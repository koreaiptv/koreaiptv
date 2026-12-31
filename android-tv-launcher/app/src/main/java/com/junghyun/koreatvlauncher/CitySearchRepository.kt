package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/** 도시 검색 결과 한 건 — 표시 이름 · 지역(도/주) · 나라 · 좌표 · 타임존. */
data class CityResult(
    val name: String,
    val admin1: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val tz: String
) {
    /** 목록 아래 줄에 보여 줄 지역 설명 (예: `경상북도 · 대한민국`) */
    val subtitle: String
        get() = listOf(admin1, country)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
}

/**
 * 키 없이 쓰는 Open-Meteo Geocoding API (v1.6) 로 도시를 검색한다.
 * 한국어·영어·베트남어 도시명을 모두 검색할 수 있고, 결과는 name·admin1·country·latitude·longitude·timezone 이다.
 *
 * Open-Meteo 지명 DB 는 한국어 짧은 이름(서울·부산·구미 등)을 마을 이름으로 먼저 찾는 경우가 있어,
 * 주요 한국어 도시명은 영어 별칭으로 한 번 더 찾아 합친다(별칭 결과를 앞에 둔다).
 */
object CitySearchRepository {

    private const val SEARCH_URL = "https://geocoding-api.open-meteo.com/v1/search"

    private val KOREAN_ALIASES = mapOf(
        "서울" to "Seoul", "서울특별시" to "Seoul",
        "부산" to "Busan", "부산광역시" to "Busan",
        "대구" to "Daegu", "대구광역시" to "Daegu",
        "인천" to "Incheon", "대전" to "Daejeon",
        "광주" to "Gwangju", "울산" to "Ulsan",
        "수원" to "Suwon", "제주" to "Jeju", "제주시" to "Jeju",
        "구미" to "Gumi", "포항" to "Pohang", "창원" to "Changwon",
        "전주" to "Jeonju", "청주" to "Cheongju", "천안" to "Cheonan",
        "박닌" to "Bac Ninh", "하노이" to "Hanoi", "다낭" to "Da Nang",
        "호치민" to "Ho Chi Minh City", "하이퐁" to "Hai Phong",
        "후에" to "Hue", "냐짱" to "Nha Trang",
        "도쿄" to "Tokyo", "오사카" to "Osaka", "후쿠오카" to "Fukuoka",
        "교토" to "Kyoto", "삿포로" to "Sapporo", "오키나와" to "Okinawa",
        "나고야" to "Nagoya", "방콕" to "Bangkok", "싱가포르" to "Singapore",
        "베이징" to "Beijing", "상하이" to "Shanghai", "타이베이" to "Taipei",
        "뉴욕" to "New York", "로스앤젤레스" to "Los Angeles",
        "파리" to "Paris", "런던" to "London", "시드니" to "Sydney"
    )

    /** 검색어로 최대 8개의 도시 후보를 돌려준다. 실패하면 빈 목록. */
    fun search(query: String): List<CityResult> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val alias = KOREAN_ALIASES[q] ?: KOREAN_ALIASES[q.removeSuffix("시").trim()]
        val out = ArrayList<CityResult>()
        val seen = HashSet<String>()

        fun addAll(list: List<CityResult>) {
            for (c in list) {
                val key = "${c.name.lowercase(Locale.ROOT)}|${c.admin1.lowercase(Locale.ROOT)}|" +
                    "${(c.lat * 100).roundToInt()}|${(c.lon * 100).roundToInt()}"
                if (seen.add(key)) out.add(c)
                if (out.size >= MAX_RESULTS) return
            }
        }

        if (alias != null) addAll(queryApi(alias))
        if (out.size < MAX_RESULTS) addAll(queryApi(q))
        return out.take(MAX_RESULTS)
    }

    private fun queryApi(q: String): List<CityResult> {
        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = "$SEARCH_URL?name=$encoded&count=$MAX_RESULTS&language=ko&format=json"
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = 5000
            c.readTimeout = 5000
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode !in 200..299) return emptyList()

            val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val arr = json.optJSONArray("results") ?: return emptyList()
            val list = ArrayList<CityResult>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                val lat = o.optDouble("latitude", Double.NaN)
                val lon = o.optDouble("longitude", Double.NaN)
                if (name.isEmpty() || lat.isNaN() || lon.isNaN()) continue
                val tz = o.optString("timezone", "").trim().ifBlank { "auto" }
                list.add(
                    CityResult(
                        name = name,
                        admin1 = o.optString("admin1", "").trim(),
                        country = o.optString("country", "").trim(),
                        lat = lat,
                        lon = lon,
                        tz = tz
                    )
                )
            }
            return list
        } catch (t: Throwable) {
            return emptyList()
        } finally {
            try {
                conn?.disconnect()
            } catch (t: Throwable) {
                // 무시
            }
        }
    }

    private const val MAX_RESULTS = 8
}
