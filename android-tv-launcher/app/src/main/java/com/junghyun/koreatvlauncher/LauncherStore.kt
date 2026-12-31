package com.junghyun.koreatvlauncher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/**
 * '내 앱' 핀 목록 · 홈 설정(배경 밝기, 시계/날씨/미세먼지 표시) · 날씨·미세먼지 캐시를 SharedPreferences 에 보관한다.
 */
class LauncherStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateFirstCityModeIfNeeded()
    }

    // ---------- 내 앱(핀) 목록 ----------

    fun getPinned(): List<String> {
        val raw = prefs.getString(KEY_PINNED, null) ?: return emptyList()
        val result = ArrayList<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val pkg = arr.optString(i, "")
                if (pkg.isNotEmpty() && !result.contains(pkg)) result.add(pkg)
            }
        } catch (t: Throwable) {
            return emptyList()
        }
        return result
    }

    fun savePinned(list: List<String>) {
        val arr = JSONArray()
        for (pkg in list) arr.put(pkg)
        prefs.edit().putString(KEY_PINNED, arr.toString()).apply()
    }

    fun pin(pkg: String): List<String> {
        val list = ArrayList(getPinned())
        if (!list.contains(pkg)) list.add(pkg)
        savePinned(list)
        return list
    }

    fun unpin(pkg: String): List<String> {
        val list = ArrayList(getPinned())
        list.remove(pkg)
        savePinned(list)
        return list
    }

    /** 핀을 왼쪽(delta=-1)/오른쪽(delta=+1)으로 한 칸 옮긴다. 경계 밖이면 그대로. */
    fun move(pkg: String, delta: Int): List<String> {
        val list = ArrayList(getPinned())
        val from = list.indexOf(pkg)
        if (from < 0) return list
        val to = from + delta
        if (to < 0 || to >= list.size) return list
        list.removeAt(from)
        list.add(to, pkg)
        savePinned(list)
        return list
    }

    fun isSeeded(): Boolean = prefs.getBoolean(KEY_SEEDED, false)

    fun markSeeded() {
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    // ---------- 홈 설정 ----------

    /** 0 = 은은하게, 1 = 어둡게, 2 = 더 어둡게 */
    var dimLevel: Int
        get() = prefs.getInt(KEY_DIM_LEVEL, 0).coerceIn(0, 2)
        set(value) {
            prefs.edit().putInt(KEY_DIM_LEVEL, value.coerceIn(0, 2)).apply()
        }

    var showWeather: Boolean
        get() = prefs.getBoolean(KEY_SHOW_WEATHER, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_WEATHER, value).apply()
        }

    var showSeoul: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SEOUL, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_SEOUL, value).apply()
        }

    /**
     * 두 번째 날씨 알약 표시 (v1.2 구미 토글 → v1.6 두 번째 도시 토글).
     * 꺼 두면 두 번째 도시 날씨 알약을 숨긴다.
     */
    var showGumi: Boolean
        get() = prefs.getBoolean(KEY_SHOW_GUMI, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_GUMI, value).apply()
        }

    /** 박닌 AQI(대기질) 알약 표시 (v1.3 토글, v1.4 US AQI 배지, 기본 켜짐) */
    var showAir: Boolean
        get() = prefs.getBoolean(KEY_SHOW_AIR, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_AIR, value).apply()
        }

    // ---------- 현재 위치 캐시 (v1.6) ----------

    fun saveCurrentLocation(city: String, lat: Double, lon: Double, tz: String, timeMs: Long) {
        prefs.edit()
            .putString(KEY_CUR_CITY, city)
            .putFloat(KEY_CUR_LAT, lat.toFloat())
            .putFloat(KEY_CUR_LON, lon.toFloat())
            .putString(KEY_CUR_TZ, tz)
            .putLong(KEY_CUR_LOC_TIME, timeMs)
            .apply()
    }

    fun curCity(): String = prefs.getString(KEY_CUR_CITY, "") ?: ""

    fun curLat(): Float = prefs.getFloat(KEY_CUR_LAT, Float.NaN)

    fun curLon(): Float = prefs.getFloat(KEY_CUR_LON, Float.NaN)

    fun curTz(): String = prefs.getString(KEY_CUR_TZ, "") ?: ""

    fun curLocTime(): Long = prefs.getLong(KEY_CUR_LOC_TIME, 0L)

    // ---------- 첫 번째 도시 모드 (v1.7: 수동 고정 / IP 자동) ----------

    /**
     * v1.7 첫 실행(또는 v1.6 이하에서 업데이트) 때 한 번만 실행된다.
     *
     * v1.6 은 IP 자동 감지 결과를 cur_city 에 캐시했는데, 베트남 ISP 특성상 박닌 집 IP 가
     * 호치민으로 잡혀 호치민 날씨가 나오는 문제가 있었다. v1.7 은 cur_mode 키가 없으면
     * (= v1.7 에서 아직 도시를 고르지 않은 상태) **박닌 고정(manual)** 으로 시작하고,
     * v1.6 에서 캐시된 호치민 날씨·공기질도 함께 비워 박닌 좌표로 다시 받게 한다.
     */
    private fun migrateFirstCityModeIfNeeded() {
        if (prefs.contains(KEY_CUR_MODE)) return
        prefs.edit()
            .putString(KEY_CUR_MODE, CITY_MODE_MANUAL)
            .putString(KEY_CUR_CITY, DEFAULT_CITY_NAME)
            .putFloat(KEY_CUR_LAT, DEFAULT_CITY_LAT.toFloat())
            .putFloat(KEY_CUR_LON, DEFAULT_CITY_LON.toFloat())
            .putString(KEY_CUR_TZ, DEFAULT_CITY_TZ)
            .putLong(KEY_CUR_LOC_TIME, 0L)
            .putInt(KEY_WEATHER_TEMP, Int.MIN_VALUE)
            .putInt(KEY_WEATHER_CODE, -1)
            .putLong(KEY_WEATHER_TIME, 0L)
            .putFloat(KEY_AIR_PM25, Float.NaN)
            .putFloat(KEY_AIR_PM10, Float.NaN)
            .putInt(KEY_AIR_USAQI, -1)
            .putString(KEY_AIR_OBSERVED, "")
            .putLong(KEY_AIR_TIME, 0L)
            .apply()
    }

    /** true = IP 자동 감지, false = 수동 고정(기본값) */
    fun isFirstCityAuto(): Boolean =
        prefs.getString(KEY_CUR_MODE, CITY_MODE_MANUAL) == CITY_MODE_AUTO

    /** 검색에서 고른 도시를 첫 번째 도시로 수동 고정한다. (이 상태에서는 IP 자동 감지를 하지 않는다) */
    fun saveFirstCityManual(name: String, lat: Double, lon: Double, tz: String) {
        prefs.edit()
            .putString(KEY_CUR_MODE, CITY_MODE_MANUAL)
            .putString(KEY_CUR_CITY, name)
            .putFloat(KEY_CUR_LAT, lat.toFloat())
            .putFloat(KEY_CUR_LON, lon.toFloat())
            .putString(KEY_CUR_TZ, tz.ifBlank { "auto" })
            .putLong(KEY_CUR_LOC_TIME, 0L)
            .apply()
    }

    /** IP 자동 감지 모드로 전환한다. 위치 캐시 시각을 0으로 되돌려 다음 새로고침에서 바로 다시 감지한다. */
    fun setFirstCityAuto() {
        prefs.edit()
            .putString(KEY_CUR_MODE, CITY_MODE_AUTO)
            .putLong(KEY_CUR_LOC_TIME, 0L)
            .apply()
    }

    fun firstCityName(): String = curCity().ifBlank { DEFAULT_CITY_NAME }

    fun firstCityLat(): Float = curLat().let { if (it.isNaN()) DEFAULT_CITY_LAT.toFloat() else it }

    fun firstCityLon(): Float = curLon().let { if (it.isNaN()) DEFAULT_CITY_LON.toFloat() else it }

    fun firstCityTz(): String = curTz().ifBlank { DEFAULT_CITY_TZ }

    // ---------- 두 번째 도시 (v1.6) ----------

    fun secondCityName(): String {
        val value = prefs.getString(KEY_SECOND_CITY_NAME, DEFAULT_SECOND_CITY_NAME) ?: DEFAULT_SECOND_CITY_NAME
        return value.trim().ifEmpty { DEFAULT_SECOND_CITY_NAME }
    }

    fun secondCityLat(): Float = prefs.getFloat(KEY_SECOND_CITY_LAT, DEFAULT_SECOND_CITY_LAT.toFloat())

    fun secondCityLon(): Float = prefs.getFloat(KEY_SECOND_CITY_LON, DEFAULT_SECOND_CITY_LON.toFloat())

    fun secondCityTz(): String {
        val value = prefs.getString(KEY_SECOND_CITY_TZ, DEFAULT_SECOND_CITY_TZ) ?: DEFAULT_SECOND_CITY_TZ
        return value.ifBlank { DEFAULT_SECOND_CITY_TZ }
    }

    fun saveSecondCity(name: String, lat: Double, lon: Double, tz: String) {
        prefs.edit()
            .putString(KEY_SECOND_CITY_NAME, name)
            .putFloat(KEY_SECOND_CITY_LAT, lat.toFloat())
            .putFloat(KEY_SECOND_CITY_LON, lon.toFloat())
            .putString(KEY_SECOND_CITY_TZ, tz.ifBlank { "auto" })
            .apply()
    }

    // ---------- 날씨 캐시 ----------

    fun saveWeather(tempC: Int, code: Int, timeMs: Long) {
        prefs.edit()
            .putInt(KEY_WEATHER_TEMP, tempC)
            .putInt(KEY_WEATHER_CODE, code)
            .putLong(KEY_WEATHER_TIME, timeMs)
            .apply()
    }

    fun weatherTemp(): Int = prefs.getInt(KEY_WEATHER_TEMP, Int.MIN_VALUE)

    fun weatherCode(): Int = prefs.getInt(KEY_WEATHER_CODE, -1)

    fun weatherTime(): Long = prefs.getLong(KEY_WEATHER_TIME, 0L)

    // ---------- 구미 날씨 캐시 (v1.2) ----------

    fun saveGumiWeather(tempC: Int, code: Int, timeMs: Long) {
        prefs.edit()
            .putInt(KEY_GUMI_WEATHER_TEMP, tempC)
            .putInt(KEY_GUMI_WEATHER_CODE, code)
            .putLong(KEY_GUMI_WEATHER_TIME, timeMs)
            .apply()
    }

    fun gumiWeatherTemp(): Int = prefs.getInt(KEY_GUMI_WEATHER_TEMP, Int.MIN_VALUE)

    fun gumiWeatherCode(): Int = prefs.getInt(KEY_GUMI_WEATHER_CODE, -1)

    fun gumiWeatherTime(): Long = prefs.getLong(KEY_GUMI_WEATHER_TIME, 0L)

    // ---------- 박닌 대기질 캐시 (v1.3 · v1.4 US AQI 배지) ----------

    fun saveAir(pm25: Float, pm10: Float, usAqi: Int, observedAt: String, timeMs: Long) {
        prefs.edit()
            .putFloat(KEY_AIR_PM25, pm25)
            .putFloat(KEY_AIR_PM10, pm10)
            .putInt(KEY_AIR_USAQI, usAqi)
            .putString(KEY_AIR_OBSERVED, observedAt)
            .putLong(KEY_AIR_TIME, timeMs)
            .apply()
    }

    fun airPm25(): Float = prefs.getFloat(KEY_AIR_PM25, Float.NaN)

    fun airPm10(): Float = prefs.getFloat(KEY_AIR_PM10, Float.NaN)

    fun airUsAqi(): Int = prefs.getInt(KEY_AIR_USAQI, -1)

    fun airObserved(): String = prefs.getString(KEY_AIR_OBSERVED, "") ?: ""

    fun airTime(): Long = prefs.getLong(KEY_AIR_TIME, 0L)

    companion object {
        private const val PREFS_NAME = "ourhome_prefs"
        private const val KEY_PINNED = "pinned_apps"
        private const val KEY_SEEDED = "seeded_v1"
        private const val KEY_DIM_LEVEL = "dim_level"
        private const val KEY_SHOW_WEATHER = "show_weather"
        private const val KEY_SHOW_SEOUL = "show_seoul"
        private const val KEY_WEATHER_TEMP = "weather_temp"
        private const val KEY_WEATHER_CODE = "weather_code"
        private const val KEY_WEATHER_TIME = "weather_time"
        private const val KEY_SHOW_GUMI = "show_gumi"
        private const val KEY_GUMI_WEATHER_TEMP = "gumi_weather_temp"
        private const val KEY_GUMI_WEATHER_CODE = "gumi_weather_code"
        private const val KEY_GUMI_WEATHER_TIME = "gumi_weather_time"
        private const val KEY_SHOW_AIR = "show_air"
        private const val KEY_AIR_PM25 = "air_pm25"
        private const val KEY_AIR_PM10 = "air_pm10"
        private const val KEY_AIR_USAQI = "air_us_aqi"
        private const val KEY_AIR_OBSERVED = "air_observed_at"
        private const val KEY_AIR_TIME = "air_time"
        private const val KEY_CUR_CITY = "cur_city"
        private const val KEY_CUR_LAT = "cur_lat"
        private const val KEY_CUR_LON = "cur_lon"
        private const val KEY_CUR_TZ = "cur_tz"
        private const val KEY_CUR_LOC_TIME = "cur_loc_time"
        private const val KEY_CUR_MODE = "cur_mode"
        const val CITY_MODE_MANUAL = "manual"
        const val CITY_MODE_AUTO = "auto"
        const val DEFAULT_CITY_NAME = "박닌"
        const val DEFAULT_CITY_LAT = 21.1696
        const val DEFAULT_CITY_LON = 106.0548
        const val DEFAULT_CITY_TZ = "Asia/Ho_Chi_Minh"
        private const val KEY_SECOND_CITY_NAME = "second_city_name"
        private const val KEY_SECOND_CITY_LAT = "second_city_lat"
        private const val KEY_SECOND_CITY_LON = "second_city_lon"
        private const val KEY_SECOND_CITY_TZ = "second_city_tz"
        const val DEFAULT_SECOND_CITY_NAME = "구미"
        const val DEFAULT_SECOND_CITY_LAT = 36.1195
        const val DEFAULT_SECOND_CITY_LON = 128.3446
        const val DEFAULT_SECOND_CITY_TZ = "Asia/Seoul"
    }
}
