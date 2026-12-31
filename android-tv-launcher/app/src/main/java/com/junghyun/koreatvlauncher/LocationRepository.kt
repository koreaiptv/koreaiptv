package com.junghyun.koreatvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** IP 기반으로 감지한 현재 위치 — 도시 표시 이름 · 위도 · 경도 · IANA 타임존. */
data class GeoPlace(val city: String, val lat: Double, val lon: Double, val tz: String)

/**
 * 키 없이 쓸 수 있는 IP 위치 조회 (v1.6).
 *
 * 안드로이드 TV(CASPER ATV R1)에는 GPS 가 없고 권한 팝업도 불편하므로
 * 1순위 get.geojs.io → 2순위 ipwho.is 로 공인 IP 의 도시·좌표·타임존을 가져온다.
 * 둘 다 실패하면 null 을 돌려주고, 호출한 쪽이 저장된 캐시나 기본 폴백(박닌)을 쓴다.
 *
 * v1.7: 이 IP 조회는 첫 번째 도시가 ‘IP 자동 감지’ 모드일 때만 호출된다.
 * 수동 고정(기본값 박닌 21.1696 · 106.0548 · Asia/Ho_Chi_Minh)일 때는 호출하지 않는다.
 */
object LocationRepository {

    private const val GEOJS_URL = "https://get.geojs.io/v1/ip/geo.json"
    private const val IPWHO_URL = "https://ipwho.is/"

    /** 감지 성공 시 GeoPlace, 둘 다 실패하면 null. */
    fun detect(): GeoPlace? = fetchGeoJs() ?: fetchIpWho()

    /** 1순위: get.geojs.io — latitude/longitude 가 문자열로 오는 경우가 많다. */
    private fun fetchGeoJs(): GeoPlace? {
        val json = getJson(GEOJS_URL) ?: return null
        val lat = json.optString("latitude", "").toDoubleOrNull()
            ?: json.optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
            ?: return null
        val lon = json.optString("longitude", "").toDoubleOrNull()
            ?: json.optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
            ?: return null
        if (!validCoords(lat, lon)) return null
        val city = displayCity(json.optString("city", ""))
        val tz = json.optString("timezone", "").trim()
        return GeoPlace(city.ifEmpty { "현재 위치" }, lat, lon, tz.ifBlank { "auto" })
    }

    /** 2순위 폴백: ipwho.is — success=true, timezone.id 안에 타임존이 들어 있다. */
    private fun fetchIpWho(): GeoPlace? {
        val json = getJson(IPWHO_URL) ?: return null
        if (json.has("success") && !json.optBoolean("success", false)) return null
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN() || !validCoords(lat, lon)) return null
        val city = displayCity(json.optString("city", ""))
        val tz = json.optJSONObject("timezone")?.optString("id", "")?.trim().orEmpty()
        return GeoPlace(city.ifEmpty { "현재 위치" }, lat, lon, tz.ifBlank { "auto" })
    }

    private fun getJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.requestMethod = "GET"
            c.connectTimeout = 4000
            c.readTimeout = 4000
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode !in 200..299) return null
            val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONObject(body)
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

    private fun validCoords(lat: Double, lon: Double): Boolean =
        lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0 &&
            !(lat == 0.0 && lon == 0.0)

    /**
     * IP 조회가 돌려준 영문/현지 지명을 화면에 짧게 띄울 이름으로 다듬는다.
     * 자주 나오는 도시는 한국어 이름으로 바꾸고, 모르는 도시는 원래 이름을 짧게 자른다.
     */
    fun displayCity(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        val key = s.lowercase(Locale.ROOT)
            .removePrefix("thành phố ")
            .removePrefix("thanh pho ")
            .removePrefix("phường ")
            .removePrefix("phuong ")
            .trim()
        val mapped = when (key) {
            "bac ninh", "bắc ninh", "băc ninh" -> "박닌"
            "vo cuong", "võ cường", "vo cuong ward" -> "박닌"
            "hanoi", "hà nội", "ha noi" -> "하노이"
            "ho chi minh city", "ho chi minh", "thành phố hồ chí minh",
            "tp. hồ chí minh", "sài gòn", "saigon" -> "호치민"
            "da nang", "đà nẵng" -> "다낭"
            "hai phong", "hải phòng" -> "하이퐁"
            "hue", "huế" -> "후에"
            "nha trang" -> "냐짱"
            "seoul" -> "서울"
            "busan" -> "부산"
            "daegu" -> "대구"
            "incheon" -> "인천"
            "daejeon" -> "대전"
            "gwangju" -> "광주"
            "tokyo" -> "도쿄"
            "osaka" -> "오사카"
            "bangkok" -> "방콕"
            "singapore" -> "싱가포르"
            else -> s
        }
        return if (mapped.length > 14) mapped.substring(0, 14).trim() else mapped
    }

    /**
     * v1.7: 검색 결과 도시 이름을 첫 번째 도시 고정 라벨로 다듬는다.
     * 예) `Bắc Ninh` → `박닌`, `Hanoi` → `하노이` (표시 이름이 이미 한글이면 그대로).
     */
    fun manualCityLabel(rawName: String): String = displayCity(rawName).ifBlank { rawName.trim() }

    /** 두 위치가 날씨를 따로 불러야 할 만큼 떨어져 있는지(약 15km 이상). */
    fun isDifferentPlace(a: GeoPlace, b: GeoPlace): Boolean =
        kotlin.math.abs(a.lat - b.lat) > 0.15 || kotlin.math.abs(a.lon - b.lon) > 0.15
}
