#!/usr/bin/env python3
"""우리집 홈 런처 정적 검증 스크립트.

검사 항목
1. 모든 XML 이 xml.etree.ElementTree 로 정상 파싱되는지
2. @color/@drawable/@string/@dimen/@style/@id/@mipmap/@layout 참조가 모두 정의되어 있는지
3. Kotlin 의 R.<type>.<name> 참조가 실제 리소스로 존재하는지
4. Kotlin 파일의 괄호·중괄호·대괄호 균형, package 선언, import 중복/미사용
5. AndroidManifest 의 HOME + QUERIES + uses-feature/permission 확인
6. PNG(배너·런처 아이콘) 크기 확인
7. CI 워크플로 템플릿 핵심 문자열 확인
"""
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
SRC = os.path.join(ROOT, "app", "src", "main", "java")
MANIFEST = os.path.join(ROOT, "app", "src", "main", "AndroidManifest.xml")
PKG = "com.junghyun.koreatvlauncher"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

errors = []
warnings = []


def err(msg):
    errors.append(msg)


def warn(msg):
    warnings.append(msg)


# ------------------------------------------------------------------ 1) XML 파싱
xml_files = []
for base, _dirs, files in os.walk(ROOT):
    if os.sep + ".gradle" in base or os.sep + "build" in base:
        continue
    for f in files:
        if f.endswith(".xml"):
            xml_files.append(os.path.join(base, f))

parsed = {}
for path in sorted(xml_files):
    try:
        parsed[path] = ET.parse(path).getroot()
    except Exception as e:  # noqa: BLE001
        err(f"XML 파싱 실패: {os.path.relpath(path, ROOT)} -> {e}")

# ------------------------------------------------------------------ 2) 리소스 정의 수집
defs = defaultdict(set)
for entry in sorted(os.listdir(RES)):
    p = os.path.join(RES, entry)
    if not os.path.isdir(p):
        continue
    rtype = entry.split("-")[0]
    for f in sorted(os.listdir(p)):
        name = os.path.splitext(f)[0]
        if rtype == "values":
            if f.endswith(".xml"):
                root = parsed.get(os.path.join(p, f))
                if root is None:
                    continue
                for child in root:
                    tag = child.tag
                    nm = child.attrib.get("name")
                    if not nm:
                        continue
                    if tag in ("color", "string", "dimen", "style", "bool", "integer"):
                        defs[tag].add(nm)
                    elif tag == "item":
                        t = child.attrib.get("type")
                        if t:
                            defs[t].add(nm)
        else:
            if f.endswith(".png") or f.endswith(".xml") or f.endswith(".webp") or f.endswith(".9.png"):
                defs[rtype].add(name)

# layout @+id 수집
for path, root in parsed.items():
    if os.sep + "layout" in path:
        for el in root.iter():
            for k, v in el.attrib.items():
                if v.startswith("@+id/"):
                    defs["id"].add(v[5:])

# ------------------------------------------------------------------ 2b) 참조 해석 검사
ref_re = re.compile(r"@(color|drawable|string|dimen|style|id|mipmap|layout|xml|menu|font)/([A-Za-z0-9_.]+)")
for path in sorted(xml_files):
    try:
        text = open(path, encoding="utf-8").read()
    except Exception as e:  # noqa: BLE001
        err(f"XML 읽기 실패: {path}: {e}")
        continue
    # '@+id/' 는 정의이므로 제외
    for m in ref_re.finditer(text):
        before = text[max(0, m.start() - 7):m.start()]
        if before.endswith("+") or before.endswith("android:") or "@android:" in text[max(0, m.start() - 9):m.start() + 1]:
            continue
        rtype, name = m.group(1), m.group(2)
        # @style/Theme.OurHome 처럼 점이 있는 이름은 그대로
        if name not in defs[rtype]:
            err(f"미정의 리소스 참조 @{rtype}/{name} ← {os.path.relpath(path, ROOT)}")

# ------------------------------------------------------------------ 3) Kotlin R.* 참조 & 4) 구문 균형
kt_files = []
for base, _dirs, files in os.walk(SRC):
    for f in files:
        if f.endswith(".kt"):
            kt_files.append(os.path.join(base, f))
if not kt_files:
    err("Kotlin 소스가 없습니다")

r_re = re.compile(r"(?<![A-Za-z0-9_.])R\.(color|string|dimen|style|drawable|mipmap|layout|id|xml|menu|font)\.([A-Za-z0-9_]+)")
import_re = re.compile(r"^import\s+([A-Za-z0-9_.]+)\s*$")


