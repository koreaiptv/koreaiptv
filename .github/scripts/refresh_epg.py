#!/usr/bin/env python3
"""Build epg_kr.json — the TV guide (EPG) data for 한국TV 플레이어 (v1.15+).

Sources (both free, public, refreshed daily, XMLTV format):
  1) epgshare01 KR1  — https://epgshare01.online/epgshare01/epg_ripper_KR1.xml.gz
     (iptv-epg.org / epgshare; ~260 Korean channels, several days ahead)
  2) darkbrow/iptv_kr — https://raw.githubusercontent.com/darkbrow/iptv_kr/refs/heads/main/kr_epg.xml.gz
     (generated with epg2xml; 63 channels incl. regional MBC / regional broadcasters,
      KBS WORLD, EBS 1/2/Kids, 국악방송, tbsTV)

For every channel in the playlist's 한국방송 group (korea_working_20261228.m3u) the
script stores the programmes that overlap "today + tomorrow" as Unix epoch seconds,
so the TV app can show exact local times in any timezone (Vietnam UTC+7, Korea UTC+9).

Output schema (epg_kr.json, repo root):
  {
    "updated_at": "2027-01-02T11:50:00Z",
    "source": "epgshare01 KR1 + darkbrow/iptv_kr",
    "window": [start_epoch, end_epoch],
    "channels": {
      "<tvg-id>": [ {"s": start_epoch_sec, "e": end_epoch_sec, "t": "제목"}, ... ],
      ...
    },
    "names": { "<normalized channel name>": "<tvg-id>", ... }
  }

- `<tvg-id>` is the playlist's own tvg-id (e.g. "TVChosun.kr@SD", "EBS1TV.kr@SD") so the
  app matches by tvg-id first and falls back to the normalized name via `names`.
- Times are epoch seconds; each channel's list is sorted, non-overlapping and clipped to
  the window. Placeholder titles like "방송시간이 아닙니다(5시부터 방송예정)" are dropped.
- If both sources fail the script exits non-zero and leaves the existing epg_kr.json intact.

Usage:
  python3 .github/scripts/refresh_epg.py            # fetch, build, write epg_kr.json
  python3 .github/scripts/refresh_epg.py --check    # fetch + report only, do not write
  python3 .github/scripts/refresh_epg.py --offline-dir DIR  # use local copies for testing
"""
import argparse
import gzip
import json
import os
import re
import sys
import tempfile
import time
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PLAYLIST = "korea_working_20261228.m3u"
OUTPUT = "epg_kr.json"
KOREA_GROUP = "한국방송"
UA = "KoreaTVPlayer-EPG/1.0 (Android TV guide refresh)"
MAX_TITLE = 80
ICT = timezone(timedelta(hours=7))
KST = timezone(timedelta(hours=9))

