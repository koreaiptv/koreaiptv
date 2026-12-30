# 우리집 홈 — 감성 안드로이드 TV 런처

`com.junghyun.koreatvlauncher` · versionCode `6` · versionName `1.5`

짙은 황혼(twilight) 빛 배경 위에 시계·날씨·내 앱만 담은, 조용하고 아름다운 미니멀 Android TV 홈 런처입니다.
`안드로이드 5.0(API 21)` 이상 Android TV / Google TV 에서 동작하며, 일반 휴대폰·태블릿에도 설치할 수 있습니다.

## 화면 구성

- **왼쪽 위** — 시간대별 따뜻한 인사말(`좋은 아침이에요` / `따뜻한 오후예요` / `편안한 저녁이에요` / `조용한 밤이에요`), 얇고 큰 시계(기기 현지 시각, 베트남 시간), `2026년 12월 29일 화요일` 날짜
- **작은 정보 알약** — `서울 KST HH:mm` (실시간 `Asia/Seoul` 계산) · `박닌 날씨` (`맑음 24°`, Open-Meteo 무료 API, 30분마다 자동 갱신·SharedPreferences 캐시, 오프라인이면 조용히 숨김) · `구미 날씨` (`☀️ 3°`, 구미시 36.1195 / 128.3446, `Asia/Seoul`) · `AQI` (`● AQI 나쁨 169`, 박닌 현재 위치 21.1696 / 106.0548, Open-Meteo Air Quality 무료 API, 30분 캐시)
  - **AQI 알약 (v1.4, `pillAir`)** — 미국 EPA **US AQI** 기준(IQAir·AirVisual·Apple 날씨와 같은 기준)으로 색 점 + 굵은 등급 글자를 바꿉니다: `좋음`(0–50) 초록 `#34D399` · `보통`(51–100) 하늘 `#60A5FA` · `민감나쁨`(101–150) 노랑주황 `#FBBF24` · `나쁨`(151–200) 주황 `#FB923C` · `매우나쁨`(201 이상) 빨강 `#F87171`. 알약에서 **OK** 를 누르면 `박닌 AQI · 나쁨` 창에 **US AQI · PM2.5 · PM10** 실제 수치와 관측 시각, US AQI 기준 안내가 나옵니다. 데이터가 없으면(오프라인·오류) 조용히 숨김
  - 리모컨: `전체 앱` 에서 **◀** → AQI 알약, AQI 알약에서 **▶** → `전체 앱`, **▼** → 내 앱 독
- **오른쪽 위 유리 알약** — `전체 앱` · `설정`
  - `전체 앱`: 설치된 모든 TV·모바일 앱(LEANBACK + LAUNCHER, 중복 제거, 한글/영문 정렬)을 전체 화면 어두운 오버레이 그리드로 표시 → OK 로 실행, OK 길게로 내 앱에 담기/빼기
  - `설정`: 배경 밝기/어둡기 3단계(`은은하게` / `어둡게` / `더 어둡게`), `기본 홈 화면으로 설정`, `기본 런처로 가기`, `TV 시스템 설정 열기`, `대기 화면 (검은 화면)`(v1.5), `런처 업데이트 확인`, `다운로드 파일 정리`, `박닌 날씨`·`구미 날씨`·`미세먼지 표시`·`서울 시각` 표시 토글
    - `대기 화면 (검은 화면)` (v1.5) — 화면만 검게 끄고 와이파이를 유지하는 가짜 절전. 뒤로가기 길게와 같은 동작을 설정에서도 바로 실행합니다.
    - `기본 런처로 가기` — 켜져 있는 다른 기본 홈 런처(`CATEGORY_HOME`)가 있으면 바로 이동(여러 개면 선택 창). 사용자가 꺼 둔 경우(`pm disable-user --user 0 com.google.android.tvlauncher` 등)에는 “기본 런처가 비활성화 상태라 일반 앱이 자동으로 켤 수 없습니다” 안내와 복구 명령 `pm enable com.google.android.tvlauncher`, `시스템 앱 설정`(앱 정보 화면) 버튼을 보여 줍니다.
    - `다운로드 파일 정리` — `Download` 폴더(와 `Downloader` 하위 폴더)의 파일을 이름·크기·수정 시각으로 보여 주고, 파일 클릭 → 확인 → 삭제, `APK 전체 삭제` 버튼 제공. `.apk` 우선·최신순 정렬, APK 강조 배지. Android 9 이하는 저장 공간 런타임 권한을 요청하고, Android 11+ 는 `모든 파일 액세스` 권한 화면으로 안내합니다.
  - `전체 앱` 그리드에서 앱을 **OK 길게** 누르면 앱 메뉴(`실행` / `앱 삭제 (언인스톨)` / `내 앱에 담기·빼기` / `닫기`)가 열립니다. 내 앱 독 타일의 **OK 길게/메뉴** 메뉴에도 `앱 삭제 (언인스톨)`가 있습니다. 시스템 앱은 앱 정보 설정으로 안내하고, 우리집 홈 자신은 삭제를 막습니다.
