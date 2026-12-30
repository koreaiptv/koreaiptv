package com.junghyun.koreatvplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 방송국 로고(tvg-logo) 로더 (v1.13) — 외부 라이브러리 없이 Android 기본 API 만으로 동작.
 *
 * - 메모리 캐시: LruCache (최대 8MB, 다운샘플된 비트맵)
 * - 디스크 캐시: cacheDir/logos (최대 12MB, 넘으면 오래된 것부터 정리)
 * - 네트워크: HttpURLConnection (연결 5초 · 읽기 6초, 리다이렉트 최대 5회 직접 처리 —
 *   상대 경로와 http↔https 전환 리다이렉트 모두 따라간다)
 * - 다운샘플링: 큰 로고는 inSampleSize 로 최대 변 128px 안팎으로 줄여 TV 메모리를 작게 유지
 * - 뷰 재활용 안전: ImageView 에 URL 태그(R.id.logo_tag)를 붙이고, 메인 스레드에서 적용하기 전에
 *   태그가 아직 그 URL 인지 확인한다 (스크롤로 다른 채널의 행이 된 뒤 늦게 도착한 로고가 덮이지 않게)
 * - 실패한 URL 은 세션 동안 기억(음수 캐시)해 스크롤할 때마다 다시 요청하지 않는다
 * - 로고가 없거나 실패하면 ImageView 를 숨기고 1~2글자 모노그램 배지를 보여준다
 * - .svg 는 BitmapFactory 로 디코딩할 수 없으므로 요청하지 않고 모노그램으로 대체한다
 *   (위키미디어 썸네일 `...svg.png` 는 PNG 이므로 그대로 표시된다)
 */
object LogoLoader {

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_REDIRECTS = 5
    private const val TARGET_MAX_PX = 128
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val MEMORY_CACHE_KB = 8 * 1024
    private const val DISK_CACHE_MAX_BYTES = 12L * 1024 * 1024
    private const val DISK_CACHE_TRIM_BYTES = 8L * 1024 * 1024
    private const val DISK_DIR_NAME = "logos"

    // 위키미디어(upload.wikimedia.org)는 일반 브라우저 UA 를 429 로 막으므로 앱 이름·주소가 든 UA 를 쓴다.
    private const val USER_AGENT =
        "KoreaTVPlayer/1.13 (Android TV logo fetcher; https://github.com/koreaiptv/koreaiptv)"