# ---------------------------------------------------------------------------
# Sources: tvg-id in our playlist -> channel id in that EPG source
# ---------------------------------------------------------------------------
SOURCES = [
    {
        "key": "epgshare",
        "name": "epgshare01 KR1",
        "url": "https://epgshare01.online/epgshare01/epg_ripper_KR1.xml.gz",
        "map": {
            "YTN.kr": "YTN.kr",
            "TVChosun.kr@SD": "TV조선.kr",
            "TVChosun2.kr@SD": "TVCHOSUN2.kr",
            "MBN.kr": "MBN.kr",
            "ChannelA.kr": "채널A.kr",
            "EBS1TV.kr@SD": "EBS.kr",
            "KBSNLife.kr": "KBS.LIFE.kr",
            "KBSStory.kr": "KBS.Story.kr",
            "KBSNKids.kr": "KBS.Kids.kr",
            "EBSEnglish.kr@SD": "EBS.English.kr",
            "EBSPlus1.kr@SD": "EBS플러스1.kr",
            "EBSPlus2.kr@SD": "EBS플러스2.kr",
            "KTV.kr@SD": "KTV.kr",
            "NATV.kr@SD": "국회방송.kr",
            "NBS.kr@SD": "NBS한국농업방송.kr",
            "GugbangTV.kr@SD": "KFN.kr",
            "WBCTV.kr@SD": "복지TV.kr",
            "OUN.kr@SD": "OUN.kr",
            "ArirangTV.kr@Korea": "Arirang.Korea.kr",
            "BBSTV.kr@SD": "BBS.불교방송.kr",
            "BTNTV.kr@SD": "BTN불교TV.kr",
            "CTS.kr@SD": "CTS기독교TV.kr",
            "GSShop.kr@SD": "GS.SHOP.kr",
            "GSMyShop.kr@SD": "GS.MY.SHOP.kr",
            "CJOnStyle.kr@SD": "CJ.온스타일.kr",
            "CJOnStylePlus.kr@SD": "CJ.온스타일플러스.kr",
            "LotteHomeShopping.kr@SD": "롯데홈쇼핑.kr",
            "LotteOneTV.kr@SD": "LOTTE.OneTV.kr",
            "HyundaiHomeShopping.kr@SD": "현대홈쇼핑.kr",
            "HyundaiHomeShoppingPlusShop.kr@SD": "현대홈쇼핑+Shop.kr",
            "ShinsegaeTVShopping.kr@SD": "신세계쇼핑.kr",
            "GongyoungHomeShopping.kr@SD": "공영쇼핑.kr",
            "HomeShopping.kr@SD": "홈&쇼핑.kr",
            "KTAlphaShop.kr@SD": "KT알파쇼핑.kr",
            "ShoppingNT.kr@SD": "쇼핑엔티.kr",
            "WShopping.kr@SD": "W쇼핑.kr",
            "ArirangTV.kr": "Arirang.World.kr",
            "CPBCTV.kr@SD": "가톨릭평화방송.kr",
            "WBSTV.kr@SD": "WBS원음방송.kr",
        },
    },
    {
        "key": "darkbrow",
        "name": "darkbrow/iptv_kr",
        "url": "https://raw.githubusercontent.com/darkbrow/iptv_kr/refs/heads/main/kr_epg.xml.gz",
        "map": {
            "KBSWorld.kr": "KBS WORLD",
            "TVChosun.kr@SD": "TV조선",
            "TVChosun2.kr@SD": "TV CHOSUN2",
            "ChannelA.kr": "채널A",
            "EBS1TV.kr@SD": "EBS1",
            "EBS2TV.kr@SD": "EBS2",
            "EBSKids.kr@SD": "EBS KIDS",
            "EBSEnglish.kr@SD": "EBS English",
            "EBSPlus1.kr@SD": "EBS플러스1",
            "EBSPlus2.kr@SD": "EBS플러스2",
            "GugakTV.kr@SD": "국악방송",
            "KTV.kr@SD": "KTV 국민방송",
            "TBSTV.kr@SD": "tbsTV",
            "NATV.kr@SD": "국회방송",
            "HLANDTV.kr@SD": "춘천 MBC",
            "HLCQDTV.kr@SD": "대전 MBC",
            "HLAODTV.kr@SD": "MBC 충북",
            "HLCTDTV.kr@SD": "대구 MBC",
            "HLAMDTV.kr@SD": "목포 MBC",
            "HLATDTV.kr@SD": "여수 MBC",
            "HLAJDTV.kr@SD": "제주 MBC",
            "HLDHDTV.kr@SD": "KBC 광주방송",
            "HLDPDTV.kr@SD": "UBC 울산방송",
            "HLDRDTV.kr@SD": "CJB 청주방송",
            "HLCGDTV.kr@SD": "G1 방송",
            "NBS.kr@SD": "NBS한국농업방송",
            "GugbangTV.kr@SD": "KFN",
            "OUN.kr@SD": "OUN",
            "ArirangTV.kr@Korea": "arirang",
            "GSShop.kr@SD": "GS SHOP",
            "GSMyShop.kr@SD": "GS MY SHOP",
            "CJOnStyle.kr@SD": "CJ온스타일",
            "CJOnStylePlus.kr@SD": "CJ온스타일플러스",
            "LotteHomeShopping.kr@SD": "롯데홈쇼핑",
            "LotteOneTV.kr@SD": "롯데OneTV",
            "HyundaiHomeShopping.kr@SD": "현대홈쇼핑",
            "HyundaiHomeShoppingPlusShop.kr@SD": "현대홈쇼핑+Shop",
            "ShinsegaeTVShopping.kr@SD": "신세계쇼핑",
            "GongyoungHomeShopping.kr@SD": "공영쇼핑",
            "HomeShopping.kr@SD": "홈&쇼핑",
            "ShoppingNT.kr@SD": "쇼핑엔티",
            "WShopping.kr@SD": "W쇼핑",
            "ArirangTV.kr": "arirang",
        },
    },
]

BAD_TITLE_RE = re.compile(r"방송\s*시간이\s*아닙니다")
BADGE_RE = re.compile(r"\s*\[[^\]]*\]\s*$")


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------
def strip_badge(name: str) -> str:
    return BADGE_RE.sub("", name).strip() or name.strip()


def norm_name(name: str) -> str:
    """Normalized channel name for name-based lookup (matches EpgRepository.normName)."""
    s = strip_badge(name).lower()
    return re.sub(r"[^0-9a-z가-힣]", "", s)


