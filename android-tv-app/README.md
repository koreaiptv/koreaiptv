# 한국TV 플레이어 (Korea TV Player) v1.6

Android TV / Google TV 리모컨(D-pad)에 최적화된 **M3U / HLS 라이브 TV · 라디오 플레이어**입니다.
Kotlin + Jetpack Media3(ExoPlayer 1.4.1)로 만들었으며, 휴대폰·태블릿에도 설치됩니다.

- 앱 이름: **한국TV 플레이어**
- 패키지: `com.junghyun.koreatvplayer`
- 버전: **1.6** (versionCode 7)
- 최소 지원: Android 5.0 (API 21) / 타깃: Android 14 (API 34)
- 기본 재생목록: `https://raw.githubusercontent.com/koreaiptv/koreaiptv/main/korea_working_20261228.m3u` (group-title 4개 그룹: **한국방송 · 한국라디오 · 베트남방송 · 미국방송**)

---

## 기능

| 기능 | 설명 |
| --- | --- |
| 전체 화면 라이브 재생 | 앱을 켜면 마지막으로 보던 채널(또는 첫 채널)을 바로 전체 화면으로 재생합니다. |
| 채널 드로어 (2열 사이드바) | 왼쪽에서 열리는 2열 드로어. **왼쪽 열**: 국가 버튼 **한국방송 · 한국라디오 · 베트남방송 · 미국방송** 4개만 크게 표시되고(스크롤·잘림 없음), 그 아래에 **자막 · 새로고침 · 설정 · 종료** 버튼이 고정됩니다(720p·1080p TV 모두 8개 버튼이 잘리지 않고 들어갑니다). **오른쪽 열**: 선택한 국가의 채널 목록(현재 채널 하이라이트, 각 행의 작은 회색 글씨로 group-title 표시). 한국방송 = `group-title="한국방송"`, 한국라디오 = `group-title="한국라디오"`, 베트남방송 = `group-title="베트남방송"`(옛 `VN ·` 접두사 포함), 미국방송 = `group-title="미국방송"`(옛 `US ·` 접두사 포함). 네 그룹은 서로 섞이지 않습니다. 채널 목록 어느 행에서든 ◀로 즉시 국가 버튼으로 이동하므로 맨 위 채널 1번까지 스크롤할 필요가 없습니다. |
| 라디오 오버레이 | **한국라디오** 채널 중 영상 트랙이 없는 오디오 전용 스트림(AAC/MP3/HLS)을 재생하면 검은 화면 대신 가운데에 **♪ 배지 + 채널 이름 + "라디오 · 오디오 전용 스트림"** 안내를 표시합니다. 버퍼링·오류 화면이나 드로어가 떠 있으면 자동으로 숨고, 영상이 있는 라디오(예: KBS 보이는 라디오)는 영상만 정상 재생합니다. |
| 내장 자막 토글 (CC / HLS) | 드로어 왼쪽 열의 **자막** 버튼으로 HLS·CC 내장 자막(CEA-608 · WebVTT)을 켜고 끕니다. 버튼에 **자막: 켬** / **자막: 끔**이 표시되고, 켜면 흰 글씨 + 검은 외곽선 + 반투명 검은 배경, 화면 높이 5% 크기로 표시됩니다(기본값 켜짐). NBC News NOW 같은 미국 뉴스·키즈 채널의 영어 CC가 바로 나오고, 내장 자막이 없는 채널에서 켜면 `자막 켜짐 (이 채널은 내장 자막 없음)` 안내가 뜹니다. |
| 선명한 포커스 링 | 리모컨 포커스를 받은 버튼·국가 버튼·채널은 선명한 주황색(`#FF7A2F`) 테두리/채우기로 강조되어 거실에서도 현재 위치를 쉽게 구분할 수 있습니다. |
| 리모컨 단축키 안내 (OSD) | 채널 변경·시작 시 하단 OSD에 `OK·◀·▶ 채널 목록 \| ▲▼ 채널 변경 \| 뒤로 목록/종료` 한 줄 안내가 함께 표시됩니다. |
| 즉시 채널 변경 | ▲/▼(또는 채널 업/다운 버튼)으로 이전·다음 채널로 바로 이동하고, 하단에 채널 번호·이름·카테고리를 3초간 표시합니다. |
| 채널별 요청 헤더 | `#EXTVLCOPT:http-referrer=...` / `#EXTVLCOPT:http-user-agent=...` 와 `#EXTINF` 의 `http-referrer`, `http-user-agent` 속성을 읽어 채널마다 개별 적용합니다. → **TV조선·TV조선2(Referer)**, **WBC 복지TV(Chrome User-Agent)** 정상 재생. |
| 자동 재시도 + 오류 안내 | 일시적인 네트워크 오류 시 1.2초·2.4초 간격으로 최대 2회 자동 재시도. 실패하면 한국어 오류 화면과 "다시 시도" 버튼을 표시합니다. |
| 설정 | 재생목록(M3U) 주소 변경, 기본 GitHub 주소 복원, 지금 새로고침, 마지막 채널 자동 재생 켜기/끄기 (`SharedPreferences` 저장). |
| 캐시 재생 | 받은 재생목록을 내부 저장소(`filesDir/playlist_cache.m3u`)에 저장해, Wi-Fi가 불안정해도 앱이 즉시 시작됩니다. 시작 후 네트워크로 조용히 최신 목록을 다시 받습니다. |
| 화면 꺼짐 방지 | 재생 중에는 화면이 꺼지지 않습니다 (`FLAG_KEEP_SCREEN_ON`). |
| Android TV 지원 | `android.software.leanback`(필수 아님), `LEANBACK_LAUNCHER` + `LAUNCHER` 아이콘, 320×180 TV 배너, 터치스크린 미사용 선언. |

