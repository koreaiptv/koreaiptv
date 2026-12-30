#!/usr/bin/env python3
"""Refresh the signed / tokenised stream URLs in the playlist.

KBS TV: https://mn.kbs.co.kr/api/getNewsLiveStreamUrl?channel=<code> returns a
CloudFront-signed .m3u8 URL that expires about 48 hours after issue.
KBS radio: same mn.kbs API for 1/2/3라디오·1/2FM·World Radio; KBS 한민족방송 is
only served by https://cfpwwwapi.kbs.co.kr/api/v1/landing/live/channel_code/26
(same 48-hour CloudFront signing).
Channel A: the on-air page embeds an HLS URL with a JWT token that expires
about 20 hours after issue.
MBN: https://www.mbn.co.kr/player/mbnStreamAuth_new_live.mbn?vod_url=<hls-live URL>
returns a plain-text CloudFront-signed URL (Policy/Signature/Key-Pair-Id) that
expires 24 hours after issue.
MBC radio: https://sminiplay.imbc.com/aacplay.ashx?agent=webapp&channel=<sfm|mfm|chm>
returns a plain-text URL carrying an _lsu_sa_ access token.
SBS radio: https://apis.sbs.co.kr/play-api/1.0/livestream/<path>?protocol=hls&ssl=Y
returns a plain-text URL carrying a 12-hour JWT (token=...).

Only the URL lines that follow the matching tvg-id are replaced, and only when
the newly fetched URL passes validation. On any error the file is left as is.
"""
import json
import re
import urllib.request

PLAYLIST = "korea_working_20261228.m3u"
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")

KBS_API = "https://mn.kbs.co.kr/api/getNewsLiveStreamUrl?channel={}"
# tvg-id -> KBS API channel code
KBS_TARGETS = {
    "KBSWorld.kr": "world",
    "KBS24News.kr": "news24",
    "KBSNLife.kr": "kbsnlife",
    "KBSStory.kr": "kbsnw",
    "KBSNKids.kr": "kbsnkids",
    "KBS1Radio.kr": "1radio-bora",
    "KBS2Radio.kr": "2radio-bora",
    "KBS2FM.kr": "2fm-bora",
    # 라디오 오디오 전용 (보이는 라디오와 별개 채널)
    "KBSWorldRadio.kr": "worldradio",
    "KBS1RadioAudio.kr": "1radio",
    "KBS2RadioAudio.kr": "2radio",
    "KBS3Radio.kr": "3radio",
    "KBS1FM.kr": "1fm",
    "KBS2FMAudio.kr": "2fm",
}
# tvg-id -> cfpwwwapi channel_code (mn.kbs API에 없는 KBS 채널, channel_item[0])
KBS_CFP_API = "https://cfpwwwapi.kbs.co.kr/api/v1/landing/live/channel_code/{}"
KBS_CFP_TARGETS = {
    "KBSHanminjok.kr": "26",
}
MBN_API = ("https://www.mbn.co.kr/player/mbnStreamAuth_new_live.mbn"
           "?vod_url=https://hls-live.mbn.co.kr/mbn-on-air/1000k/playlist.m3u8")
CHANNELA_PAGE = "https://ichannela.com/com/cmm/onair.do"
CHANNELA_RE = re.compile(
    r"https://channelaid3\.ichannela\.com/atv3/playlist\.m3u8\?token=[A-Za-z0-9._~-]+")

# tvg-id -> MBC sminiplay channel code (응답 본문 한 줄이 스트림 URL)
MBC_API = "https://sminiplay.imbc.com/aacplay.ashx?agent=webapp&channel={}"
MBC_TARGETS = {
    "MBCSFM.kr": "sfm",
    "MBCFM4U.kr": "mfm",
    "MBCAllThatMusic.kr": "chm",
}

