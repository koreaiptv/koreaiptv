package com.junghyun.koreatvplayer

/**
 * M3U / M3U8 재생목록 파서 (Android 프레임워크에 의존하지 않는 순수 Kotlin).
 *
 * 지원 항목
 * - #EXTINF 의 tvg-id, tvg-logo, group-title, http-user-agent, http-referrer 등 속성
 * - #EXTVLCOPT:http-user-agent=..., #EXTVLCOPT:http-referrer=... (TV조선 / WBC 복지TV 용)
 * - 속성값 안에 쉼표가 들어 있는 경우(예: Chrome User-Agent)도 올바르게 파싱
 * - CRLF / LF, 주석 줄(#...), 빈 줄 처리
 */
object M3uParser {

    private const val EXTINF_PREFIX = "#EXTINF:"
    private const val EXTVLCOPT_PREFIX = "#EXTVLCOPT:"

    private class Pending(
        val name: String,
        val attrs: Map<String, String>
    )

    fun parse(text: String): List<Channel> {
        val channels = ArrayList<Channel>()
        val seenKeys = HashMap<String, Int>()
        var pending: Pending? = null
        var vlcUserAgent: String? = null
        var vlcReferer: String? = null

        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        for (raw in normalized.split('\n')) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            if (line.startsWith(EXTINF_PREFIX, ignoreCase = true)) {
                pending = parseExtInf(line)
                vlcUserAgent = null
                vlcReferer = null
                continue
            }

            if (line.startsWith(EXTVLCOPT_PREFIX, ignoreCase = true)) {
                val opt = line.substring(EXTVLCOPT_PREFIX.length).trim()
                val eq = opt.indexOf('=')
                if (eq > 0) {
                    val key = opt.substring(0, eq).trim().lowercase()
                    val value = opt.substring(eq + 1).trim()
                    when (key) {
                        "http-user-agent" -> vlcUserAgent = value
                        "http-referrer", "http-referer" -> vlcReferer = value
                    }
                }
                continue
            }

            if (line.startsWith("#")) continue

            // URL 줄
            val info = pending
            val attrs = info?.attrs ?: emptyMap()
            val name = info?.name?.takeIf { it.isNotBlank() }
                ?: attrs["tvg-id"]?.takeIf { it.isNotBlank() }
                ?: "채널 ${channels.size + 1}"
            val group = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "기타"
            val tvgId = attrs["tvg-id"] ?: ""
            // 즐겨찾기 키: 웹앱(index.html)과 같은 규칙 — "그룹|tvg-id", tvg-id가 없으면 배지([1080p])를 뺀 이름.
            // 스트림 URL(단기 토큰 포함)은 쓰지 않으므로 6시간 토큰 갱신 뒤에도 즐겨찾기가 유지된다.
            val baseKey = group + "|" + tvgId.ifBlank { stripBadge(name) }
            val seenCount = (seenKeys[baseKey] ?: 0) + 1
            seenKeys[baseKey] = seenCount
            val favKey = if (seenCount == 1) baseKey else "$baseKey#$seenCount"
            channels.add(
                Channel(
                    name = name,
                    url = line,
                    group = group,
                    tvgId = tvgId,
                    logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                    userAgent = firstNonBlank(
                        vlcUserAgent,
                        attrs["http-user-agent"],
                        attrs["user-agent"]
                    ),
                    referer = firstNonBlank(
                        vlcReferer,
                        attrs["http-referrer"],
                        attrs["http-referer"],
                        attrs["referrer"]
                    ),
                    favKey = favKey
                )
            )
            pending = null
            vlcUserAgent = null
            vlcReferer = null
        }
        return channels
    }

    /** 채널 이름 끝의 해상도 배지(예: " [1080p]")를 뺀 이름. */
    private fun stripBadge(name: String): String =
        name.replace(Regex("\\s*\\[[^\\]]*\\]\\s*$"), "").trim().ifBlank { name.trim() }

    private fun firstNonBlank(vararg values: String?): String? {
        for (v in values) {
            if (!v.isNullOrBlank()) return v.trim()
        }
        return null
    }

    /**
     * "#EXTINF:-1 key="value" key2="value, with comma",채널 이름" 형태의 줄을 파싱한다.
     * 따옴표 안의 쉼표(예: User-Agent)를 구분자로 오인하지 않도록 문자 단위로 읽는다.
     */
    private fun parseExtInf(line: String): Pending {
        val len = line.length
        var i = EXTINF_PREFIX.length

        // 재생 시간(예: -1) 건너뛰기
        while (i < len && line[i] != ' ' && line[i] != ',') i++

        val attrs = LinkedHashMap<String, String>()
        while (i < len) {
            while (i < len && line[i].isWhitespace()) i++
            if (i >= len) break
            if (line[i] == ',') {
                i++
                break
            }

            val keyStart = i
            while (i < len && line[i] != '=' && line[i] != ' ' && line[i] != ',') i++
            val key = line.substring(keyStart, i).trim().lowercase()

            if (i < len && line[i] == '=') {
                i++
                if (i < len && line[i] == '"') {
                    i++
                    val valueStart = i
                    while (i < len && line[i] != '"') i++
                    attrs[key] = line.substring(valueStart, i)
                    if (i < len) i++ // 닫는 따옴표 건너뛰기
                } else {
                    val valueStart = i
                    while (i < len && line[i] != ' ' && line[i] != ',') i++
                    attrs[key] = line.substring(valueStart, i)
                }
            }
        }

        val name = if (i < len) line.substring(i).trim() else ""
        return Pending(name, attrs)
    }
}
