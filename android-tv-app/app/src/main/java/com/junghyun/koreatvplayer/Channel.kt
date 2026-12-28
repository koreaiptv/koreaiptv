package com.junghyun.koreatvplayer

/**
 * 재생목록의 채널 한 개.
 * [userAgent], [referer] 는 #EXTVLCOPT 또는 #EXTINF 속성에서 읽은 HTTP 헤더 값
 * (예: TV조선 Referer, WBC 복지TV Chrome User-Agent).
 */
data class Channel(
    val name: String,
    val url: String,
    val group: String,
    val tvgId: String,
    val logo: String?,
    val userAgent: String?,
    val referer: String?
)

/** 채널 드로어 왼쪽 국가 버튼: 국내 채널(한국방송) / 베트남 채널(베트남방송) / 미국 채널(미국방송) */
const val COUNTRY_KOREA = "한국방송"
const val COUNTRY_VIETNAM = "베트남방송"
const val COUNTRY_USA = "미국방송"

/** 베트남 채널의 group-title 접두사 (예: "VN · VTV", "VN · HTV") */
const val VN_GROUP_PREFIX = "VN ·"

/** 미국 채널의 group-title 접두사 (예: "US · 뉴스·경제", "US · 영화·예능·어린이") */
const val US_GROUP_PREFIX = "US · "
