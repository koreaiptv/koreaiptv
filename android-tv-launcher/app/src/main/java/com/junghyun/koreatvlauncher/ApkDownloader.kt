package com.junghyun.koreatvlauncher

import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 런처 앱 내 업데이트용 APK 다운로더 (v1.2).
 * - 백그라운드 스레드 하나에서 순서대로 내려받고, 진행률·완료·오류 콜백은 메인 스레드에서 호출한다.
 * - .part 임시 파일에 받은 뒤 크기(1MB 이상)와 ZIP 헤더(PK)를 확인하고 최종 파일로 바꾼다.
 */
object ApkDownloader {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MIN_APK_SIZE = 1_048_576L // 1MB — 오류 페이지·빈 파일 거르기
    private const val HTTP_USER_AGENT = "KoreaTVLauncher-Updater"

    /** 진행 중인 다운로드 핸들 (취소용). */
    class Task internal constructor(private val cancelFlag: AtomicBoolean) {
        fun cancel() {
            cancelFlag.set(true)
        }
    }

    data class Progress(val downloaded: Long, val total: Long) {
        /** 0~100, 전체 크기를 모르면 -1 */
        val percent: Int
            get() = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else -1
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "apk-downloader").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    fun download(
        url: String,
        destFile: File,
        onProgress: (Progress) -> Unit,
        onSuccess: (File) -> Unit,
        onError: (String) -> Unit
    ): Task {
        val cancelFlag = AtomicBoolean(false)
        executor.execute {
            try {
                if (url.isBlank()) throw IllegalStateException("다운로드 주소 없음")
                val dir = destFile.parentFile
                if (dir != null && !dir.exists()) dir.mkdirs()
                val tmp = File(destFile.parentFile, destFile.name + ".part")
                if (tmp.exists()) tmp.delete()

                val conn = URL(url).openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.instanceFollowRedirects = true
                    conn.setRequestProperty("User-Agent", HTTP_USER_AGENT)
                    val code = conn.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val total = conn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: -1L

                    var downloaded = 0L
                    var lastReport = 0L
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (cancelFlag.get()) {
                                    tmp.delete()
                                    throw DownloadCancelledException()
                                }
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastReport >= 200L || (total > 0 && downloaded >= total)) {
                                    lastReport = now
                                    val progress = Progress(downloaded, total)
                                    mainHandler.post { onProgress(progress) }
                                }
                            }
                        }
                    }

                    if (cancelFlag.get()) {
                        tmp.delete()
                        throw DownloadCancelledException()
                    }
                    if (downloaded < MIN_APK_SIZE) {
                        tmp.delete()
                        throw IllegalStateException("APK 크기가 너무 작아요")
                    }
                    if (total > 0 && downloaded != total) {
                        tmp.delete()
                        throw IllegalStateException("다운로드가 중간에 끊겼어요")
                    }
                    if (!looksLikeZip(tmp)) {
                        tmp.delete()
                        throw IllegalStateException("APK 파일이 아니에요")
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!tmp.renameTo(destFile)) {
                        tmp.copyTo(destFile, overwrite = true)
                        tmp.delete()
                    }
                    mainHandler.post { onSuccess(destFile) }
                } finally {
                    conn.disconnect()
                }
            } catch (e: DownloadCancelledException) {
                mainHandler.post { onError("취소했어요") }
            } catch (e: Exception) {
                mainHandler.post { onError(e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName) }
            }
        }
        return Task(cancelFlag)
    }

    private fun looksLikeZip(file: File): Boolean {
        return try {
            file.inputStream().use { input ->
                val b0 = input.read()
                val b1 = input.read()
                b0 == 'P'.code && b1 == 'K'.code
            }
        } catch (_: Exception) {
            false
        }
    }

    private class DownloadCancelledException : Exception()
}