---

## 리모컨 조작법

| 버튼 | 동작 |
| --- | --- |
| **OK / Enter** (전체 화면) | 채널 드로어 열기 — 오른쪽 채널 목록의 **현재 시청 채널**에 포커스 |
| **◀** (전체 화면) | 채널 드로어 열기 — 왼쪽 열의 현재 국가 버튼(**한국방송** / **한국라디오** / **베트남방송** / **미국방송**)에 포커스 |
| **▶** (전체 화면) | 채널 드로어 열기 — 오른쪽 채널 목록의 **현재 시청 채널**에 포커스 (설정은 드로어 왼쪽 열의 **설정** 버튼, 메뉴 버튼, OK 길게 누르기로 엽니다) |
| **뒤로 가기** (전체 화면) | 앱을 끄지 않고 채널 드로어 열기 (`한 번 더 누르면 종료됩니다` 안내 표시) |
| **뒤로 가기** (드로어 열림) | 종료 확인 대화상자 (`한국TV 플레이어를 종료할까요?` — **취소**에 포커스, **종료**를 눌러야 앱 종료) |
| **종료** 버튼 (드로어) / **앱 종료** 버튼 (설정) | 종료 확인 대화상자 → **종료**를 눌러야 앱 종료 |
| **OK 길게 누르기** | 설정 대화상자 열기 |
| **▲ / ▼** (전체 화면) | 이전 / 다음 채널 즉시 변경 + 하단 OSD |
| **채널 업 / 다운** | 다음 / 이전 채널 |
| **메뉴(≡) / 설정** | 설정 대화상자 열기 |
| **재생/일시정지** | 재생 / 일시정지 |

### 드로어가 열려 있을 때 (2열 사이드바)