    private val executor: ExecutorService = Executors.newFixedThreadPool(4) { r ->
        Thread(r, "LogoLoader").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 메모리 캐시 (URL → 다운샘플된 비트맵), 최대 8MB */
    private var memoryCache: LruCache<String, Bitmap>? = null

    /** 세션 동안 실패한 URL (네트워크 오류 · 디코딩 실패) */
    private val failedUrls = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var diskDir: File? = null

    @Volatile
    private var initialized = false

    /** 앱 시작 시 한 번 호출 (applicationContext 로 cacheDir/logos 를 준비한다). */
    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            diskDir = File(app.cacheDir, DISK_DIR_NAME)
            memoryCache = object : LruCache<String, Bitmap>(MEMORY_CACHE_KB) {
                override fun sizeOf(key: String, value: Bitmap): Int =
                    maxOf(1, value.byteCount / 1024)
            }
            initialized = true
            executor.execute { pruneDiskIfNeeded() }
        }
    }

    /**
     * 채널 하나의 로고를 [image] 에 표시한다. 로고가 없거나(blank · svg) 아직/실패로 못 불러오면
     * [image] 를 숨기고 [monogram] 에 채널 이름 1~2글자 배지를 보여준다.
     */
    fun bind(image: ImageView, monogram: TextView, url: String?, channelName: String) {
        init(image.context)
        val cleanUrl = normalizeUrl(url)

        monogram.text = monogramFor(channelName)
        image.setTag(R.id.logo_tag, cleanUrl)
        image.setImageDrawable(null)
        image.visibility = View.INVISIBLE
        monogram.visibility = View.VISIBLE
        if (cleanUrl == null) return

        val cached = memoryCache?.get(cleanUrl)
        if (cached != null && !cached.isRecycled) {
            showBitmap(image, monogram, cached)
            return
        }
        if (failedUrls.containsKey(cleanUrl)) return

        executor.execute {
            val bitmap = loadBitmap(cleanUrl)
            if (bitmap == null) {
                failedUrls[cleanUrl] = true
                return@execute
            }
            mainHandler.post {
                // 뷰 재활용 대비: 이 ImageView 가 아직 같은 URL 을 담당할 때만 적용한다.
                if (image.getTag(R.id.logo_tag) == cleanUrl) {
                    showBitmap(image, monogram, bitmap)
                }
            }
        }
    }

    /** 채널 이름에서 모노그램 배지 글자 1~2개를 만든다. 예) "KBS World [1080p]" → "KB", "채널A" → "채널" */
    fun monogramFor(name: String): String {
        val cleaned = name.replace(Regex("\\s*\\[[^\\]]*\\]\\s*"), " ").trim()
        val sb = StringBuilder()
        for (ch in cleaned) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch)
                if (sb.length >= 2) break
            }
        }
        return sb.toString().uppercase(Locale.US).ifEmpty { "TV" }
    }

    private fun showBitmap(image: ImageView, monogram: TextView, bitmap: Bitmap) {
        image.setImageBitmap(bitmap)
        image.visibility = View.VISIBLE
        monogram.visibility = View.INVISIBLE
    }

    private fun normalizeUrl(raw: String?): String? {
        val url = raw?.trim().orEmpty()
        if (url.isEmpty()) return null
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        return if (isSvg(url)) null else url
    }

    /** 확장자가 .svg/.svgz 인 URL 인지 (위키미디어 썸네일 `...svg.png` 는 PNG 이므로 false) */
    private fun isSvg(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return path.endsWith(".svg") || path.endsWith(".svgz")
    }

    private fun loadBitmap(url: String): Bitmap? {
        // 1) 메모리 캐시 (다른 스레드가 먼저 올렸을 수도 있다)
        val inMemory = memoryCache?.get(url)
        if (inMemory != null && !inMemory.isRecycled) return inMemory

        // 2) 디스크 캐시
        val file = diskFileFor(url)
        if (file != null && file.isFile && file.length() > 0) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                val decoded = decode(bytes)
                if (decoded != null) {
                    memoryCache?.put(url, decoded)
                    return decoded
                }
            }
            // 깨진 캐시 파일은 지우고 네트워크에서 다시 받는다
            runCatching { file.delete() }
        }

        // 3) 네트워크 다운로드 → 디코딩 → 캐시
        val bytes = download(url) ?: return null
        val bitmap = decode(bytes) ?: return null
        memoryCache?.put(url, bitmap)
        writeDiskCache(url, bytes)
        return bitmap
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            val maxDim = maxOf(w, h)
            var sample = 1
            while (maxDim / sample > TARGET_MAX_PX) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (e: OutOfMemoryError) {
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun download(url: String): ByteArray? {
        var current: URL = try {
            URL(url)
        } catch (e: Exception) {
            return null
        }
        var redirects = 0
        while (true) {
            val conn: HttpURLConnection = try {
                (current.openConnection() as? HttpURLConnection) ?: return null
            } catch (e: Exception) {
                return null
            }
            try {
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/*;q=0.8")
                conn.setRequestProperty("Accept-Encoding", "identity")
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) return null
                    redirects++
                    // 상대 경로 리다이렉트와 http↔https 전환 리다이렉트를 모두 따라간다
                    current = URL(current, location)
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                val contentType = conn.contentType.orEmpty().lowercase(Locale.US)
                if (contentType.startsWith("text/") || contentType.contains("html") || contentType.contains("svg")) {
                    return null
                }
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        if (out.size() > MAX_IMAGE_BYTES) return null
                    }
                }
                val bytes = out.toByteArray()
                return if (bytes.isNotEmpty()) bytes else null
            } catch (e: Exception) {
                return null
            } finally {
                conn.disconnect()
            }
        }
    }

    // ------------------------------------------------------------------
    // 디스크 캐시 (cacheDir/logos)
    // ------------------------------------------------------------------

    private fun diskFileFor(url: String): File? {
        val dir = diskDir ?: return null
        return File(dir, md5Hex(url) + ".img")
    }

    private fun writeDiskCache(url: String, bytes: ByteArray) {
        val dir = diskDir ?: return
        val file = diskFileFor(url) ?: return
        try {
            if (!dir.exists()) dir.mkdirs()
            if (file.isFile && file.length() > 0) return
            val tmp = File.createTempFile("logo_", ".tmp", dir)
            try {
                FileOutputStream(tmp).use { it.write(bytes) }
                if (!tmp.renameTo(file)) tmp.delete()
            } catch (e: Exception) {
                tmp.delete()
            }
            pruneDiskIfNeeded()
        } catch (e: Exception) {
            // 디스크 캐시 실패는 무시 (메모리 캐시로 계속 동작)
        }
    }

    private fun pruneDiskIfNeeded() {
        val dir = diskDir ?: return
        try {
            if (!dir.exists()) return
            val files = dir.listFiles() ?: return
            var total = 0L
            for (f in files) total += f.length()
            if (total <= DISK_CACHE_MAX_BYTES) return
            val sorted = files.sortedBy { it.lastModified() }
            var remaining = total
            for (f in sorted) {
                if (remaining <= DISK_CACHE_TRIM_BYTES) break
                val len = f.length()
                if (f.delete()) remaining -= len
            }
        } catch (e: Exception) {
            // 정리 실패는 무시
        }
    }

    private fun md5Hex(text: String): String {
        return try {
            val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) sb.append(String.format(Locale.US, "%02x", b))
            sb.toString()
        } catch (e: Exception) {
            Math.abs(text.hashCode()).toString(16)
        }
    }
}
