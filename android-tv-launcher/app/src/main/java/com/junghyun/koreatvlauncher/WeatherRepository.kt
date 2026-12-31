package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** 현재 날씨(섭씨 정수 + WMO 날씨 코드). */
data class WeatherNow(val tempC: Int, val code: Int)

/**
 * 키 없이 쓸 수 있는 Open-Meteo 무료 API 로 날씨를 가져온다.
 *
 * v1.6: 위치를 고정 좌표로 두지 않고 `fetchAt(lat, lon, timezone)` 으로 아무 도시의
 * 현재 기온·날씨 코드를 가져올 수 있게 일반화했다. 첫 번째 날씨는 IP 로 감지한 현재 위치,
 * 두 번째 날씨는 검색으로 고른 도시 좌표를 쓴다.
 * 기존 호출(fetch = 박닌, fetchGumi = 구미)도 그대로 동작한다.
 */
object WeatherRepository {

    private const val BASE_URL = "https://api.open-meteo.com/v1/forecast"

    /** 기본 폴백(박닌) 좌표 — 21.17 / 106.05, Asia/Ho_Chi_Minh */
    private const val DEFAULT_LAT = 21.17
    private const val DEFAULT_LON = 106.05
    private const val DEFAULT_TZ = "Asia/Ho_Chi_Minh"

    /** 구미시(경상북도 구미시) — 36.1195 / 128.3446 (두 번째 도시 기본값) */
    private const val GUMI_LAT = 36.1195
    private const val GUMI_LON = 128.3446
    private const val GUMI_TZ = "Asia/Seoul"

    /** 박닌 현재 날씨. */
    fun fetch(): WeatherNow? = fetchAt(DEFAULT_LAT, DEFAULT_LON, DEFAULT_TZ)

    /** 구미 현재 날씨. */
    fun fetchGumi(): WeatherNow? = fetchAt(GUMI_LAT, GUMI_LON, GUMI_TZ)

    /** 임의의 위도·경도·타임존의 현재 날씨 (v1.6). timezone 이 비면 Open-Meteo 의 auto 를 쓴다. */
    fun fetchAt(lat: Double, lon: Double, timezone: String): WeatherNow? {
        val tz = URLEncoder.encode(timezone.ifBlank { "auto" }, "UTF-8")
        val endpoint =
            "$BASE_URL?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=$tz"
        return fetchUrl(endpoint)
    }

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