| 위치 | 버튼 | 동작 |
| --- | --- | --- |
| 오른쪽 열 (채널 목록) | **◀** | **어느 행에서든** 왼쪽 열의 현재 국가 버튼(한국방송/한국라디오/베트남방송/미국방송)으로 즉시 이동 |
| 오른쪽 열 (채널 목록) | **▲ / ▼** | 채널 이동 · 맨 첫 행에서 **▲**는 현재 국가 버튼으로 이동 |
| 오른쪽 열 (채널 목록) | **▶** | 드로어 닫고 전체 화면으로 복귀 |
| 왼쪽 열 (버튼 8개 공통) | **▲ / ▼** | 위아래로 한 줄 이동: **한국방송 ↔ 한국라디오 ↔ 베트남방송 ↔ 미국방송 ↔ 자막 ↔ 새로고침 ↔ 설정 ↔ 종료** (한국방송에서 ▲, 종료에서 ▼는 그대로 머문다) |
| 왼쪽 열 (국가 버튼 4개) | **OK** | 해당 국가 채널만 표시 → 오른쪽 채널 목록 **맨 위(첫 채널)**로 포커스 |
| 왼쪽 열 (자막 버튼) | **OK** | 내장 자막 켬/끔 전환 — 버튼 글씨가 **자막: 켬** / **자막: 끔**으로 바뀌고, 켤 때 이 채널에 내장 자막이 없으면 `자막 켜짐 (이 채널은 내장 자막 없음)` 안내가 뜹니다 |
| 왼쪽 열 (버튼 8개 공통) | **▶** | 오른쪽 채널 목록으로 복귀 (현재 채널이 보이면 그 행, 아니면 첫 행) |

왼쪽 열에서 **▲ / ▼**는 위에서 아래로 `한국방송 ↔ 한국라디오 ↔ 베트남방송 ↔ 미국방송 ↔ 자막 ↔ 새로고침 ↔ 설정 ↔ 종료` 순서로 한 줄씩 정확히 이동합니다(예: 한국라디오에서 ▲ = 한국방송, 미국방송에서 ▼ = 자막, 새로고침에서 ▲ = 자막). 왼쪽 열의 8개 버튼은 모두 같은 핸들러(`handleLeftColumnDpad`)가 처리하므로 어느 버튼에서든 ▲/▼가 막히는 곳이 없습니다.

왼쪽 열에는 **한국방송 · 한국라디오 · 베트남방송 · 미국방송** 네 국가 버튼만 크게(48dp 이상, 높이를 채워) 표시되며, 하단에 **자막 · 새로고침 · 설정 · 종료** 버튼이 고정되어 있습니다. 채널 목록에서 채널을 고르면(OK) 드로어가 닫히고 바로 재생합니다. 종료는 드로어의 **종료** 버튼·**뒤로 가기**·설정의 **앱 종료** 버튼 모두 확인 대화상자를 거칩니다.

---

## 프로젝트 구조

```
korea-tv-player/
├── settings.gradle.kts            프로젝트 이름, 저장소(google/mavenCentral)
├── build.gradle.kts               AGP 8.5.2 + Kotlin 2.0.21
├── gradle.properties
├── ci/
│   └── build-apk.yml              GitHub Actions 워크플로 초안 (그대로 복사해 사용)
└── app/
    ├── build.gradle.kts           compileSdk 34 / minSdk 21 / Media3 1.4.1
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/junghyun/koreatvplayer/
        │   ├── MainActivity.kt        재생·리모컨 키·드로어·OSD·설정 대화상자
        │   ├── M3uParser.kt           #EXTINF / #EXTVLCOPT 파서 (순수 Kotlin)
        │   ├── PlaylistStore.kt       재생목록 다운로드 + 캐시
        │   ├── Prefs.kt               SharedPreferences 설정 저장
        │   ├── Channel.kt             채널 데이터 모델
        │   ├── ChannelAdapter.kt      채널 목록 RecyclerView 어댑터
        └── res/
            ├── layout/                activity_main, dialog_settings, item_channel
            ├── drawable/ + drawable-xhdpi/banner.png (320×180)
            ├── mipmap-*/ic_launcher.png (48~192px)
            ├── color/country_text.xml, category_text.xml, button_text.xml
            └── values/                colors, strings(한국어), themes
```

---

## 빌드 방법 (GitHub Actions — 계정에 APK 받기)

