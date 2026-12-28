package com.junghyun.koreatvplayer

import android.content.Context

/** SharedPreferences 래퍼: 재생목록 URL, 마지막 시청 채널, 자동 재생, 내장 자막 설정. */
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

    private companion object {
        const val KEY_URL = "playlist_url"
        const val KEY_AUTOPLAY_LAST = "autoplay_last"
        const val KEY_LAST_NAME = "last_channel_name"
        const val KEY_LAST_URL = "last_channel_url"
        const val KEY_SUBTITLES = "subtitles_enabled"
    }
}
