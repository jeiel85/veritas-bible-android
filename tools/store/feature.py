"""피처 그래픽(1024x500)을 앱의 창 그림과 돌벽으로 짠다.

사용: python tools/store/feature.py 나올파일.png
      python tools/store/feature.py 나올파일.webp hall   (소개 페이지 머리 그림: 글자 없이 2048x1000)
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
WINDOWS = ROOT / "app/src/main/assets/windows"
S = 2  # 두 배로 그려 줄인다
W, H = 1024 * S, 500 * S


def lancet(w, h, k=0.84):
    """뾰족한 아치 모양 마스크."""
    m = Image.new("L", (w * 2, h * 2), 0)
    d = ImageDraw.Draw(m)
    W2, H2 = w * 2, h * 2
    r = W2 * k
    rise = math.sqrt(r * r - (r - W2 / 2) ** 2)
    pts = [(0, H2), (0, rise)]
    end = math.atan2(rise, r - W2 / 2)
    for i in range(61):
        a = end * i / 60
        pts.append((r - r * math.cos(a), rise - r * math.sin(a)))
    for i in range(60, -1, -1):
        a = end * i / 60
        pts.append((W2 - r + r * math.cos(a), rise - r * math.sin(a)))
    pts += [(W2, rise), (W2, H2)]
    d.polygon(pts, fill=255)
    return m.resize((w, h), Image.LANCZOS)


def wall():
    stone = Image.open(ROOT / "app/src/main/res/drawable-nodpi/stone.webp").convert("RGBA")
    base = Image.new("RGB", (W, H), (11, 14, 25))
    tile = Image.new("RGBA", (W, H))
    for y in range(0, H, stone.height):
        for x in range(0, W, stone.width):
            tile.paste(stone, (x, y))
    a = tile.getchannel("A").point(lambda v: int(v * 0.42))
    base.paste(tile.convert("RGB"), (0, 0), a)
    return base


def glow_add(img, light, strength=1.0):
    a = np.asarray(img, np.float32)
    b = np.asarray(light, np.float32) * strength
    return Image.fromarray(np.clip(255 - (255 - a) * (1 - b / 255), 0, 255).astype(np.uint8))


def main(out, hall=False):
    img = wall()
    sill = int(H * 0.80)
    plan = [  # 책, 가운데 x, 너비, 높이
        (2, 0.055, 0.105, 0.50), (19, 0.170, 0.112, 0.56), (40, 0.296, 0.122, 0.62),
        (43, 0.500, 0.232, 0.74),
        (45, 0.704, 0.122, 0.62), (27, 0.830, 0.112, 0.56), (66, 0.945, 0.105, 0.50),
    ]
    light = Image.new("RGB", (W, H))
    panes = []
    for book, cx, w, h in plan:
        w, h = int(W * w), int(H * h)
        x, y = int(W * cx - w / 2), sill - h
        g = Image.open(WINDOWS / f"{book:02d}.webp").convert("RGB")
        scale = max(w / g.width, h / g.height)
        g = g.resize((math.ceil(g.width * scale), math.ceil(g.height * scale)), Image.LANCZOS)
        ox, oy = (g.width - w) // 2, (g.height - h) // 2
        g = g.crop((ox, oy, ox + w, oy + h))
        m = lancet(w, h)
        panes.append((x, y, w, h, g, m))
        light.paste(g, (x, y), m)
        # 바닥에 떨어진 빛: 아래위를 뒤집어 납작하게, 가운데에서 멀어지게 기울인다
        drop = g.transpose(Image.FLIP_TOP_BOTTOM).resize((w, int(H * 0.30)), Image.LANCZOS)
        dm = Image.linear_gradient("L").transpose(Image.FLIP_TOP_BOTTOM).resize(drop.size)
        lean = (cx - 0.5) * 0.9
        size = (w + int(abs(lean) * drop.height) + 2, drop.height)
        shift = lean * drop.height
        coef = (1, -lean, 0 if lean >= 0 else shift, 0, 1, 0)
        d2 = drop.transform(size, Image.AFFINE, coef, Image.BICUBIC)
        m2 = dm.transform(size, Image.AFFINE, coef, Image.BICUBIC)
        layer = Image.new("RGB", (W, H))
        layer.paste(d2, (x + (0 if lean >= 0 else int(shift)), sill + int(5 * S)), m2)
        img = glow_add(img, layer.filter(ImageFilter.GaussianBlur(9 * S)), 0.62)
    img = glow_add(img, light.filter(ImageFilter.GaussianBlur(46 * S)), 0.50)
    img = glow_add(img, light.filter(ImageFilter.GaussianBlur(14 * S)), 0.32)
    for x, y, w, h, g, m in panes:
        e = 6 * S
        frame = lancet(w + e * 2, h + e)
        shade = Image.linear_gradient("L").rotate(90).resize(frame.size)
        rim = Image.merge("RGB", [shade.point(lambda v, c=c: int(c * (0.55 + v / 255 * 0.8))) for c in (40, 47, 72)])
        img.paste(rim, (x - e, y - e), frame)
        img.paste((4, 5, 9), (x - S, y - S), lancet(w + 2 * S, h + S))
        img.paste(g, (x, y), m)
    # 가장자리로 갈수록 어두운 방
    yy, xx = np.mgrid[0:H, 0:W]
    v = 1 - 0.55 * np.clip((((xx - W / 2) / (W * 0.62)) ** 2 + ((yy - H * 0.5) / (H * 0.80)) ** 2) - 0.35, 0, 1)
    img = Image.fromarray((np.asarray(img, np.float32) * v[..., None]).clip(0, 255).astype(np.uint8))
    if hall:
        img.save(out, quality=80, method=6)
        return
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(str(ROOT / "app/src/main/res/font/scripture_bold.ttf"), 46 * S)
    text = "Veritas Bible"
    d.text((W / 2, H * 0.905), text, font=font, fill=(243, 238, 226), anchor="mm")
    img.resize((1024, 500), Image.LANCZOS).save(out)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:] == ["hall"])