이 저장소(`koreaiptv/koreaiptv`)의 `android-tv-app/` 폴더가 이 프로젝트입니다.
GitHub Actions가 **`android-tv-app/` 폴더 기준으로** Gradle을 실행하도록 `ci/build-apk.yml` 이 설정되어 있습니다.

### 1단계: 워크플로 파일 만들기 (딱 한 번)

1. GitHub에서 `koreaiptv/koreaiptv` 저장소로 들어갑니다.
2. **Add file → Create new file** 클릭.
3. 파일 이름 칸에 아래 주소를 그대로 입력합니다.

   ```
   .github/workflows/build-apk.yml
   ```

4. 이 프로젝트의 **`ci/build-apk.yml`** 파일 내용을 전부 복사해서 붙여넣습니다.
5. 오른쪽 위 **Commit changes** 클릭.

> 커밋하는 순간 `push` 트리거(`.github/workflows/build-apk.yml`, `android-tv-app/**`)가 걸려 **자동으로 빌드가 시작**됩니다. 따로 버튼을 누를 필요가 없습니다.

### 2단계: 완성된 APK 내려받기

빌드가 성공하면 APK가 **두 곳**에 자동으로 올라갑니다.

**① Android TV Downloader 앱용 직접 주소 (로그인 불필요)**

```
https://github.com/koreaiptv/koreaiptv/releases/download/tv-latest/korea-tv-player.apk
```

빌드할 때마다 GitHub Release의 **`tv-latest`** 태그에 `korea-tv-player.apk` 파일이 자동으로 새로 게시되므로, 주소는 항상 같고 내용은 항상 최신 빌드입니다. TV의 Downloader 앱 주소창에 이 주소를 그대로 넣으면 됩니다.

**② Actions Artifacts**

1. 저장소 상단 **Actions** 탭 → **Build Korea TV Player APK** 워크플로 선택.
2. 가장 최근 실행(초록 체크)을 클릭합니다.
3. 페이지 아래 **Artifacts** 영역에서 **`korea-tv-player-debug-apk`** 를 클릭해 ZIP을 내려받습니다.
4. ZIP을 풀면 **`app-debug.apk`** 가 나옵니다. (디버그 키로 서명되어 있어 TV에 바로 설치할 수 있습니다.)

다시 빌드하고 싶을 때는 Actions 탭 → **Run workflow** 를 누르거나, `android-tv-app/` 폴더의 파일을 수정해 커밋하면 됩니다.

### 빌드 환경 (워크플로가 자동 구성)

- `ubuntu-latest` + **JDK 17 (Temurin)** + **Gradle 8.7** (`gradle/actions/setup-gradle@v4`, Gradle 래퍼 파일 없이 동작)
- AGP 8.5.2 · Kotlin 2.0.21 · Media3 1.4.1 · RecyclerView 1.3.2 · core-ktx 1.13.1
- 의존성은 모두 `google()` / `mavenCentral()` 공식 저장소만 사용합니다.
- 워크플로 권한: `contents: write` (Artifact 업로드 + Release `tv-latest` 게시용, 내장 `GITHUB_TOKEN` 사용 · 외부 액션 없음)

---

## Android TV / 스마트박스에 설치하기

**방법 A — Downloader 앱 (추천, PC 없이 TV에서)**

1. TV에 **Downloader by AFTVnews** 앱을 설치합니다 (Google Play에서 `Downloader` 검색).
2. Downloader 주소창에 아래 주소를 입력합니다. (로그인 필요 없음)

   ```
   https://github.com/koreaiptv/koreaiptv/releases/download/tv-latest/korea-tv-player.apk
   ```

3. 다운로드가 끝나면 설치 확인 창이 뜹니다. "출처를 알 수 없는 앱 설치"를 허용하고 설치합니다.
4. 홈 화면에 **한국TV 플레이어** 배너와 아이콘이 생깁니다.

USB 메모리에 `app-debug.apk` 를 넣어 TV의 파일 관리자(X-plore 등)로 설치해도 됩니다.