- **아래쪽 '내 앱' 독** — 큰 유리 카드(112×104dp, 20dp 라운드)에 앱 배너/아이콘과 이름. 포커스 시 1.08배 확대 + 호박빛 테두리
  - **아이콘 표시 (v1.2)** — 16:9 TV 배너는 어두운 라운드 컨테이너(`#1A2033`) 위에 `FIT_CENTER` 로 그려 좌우 글자가 절대 잘리지 않습니다. 정사각에 가까운 배너만 타일 가득 채우고(라운드 클립), 배너가 없으면 정사각 런처 아이콘(60dp)을 가운데에 그립니다. `전체 앱` 그리드의 넓은 배너도 같은 방식입니다 (`AppIconBinder.kt`)
  - 독 아래에는 조작 안내를 **한 줄로** 모아 두었습니다(`◀▶ 이동 · OK 열기 · 길게: 메뉴 · ← 길게: 대기 화면`)
  - 첫 실행 시 `한국TV 플레이어`(`com.junghyun.koreatvplayer`)가 있으면 자동으로 담고, 흔한 TV 앱(YouTube·Netflix·Google Play 등) 중 설치된 것을 최대 3개까지 함께 담아 줍니다
  - 맨 끝 `＋ 앱 추가` 타일 → 설치된 앱 고르기 오버레이에서 OK 로 담기/빼기(즉시 저장)
  - 앱 타일에서 **OK 길게**(또는 **메뉴** 버튼) → `실행` / `왼쪽으로 이동` / `오른쪽으로 이동` / `목록에서 빼기` / `앱 삭제 (언인스톨)`

## 리모컨 조작

| 위치 | 조작 |
| --- | --- |
| 위쪽 알약 | ◀ ▶ 로 이동(AQI ↔ 전체 앱 ↔ 설정) · OK 선택 · ▼ → 마지막에 보던 '내 앱' 타일 |
| AQI 알약 | OK → US AQI · PM2.5 · PM10 자세히 보기 · ▶ → 전체 앱 · ▼ → 내 앱 타일 |
| 내 앱 타일 | ◀ ▶ 이동 · OK 실행 · OK 길게/메뉴 → 정리 메뉴 · ▲ → 위쪽 알약(마지막에 보던 알약) |
| 전체 앱 / 고르기 | 방향키 이동 · OK 실행/담기 · OK 길게(전체 앱에서) 앱 메뉴(삭제·담기) · 뒤로 → 닫기 |
| 홈 화면 | 짧은 뒤로 가기로 빠져나가지 않음(런처) · 뒤로 가기(←) **길게(0.8초)** → 대기 화면(검은 화면) |
| 대기 화면 | 들어온 뒤 0.5초 지나면 아무 버튼(OK · 방향키 · 뒤로 · 홈 등) → 즉시 복귀 (누른 키는 소비) |

## 대기 화면 (가짜 절전, v1.5)

TV 를 끄지 않고 화면만 검게 가리는 ‘가짜 절전’입니다. 와이파이·ADB 연결을 살린 채 전기를 아끼고, 아무 버튼으로 0.1초 만에 돌아옵니다.

- **들어가기**: 홈 화면에서 리모컨 `←`(뒤로)를 **0.8초 길게** 누르거나, `설정 → 대기 화면 (검은 화면)` 선택
- **화면**: 전체를 덮는 순수 검정 `#000000` 오버레이(`standbyOverlay`) + 시스템 바 숨김 + 창 밝기 `0.01`(빛을 최소화)
- **유지**: `FLAG_KEEP_SCREEN_ON` 으로 화면 보호기(드림)·절전 진입을 막아 와이파이·ADB 가 끊기지 않습니다. 배경 애니메이션과 시계 갱신은 잠시 멈춰 CPU 를 아낍니다.
- **소리**: `AUDIOFOCUS_GAIN`(Android 8+ `AudioFocusRequest`, 이전은 레거시 API)으로 오디오 포커스를 가져와 뒤에서 나오던 소리·음악을 즉시 멈춥니다.
- **복귀**: 들어온 뒤 **0.5초**는 무시(길게 누르던 `←` 가 떼어지며 바로 깨지지 않게)하고, 그 뒤 아무 키나 누르면 오버레이를 숨기고 밝기·화면 켜짐·오디오 포커스를 원래대로 되돌린 뒤 독 타일로 포커스를 돌려놓습니다. `onPause` · `onWindowFocusChanged(false)` · `onNewIntent` 에서도 깨끗하게 풀립니다.
- 짧은 `←`(뒤로 가기)는 기존 동작 그대로(전체 앱·고르기 오버레이 닫기, 홈에서는 아무 일도 없음)입니다.

