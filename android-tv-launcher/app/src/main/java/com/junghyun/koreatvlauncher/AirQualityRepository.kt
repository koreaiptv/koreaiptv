package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** 박닌 현재 위치 미세먼지 — PM2.5 · PM10 (㎍/㎥) 과 US AQI, 관측 시각(ISO). */
data class AirNow(val pm25: Float, val pm10: Float, val usAqi: Int, val observedAt: String)

/**
 * 키 없이 쓸 수 있는 Open-Meteo Air Quality 무료 API 로
 * 박닌(Bắc Ninh Võ Cường, 21.1696 / 106.0548, Asia/Ho_Chi_Minh)의
 * 현재 미세먼지(PM2.5 · PM10 · US AQI)를 가져온다. 실패하면 조용히 null 을 돌려준다.
 */
object AirQualityRepository {

    private const val ENDPOINT =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=21.1696&longitude=106.0548&current=pm2_5,pm10,us_aqi&timezone=Asia%2FHo_Chi_Minh"

    /** 환경부 PM2.5 등급 — 등급 이름 · 등급 글자색 · 색 점 */
    enum class Grade(val labelRes: Int, val colorRes: Int, val dotRes: Int) {
        GOOD(R.string.air_grade_good, R.color.air_good, R.drawable.dot_air_good),
        MODERATE(R.string.air_grade_moderate, R.color.air_moderate, R.drawable.dot_air_moderate),
        BAD(R.string.air_grade_bad, R.color.air_bad, R.drawable.dot_air_bad),
        VERY_BAD(R.string.air_grade_very_bad, R.color.air_very_bad, R.drawable.dot_air_very_bad)
    }

    /** 환경부 기준(정수 ㎍/㎥): 좋음 0–15 · 보통 16–35 · 나쁨 36–75 · 매우나쁨 76 이상. */
    fun grade(pm25: Float): Grade {
        val v = pm25.roundToInt()
        return when {
            v <= 15 -> Grade.GOOD
            v <= 35 -> Grade.MODERATE
            v <= 75 -> Grade.BAD
            else -> Grade.VERY_BAD
        }
    }

    /** 박닌 현재 미세먼지. */
    fun fetch(): AirNow? = fetchUrl(ENDPOINT)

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
            val usAqi = current.optInt("us_aqi", -1)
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