def parse_xmltv_time(s: str) -> int:
    """'20270102003800 +0900' -> epoch seconds (UTC)."""
    s = s.strip()
    m = re.match(r"^(\d{14})(?:\s*([+-]\d{4}))?$", s)
    if not m:
        raise ValueError("bad xmltv time: %r" % s)
    dt = datetime.strptime(m.group(1), "%Y%m%d%H%M%S")
    off = m.group(2)
    if off:
        sign = 1 if off[0] == "+" else -1
        tz = timezone(sign * timedelta(hours=int(off[1:3]), minutes=int(off[3:5])))
    else:
        tz = KST
    return int(dt.replace(tzinfo=tz).timestamp())


def parse_playlist_korean(text: str):
    """Return [(tvg-id, name)] for 한국방송 entries in playlist order."""
    out = []
    for raw in text.replace("\r\n", "\n").replace("\r", "\n").split("\n"):
        line = raw.strip()
        if not line.lower().startswith("#extinf"):
            continue
        if 'group-title="%s"' % KOREA_GROUP not in line:
            continue
        m = re.search(r'tvg-id="([^"]*)"', line)
        tvg_id = m.group(1).strip() if m else ""
        name = line.rsplit(",", 1)[-1].strip() if "," in line else ""
        if not tvg_id and not name:
            continue
        out.append((tvg_id, name))
    return out


def fetch_bytes(url: str, timeout: int = 60) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Encoding": "gzip, identity"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = resp.read()
        if resp.headers.get("Content-Encoding", "").lower() == "gzip" and not data.startswith(b"\x1f\x8b"):
            try:
                data = gzip.decompress(data)
            except OSError:
                pass
    return data


def read_source_bytes(source, offline_dir):
    if offline_dir:
        p = Path(offline_dir) / (source["key"] + ".xml.gz")
        data = p.read_bytes()
    else:
        data = fetch_bytes(source["url"])
    if data[:2] == b"\x1f\x8b":
        data = gzip.decompress(data)
    return data


def load_programmes(xml_bytes: bytes, win_start: int, win_end: int):
    """Parse XMLTV -> {channel_id: [(s, e, title), ...]} clipped, sorted, cleaned."""
    root = ET.fromstring(xml_bytes)
    by = {}
    for pr in root.findall("programme"):
        ch = pr.get("channel")
        if not ch:
            continue
        t_el = pr.find("title")
        title = " ".join((t_el.text or "").split()) if t_el is not None else ""
        if not title or BAD_TITLE_RE.search(title):
            continue
        try:
            s = parse_xmltv_time(pr.get("start", ""))
            e = parse_xmltv_time(pr.get("stop", ""))
        except ValueError:
            continue
        if e <= s:
            continue
        # clip to window
        s = max(s, win_start)
        e = min(e, win_end)
        if e <= s:
            continue
        if len(title) > MAX_TITLE:
            title = title[: MAX_TITLE - 1].rstrip() + "…"
        by.setdefault(ch, []).append((s, e, title))

    cleaned = {}
    for ch, items in by.items():
        items.sort(key=lambda x: (x[0], -x[1]))
        out = []
        for s, e, title in items:
            if out and s < out[-1][1]:
                # overlap: keep the earlier programme, trim its end; skip contained duplicates
                if s <= out[-1][0]:
                    continue
                out[-1] = (out[-1][0], s, out[-1][2])
                if out[-1][1] <= out[-1][0]:
                    out.pop()
                    continue
            if out and out[-1][1] == s and out[-1][2] == title:
                out[-1] = (out[-1][0], e, title)
                continue
            out.append((s, e, title))
        if out:
            cleaned[ch] = out
    return cleaned


def build_window(now: float):
    """today 00:00 ICT − 2h .. start of day after tomorrow (ICT) + 1h.

    Covers 'today' and 'tomorrow' in full for devices in Vietnam (UTC+7) and in Korea (UTC+9).
    """
    today0 = datetime.fromtimestamp(now, ICT).replace(hour=0, minute=0, second=0, microsecond=0)
    start = int((today0 - timedelta(hours=2)).timestamp())
    end = int((today0 + timedelta(days=2, hours=1)).timestamp())
    return start, end


def fmt_local(epoch: int, tz) -> str:
    return datetime.fromtimestamp(epoch, tz).strftime("%m-%d %H:%M")


