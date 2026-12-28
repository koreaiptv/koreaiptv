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

/** 채널 드로어 왼쪽 국가 버튼: 국내 채널(한국방송) / 한국 라디오(한국라디오) / 베트남 채널(베트남방송) / 미국 채널(미국방송) */
const val COUNTRY_KOREA = "한국방송"
const val COUNTRY_RADIO = "한국라디오"
const val COUNTRY_VIETNAM = "베트남방송"
const val COUNTRY_USA = "미국방송"

/** 한국라디오 그룹 접두사 — 새 재생목록은 group-title이 "한국라디오" (혹시 뒤에 부가 설명이 붙어도 라디오로 인식) */
const val RADIO_GROUP_PREFIX = "한국라디오"

/** 옛 재생목록의 베트남 채널 group-title 접두사 (예: "VN · VTV") — 새 재생목록은 group-title이 "베트남방송" */
const val VN_GROUP_PREFIX = "VN ·"

/** 옛 재생목록의 미국 채널 group-title 접두사 (예: "US · 뉴스·경제") — 새 재생목록은 group-title이 "미국방송" */
const val US_GROUP_PREFIX = "US · "
