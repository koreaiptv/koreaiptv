#!/usr/bin/env python3
"""Refresh the signed HLS URLs for the KBS / Channel A entries in the playlist.

KBS: https://mn.kbs.co.kr/api/getNewsLiveStreamUrl?channel=<code> returns a
CloudFront-signed .m3u8 URL that expires about 48 hours after issue.
Channel A: the on-air page embeds an HLS URL with a JWT token that expires
about 20 hours after issue.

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
}
CHANNELA_PAGE = "https://ichannela.com/com/cmm/onair.do"
CHANNELA_RE = re.compile(
    r"https://channelaid3\.ichannela\.com/atv3/playlist\.m3u8\?token=[A-Za-z0-9._~-]+")


def get(url, timeout=25):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")


def valid_kbs(url):
    return (url.startswith("https://")
            and ".m3u8" in url
            and ".gscdn.kbs.co.kr/" in url
            and "Policy=" in url)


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

    try:
        m = CHANNELA_RE.search(get(CHANNELA_PAGE))
        if m:
            new["ChannelA.kr"] = m.group(0)
        else:
            errors.append("ChannelA: token not found")
    except Exception as e:
        errors.append("ChannelA: %s" % e)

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
