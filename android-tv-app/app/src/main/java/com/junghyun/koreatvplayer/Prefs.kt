package com.junghyun.koreatvplayer

import android.content.Context

/** SharedPreferences 래퍼: 재생목록 URL, 마지막 시청 채널, 자동 재생, 내장 자막, 즐겨찾기 설정. */
class Prefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences("korea_tv_player", Context.MODE_PRIVATE)

    var playlistUrl: String
        get() = sp.getString(KEY_URL, null)?.takeIf { it.isNotBlank() } ?: PlaylistStore.DEFAULT_URL
        set(value) {
            sp.edit().putString(KEY_URL, value).apply()
        }

    var autoplayLast: Boolean
        get() = sp.getBoolean(KEY_AUTOPLAY_LAST, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTOPLAY_LAST, value).apply()
        }

    var lastChannelName: String?
        get() = sp.getString(KEY_LAST_NAME, null)
        set(value) {
            sp.edit().putString(KEY_LAST_NAME, value).apply()
        }

    var lastChannelUrl: String?
        get() = sp.getString(KEY_LAST_URL, null)
        set(value) {
            sp.edit().putString(KEY_LAST_URL, value).apply()
        }

    /** HLS/CC 내장 자막 표시 여부 (기본 켜짐). */
    var subtitlesEnabled: Boolean
        get() = sp.getBoolean(KEY_SUBTITLES, true)
        set(value) {
            sp.edit().putBoolean(KEY_SUBTITLES, value).apply()
        }

    /** 즐겨찾기한 채널 키 집합 (Channel.favKey — 토큰이 바뀐 URL과 무관). */
    val favorites: Set<String>
        get() = sp.getStringSet(KEY_FAVORITES, null)?.toHashSet() ?: HashSet()

    fun isFavorite(key: String): Boolean = key.isNotBlank() && favorites.contains(key)

    /**
     * 마지막으로 재생을 시작한 목록이 ⭐ 즐겨찾기였는지 (v1.12).
     * true 면 전체 화면 ▲▼ · 채널 업/다운 이 즐겨찾기 목록 안에서만 순환한다.
     */
    var playbackFromFavorites: Boolean
        get() = sp.getBoolean(KEY_PLAYBACK_FROM_FAVORITES, false)
        set(value) {
            sp.edit().putBoolean(KEY_PLAYBACK_FROM_FAVORITES, value).apply()
        }

    /**
     * 재생 실패 시 자동 채널 이동 (v1.14, 기본 켜짐).
     * true 면 채널이 연결에 실패했을 때 다음 작동하는 채널을 찾아 자동으로 넘어간다.
     */
    var autoSkipOnError: Boolean
        get() = sp.getBoolean(KEY_AUTO_SKIP_ON_ERROR, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_SKIP_ON_ERROR, value).apply()
        }

    /** 즐겨찾기 상태를 뒤집고, 뒤집은 뒤 추가 상태면 true 를 돌려준다. */
    fun toggleFavorite(key: String): Boolean {
        if (key.isBlank()) return false
        val current = favorites.toHashSet()
        val added = !current.contains(key)
        if (added) current.add(key) else current.remove(key)
        sp.edit().putStringSet(KEY_FAVORITES, current).apply()
        return added
    }

    private companion object {
        const val KEY_URL = "playlist_url"
        const val KEY_AUTOPLAY_LAST = "autoplay_last"
        const val KEY_LAST_NAME = "last_channel_name"
        const val KEY_LAST_URL = "last_channel_url"
        const val KEY_SUBTITLES = "subtitles_enabled"
        const val KEY_FAVORITES = "favorite_keys"
        const val KEY_PLAYBACK_FROM_FAVORITES = "playback_from_favorites"
        const val KEY_AUTO_SKIP_ON_ERROR = "auto_skip_on_error"
    }
}