## 변경 이력 (v1.5)

- **뒤로가기(←) 길게 → 대기 화면** — 홈 화면에서 `KEYCODE_BACK` 을 800ms 이상 누르면 순수 검정 `#000000` 대기 화면(`standbyOverlay`)으로 들어갑니다. 밝기 `0.01`, `FLAG_KEEP_SCREEN_ON` 유지, `AUDIOFOCUS_GAIN` 오디오 포커스, 시스템 바 숨김.
- 들어온 뒤 0.5초 디바운스 후 **아무 리모컨 버튼**으로 즉시 복귀. 오버레이·대화상자가 열려 있을 때의 짧은 뒤로 가기는 그대로 유지.
- `설정 → 대기 화면 (검은 화면)` 항목과 하단 안내 문구 `← 길게: 대기 화면` 추가. 4개 알약(`서울 KST · 박닌 · 구미 · AQI`)은 그대로.
- v1.4 의 US AQI 배지·`AppIconBinder`·오버스캔 `56/36dp`·앱 삭제·다운로드 정리·`UpdateChecker`/`ApkDownloader`·고정 키(`D8:3B:D7:F1…`) 모두 유지.

### v1.4

- **메인 배지 US AQI 기준 전환** — `● AQI 나쁨 169` 처럼 US EPA **US AQI** 등급·값을 보여 주고 등급 색 점·색 글자로 한눈에 구분. `AirQualityRepository.kt` 의 `grade(usAqi)` 가 US AQI 0–50 좋음 · 51–100 보통 · 101–150 민감나쁨 · 151–200 나쁨 · 201 이상 매우나쁨으로 매긴다(API 가 `us_aqi` 를 비워 보내면 EPA PM2.5 24시간 구간으로 환산).
- 알약 OK → `박닌 AQI · 나쁨` 창에 **US AQI**(등급) · PM2.5 · PM10 · 관측 시각 · US AQI 기준 안내 표시.
- v1.3 의 `설정 → 미세먼지 표시` 토글·30분 TTL 캐시(`current=pm2_5,pm10,us_aqi`, 21.1696 / 106.0548 / `Asia/Ho_Chi_Minh`)와 v1.2 기능은 모두 유지.


## 앱 내 업데이트 (v1.2)

- 앱을 켜면 2.5초 뒤 GitHub Release `launcher-latest` 를 조용히 확인해, 새 `versionCode` 가 있으면 `새 버전이 있어요 (vX.Y)` 창을 띄웁니다(`나중에` 를 누르면 이번 실행 동안은 다시 묻지 않음).
- `설정 → 런처 업데이트 확인` 으로 언제든 수동 확인할 수 있습니다(최신이면 `최신 버전(vX.Y)을 사용 중이에요`).
- `업데이트` 를 누르면 Android 8+ 에서 `알 수 없는 앱 설치` 권한을 확인(없으면 설정 화면 안내 → 돌아오면 자동 시작)한 뒤, `korea-tv-launcher.apk` 를 `cacheDir/update/` 에 진행률 표시와 함께 내려받고 `FileProvider` Uri 로 시스템 설치 화면을 엽니다.
- 릴리스 본문에 `v1.2 (code 3)` 형식이 있으면 그대로 읽고, 없으면 본문의 `커밋 <sha>` 로 그 커밋의 `android-tv-launcher/app/build.gradle.kts` 를 읽어 `versionName`·`versionCode` 를 확인합니다. 앱은 `versionCode` 우선(없으면 버전 문자열)으로 비교합니다. 고정 서명 키가 같아 그대로 덮어쓰기 업데이트됩니다.
- 버전 표기를 릴리스 본문에 적는 워크플로 개선본은 `ci/build-launcher.yml` 에 있습니다. (GitHub App 토큰으로는 `.github/workflows/` 파일을 푸시할 수 없어 `.github` 사본에는 아직 반영되지 않았습니다 — 반영되기 전까지는 위 커밋 SHA 대비 경로가 동작합니다.)

