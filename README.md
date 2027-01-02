# koreaiptv — 한국TV 플레이어 & IPTV 재생목록

Android TV용 **한국TV 플레이어** 앱과 공개 M3U 재생목록을 배포하는 저장소입니다.

## 재생목록 (M3U)

- **Raw 주소 (플레이어에 넣는 주소)**
  `https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/korea_working_20261228.m3u`
- **GitHub Pages 주소** (저장소 Settings → Pages → Source: Deploy from a branch → `main` / `/ (root)`를 켜면 사용 가능)
  `https://koreaiptv.github.io/koreaiptv/korea_working_20261228.m3u`

`group-title`은 **한국방송 · 한국라디오 · 베트남방송 · 미국방송** 네 그룹입니다(`#EXTINF` 191줄, 한국방송 56 · 한국라디오 36 · 베트남방송 69 · 미국방송 30 순서).

| group-title | 채널 수 | 내용 |
| --- | ---: | --- |
| `한국방송` | 56 | 인기순: 지상파·KBS 8, 종합·문화·기타 5, 교육·어린이 7, 보도·공공·경제 9, 지역방송 13, 홈쇼핑 13, 종교 5 |
| `한국라디오` | 36 | KBS 보이는 라디오 3 · Arirang Radio · 라디오 오디오 32(KBS 7, MBC 3, SBS 3, EBS 2, CBS 3, TBS 2, YTN, 국악방송, TBN 경인, BBS, CPBC, FEBC, WBS, AFN 3, iFM, KFN) |
| `베트남방송` | 69 | VN · VTV 12, VN · HTV 10, VN · SCTV·ON 18, VN · 뉴스·지역 29 (맨 앞 Bắc Ninh TV) |
| `미국방송` | 30 | US · 뉴스·경제 12, US · 과학·다큐·스포츠 9, US · 영화·예능·어린이 9 |
| **합계** | **191** | TV 채널은 이름 뒤에 `[480p]`·`[720p]`·`[1080p]` 해상도, 라디오는 `[HLS·AAC]`·`[HLS·360p]`·`[MP3]` 형식 표시 |

- 파일: `korea_working_20261228.m3u` (UTF-8)
- KBS TV 5개(KBS World, KBS NEWS 24, KBSN Life, KBS Story, KBSN Kids), KBS 보이는 라디오 3개, KBS 라디오 오디오 7개(KBS World Radio·1라디오·2라디오·3라디오·1FM·2FM·한민족방송), 채널A, MBC 라디오 3개(표준FM·FM4U·올댓뮤직), SBS 라디오 3개(파워FM·러브FM·고릴라M)는 서명·토큰이 있는 URL이라 만료됩니다. **매일 03:00 · 09:00 · 15:00 · 21:00 (베트남 시간, ICT) 6시간마다** 자동으로 새 토큰으로 갱신됩니다(SBS 토큰이 12시간짜리라 여유를 두기 위해 6시간 주기).
- 갱신 스크립트: `.github/scripts/refresh_kbs.py` — `tvg-id`가 일치하는 22개 줄의 URL만 바꾸고 나머지 채널 줄은 그대로 둡니다. 갱신 커밋 메시지는 `Auto-refresh KBS/Channel A stream tokens` 입니다.

## 편성표 (EPG)

- **`epg_kr.json`** (저장소 루트, 편성표 데이터 — TV 앱 v1.15 이상이 앱 시작 시 읽어 `cacheDir`에 캐시)
  `https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/epg_kr.json`
- 형식: `channels["<tvg-id>"] = [{ "s": 시작(epoch 초), "e": 종료(epoch 초), "t": "제목" }, …]`, `names["<정규화한 채널 이름>"] = "<tvg-id>"` — 오늘·내일 편성만 담습니다(약 210KB).
- 생성 스크립트: `.github/scripts/refresh_epg.py` — 무료 XMLTV 소스 2곳(`epgshare01 KR1`, `darkbrow/iptv_kr`)을 받아 재생목록의 `한국방송` 67채널 중 매칭되는 채널(현재 55개)의 오늘·내일 편성을 다시 씁니다. 두 소스 모두 실패하면 기존 `epg_kr.json`을 그대로 두고 종료합니다.
- 수동 갱신: `python3 .github/scripts/refresh_epg.py` (확인만 하려면 `--check`)

## 한국TV 플레이어 (Android TV)

- 소스: `android-tv-app/` (Kotlin + Media3 ExoPlayer 1.4.1, 리모컨 D-pad UI)
- 기본 재생목록 주소가 위 Raw 주소로 내장되어 있습니다.
- APK 다운로드: `https://github.com/koreaiptv/koreaiptv/releases/download/tv-latest/korea-tv-player.apk`
- 사용법·리모컨 조작·빌드 방법은 `android-tv-app/README.md` 참고.

## 저장소 구조

```
korea_working_20261228.m3u           공개 재생목록 (191채널)
epg_kr.json                          편성표(EPG) 데이터 — 한국방송 채널별 오늘·내일 편성 (epoch 초)
.github/scripts/refresh_kbs.py       KBS·채널A·MBC·SBS 서명/토큰 URL 자동 갱신 스크립트
.github/scripts/refresh_epg.py       편성표(EPG) 갱신 스크립트 (epgshare01 KR1 + darkbrow/iptv_kr)
android-tv-app/                      한국TV 플레이어 Android TV 프로젝트
  ci/build-apk.yml                   APK 빌드 워크플로 초안 (Actions에 올려 사용)
  README.md                          앱 설명·조작법·빌드 안내
```