def main():
    ap = argparse.ArgumentParser(description="Build epg_kr.json for 한국TV 플레이어")
    ap.add_argument("--check", action="store_true", help="fetch and report only (do not write file)")
    ap.add_argument("--offline-dir", default="", help="use local <key>.xml.gz copies (testing)")
    ap.add_argument("--root", default=str(ROOT), help="repository root")
    ap.add_argument("--now", type=int, default=0, help="override 'now' epoch seconds (testing)")
    args = ap.parse_args()

    root = Path(args.root)
    now = args.now if args.now > 0 else int(time.time())
    win_start, win_end = build_window(now)

    playlist_path = root / PLAYLIST
    if not playlist_path.is_file():
        print("ERROR: playlist not found: %s" % playlist_path, file=sys.stderr)
        return 1
    korean = parse_playlist_korean(playlist_path.read_text(encoding="utf-8"))
    if not korean:
        print("ERROR: no 한국방송 channels found in playlist", file=sys.stderr)
        return 1

    source_data = []  # [(source, programmes or None, error)]
    for src in SOURCES:
        try:
            raw = read_source_bytes(src, args.offline_dir)
            progs = load_programmes(raw, win_start, win_end)
            source_data.append((src, progs, None))
            print("source %-18s ok: %d channels, %d programmes in window"
                  % (src["name"], len(progs), sum(len(v) for v in progs.values())))
        except Exception as exc:  # noqa: BLE001 - one source failing must not stop the other
            source_data.append((src, None, "%s: %s" % (type(exc).__name__, exc)))
            print("source %-18s FAILED: %s" % (src["name"], exc), file=sys.stderr)

    if all(progs is None for _, progs, _ in source_data):
        print("ERROR: all EPG sources failed — keeping existing %s" % OUTPUT, file=sys.stderr)
        return 1

    channels = {}
    names = {}
    used_source_keys = set()
    matched = []
    unmatched = []

    for tvg_id, name in korean:
        key = tvg_id if tvg_id else ("name:" + norm_name(name))
        chosen = None
        for src, progs, _err in source_data:
            if not progs:
                continue
            src_ch = src["map"].get(tvg_id)
            if src_ch and progs.get(src_ch):
                chosen = progs[src_ch]
                used_source_keys.add(src["key"])
                break
        if chosen is None:
            unmatched.append((tvg_id, name))
            continue
        channels[key] = [{"s": s, "e": e, "t": t} for s, e, t in chosen]
        nn = norm_name(name)
        if nn and nn not in names:
            names[nn] = key
        matched.append((tvg_id, name, len(chosen)))

    if not channels:
        print("ERROR: no playlist channel matched any EPG source — keeping existing %s" % OUTPUT,
              file=sys.stderr)
        return 1

    # keep source attribution in declared priority order (independent of playlist order)
    used_sources = [src["name"] for src in SOURCES if src["key"] in used_source_keys]
    doc = {
        "updated_at": datetime.fromtimestamp(now, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "source": " + ".join(used_sources),
        "window": [win_start, win_end],
        "channels": channels,
        "names": names,
    }
    text = json.dumps(doc, ensure_ascii=False, separators=(",", ":"))

    # Report
    print("— matched %d / %d 한국방송 channels (%d programmes, %d bytes)"
          % (len(matched), len(korean), sum(len(v) for v in channels.values()), len(text.encode("utf-8"))))
    print("— unmatched (%d): %s" % (len(unmatched), ", ".join(n for _, n in unmatched) or "-"))
    print("— now: %s ICT / %s KST" % (fmt_local(now, ICT), fmt_local(now, KST)))
    sample = []
    for tvg_id, name, _n in matched:
        for p in channels[tvg_id]:
            if p["s"] <= now < p["e"]:
                nxt = next((q for q in channels[tvg_id] if q["s"] >= p["e"]), None)
                sample.append((name, p, nxt))
                break
    for name, p, nxt in sample[:12]:
        print("   %-22s %s–%s %s%s" % (
            name,
            fmt_local(p["s"], ICT), fmt_local(p["e"], ICT)[-5:], p["t"],
            ("  | 다음: " + nxt["t"]) if nxt else "",
        ))

    if args.check:
        print("--check: epg_kr.json NOT written")
        return 0

    out_path = root / OUTPUT
    fd, tmp_path = tempfile.mkstemp(prefix=".epg_kr.", suffix=".tmp", dir=str(root))
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(text)
        os.chmod(tmp_path, 0o644)
        os.replace(tmp_path, out_path)
    finally:
        if os.path.exists(tmp_path):
            try:
                os.remove(tmp_path)
            except OSError:
                pass
    print("wrote %s (%d bytes)" % (out_path, len(text.encode("utf-8"))))
    return 0


if __name__ == "__main__":
    sys.exit(main())
