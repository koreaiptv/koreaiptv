package com.junghyun.koreatvplayer

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * 재생목록 다운로드 + 내부 저장소 캐시(filesDir/playlist_cache.m3u).
 * - 네트워크가 느리거나 끊겨도 캐시로 즉시 시작할 수 있다.
 * - load() 의 callback 은 항상 메인 스레드에서 호출된다.
 */
object PlaylistStore {

    const val DEFAULT_URL =
        "https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/korea_working_20261228.m3u"

    private const val CACHE_FILE = "playlist_cache.m3u"
    private const val TIMEOUT_MS = 15_000
    private const val HTTP_USER_AGENT = "KoreaTVPlayer/1.0 (Android)"

    data class Result(
        val channels: List<Channel>,
        val fromCache: Boolean,
        val error: String?
    )

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "playlist-loader").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 캐시된 재생목록. 없으면 빈 목록. */
    fun readCache(context: Context): List<Channel> {
        return try {
            val file = File(context.filesDir, CACHE_FILE)
            if (!file.exists()) emptyList() else M3uParser.parse(file.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 네트워크에서 받아 파싱한다. 실패하면 캐시로 대체한다. */
    fun load(context: Context, url: String, callback: (Result) -> Unit) {
        val appContext = context.applicationContext
        executor.execute {
            var fresh: List<Channel>? = null
            var error: String? = null
            try {
                val text = fetch(url)
                val parsed = M3uParser.parse(text)
                if (parsed.isEmpty()) throw IllegalStateException("채널이 없는 재생목록")
                writeCache(appContext, text)
                fresh = parsed
            } catch (e: Exception) {
                error = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            }

            val freshChannels = fresh
            val result = if (freshChannels != null) {
                Result(freshChannels, fromCache = false, error = null)
            } else {
                val cached = readCache(appContext)
                Result(cached, fromCache = cached.isNotEmpty(), error = error)
            }
            mainHandler.post { callback(result) }
        }
    }

    private fun fetch(urlText: String): String {
        val conn = URL(urlText).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", HTTP_USER_AGENT)
            conn.setRequestProperty("Cache-Control", "no-cache")
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun writeCache(context: Context, text: String) {
        try {
            File(context.filesDir, CACHE_FILE).writeText(text, Charsets.UTF_8)
        } catch (_: Exception) {
            // 캐시 저장 실패는 무시 (다음에 네트워크로 다시 받는다)
        }
    }
}