def strip_kotlin(src):
    """주석·문자열·문자 리터럴을 공백으로 치환한 코드 뼈대를 돌려준다."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if c == "/" and i + 1 < n and src[i + 1] == "/":
            j = src.find("\n", i)
            if j < 0:
                j = n
            out.append(" " * (j - i))
            i = j
        elif c == "/" and i + 1 < n and src[i + 1] == "*":
            j = src.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(re.sub(r"[^\n]", " ", src[i:j]))
            i = j
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append(" " * (j - i))
            i = j
        elif c == '"':
            j = i + 1
            while j < n:
                if src[j] == "\\":
                    j += 2
                    continue
                if src[j] == '"':
                    j += 1
                    break
                j += 1
            out.append(" " * (j - i))
            i = j
        elif c == "'":
            j = i + 1
            while j < n:
                if src[j] == "\\":
                    j += 2
                    continue
                if src[j] == "'":
                    j += 1
                    break
                j += 1
            out.append(" " * (j - i))
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


pairs = {"(": ")", "{": "}", "[": "]"}
closing = {")": "(", "}": "{", "]": "["}
declared_pkgs = {}

for path in sorted(kt_files):
    src = open(path, encoding="utf-8").read()
    rel = os.path.relpath(path, ROOT)

    # package 선언
    pm = re.search(r"^package\s+([A-Za-z0-9_.]+)", src, re.M)
    if not pm:
        err(f"package 선언 없음: {rel}")
    else:
        declared_pkgs[path] = pm.group(1)
        if pm.group(1) != PKG:
            err(f"package 불일치: {rel} -> {pm.group(1)} (기대: {PKG})")

    # R.* 참조
    for m in r_re.finditer(src):
        rtype, name = m.group(1), m.group(2)
        if name not in defs[rtype]:
            err(f"미정의 R.{rtype}.{name} ← {rel}")

    # import 점검
    imports = import_re.findall(src)
    seen = set()
    for imp in imports:
        if imp in seen:
            err(f"중복 import {imp} ← {rel}")
        seen.add(imp)
    stripped = strip_kotlin(src)
    body_no_imports = "\n".join(
        ln for ln in stripped.splitlines() if not ln.strip().startswith("import ")
    )
    for imp in imports:
        simple = imp.split(".")[-1]
        if not re.search(r"\b" + re.escape(simple) + r"\b", body_no_imports):
            warn(f"사용되지 않는 import {imp} ← {rel}")

    # 괄호 균형
    stack = []
    line = 1
    for ch in stripped:
        if ch == "\n":
            line += 1
            continue
        if ch in pairs:
            stack.append((ch, line))
        elif ch in closing:
            if not stack or stack[-1][0] != closing[ch]:
                err(f"괄호 불균형 '{ch}' (line {line}) ← {rel}")
                break
            stack.pop()
    if stack:
        ch, ln = stack[-1]
        err(f"닫히지 않은 '{ch}' (line {ln}) ← {rel}")

# 같은 패키지 밖 참조 확인: R 외의 클래스 (AppEntry 등) 가 같은 패키지에 있는지
for path in sorted(kt_files):
    src = open(path, encoding="utf-8").read()
    rel = os.path.relpath(path, ROOT)
    if "class MainActivity" in src and "AppEntry" in src and not any(
        os.path.basename(p) == "AppEntry.kt" for p in kt_files
    ):
        err(f"AppEntry.kt 없음 ← {rel}")

# ------------------------------------------------------------------ 5) Manifest
if MANIFEST not in parsed:
    err("AndroidManifest.xml 파싱 실패")
else:
    mroot = parsed[MANIFEST]
    andro = ANDROID_NS

    def attr(el, name):
        return el.attrib.get(andro + name)

    perms = {attr(el, "name") for el in mroot.findall("uses-permission")}
    for need in (
        "android.permission.INTERNET",
        "android.permission.QUERY_ALL_PACKAGES",
        "android.permission.REQUEST_DELETE_PACKAGES",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.REQUEST_INSTALL_PACKAGES",
    ):
        if need not in perms:
            err(f"Manifest 권한 누락: {need}")

    feats = {attr(el, "name"): attr(el, "required") for el in mroot.findall("uses-feature")}
    if feats.get("android.software.leanback") != "false":
        err("uses-feature leanback(required=false) 누락")
    if feats.get("android.hardware.touchscreen") != "false":
        err("uses-feature touchscreen(required=false) 누락")

    queries = mroot.find("queries")
    q_cats = set()
    if queries is None:
        err("Manifest <queries> 누락")
    else:
        for intent in queries.findall("intent"):
            action = intent.find("action")
            if action is not None and attr(action, "name") == "android.intent.action.MAIN":
                for cat in intent.findall("category"):
                    q_cats.add(attr(cat, "name"))
        for need in (
            "android.intent.category.LAUNCHER",
            "android.intent.category.LEANBACK_LAUNCHER",
        ):
            if need not in q_cats:
                err(f"<queries> 에 {need} 인텐트 누락")

    app = mroot.find("application")
    if app is None:
        err("Manifest <application> 누락")
    else:
        for a in ("banner", "icon", "label", "theme"):
            if not attr(app, a):
                err(f"<application> android:{a} 누락")
        provider = None
        for pr in app.findall("provider"):
            if attr(pr, "name") == "androidx.core.content.FileProvider":
                provider = pr
                break
        if provider is None:
            err("Manifest FileProvider(앱 내 업데이트) 누락")
        else:
            if attr(provider, "authorities") != "${applicationId}.fileprovider":
                err("FileProvider authorities 가 ${applicationId}.fileprovider 가 아님")
            if attr(provider, "exported") != "false":
                err("FileProvider exported=false 아님")
            if attr(provider, "grantUriPermissions") != "true":
                err("FileProvider grantUriPermissions=true 아님")
            md = provider.find("meta-data")
            if md is None or attr(md, "resource") != "@xml/file_paths":
                err("FileProvider meta-data @xml/file_paths 누락")
        act = app.find("activity")
        if act is None:
            err("Manifest <activity> 누락")
        else:
            if attr(act, "exported") != "true":
                err("MainActivity exported=true 아님")
            filters = act.findall("intent-filter")
            has_home = False
            has_leanback = False
            has_launcher = False
            for f in filters:
                actions = {attr(a, "name") for a in f.findall("action")}
                cats = {attr(c, "name") for c in f.findall("category")}
                if "android.intent.action.MAIN" in actions and "android.intent.category.HOME" in cats and "android.intent.category.DEFAULT" in cats:
                    has_home = True
                if "android.intent.action.MAIN" in actions and "android.intent.category.LEANBACK_LAUNCHER" in cats:
                    has_leanback = True
                if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in cats:
                    has_launcher = True
            if not has_home:
                err("Manifest HOME intent-filter(MAIN+HOME+DEFAULT) 누락")
            if not has_leanback:
                err("Manifest LEANBACK_LAUNCHER intent-filter 누락")
            if not has_launcher:
                err("Manifest LAUNCHER intent-filter 누락")

# ------------------------------------------------------------------ 6) PNG 크기
png_checks = [
    (os.path.join(RES, "drawable-xhdpi", "banner.png"), (320, 180)),
    (os.path.join(RES, "mipmap-mdpi", "ic_launcher.png"), (48, 48)),
    (os.path.join(RES, "mipmap-hdpi", "ic_launcher.png"), (72, 72)),
    (os.path.join(RES, "mipmap-xhdpi", "ic_launcher.png"), (96, 96)),
    (os.path.join(RES, "mipmap-xxhdpi", "ic_launcher.png"), (144, 144)),
    (os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher.png"), (192, 192)),
]
for path, size in png_checks:
    if not os.path.exists(path):
        err(f"PNG 없음: {os.path.relpath(path, ROOT)}")
        continue
    try:
        im = Image.open(path)
        if im.size != size:
            err(f"PNG 크기 불일치 {os.path.relpath(path, ROOT)}: {im.size} (기대 {size})")
    except Exception as e:  # noqa: BLE001
        err(f"PNG 열기 실패 {path}: {e}")

# ------------------------------------------------------------------ 7) Gradle / CI / 버전
gradle_app = os.path.join(ROOT, "app", "build.gradle.kts")
if os.path.exists(gradle_app):
    g = open(gradle_app, encoding="utf-8").read()
    for needle in (
        'namespace = "com.junghyun.koreatvlauncher"',
        'applicationId = "com.junghyun.koreatvlauncher"',
        "versionCode = 8",
        'versionName = "1.7"',
        "compileSdk = 34",
        "minSdk = 21",
        "targetSdk = 34",
        "jvmTarget = \"17\"",
        # Ubuntu 24.04+ XDG_CONFIG_HOME 때문에 AGP 기본 debug keystore 대신 고정 키를 명시한다
        "fixedDebugKeystore",
        'create("fixedDebug")',
        'keyAlias = "androiddebugkey"',
        'getByName("debug")',
    ):
        if needle not in g:
            err(f"app/build.gradle.kts 누락: {needle}")
else:
    err("app/build.gradle.kts 없음")

gradle_root = os.path.join(ROOT, "build.gradle.kts")
if os.path.exists(gradle_root):
    g = open(gradle_root, encoding="utf-8").read()
    for needle in ('version "8.5.2"', 'version "2.0.21"'):
        if needle not in g:
            err(f"build.gradle.kts 누락: {needle}")
else:
    err("build.gradle.kts 없음")

ci = os.path.join(ROOT, "ci", "build-launcher.yml")
if os.path.exists(ci):
    c = open(ci, encoding="utf-8").read()
    for needle in (
        "android-tv-launcher/**",
        ".github/workflows/build-launcher.yml",
        "workflow_dispatch",
        "working-directory: android-tv-launcher",
        "Restore fixed debug keystore",
        "gradle :app:assembleDebug",
        'TAG="launcher-latest"',
        'FILE="korea-tv-launcher.apk"',
        "releases/download/launcher-latest/korea-tv-launcher.apk",
        # 앱 내 업데이트가 읽는 버전 표기: 본문 첫 줄 "v1.3 (code 4)"
        "VERSION_NAME=$(sed",
        "VERSION_CODE=$(sed",
        'v${VERSION_NAME} (code ${VERSION_CODE})',
    ):
        if needle not in c:
            err(f"ci/build-launcher.yml 누락: {needle}")
    try:
        import yaml  # type: ignore

        yaml.safe_load(c)
    except ImportError:
        warn("PyYAML 없음 → YAML 구조 파싱은 건너뜀")
    except Exception as e:  # noqa: BLE001
        err(f"ci/build-launcher.yml YAML 오류: {e}")
else:
    err("ci/build-launcher.yml 없음")

# ------------------------------------------------------------------ 8) v1.2 기능 점검
src_dir = os.path.join(SRC, *PKG.split("."))


def read_src(name):
    path = os.path.join(src_dir, name)
    if not os.path.exists(path):
        err(f"소스 없음: {name}")
        return ""
    return open(path, encoding="utf-8").read()


main_kt = read_src("MainActivity.kt")
grid_kt = read_src("AppGridAdapter.kt")
weather_kt = read_src("WeatherRepository.kt")
store_kt = read_src("LauncherStore.kt")
binder_kt = read_src("AppIconBinder.kt")
checker_kt = read_src("UpdateChecker.kt")
downloader_kt = read_src("ApkDownloader.kt")
air_kt = read_src("AirQualityRepository.kt")

# 8a) 아이콘 잘림 수정: 독·그리드 모두 AppIconBinder의 FIT_CENTER 경로를 쓴다
for needle in ("FIT_CENTER", "CENTER_CROP", "bg_icon_frame", "bindDock", "bindGrid"):
    if needle not in binder_kt:
        err(f"AppIconBinder.kt 누락: {needle}")
if "AppIconBinder.bindDock" not in main_kt:
    err("MainActivity.kt: 독 타일이 AppIconBinder.bindDock 을 쓰지 않음")
if "AppIconBinder.bindGrid" not in grid_kt:
    err("AppGridAdapter.kt: 그리드 타일이 AppIconBinder.bindGrid 를 쓰지 않음")
if "ScaleType.CENTER_CROP" in main_kt:
    err("MainActivity.kt: v1.1 의 CENTER_CROP 배너 자르기가 남아 있음")

# 8b) 안내 문구 한 줄 통합 + 오버스캔 여백
main_xml = open(os.path.join(RES, "layout", "activity_main.xml"), encoding="utf-8").read()
if "@string/dock_hint" in main_xml:
    err("activity_main.xml: 중복 안내문(dock_hint)이 남아 있음")
if "@string/footer_hint" not in main_xml:
    err("activity_main.xml: footer_hint 누락")
strings = {}
for el in parsed[os.path.join(RES, "values", "strings.xml")]:
    if el.tag == "string" and el.attrib.get("name"):
        strings[el.attrib["name"]] = (el.text or "")
if "dock_hint" in strings:
    err("strings.xml: dock_hint 가 남아 있음")
footer = strings.get("footer_hint", "")
if not footer or len(footer) > 40:
    err(f"strings.xml: footer_hint 가 없거나 너무 김({len(footer)}자)")
if "maxLines=\"1\"" not in main_xml:
    err("activity_main.xml: 안내 문구 maxLines=1 누락")

dimens = {}
for el in parsed[os.path.join(RES, "values", "dimens.xml")]:
    if el.tag == "dimen" and el.attrib.get("name"):
        dimens[el.attrib["name"]] = (el.text or "").strip()
for name, minimum in (("overscan_horizontal", 56), ("overscan_vertical", 36)):
    val = dimens.get(name, "")
    digits = re.sub(r"[^0-9]", "", val)
    if not digits or int(digits) < minimum:
        err(f"dimens.xml: {name}={val} (≥{minimum}dp 필요)")

# 8c) 구미 날씨 알약
for needle in ("36.1195", "128.3446", "fetchGumi"):
    if needle not in weather_kt:
        err(f"WeatherRepository.kt 누락: {needle}")
if "pillWeather" not in main_kt or "pillGumi" not in main_kt:
    err("MainActivity.kt: 박닌·구미 날씨 알약 처리 누락")
if "rowGumi" not in main_kt or "showGumi" not in store_kt:
    err("구미 날씨 토글(rowGumi / showGumi) 누락")
if "pill_weather_gumi" not in strings or "settings_gumi" not in strings:
    err("strings.xml: 구미 날씨 문구 누락")
if "@+id/pillGumi" not in main_xml:
    err("activity_main.xml: pillGumi 누락")

# 8d) 앱 내 업데이트 (launcher-latest)
for needle in (
    "releases/tags/launcher-latest",
    "korea-tv-launcher.apk",
    "isNewer",
    # .github 워크플로가 아직 버전 표기를 안 적어도 릴리스 본문의 커밋 SHA로 build.gradle.kts를 읽는 대비 경로
    "android-tv-launcher/app/build.gradle.kts",
    "커밋",
):
    if needle not in checker_kt:
        err(f"UpdateChecker.kt 누락: {needle}")
for needle in ("MIN_APK_SIZE", "onProgress", "cancel"):
    if needle not in downloader_kt:
        err(f"ApkDownloader.kt 누락: {needle}")
for needle in (
    "checkForUpdate",
    "maybeShowUpdateDialog",
    "startUpdate",
    "beginDownload",
    "installApk",
    "FileProvider.getUriForFile",
    "canRequestPackageInstalls",
    "ACTION_MANAGE_UNKNOWN_APP_SOURCES",
    "AUTO_UPDATE_DELAY_MS",
):
    if needle not in main_kt:
        err(f"MainActivity.kt 업데이트 처리 누락: {needle}")
for needle in ("rowUpdate", "updateSub", "checkForUpdate(manual = true)"):
    if needle not in main_kt:
        err(f"MainActivity.kt 설정 업데이트 버튼 누락: {needle}")
dialog_xml = open(os.path.join(RES, "layout", "dialog_settings.xml"), encoding="utf-8").read()
for needle in ("@+id/rowUpdate", "@+id/updateSub", "@+id/rowGumi", "@+id/gumiState"):
    if needle not in dialog_xml:
        err(f"dialog_settings.xml 누락: {needle}")

# 8e) 실제 워크플로(.github/workflows): GitHub App 토큰은 워크플로 파일을 못 바꾸므로
#     버전 표기는 아직 없을 수 있다(그때는 UpdateChecker 가 커밋 SHA의 build.gradle.kts 로 대신 읽는다).
wf = os.path.join(ROOT, "..", ".github", "workflows", "build-launcher.yml")
if os.path.exists(wf):
    w = open(wf, encoding="utf-8").read()
    for needle in ('TAG="launcher-latest"', 'FILE="korea-tv-launcher.apk"'):
        if needle not in w:
            err(f".github/workflows/build-launcher.yml 누락: {needle}")

# 8f) v1.4 박닌 대기질 배지 (US EPA US AQI 기준·Open-Meteo Air Quality, 5등급 색 점)
for needle in (
    "air-quality-api.open-meteo.com/v1/air-quality",
    "current=pm2_5,pm10,us_aqi",
    "21.1696",
    "106.0548",
    "fun grade(usAqi: Int)",
    "usAqi <= 50",
    "usAqi <= 100",
    "usAqi <= 150",
    "usAqi <= 200",
    "SENSITIVE",
    "fun usAqiFromPm25",
    "VERY_BAD",
):
    if needle not in air_kt:
        err(f"AirQualityRepository.kt 누락: {needle}")
for needle in (
    "pillAir",
    "store.airUsAqi()",
    "AirQualityRepository.fetch",
    "AirQualityRepository.grade(aqi)",
    "showAirDialog",
    "rowAir",
    "airState",
    "showAir",
    "setCompoundDrawablesWithIntrinsicBounds",
):
    if needle not in main_kt:
        err(f"MainActivity.kt 대기질 처리 누락: {needle}")
if "AirQualityRepository.grade(pm25)" in main_kt:
    err("MainActivity.kt: 환경부 PM2.5 기준 grade(pm25) 호출이 남아 있음")
if "@+id/pillAir" not in main_xml:
    err("activity_main.xml: pillAir 누락")
if "@drawable/bg_info_pill" not in main_xml:
    err("activity_main.xml: 알약 배경(bg_info_pill) 누락")
if "@drawable/bg_info_pill_focusable" in main_xml:
    err("activity_main.xml: v1.6 알약은 보기 전용이라 포커스 배경이 남아 있으면 안 됨")
if "@+id/rowAir" not in dialog_xml or "@+id/airState" not in dialog_xml:
    err("dialog_settings.xml: 미세먼지 토글(rowAir / airState) 누락")
for needle in ("showAir", "saveAir", "airPm25", "airTime", "airObserved"):
    if needle not in store_kt:
        err(f"LauncherStore.kt 누락: {needle}")
for name in (
    "pill_air",
    "settings_air",
    "air_grade_good",
    "air_grade_moderate",
    "air_grade_sensitive",
    "air_grade_bad",
    "air_grade_very_bad",
    "air_dialog_title",
    "air_dialog_pm25",
    "air_dialog_pm10",
    "air_dialog_aqi",
    "air_dialog_scale",
):
    if name not in strings:
        err(f"strings.xml 누락: {name}")
if not strings.get("pill_air", "").startswith("AQI "):
    err(f"strings.xml: pill_air 가 AQI 형식이 아님 ({strings.get('pill_air')})")
if "US AQI 기준" not in strings.get("air_dialog_scale", ""):
    err("strings.xml: air_dialog_scale 이 US AQI 기준 설명이 아님")

colors = {}
for el in parsed[os.path.join(RES, "values", "colors.xml")]:
    if el.tag == "color" and el.attrib.get("name"):
        colors[el.attrib["name"]] = (el.text or "").strip().upper()
for name, hexv in (
    ("air_good", "#34D399"),
    ("air_moderate", "#60A5FA"),
    ("air_sensitive", "#FBBF24"),
    ("air_bad", "#FB923C"),
    ("air_very_bad", "#F87171"),
):
    if colors.get(name) != hexv:
        err(f"colors.xml: {name} 색이 {hexv} 가 아님 ({colors.get(name)})")
for name in ("dot_air_good", "dot_air_moderate", "dot_air_sensitive", "dot_air_bad", "dot_air_very_bad"):
    if name not in defs["drawable"]:
        err(f"drawable 누락: {name}.xml")

readme_path = os.path.join(ROOT, "README.md")
if os.path.exists(readme_path):
    rd = open(readme_path, encoding="utf-8").read()
    for needle in ("versionCode `8`", "versionName `1.7`", "US AQI", "pillAir", "대기 화면", "standbyOverlay", "fetchAt", "LocationRepository", "CitySearchRepository", "BACK_DOUBLE_TAP", "서울 12:32", "첫 번째 도시 검색 · 변경", "cur_mode"):
        if needle not in rd:
            err(f"README.md 누락: {needle}")
else:
    err("README.md 없음")

# 8g) v1.5 대기 화면(가짜 절전): 뒤로가기(←) 길게 → 완전 검은 화면 + 최소 밝기, 와이파이 유지, 아무 버튼 복귀
for needle in (
    "@+id/standbyOverlay",
    "@+id/standbyHint",
    "@color/standby_black",
    "@string/standby_hint",
):
    if needle not in main_xml:
        err(f"activity_main.xml 대기 화면 오버레이 누락: {needle}")
if colors.get("standby_black") != "#000000":
    err(f"colors.xml: standby_black 이 순수 검정(#000000)이 아님 ({colors.get('standby_black')})")
for needle in (
    "dispatchKeyEvent",
    "KeyEvent.KEYCODE_BACK",
    "BACK_LONG_PRESS_MS = 800L",
    "armBackLongPress",
    "cancelBackLongPress",
    "STANDBY_WAKE_DEBOUNCE_MS = 500L",
    "STANDBY_BRIGHTNESS = 0.01f",
    "lp.screenBrightness = STANDBY_BRIGHTNESS",
    "WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE",
    "WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON",
    "FLAG_KEEP_SCREEN_ON",
    "AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)",
    "requestAudioFocus",
    "abandonAudioFocus",
    "enterStandby",
    "exitStandby",
    "standbyOverlay",
    "onWindowFocusChanged",
    "onNewIntent",
    "WindowInsets.Type.systemBars()",
    "rowStandby",
    "handleShortBack",
):
    if needle not in main_kt:
        err(f"MainActivity.kt 대기 화면 처리 누락: {needle}")
if "@+id/rowStandby" not in dialog_xml:
    err("dialog_settings.xml: 대기 화면 항목(rowStandby) 누락")
for name in ("standby_hint", "settings_standby_title", "settings_standby_sub"):
    if name not in strings:
        err(f"strings.xml 누락: {name}")
if "대기" not in footer or "←" not in footer:
    err(f"strings.xml: footer_hint 에 ‘← 길게: 대기 화면’ 안내가 없음 ({footer})")
# 짧은 뒤로가기는 기존 오버레이 닫기 동작을 그대로 유지한다
if "if (overlayMode != OverlayMode.NONE) return super.dispatchKeyEvent(event)" not in main_kt:
    err("MainActivity.kt: 오버레이가 열렸을 때의 평소 뒤로가기 동작이 빠짐")
if "if (overlayMode != OverlayMode.NONE) {\n            closeAppsOverlay()\n        }" not in main_kt:
    err("MainActivity.kt: handleShortBack 의 오버레이 닫기 동작 누락")
# KeyEvent 에는 ACTION_CANCEL 이 없다(취소된 키는 ACTION_UP + isCanceled 로 온다)
if "ACTION_CANCEL" in main_kt:
    err("MainActivity.kt: KeyEvent.ACTION_CANCEL 은 존재하지 않는 상수 (ACTION_UP + event.isCanceled 사용)")
if "event.isCanceled" not in main_kt:
    err("MainActivity.kt: 취소된 키(ACTION_UP + isCanceled) 처리 누락")

# ------------------------------------------------------------------ 8h) v1.6 현재 위치 날씨·도시 검색·알약 3개(보기 전용)·뒤로가기 두 번 → 대기 화면
location_kt = read_src("LocationRepository.kt")
city_kt = read_src("CitySearchRepository.kt")
for needle in ("get.geojs.io/v1/ip/geo.json", "ipwho.is", "fun detect", "displayCity", "isDifferentPlace"):
    if needle not in location_kt:
        err(f"LocationRepository.kt v1.6 누락: {needle}")
for needle in ("geocoding-api.open-meteo.com/v1/search", "count=$MAX_RESULTS", "language=ko", "fun search", "KOREAN_ALIASES"):
    if needle not in city_kt:
        err(f"CitySearchRepository.kt v1.6 누락: {needle}")
if "fun fetchAt(" not in weather_kt or "WeatherRepository.fetchAt(" not in main_kt:
    err("WeatherRepository.kt/MainActivity.kt: fetchAt 누락")
if "fun fetchAt(" not in air_kt or "AirQualityRepository.fetchAt(" not in main_kt:
    err("AirQualityRepository.kt/MainActivity.kt: fetchAt 누락")
for needle in (
    "saveCurrentLocation", "curCity", "curLat", "curLon", "curTz", "curLocTime",
    "secondCityName", "secondCityLat", "secondCityLon", "secondCityTz", "saveSecondCity",
    "cur_city", "cur_loc_time", "second_city_name",
):
    if needle not in store_kt:
        err(f"LauncherStore.kt v1.6 누락: {needle}")
for needle in (
    "LocationRepository.detect()",
    "WeatherRepository.fetchAt(",
    "AirQualityRepository.fetchAt(",
    "CitySearchRepository.search(",
    "showCitySearchDialog",
    "BACK_DOUBLE_TAP_MS = 600L",
    "showBackDoubleTapHint",
    "toast_back_double_tap_hint",
    "LOCATION_TTL_MS",
    "seoul_clock_small",
    "rowSecondCity",
    "rowAirDetail",
    "secondCitySub",
    "pill_weather_city",
    "toast_second_city_cleared",
):
    if needle not in main_kt:
        err(f"MainActivity.kt v1.6 누락: {needle}")
# 홈 알약 3개는 보기 전용(포커스·클릭 불가)이고 순서는 [현재 위치 날씨 → 공기질 → 두 번째 날씨]
for pid in ("pillWeather", "pillAir", "pillGumi"):
    pm = re.search(r'<TextView\s+android:id="@\+id/' + pid + r'"(.*?)/>', main_xml, re.S)
    if not pm:
        err(f"activity_main.xml: {pid} 블록을 찾지 못함")
        continue
    block = pm.group(1)
    for must in ('android:focusable="false"', 'android:focusableInTouchMode="false"', 'android:clickable="false"'):
        if must not in block:
            err(f"activity_main.xml: {pid} 가 보기 전용이 아님({must} 누락)")
if not (main_xml.index('@+id/pillWeather') < main_xml.index('@+id/pillAir') < main_xml.index('@+id/pillGumi')):
    err("activity_main.xml: 알약 순서가 [현재 위치 날씨 → 공기질 → 두 번째 날씨] 가 아님")
if '@+id/pillSeoul' not in main_xml or '@+id/pillsRow' not in main_xml or main_xml.index('@+id/pillSeoul') > main_xml.index('@+id/pillsRow'):
    err("activity_main.xml: pillSeoul 이 큰 시계 옆(알약 줄 위)에 있지 않음")
for needle in ("@+id/rowSecondCity", "@+id/secondCitySub", "@+id/rowAirDetail"):
    if needle not in dialog_xml:
        err(f"dialog_settings.xml v1.6 누락: {needle}")
for name in (
    "seoul_clock_small", "pill_weather_city", "settings_second_city_title",
    "settings_second_city_sub", "settings_air_detail", "city_search_title",
    "city_search_hint", "city_search_action", "city_search_clear",
    "toast_back_double_tap_hint", "toast_second_city_set", "air_dialog_nodata",
):
    if name not in strings:
        err(f"strings.xml v1.6 누락: {name}")
if "bg_city_input" not in defs["drawable"]:
    err("drawable 누락: bg_city_input.xml")

# ------------------------------------------------------------------ 8i) v1.7 첫 번째 도시 직접 지정(수동 고정) · IP 자동 감지 복귀
if "manualCityLabel" not in location_kt:
    err("LocationRepository.kt v1.7 누락: manualCityLabel")
for needle in (
    "cur_mode",
    "CITY_MODE_MANUAL",
    "CITY_MODE_AUTO",
    "isFirstCityAuto",
    "saveFirstCityManual",
    "setFirstCityAuto",
    "firstCityName",
    "firstCityLat",
    "firstCityLon",
    "firstCityTz",
    "migrateFirstCityModeIfNeeded",
    "DEFAULT_CITY_NAME = \"박닌\"",
    "DEFAULT_CITY_LAT = 21.1696",
    "DEFAULT_CITY_LON = 106.0548",
    "DEFAULT_CITY_TZ = \"Asia/Ho_Chi_Minh\"",
):
    if needle not in store_kt:
        err(f"LauncherStore.kt v1.7 누락: {needle}")
for needle in (
    "CityTarget",
    "city_search_title_first",
    "city_search_sub_first",
    "city_search_auto",
    "selectFirstCity",
    "switchFirstCityToAuto",
    "firstCitySub",
    "rowFirstCity",
    "firstCityModeLabel",
    "store.isFirstCityAuto()",
    "store.firstCityName()",
    "toast_first_city_set",
    "toast_first_city_auto",
    "weatherEpoch",
):
    if needle not in main_kt:
        err(f"MainActivity.kt v1.7 누락: {needle}")
# 수동 고정일 때는 IP 자동 감지를 하지 않는다: needLoc 은 autoLoc 일 때만 참
if "val autoLoc = store.isFirstCityAuto()" not in main_kt:
    err("MainActivity.kt v1.7: autoLoc 판정 누락")
if "val needLoc = autoLoc && (showCur || showAir) && (forceLocation || locationStale())" not in main_kt:
    err("MainActivity.kt v1.7: 수동 고정일 때 needLoc 이 거짓이 되지 않음")
if "val usePlace = if (autoLoc) (detected ?: curBefore) else curBefore" not in main_kt:
    err("MainActivity.kt v1.7: 수동 고정일 때 저장된 도시를 쓰지 않음")
for needle in ("@+id/rowFirstCity", "@+id/firstCitySub"):
    if needle not in dialog_xml:
        err(f"dialog_settings.xml v1.7 누락: {needle}")
for name in (
    "settings_first_city_title",
    "settings_first_city_sub",
    "city_search_title_first",
    "city_search_sub_first",
    "city_search_auto",
    "city_mode_auto",
    "city_mode_manual",
    "toast_first_city_set",
    "toast_first_city_auto",
):
    if name not in strings:
        err(f"strings.xml v1.7 누락: {name}")

# ------------------------------------------------------------------ 결과
print("=" * 64)
print(f"XML 파일 {len(xml_files)}개 파싱 · Kotlin 파일 {len(kt_files)}개 검사")
print("리소스 정의:", {k: len(v) for k, v in sorted(defs.items())})
print("=" * 64)
if warnings:
    print(f"[경고 {len(warnings)}]")
    for w in warnings:
        print("  -", w)
if errors:
    print(f"[오류 {len(errors)}]")
    for e in errors:
        print("  ✗", e)
    sys.exit(1)
print("정적 검증 통과 ✅  오류 0건")
