package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** 현재 위치 대기질 — US AQI · PM2.5 · PM10 (㎍/㎥), 관측 시각(ISO). */
data class AirNow(val pm25: Float, val pm10: Float, val usAqi: Int, val observedAt: String)

/**
 * 키 없이 쓸 수 있는 Open-Meteo Air Quality 무료 API 로 현재 대기질
 * (US AQI · PM2.5 · PM10)을 가져온다. 실패하면 조용히 null 을 돌려준다.
 *
 * v1.4: 메인 배지 등급은 미국 EPA(US AQI — IQAir·AirVisual·Apple 날씨와 같은 기준)로 매긴다.
 * v1.6: `fetchAt(lat, lon, timezone)` 을 추가해 첫 번째 날씨(현재 위치)와 같은 좌표를 쓴다.
 *       기존 기본값(박닌 Võ Cường, 21.1696 / 106.0548, Asia/Ho_Chi_Minh)은 fetch() 로 유지.
 */
object AirQualityRepository {

    private const val AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"

    /** 기본 폴백(박닌 Võ Cường) 좌표 */
    private const val DEFAULT_LAT = 21.1696
    private const val DEFAULT_LON = 106.0548
    private const val DEFAULT_TZ = "Asia/Ho_Chi_Minh"

    /** US AQI 등급 — 등급 이름 · 등급 글자색 · 색 점 */
    enum class Grade(val labelRes: Int, val colorRes: Int, val dotRes: Int) {
        GOOD(R.string.air_grade_good, R.color.air_good, R.drawable.dot_air_good),
        MODERATE(R.string.air_grade_moderate, R.color.air_moderate, R.drawable.dot_air_moderate),
        SENSITIVE(R.string.air_grade_sensitive, R.color.air_sensitive, R.drawable.dot_air_sensitive),
        BAD(R.string.air_grade_bad, R.color.air_bad, R.drawable.dot_air_bad),
        VERY_BAD(R.string.air_grade_very_bad, R.color.air_very_bad, R.drawable.dot_air_very_bad)
    }

    /** US EPA(US AQI) 기준: 좋음 0–50 · 보통 51–100 · 민감나쁨 101–150 · 나쁨 151–200 · 매우나쁨 201 이상. */
    fun grade(usAqi: Int): Grade = when {
        usAqi <= 50 -> Grade.GOOD
        usAqi <= 100 -> Grade.MODERATE
        usAqi <= 150 -> Grade.SENSITIVE
        usAqi <= 200 -> Grade.BAD
        else -> Grade.VERY_BAD
    }

    /**
     * API 가 us_aqi 를 비워 보냈을 때만 쓰는 미국 EPA PM2.5(24시간) → US AQI 환산.
     * 구간: 0–12.0→0–50 · 12.1–35.4→51–100 · 35.5–55.4→101–150 · 55.5–150.4→151–200 · 150.5–250.4→201–300 · 그 이상→301–500.
     */
    fun usAqiFromPm25(pm25: Float): Int {
        val c = pm25.toDouble()
        val cLow: Double
        val cHigh: Double
        val iLow: Int
        val iHigh: Int
        when {
            c <= 12.0 -> {
                cLow = 0.0; cHigh = 12.0; iLow = 0; iHigh = 50
            }
            c <= 35.4 -> {
                cLow = 12.1; cHigh = 35.4; iLow = 51; iHigh = 100
            }
            c <= 55.4 -> {
                cLow = 35.5; cHigh = 55.4; iLow = 101; iHigh = 150
            }
            c <= 150.4 -> {
                cLow = 55.5; cHigh = 150.4; iLow = 151; iHigh = 200
            }
            c <= 250.4 -> {
                cLow = 150.5; cHigh = 250.4; iLow = 201; iHigh = 300
            }
            c <= 350.4 -> {
                cLow = 250.5; cHigh = 350.4; iLow = 301; iHigh = 400
            }
            c <= 500.4 -> {
                cLow = 350.5; cHigh = 500.4; iLow = 401; iHigh = 500
            }
            else -> return 500
        }
        val aqi = (iHigh - iLow) / (cHigh - cLow) * (c - cLow) + iLow
        return aqi.roundToInt().coerceIn(iLow, iHigh)
    }

    /** 박닌(기본 좌표) 현재 대기질. */
    fun fetch(): AirNow? = fetchAt(DEFAULT_LAT, DEFAULT_LON, DEFAULT_TZ)

    /** 임의의 위도·경도·타임존의 현재 대기질 (v1.6). timezone 이 비면 Open-Meteo 의 auto 를 쓴다. */
    fun fetchAt(lat: Double, lon: Double, timezone: String): AirNow? {
        val tz = URLEncoder.encode(timezone.ifBlank { "auto" }, "UTF-8")
        val endpoint =
            "$AIR_URL?latitude=$lat&longitude=$lon&current=pm2_5,pm10,us_aqi&timezone=$tz"
        return fetchUrl(endpoint)
    }

    private fun fetchUrl(endpoint: String): AirNow? {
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
            val pm25 = current.optDouble("pm2_5", Double.NaN)
            if (pm25.isNaN()) return null
            val pm10 = current.optDouble("pm10", Double.NaN)
            val apiAqi = current.optInt("us_aqi", -1)
            val usAqi = if (apiAqi >= 0) apiAqi else usAqiFromPm25(pm25.toFloat())
            val observedAt = current.optString("time", "")
            return AirNow(
                pm25.toFloat(),
                if (pm10.isNaN()) 0f else pm10.toFloat(),
                usAqi,
                observedAt
            )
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
}
