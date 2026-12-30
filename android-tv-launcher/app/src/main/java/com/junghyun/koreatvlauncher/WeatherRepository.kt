package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** 현재 날씨(섭씨 정수 + WMO 날씨 코드). */
data class WeatherNow(val tempC: Int, val code: Int)

/**
 * 키 없이 쓸 수 있는 Open-Meteo 무료 API 로
 *  - 박닌(Bắc Ninh, 21.17 / 106.05, Asia/Ho_Chi_Minh)
 *  - 구미(경북 구미시, 36.1195 / 128.3446, Asia/Seoul)
 * 의 현재 기온과 날씨 코드를 가져온다. 실패하면 조용히 null 을 돌려준다.
 */
object WeatherRepository {

    private const val ENDPOINT =
        "https://api.open-meteo.com/v1/forecast?latitude=21.17&longitude=106.05&current=temperature_2m,weather_code&timezone=Asia%2FHo_Chi_Minh"

    /** 구미시(경상북도 구미시) — 36.1195, 128.3446 */
    private const val GUMI_ENDPOINT =
        "https://api.open-meteo.com/v1/forecast?latitude=36.1195&longitude=128.3446&current=temperature_2m,weather_code&timezone=Asia%2FSeoul"

    /** 박닌 현재 날씨. */
    fun fetch(): WeatherNow? = fetchUrl(ENDPOINT)

    /** 구미 현재 날씨. */
    fun fetchGumi(): WeatherNow? = fetchUrl(GUMI_ENDPOINT)

    private fun fetchUrl(endpoint: String): WeatherNow? {
        var conn: HttpURLConnection? = null
        try {
            val c = URL(endpoint).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = 4500
            c.readTimeout = 4500
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode !in 200..299) return null

            val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val current = json.optJSONObject("current") ?: return null
            if (!current.has("temperature_2m")) return null
            val temp = current.optDouble("temperature_2m", Double.NaN)
            if (temp.isNaN()) return null
            val code = current.optInt("weather_code", -1)
            return WeatherNow(temp.roundToInt(), code)
        } catch (t: Throwable) {
            return null
        } finally {
            try {
                conn?.disconnect()
            } catch (t: Throwable) {
                // 무시
            }
        }
    }

    /** WMO 날씨 코드 → (이모지, 한글 설명) */
    fun describe(code: Int): Pair<String, String> = when (code) {
        0 -> "☀️" to "맑음"
        1 -> "🌤️" to "대체로 맑음"
        2 -> "⛅" to "구름 조금"
        3 -> "☁️" to "흐림"
        45, 48 -> "🌫️" to "안개"
        51, 53, 55 -> "🌦️" to "이슬비"
        56, 57 -> "🌧️" to "어는 이슬비"
        61 -> "🌦️" to "약한 비"
        63 -> "🌧️" to "비"
        65 -> "🌧️" to "강한 비"
        66, 67 -> "🌧️" to "어는 비"
        71, 73, 75, 77 -> "🌨️" to "눈"
        80, 81 -> "🌦️" to "소나기"
        82 -> "⛈️" to "강한 소나기"
        85, 86 -> "🌨️" to "눈 소나기"
        95 -> "⛈️" to "천둥번개"
        96, 99 -> "⛈️" to "우박 동반 천둥번개"
        else -> "🌙" to "고요함"
    }
}
