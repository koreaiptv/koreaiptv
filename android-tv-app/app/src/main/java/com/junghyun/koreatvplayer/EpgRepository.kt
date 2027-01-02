package com.junghyun.koreatvplayer

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * 편성표(EPG) 저장소 (v1.15).
 *
 * - 저장소 루트의 `epg_kr.json` (https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/epg_kr.json)을
 *   백그라운드에서 읽어 cacheDir/epg_kr.json 에 캐시한다. 앱 시작 시 캐시를 먼저 쓰고,
 *   캐시가 없거나 2시간 이상 지났으면 조용히 새로 받는다(오프라인이면 캐시 그대로, 실패해도 앱 동작에 영향 없음).
 * - JSON 형식: { "channels": { "<tvg-id>": [ {"s": 시작(epoch초), "e": 종료(epoch초), "t": 제목}, ... ] },
 *               "names": { "<정규화한 채널 이름>": "<tvg-id>" } }
 * - 채널 매칭 순서: tvg-id → tvg-id의 '@' 앞부분 → 정규화한 채널 이름(`names`) → 정규화한 이름 키 직접.
 * - 모든 시각은 Unix epoch 초라서 기기 시간대(베트남 UTC+7 · 한국 UTC+9)에 맞춰 정확히 표시된다.
 *   (시간 표시는 화면 쪽에서 기기 기본 시간대의 SimpleDateFormat/Calendar 로 한다)
 * - 데이터가 바뀌면 [addListener] 로 등록한 콜백을 메인 스레드에서 부른다.
 */
object EpgRepository {

    const val EPG_URL = "https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/epg_kr.json"
    private const val CACHE_FILE = "epg_kr.json"
    private const val STALE_MS = 2 * 60 * 60 * 1000L // 2시간
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val HTTP_USER_AGENT = "KoreaTVPlayer/1.15 (Android)"

    data class Program(val startSec: Long, val endSec: Long, val title: String)

    private class Parsed(val channels: Map<String, List<Program>>, val names: Map<String, String>)

    private class Guide(
        val channels: Map<String, List<Program>>,
        val names: Map<String, String>,
        /** 이 데이터를 받아온 시각(ms) — 캐시 파일이면 파일 수정 시각 */
        val fetchedAtMs: Long
    )