**방법 B — ADB로 PC에서 설치**

```bash
adb connect <TV_IP>:5555
adb install -r app-debug.apk
```

설치가 끝나면 리모컨의 OK 버튼으로 첫 채널이 바로 재생됩니다.

---

## 설정 (재생목록 주소 변경 등)

리모컨 **메뉴** 버튼, **OK 길게 누르기**, 또는 채널 드로어 왼쪽 열의 **설정** 버튼 → 설정 대화상자

설정창을 열면 포커스가 **닫기** 버튼에 놓입니다(URL 입력칸에 커서가 들어가지 않아 방향키가 막히지 않습니다). 실수로 열렸어도 **OK** 한 번이면 바로 닫히고, 리모컨 **뒤로 가기 / ESC** 키를 누르면 포커스 위치와 상관없이 설정창이 즉시 닫힙니다.
**◀/▶** = 기본 주소 복원 ↔ 지금 새로고침 ↔ 닫기 ↔ 저장 행 이동 · **▲** = 자동 재생 체크박스(한 번 더 ▲를 누르면 URL 입력칸, URL 입력칸에서 **▼**를 누르면 바로 자동 재생 체크박스로 빠져나옴) · **▼** = 아래 행(앱 종료 · 닫기 · 저장)으로 이동 · **OK** = 선택한 버튼 실행.

- **재생목록(M3U) 주소**: 다른 M3U 주소로 바꿀 수 있습니다.
- **기본 주소 복원**: GitHub의 기본 주소(`…/koreaiptv/main/korea_working_20261228.m3u`)로 되돌립니다.
- **지금 새로고침**: 주소를 저장하고 네트워크에서 재생목록을 새로 받아 현재 채널을 다시 시작합니다.
- **저장**: 주소·자동 재생 설정을 저장합니다(주소가 바뀌면 자동으로 다시 불러옵니다).
- **앱 시작 시 마지막 시청 채널 자동 재생**: 끄면 항상 첫 채널부터 시작합니다.
- **앱 종료**: 종료 확인 대화상자가 뜨고 **종료**를 눌러야 꺼집니다(기본 포커스는 **취소**).

> 참고: 이 재생목록의 KBS·채널A 주소는 서명 토큰이 12시간마다 자동 갱신됩니다. 앱은 시작할 때와 "지금 새로고침" 때 항상 최신 재생목록을 새로 받아오므로, 토큰이 갱신되면 앱을 다시 열거나 새로고침만 하면 됩니다.

---

## 로컬에서 직접 빌드하기 (선택)

Android Studio(Ladybug 이상, JDK 17)에서 `korea-tv-player` 폴더를 열고 **Run ▶** 하거나, 터미널에서:

```bash
cd korea-tv-player
gradle :app:assembleDebug
# 결과물: app/build/outputs/apk/debug/app-debug.apk
```

릴리스용 서명 APK가 필요하면 Android Studio의 **Build → Generate Signed App Bundle / APK** 로 keystore를 만들어 `assembleRelease`로 빌드하면 됩니다. (디버그 APK로도 사이드로딩 설치는 충분합니다.)

---

## 참고

- 내장 자막은 방송 스트림에 들어 있는 HLS/CC 자막(CEA-608 · WebVTT)을 그대로 표시합니다. 미국 뉴스·키즈 채널 대부분이 영어 CC를 포함하며, 자막이 없는 채널에서는 아무것도 표시되지 않습니다.
- `usesCleartextTraffic="true"`: 일부 공개 IPTV 스트림·리다이렉트가 HTTP를 사용하므로 허용했습니다.
- 기본 플레이어 User-Agent는 `VLC/3.0.20 LibVLC/3.0.20` 이며, 재생목록에 채널별 User-Agent가 있으면 그 값을 사용합니다.
- 이 앱은 공개적으로 배포된 스트림 주소를 재생하는 플레이어이며, 채널 콘텐츠에 대한 권리는 각 방송사에 있습니다.
