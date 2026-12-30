# 우리집 홈 — 감성 안드로이드 TV 런처

`com.junghyun.koreatvlauncher` · versionCode `2` · versionName `1.1`

짙은 황혼(twilight) 빛 배경 위에 시계·날씨·내 앱만 담은, 조용하고 아름다운 미니멀 Android TV 홈 런처입니다.
`안드로이드 5.0(API 21)` 이상 Android TV / Google TV 에서 동작하며, 일반 휴대폰·태블릿에도 설치할 수 있습니다.

## 화면 구성

- **왼쪽 위** — 시간대별 따뜻한 인사말(`좋은 아침이에요` / `따뜻한 오후예요` / `편안한 저녁이에요` / `조용한 밤이에요`), 얇고 큰 시계(기기 현지 시각, 베트남 시간), `2026년 12월 29일 화요일` 날짜
- **작은 정보 알약** — `서울 KST HH:mm` (실시간 `Asia/Seoul` 계산) · `박닌 날씨` (Open-Meteo 무료 API, 30분마다 자동 갱신·SharedPreferences 캐시, 오프라인이면 조용히 숨김)
- **오른쪽 위 유리 알약** — `전체 앱` · `설정`
  - `전체 앱`: 설치된 모든 TV·모바일 앱(LEANBACK + LAUNCHER, 중복 제거, 한글/영문 정렬)을 전체 화면 어두운 오버레이 그리드로 표시 → OK 로 실행, OK 길게로 내 앱에 담기/빼기
  - `설정`: 배경 밝기/어둡기 3단계(`은은하게` / `어둡게` / `더 어둡게`), `기본 홈 화면으로 설정`, `기본 런처로 가기`, `TV 시스템 설정 열기`, `다운로드 파일 정리`, `박닌 날씨`·`서울 시각` 표시 토글
    - `기본 런처로 가기` — 켜져 있는 다른 기본 홈 런처(`CATEGORY_HOME`)가 있으면 바로 이동(여러 개면 선택 창). 사용자가 꺼 둔 경우(`pm disable-user --user 0 com.google.android.tvlauncher` 등)에는 “기본 런처가 비활성화 상태라 일반 앱이 자동으로 켤 수 없습니다” 안내와 복구 명령 `pm enable com.google.android.tvlauncher`, `시스템 앱 설정`(앱 정보 화면) 버튼을 보여 줍니다.
    - `다운로드 파일 정리` — `Download` 폴더(와 `Downloader` 하위 폴더)의 파일을 이름·크기·수정 시각으로 보여 주고, 파일 클릭 → 확인 → 삭제, `APK 전체 삭제` 버튼 제공. `.apk` 우선·최신순 정렬, APK 강조 배지. Android 9 이하는 저장 공간 런타임 권한을 요청하고, Android 11+ 는 `모든 파일 액세스` 권한 화면으로 안내합니다.
  - `전체 앱` 그리드에서 앱을 **OK 길게** 누르면 앱 메뉴(`실행` / `앱 삭제 (언인스톨)` / `내 앱에 담기·빼기` / `닫기`)가 열립니다. 내 앱 독 타일의 **OK 길게/메뉴** 메뉴에도 `앱 삭제 (언인스톨)`가 있습니다. 시스템 앱은 앱 정보 설정으로 안내하고, 우리집 홈 자신은 삭제를 막습니다.
- **아래쪽 '내 앱' 독** — 큰 유리 카드(112×104dp, 20dp 라운드)에 앱 배너/아이콘과 이름. 포커스 시 1.08배 확대 + 호박빛 테두리
  - 첫 실행 시 `한국TV 플레이어`(`com.junghyun.koreatvplayer`)가 있으면 자동으로 담고, 흔한 TV 앱(YouTube·Netflix·Google Play 등) 중 설치된 것을 최대 3개까지 함께 담아 줍니다
  - 맨 끝 `＋ 앱 추가` 타일 → 설치된 앱 고르기 오버레이에서 OK 로 담기/빼기(즉시 저장)
  - 앱 타일에서 **OK 길게**(또는 **메뉴** 버튼) → `실행` / `왼쪽으로 이동` / `오른쪽으로 이동` / `목록에서 빼기` / `앱 삭제 (언인스톨)`

## 리모컨 조작

| 위치 | 조작 |
| --- | --- |
| 위쪽 알약 | ◀ ▶ 로 이동 · OK 선택 · ▼ → 마지막에 보던 '내 앱' 타일 |
| 내 앱 타일 | ◀ ▶ 이동 · OK 실행 · OK 길게/메뉴 → 정리 메뉴 · ▲ → 위쪽 알약 |
| 전체 앱 / 고르기 | 방향키 이동 · OK 실행/담기 · OK 길게(전체 앱에서) 앱 메뉴(삭제·담기) · 뒤로 → 닫기 |
| 홈 화면 | 뒤로 가기로 빠져나가지 않음(런처) |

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
│  ├─ AndroidManifest.xml          # HOME + LEANBACK_LAUNCHER + <queries> + QUERY_ALL_PACKAGES + 앱 삭제·저장소 권한
│  ├─ java/com/junghyun/koreatvlauncher/
│  │  ├─ MainActivity.kt           # 홈 화면·포커스 그래프·오버레이·설정·날씨·시계·기본 런처·앱 삭제·다운로드 정리
│  │  ├─ AmbientBackgroundView.kt  # 황혼 그라데이션 + 지평선 글로우 + 보케(20fps)
│  │  ├─ AppRepository.kt          # LEANBACK/LAUNCHER 앱 목록(중복 제거·정렬)
│  │  ├─ AppGridAdapter.kt         # 전체 앱 / 고르기 그리드
│  │  ├─ LauncherStore.kt          # 핀 목록·설정·날씨 캐시 (SharedPreferences)
│  │  └─ WeatherRepository.kt      # Open-Meteo 호출 + WMO 코드 한글 변환
│  └─ res/                         # layout · drawable · color · values · mipmap · banner
├─ ci/build-launcher.yml           # GitHub Actions 워크플로 템플릿
└─ tools/generate_assets.py        # 배너·런처 아이콘 생성 스크립트 (Pillow)
```
