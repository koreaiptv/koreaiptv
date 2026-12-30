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
        "versionCode = 2",
        'versionName = "1.1"',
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