    @Volatile private var guide: Guide? = null
    private var appContext: Context? = null

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "epg-loader").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** Application context 로 초기화 (onCreate 에서 한 번). */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun addListener(listener: () -> Unit) {
        if (!listeners.contains(listener)) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** 편성 데이터가 하나라도 있으면 true */
    fun hasData(): Boolean = guide?.channels?.isNotEmpty() == true

    /** 데이터가 준비되면 콜백(메인 스레드) — 이미 준비돼 있으면 리스너 등록 뒤 즉시 쓰면 된다. */
    fun isReady(): Boolean = guide != null

    /**
     * 앱 시작 시 호출: 캐시를 읽어 바로 보여주고, 캐시가 없거나 2시간 넘게 지났으면
     * 네트워크에서 새로 받아 교체한다. 모든 오류는 조용히 무시한다.
     */
    fun refreshIfStale() {
        val ctx = appContext ?: return
        executor.execute {
            val cacheFile = File(ctx.cacheDir, CACHE_FILE)

            // 1) 캐시 읽기 (아직 메모리에 없을 때만)
            if (guide == null && cacheFile.isFile) {
                try {
                    val parsed = parse(cacheFile.readText(Charsets.UTF_8))
                    if (parsed != null) {
                        guide = Guide(parsed.channels, parsed.names, cacheFile.lastModified())
                        notifyListeners()
                    }
                } catch (_: Exception) {
                    // 깨진 캐시는 무시하고 네트워크로 넘어간다
                }
            }

            val current = guide
            val age = if (current != null) System.currentTimeMillis() - current.fetchedAtMs else Long.MAX_VALUE
            if (current != null && age in 0 until STALE_MS) return@execute

            // 2) 네트워크 갱신
            try {
                val text = fetch(EPG_URL)
                val parsed = parse(text) ?: return@execute
                guide = Guide(parsed.channels, parsed.names, System.currentTimeMillis())
                try {
                    cacheFile.writeText(text, Charsets.UTF_8)
                } catch (_: Exception) {
                    // 캐시 쓰기 실패는 무시 (메모리 데이터는 살아 있다)
                }
                notifyListeners()
            } catch (_: Exception) {
                // 오프라인 등 — 캐시(또는 없음) 상태로 조용히 동작
            }
        }
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    /** 지금 방송 중인 프로그램 (없으면 null) */
    fun current(channel: Channel, nowSec: Long = System.currentTimeMillis() / 1000L): Program? {
        val list = programsFor(channel) ?: return null
        for (p in list) {
            if (p.endSec <= nowSec) continue
            if (p.startSec <= nowSec) return p
            break // 아직 시작 전 → 이후 프로그램도 모두 미래
        }
        return null
    }

    /** 다음 프로그램 (지금 방송 중인 것이 끝난 뒤 시작하는 첫 프로그램) */
    fun next(channel: Channel, nowSec: Long = System.currentTimeMillis() / 1000L): Program? {
        val list = programsFor(channel) ?: return null
        for (p in list) {
            if (p.startSec > nowSec) return p
        }
        return null
    }

    /** 기기 시간대 기준 '오늘' 하루와 겹치는 편성 목록 (시간순) */
    fun today(channel: Channel, nowMs: Long = System.currentTimeMillis()): List<Program> {
        val list = programsFor(channel) ?: return emptyList()
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val dayStart = cal.timeInMillis / 1000L
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val dayEnd = cal.timeInMillis / 1000L
        val out = ArrayList<Program>()
        for (p in list) {
            if (p.endSec > dayStart && p.startSec < dayEnd) out.add(p)
        }
        return out
    }

    /** 채널의 편성 목록 전체 (오늘·내일 창) */
    fun programsFor(channel: Channel): List<Program>? {
        val g = guide ?: return null
        val id = channel.tvgId
        if (id.isNotEmpty()) {
            g.channels[id]?.let { return it }
            val base = id.substringBefore('@')
            if (base != id) g.channels[base]?.let { return it }
        }
        val norm = normalizeName(channel.name)
        if (norm.isNotEmpty()) {
            val key = g.names[norm]
            if (key != null) g.channels[key]?.let { return it }
            g.channels[norm]?.let { return it }
        }
        return null
    }

    /** 채널 이름 정규화 — 앞뒤 해상도 배지([720p]) 제거, 소문자, 한글·영문·숫자만 남김 */
    fun normalizeName(name: String): String {
        val stripped = name.replace(Regex("\\s*\\[[^\\]]*\\]\\s*$"), "").trim().ifEmpty { name.trim() }
        return stripped.lowercase(Locale.US).replace(Regex("[^0-9a-z가-힣]"), "")
    }

    // ------------------------------------------------------------------
    // 내부
    // ------------------------------------------------------------------

    private fun notifyListeners() {
        mainHandler.post {
            for (l in listeners) {
                try {
                    l()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun parse(text: String): Parsed? {
        return try {
            val root = JSONObject(text)
            val chObj = root.optJSONObject("channels") ?: return null
            val map = HashMap<String, List<Program>>(chObj.length())
            val keys = chObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val arr = chObj.optJSONArray(key) ?: continue
                val list = ArrayList<Program>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val s = o.optLong("s", 0L)
                    val e = o.optLong("e", 0L)
                    val t = o.optString("t", "").trim()
                    if (s > 0L && e > s && t.isNotEmpty()) list.add(Program(s, e, t))
                }
                if (list.isNotEmpty()) map[key] = list
            }
            val names = HashMap<String, String>()
            root.optJSONObject("names")?.let { n ->
                val nk = n.keys()
                while (nk.hasNext()) {
                    val k = nk.next()
                    val v = n.optString(k, "")
                    if (k.isNotEmpty() && v.isNotEmpty()) names[k] = v
                }
            }
            if (map.isEmpty()) null else Parsed(map, names)
        } catch (_: Exception) {
            null
        }
    }

    private fun fetch(urlText: String): String {
        val conn = URL(urlText).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", HTTP_USER_AGENT)
            conn.setRequestProperty("Cache-Control", "no-cache")
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }
}
