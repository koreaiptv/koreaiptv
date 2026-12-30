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

    /** 구미 날씨 알약 표시 (v1.2) */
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
    }
}
