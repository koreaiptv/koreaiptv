package com.junghyun.koreatvlauncher

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * 런처 앱 내 업데이트 확인 (v1.2).
 *
 * GitHub Release `launcher-latest`의 JSON API를 읽어 최신 버전을 확인한다.
 * 버전 표기는 아래 순서로 찾는다.
 *  1) 릴리스 본문/제목의 `v1.2 (code 3)` 형식 (새 워크플로가 적어 두는 표기).
 *  2) 없으면 릴리스 본문의 `커밋 <sha>` 로 그 커밋의 `android-tv-launcher/app/build.gradle.kts` 를 읽어
 *     versionName·versionCode 를 확인한다 (기존 워크플로 본문에도 항상 있는 커밋 표기를 이용).
 *  3) 둘 다 없으면 버전을 알 수 없으므로 "업데이트 없음"으로 처리해 잘못된 팝업을 띄우지 않는다.
 * - 비교는 versionCode 우선, 없으면 버전 문자열(1.2 < 1.10)로 한다.
 * - 콜백은 항상 메인 스레드에서 호출된다.
 */
object UpdateChecker {

    const val RELEASE_API_URL = "https://api.github.com/repos/koreaiptv/koreaiptv/releases/tags/launcher-latest"
    const val APK_ASSET_NAME = "korea-tv-launcher.apk"
    private const val GRADLE_RAW_URL =
        "https://raw.githubusercontent.com/koreaiptv/koreaiptv/%s/android-tv-launcher/app/build.gradle.kts"

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val HTTP_USER_AGENT = "KoreaTVLauncher-UpdateCheck"
    private const val MAX_NOTES_LENGTH = 400

    data class ReleaseInfo(
        val versionName: String,
        /** 릴리스 본문에 versionCode가 없으면 -1 */
        val versionCode: Int,
        val notes: String,
        val apkUrl: String,
        val apkSize: Long
    )

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "update-checker").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 최신 릴리스 정보를 백그라운드에서 확인한다. 실패하면 info=null, error=사유. */
    fun check(callback: (ReleaseInfo?, String?) -> Unit) {
        executor.execute {
            var info: ReleaseInfo? = null
            var error: String? = null
            try {
                info = fetch()
                if (info == null) error = "릴리스 정보에 버전 표시가 없어요"
            } catch (e: Exception) {
                error = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            }
            mainHandler.post { callback(info, error) }
        }
    }

    private fun fetch(): ReleaseInfo? {
        val json = httpGet(RELEASE_API_URL, "application/vnd.github+json")
        val root = JSONObject(json)
        val name = root.optString("name", "")
        val body = root.optString("body", "")

        var versionName: String? = null
        var versionCode = -1

        // 1) 릴리스 본문/제목의 "v1.2 (code 3)" 표기
        val source = body + "\n" + name
        val fromText = Regex("v(\\d+(?:\\.\\d+){1,2})").find(source)?.groupValues?.get(1)
        if (fromText != null) {
            versionName = fromText
            versionCode = Regex("code\\s*(\\d+)", RegexOption.IGNORE_CASE).find(source)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("versionCode\\s*[:=]?\\s*(\\d+)", RegexOption.IGNORE_CASE).find(source)?.groupValues?.get(1)?.toIntOrNull()
                ?: -1
        } else {
            // 2) 본문의 "커밋 <sha>" 로 그 커밋의 build.gradle.kts 에서 버전을 읽는다 (없으면 main 기준)
            val sha = Regex("커밋\\s+([0-9a-fA-F]{7,40})").find(body)?.groupValues?.get(1)
            val ref = sha ?: "main"
            val gradle = httpGet(GRADLE_RAW_URL.format(ref), "text/plain")
            val vn = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(gradle)?.groupValues?.get(1)
            if (vn != null) {
                versionName = vn
                versionCode = Regex("versionCode\\s*=\\s*(\\d+)").find(gradle)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            }
        }
        val resolvedName = versionName ?: return null

        var apkUrl = ""
        var apkSize = 0L
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name") == APK_ASSET_NAME) {
                    apkUrl = a.optString("browser_download_url", "")
                    apkSize = a.optLong("size", 0L)
                    break
                }
            }
        }
        return ReleaseInfo(resolvedName, versionCode, buildNotes(body), apkUrl, apkSize)
    }

    private fun httpGet(urlText: String, accept: String): String {
        val conn = URL(urlText).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", HTTP_USER_AGENT)
            conn.setRequestProperty("Accept", accept)
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** 릴리스 본문에서 버전 표기·커밋 줄을 뺀 짧은 안내문. */
    private fun buildNotes(body: String): String {
        val lines = ArrayList<String>()
        for (raw in body.replace("\r\n", "\n").split('\n')) {
            var line = raw.trim()
            if (line.isEmpty()) continue
            line = line.replace(Regex("^v\\d+(?:\\.\\d+)*\\s*\\(code\\s*\\d+\\)\\s*[—\\-·:]?\\s*", RegexOption.IGNORE_CASE), "")
            if (line.isEmpty()) continue
            if (line.contains("커밋 ")) continue
            lines.add(line)
        }
        val text = lines.joinToString("\n")
        return if (text.length > MAX_NOTES_LENGTH) text.substring(0, MAX_NOTES_LENGTH) + "…" else text
    }

    /** 원격 버전이 현재 설치된 버전보다 새로운지 (versionCode 우선, 없으면 버전 문자열 비교). */
    fun isNewer(remote: ReleaseInfo, currentCode: Int, currentName: String): Boolean {
        if (remote.versionCode > 0) return remote.versionCode > currentCode
        return compareVersionNames(remote.versionName, currentName) > 0
    }

    /** "1.10" vs "1.9" 같은 점(.) 구분 버전 문자열 비교. a가 크면 양수. */
    fun compareVersionNames(a: String, b: String): Int {
        val pa = a.trim().split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.trim().split('.').map { it.toIntOrNull() ?: 0 }
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