# tvg-id -> SBS play-api livestream path (응답 본문 한 줄이 스트림 URL)
SBS_API = "https://apis.sbs.co.kr/play-api/1.0/livestream/{}?protocol=hls&ssl=Y"
SBS_TARGETS = {
    "SBSPowerFM.kr": "powerpc/powerfm",
    "SBSLoveFM.kr": "lovepc/lovefm",
    "SBSGorillaM.kr": "sbsdmbpc/sbsdmb",
}


def get(url, timeout=25):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")


def valid_kbs(url):
    return (url.startswith("https://")
            and ".m3u8" in url
            and ".gscdn.kbs.co.kr/" in url
            and "Policy=" in url)


def valid_mbn(url):
    return (url.startswith("https://hls-live.mbn.co.kr/mbn-on-air/1000k/playlist.m3u8?")
            and "Policy=" in url
            and "Signature=" in url
            and "Key-Pair-Id=" in url)


def valid_mbc(url):
    return (url.startswith("https://")
            and ".m3u8" in url
            and ".imbc.com/" in url
            and "_lsu_sa_=" in url)


def valid_sbs(url):
    return (url.startswith("https://radiolive.sbs.co.kr/")
            and ".m3u8" in url
            and "token=" in url)


def main():
    new = {}
    errors = []

    for tid, code in KBS_TARGETS.items():
        try:
            data = json.loads(get(KBS_API.format(code)))
            url = (data.get("data") or {}).get("streamUrl") or ""
            if data.get("success") and valid_kbs(url):
                new[tid] = url
            else:
                errors.append("KBS %s: invalid response" % code)
        except Exception as e:  # keep the old URL on any transient failure
            errors.append("KBS %s: %s" % (code, e))

    for tid, code in KBS_CFP_TARGETS.items():
        try:
            data = json.loads(get(KBS_CFP_API.format(code)))
            items = data.get("channel_item") or []
            url = (items[0].get("service_url") if items else "") or ""
            if valid_kbs(url):
                new[tid] = url
            else:
                errors.append("KBS cfp %s: invalid response" % code)
        except Exception as e:
            errors.append("KBS cfp %s: %s" % (code, e))

    try:
        m = CHANNELA_RE.search(get(CHANNELA_PAGE))
        if m:
            new["ChannelA.kr"] = m.group(0)
        else:
            errors.append("ChannelA: token not found")
    except Exception as e:
        errors.append("ChannelA: %s" % e)

    try:
        url = get(MBN_API, timeout=15).strip()
        if valid_mbn(url):
            new["MBN.kr"] = url
        else:
            errors.append("MBN: invalid response")
    except Exception as e:
        errors.append("MBN: %s" % e)

    for tid, channel in MBC_TARGETS.items():
        try:
            url = get(MBC_API.format(channel), timeout=15).strip()
            if valid_mbc(url):
                new[tid] = url
            else:
                errors.append("MBC %s: invalid response" % channel)
        except Exception as e:
            errors.append("MBC %s: %s" % (channel, e))

    for tid, path in SBS_TARGETS.items():
        try:
            url = get(SBS_API.format(path), timeout=15).strip()
            if valid_sbs(url):
                new[tid] = url
            else:
                errors.append("SBS %s: invalid response" % path)
        except Exception as e:
            errors.append("SBS %s: %s" % (path, e))

    lines = open(PLAYLIST, encoding="utf-8").read().split("\n")
    current_tid = None
    changed = 0
    for i, line in enumerate(lines):
        if line.startswith("#EXTINF"):
            m = re.search(r'tvg-id="([^"]+)"', line)
            current_tid = m.group(1) if m else None
        elif line and not line.startswith("#"):
            if current_tid in new and line != new[current_tid]:
                lines[i] = new[current_tid]
                changed += 1

    if changed:
        with open(PLAYLIST, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines))

    print("updated %d url(s)" % changed)
    for e in errors:
        print("warning:", e)


if __name__ == "__main__":
    main()