## 다운로드 (GitHub Actions 빌드 후)

```
https://github.com/koreaiptv/koreaiptv/releases/download/launcher-latest/korea-tv-launcher.apk
```

Android TV 의 Downloader 앱(또는 ADB `adb install korea-tv-launcher.apk`)으로 설치한 뒤,
`설정 → 기본 홈 화면으로 설정` 에서 **우리집 홈**을 고르면 리모컨 홈 버튼이 이 런처로 바뀝니다.

> **v1.0 → v1.1 서명 안내**: v1.0 APK 는 GitHub Actions 의 `XDG_CONFIG_HOME` 문제로 임시 랜덤 debug 키(`6D:23:95:…`)로 서명돼 있었습니다. v1.1 부터는 고정 키(`D8:3B:D7:F1:90:44:CE:96:C2:57:88:FA:BB:EA:65:AA:BD:6E:A9:E2:26:EC:E4:93:25:88:12:64:B2:DC:8A:DF`)로 서명되므로, v1.0 이 설치된 TV 에서는 **한 번 삭제 후 설치**해야 합니다. 그 뒤로는 덮어쓰기 업데이트가 됩니다.

## CI (GitHub Actions) 활성화

GitHub App 토큰에는 `workflows` 권한이 없어 워크플로 파일을 직접 푸시할 수 없습니다.
아래 템플릿을 저장소의 `.github/workflows/build-launcher.yml` 로 복사해 커밋하면
`android-tv-launcher/**` 변경 시 자동 빌드되어 Release `launcher-latest` 에 게시됩니다.

- 템플릿: `android-tv-launcher/ci/build-launcher.yml`
- 복사본: `downloads/build-launcher.yml`

```bash
mkdir -p .github/workflows
cp android-tv-launcher/ci/build-launcher.yml .github/workflows/build-launcher.yml
git add .github/workflows/build-launcher.yml && git commit -m "Add launcher APK build workflow" && git push
```

## 직접 빌드

```bash
cd android-tv-launcher
gradle :app:assembleDebug     # JDK 17 · Gradle 8.7 · AGP 8.5.2 · Kotlin 2.0.21
```

## 구조

```
android-tv-launcher/
├─ app/src/main/
│  ├─ AndroidManifest.xml          # HOME + LEANBACK_LAUNCHER + <queries> + QUERY_ALL_PACKAGES + 앱 삭제·저장소·REQUEST_INSTALL_PACKAGES + FileProvider
│  ├─ java/com/junghyun/koreatvlauncher/
│  │  ├─ MainActivity.kt           # 홈 화면·포커스 그래프·오버레이·설정·날씨(박닌·구미)·미세먼지·시계·기본 런처·앱 삭제·다운로드 정리·앱 내 업데이트·대기 화면(뒤로가기 길게, v1.5)
│  │  ├─ AppIconBinder.kt          # 16:9 배너 잘림 없이 FIT_CENTER / 정사각 배너 / 정사각 아이콘 (v1.2)
│  │  ├─ UpdateChecker.kt          # GitHub Release launcher-latest 버전 확인 (v1.2)
│  │  ├─ ApkDownloader.kt          # 새 APK 다운로드·진행률·검증 (v1.2)
│  │  ├─ AmbientBackgroundView.kt  # 황혼 그라데이션 + 지평선 글로우 + 보케(20fps)
│  │  ├─ AppRepository.kt          # LEANBACK/LAUNCHER 앱 목록(중복 제거·정렬)
│  │  ├─ AppGridAdapter.kt         # 전체 앱 / 고르기 그리드
│  │  ├─ LauncherStore.kt          # 핀 목록·설정·날씨·미세먼지 캐시 (SharedPreferences)
│  │  ├─ AirQualityRepository.kt   # Open-Meteo Air Quality 호출 + US AQI 등급(색 점·색 글자) (v1.4)
│  │  └─ WeatherRepository.kt      # Open-Meteo 호출 + WMO 코드 한글 변환
│  └─ res/                         # layout · drawable · color · values · mipmap · banner · xml/file_paths
├─ ci/build-launcher.yml           # GitHub Actions 워크플로 템플릿
└─ tools/generate_assets.py        # 배너·런처 아이콘 생성 스크립트 (Pillow)
```
