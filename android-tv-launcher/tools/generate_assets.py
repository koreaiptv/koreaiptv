#!/usr/bin/env python3
"""우리집 홈(com.junghyun.koreatvlauncher) 배너·런처 아이콘 생성 스크립트.

- app/src/main/res/drawable-xhdpi/banner.png    (320×180, Android TV android:banner)
- app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png (48/72/96/144/192)

디자인: 황혼 그라데이션(#131829 → #090C14) + 지평선의 은은한 호박빛 글로우 +
         크림색 미니멀 하우스 라인 + 하우스 안의 호박빛 초승달.

실행: python3 tools/generate_assets.py
"""
import os
import random

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

FONT_SERIF = "/usr/share/fonts/pickle-hwp/NotoSerifCJKkr-Regular.ttf"
FONT_SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

CREAM = (247, 244, 239)
AMBER = (217, 119, 54)
AMBER_SOFT = (245, 166, 91)
CORAL = (232, 185, 138)


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def vgrad(w, h, top, mid, bot):
    """세로 3색 그라데이션."""
    g = Image.new("RGB", (1, h))
    px = g.load()
    for y in range(h):
        t = y / (h - 1) if h > 1 else 0.0
        if t < 0.52:
            c = lerp(top, mid, t / 0.52)
        else:
            c = lerp(mid, bot, (t - 0.52) / 0.48)
        px[0, y] = c
    return g.resize((w, h), Image.BILINEAR)


def add_glow(base, cx, cy, rx, ry, color, strength=0.5):
    """타원형 글로우를 부드럽게 겹친다."""
    gw, gh = max(2, int(rx * 2)), max(2, int(ry * 2))
    rad = Image.radial_gradient("L").resize((gw, gh), Image.BILINEAR)
    # radial_gradient: 중심 0 → 가장자리 255
    alpha = rad.point(lambda v: int((max(0.0, 1.0 - v / 255.0) ** 1.7) * 255 * strength))
    layer = Image.new("RGB", (gw, gh), color)
    base.paste(layer, (int(cx - rx), int(cy - ry)), alpha)


def add_stars(img, count, seed, max_y_ratio=0.8):
    rnd = random.Random(seed)
    w, h = img.size
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for _ in range(count):
        x = rnd.randint(int(w * 0.04), int(w * 0.96))
        y = rnd.randint(int(h * 0.05), int(h * max_y_ratio))
        r = max(1, int(min(w, h) * rnd.choice([0.004, 0.005, 0.006, 0.008, 0.010])))
        a = rnd.randint(40, 115)
        col = rnd.choice([CREAM, AMBER_SOFT, CORAL])
        d.ellipse((x - r, y - r, x + r, y + r), fill=(col[0], col[1], col[2], a))
    return Image.alpha_composite(img.convert("RGBA"), layer)


def draw_mark(layer, x0, y0, size):
    """512 기준 좌표로 그린 '하우스 + 초승달' 마크를 (x0, y0)에서 size 크기로 그린다."""
    sc = size / 512.0
    md = ImageDraw.Draw(layer)

    def P(x, y):
        return (x0 + x * sc, y0 + y * sc)

    lw = max(2, int(26 * sc))
    cream = (CREAM[0], CREAM[1], CREAM[2], 255)

    # 지붕
    roof = [P(126, 280), P(256, 158), P(386, 280)]
    md.line(roof, fill=cream, width=lw, joint="curve")
    for pt in roof:
        md.ellipse((pt[0] - lw / 2, pt[1] - lw / 2, pt[0] + lw / 2, pt[1] + lw / 2), fill=cream)

    # 몸체(벽 + 바닥)
    body = [(P(158, 262), P(158, 362)), (P(354, 262), P(354, 362)), (P(158, 362), P(354, 362))]
    for a, b in body:
        md.line([a, b], fill=cream, width=lw)
    for pt in [P(158, 362), P(354, 362), P(158, 262), P(354, 262)]:
        md.ellipse((pt[0] - lw / 2, pt[1] - lw / 2, pt[0] + lw / 2, pt[1] + lw / 2), fill=cream)

    # 하우스 안의 호박빛 초승달
    S = layer.size[0]
    cres = Image.new("L", layer.size, 0)
    cd = ImageDraw.Draw(cres)
    cx, cy = P(256, 298)
    r = 60 * sc
    cd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=255)
    ox, oy = P(288, 278)
    r2 = 52 * sc
    cd.ellipse((ox - r2, oy - r2, ox + r2, oy + r2), fill=0)

    amber_layer = Image.new("RGBA", layer.size, (AMBER_SOFT[0], AMBER_SOFT[1], AMBER_SOFT[2], 255))
    layer.paste(amber_layer, (0, 0), cres)


