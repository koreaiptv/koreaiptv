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
    }
}