def render_icon_master():
    S = 1024
    bg = vgrad(S, S, (25, 34, 60), (16, 23, 42), (9, 13, 24))
    add_glow(bg, S * 0.50, S * 0.98, S * 0.80, S * 0.46, AMBER, 0.52)
    add_glow(bg, S * 0.16, S * 0.02, S * 0.55, S * 0.45, (92, 125, 181), 0.30)
    bg = add_stars(bg, 26, seed=7, max_y_ratio=0.66).convert("RGB")

    mark = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw_mark(mark, 0, 0, S)
    bg = Image.alpha_composite(bg.convert("RGBA"), mark).convert("RGB")

    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, S - 1, S - 1), radius=int(S * 0.235), fill=255)
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)
    return out


def render_banner_master():
    W, H = 640, 360
    bg = vgrad(W, H, (9, 12, 20), (16, 22, 40), (19, 24, 41))
    add_glow(bg, W * 0.50, H * 1.02, W * 0.74, H * 0.52, AMBER, 0.48)
    add_glow(bg, W * 0.12, H * -0.10, W * 0.52, H * 0.62, (92, 125, 181), 0.30)
    bg = add_stars(bg, 30, seed=11, max_y_ratio=0.8).convert("RGB")

    mark_size = 146
    mark_x, mark_y = 44, (H - mark_size) // 2 - 2
    # 마크 뒤의 옅은 후광 원
    add_glow(bg, mark_x + mark_size * 0.5, mark_y + mark_size * 0.58, mark_size * 0.62, mark_size * 0.62, AMBER, 0.18)
    mark = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw_mark(mark, mark_x, mark_y, mark_size)
    bg = Image.alpha_composite(bg.convert("RGBA"), mark).convert("RGB")

    d = ImageDraw.Draw(bg)
    title_font = ImageFont.truetype(FONT_SERIF, 48)
    sub_font = ImageFont.truetype(FONT_SANS, 16)
    small_font = ImageFont.truetype(FONT_SANS, 11)

    tx = mark_x + mark_size + 26
    d.text((tx, 104), "우리집 홈", font=title_font, fill=CREAM)
    # 호박빛 짧은 밑줄
    d.rounded_rectangle((tx + 2, 178, tx + 52, 181), radius=2, fill=AMBER_SOFT)
    d.text((tx + 2, 194), "우리의 저녁, 우리의 작은 집", font=sub_font, fill=(201, 184, 166))
    d.text((tx + 2, 250), "OUR HOME  ·  TV LAUNCHER", font=small_font, fill=(110, 120, 144))

    # 가장자리 은은한 비네트 느낌의 얇은 선
    d.rounded_rectangle((0, 0, W - 1, H - 1), radius=0, outline=(255, 255, 255, 18), width=2)
    return bg


def main():
    # 1) 런처 아이콘
    icon_master = render_icon_master()
    icon_sizes = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, px in icon_sizes.items():
        out_dir = os.path.join(RES, folder)
        os.makedirs(out_dir, exist_ok=True)
        path = os.path.join(out_dir, "ic_launcher.png")
        icon_master.resize((px, px), Image.LANCZOS).save(path, "PNG", optimize=True)
        print("icon   ", path, (px, px))

    # 2) TV 배너 (320×180)
    banner = render_banner_master().resize((320, 180), Image.LANCZOS)
    banner_dir = os.path.join(RES, "drawable-xhdpi")
    os.makedirs(banner_dir, exist_ok=True)
    banner_path = os.path.join(banner_dir, "banner.png")
    banner.save(banner_path, "PNG", optimize=True)
    print("banner ", banner_path, banner.size)


if __name__ == "__main__":
    main()
