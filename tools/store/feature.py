"""피처 그래픽(1024x500)을 앱의 창밖 풍경과 흰 벽, 참나무 틀로 짠다.

사용: python tools/store/feature.py 나올파일.png
      python tools/store/feature.py 나올파일.webp hall   (소개 페이지 머리 그림: 글자 없이 2048x1000)
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
WINDOWS = ROOT / "app/src/main/assets/windows"
RES = ROOT / "app/src/main/res"
S = 2  # 두 배로 그려 줄인다
W, H = 1024 * S, 500 * S
WALL = np.array([0xEA, 0xE6, 0xDF], np.float32)  # Chapel.kt 의 낮 벽
SUN = np.array([0xFF, 0xFB, 0xEE], np.float32)
OAK = Image.open(RES / "drawable-nodpi/oak.webp").convert("RGB")


AIM = {1: .35, 44: .80}  # 볼거리가 한쪽에 있는 풍경은 그쪽을 담는다(가로 0~1)


def tiled(im, w, h):
    out = Image.new(im.mode, (w, h))
    for y in range(0, h, im.height):
        for x in range(0, w, im.width):
            out.paste(im, (x, y))
    return out


def timber(w, h):
    """참나무 한 토막. 길쭉한 쪽으로 결이 눕고, 빛은 왼쪽 위에서 든다."""
    upright = h > w
    im = tiled(OAK.rotate(90, expand=True) if upright else OAK, w, h)
    d = ImageDraw.Draw(im, "RGBA")
    e = max(1, min(w, h) // 8)
    if upright:
        d.rectangle((0, 0, e - 1, h), fill=(255, 255, 255, 110)); d.rectangle((w - e, 0, w, h), fill=(30, 18, 6, 80))
    else:
        d.rectangle((0, 0, w, e - 1), fill=(255, 255, 255, 110)); d.rectangle((0, h - e, w, h), fill=(30, 18, 6, 80))
    return im


def window(book, w, h, cols, rows, frame, bar):
    """틀까지 포함한 [w]x[h] 창."""
    im = Image.new("RGB", (w, h))
    gw, gh = w - frame * 2, h - frame * 2
    g = Image.open(WINDOWS / f"{book:02d}.webp").convert("RGB")
    k = max(gw / g.width, gh / g.height)
    g = g.resize((math.ceil(g.width * k), math.ceil(g.height * k)), Image.LANCZOS)
    ox, oy = int((g.width - gw) * AIM.get(book, .5)), (g.height - gh) // 2
    im.paste(g.crop((ox, oy, ox + gw, oy + gh)), (frame, frame))
    d = ImageDraw.Draw(im, "RGBA")
    xs = [frame + round(gw * c / cols) - bar // 2 for c in range(1, cols)]
    ys = [frame + round(gh * r / rows) - bar // 2 for r in range(1, rows)]
    for x in xs:
        d.rectangle((x + bar, frame, x + bar + bar // 2, h - frame), fill=(0, 0, 0, 50))
    for y in ys:
        d.rectangle((frame, y + bar, w - frame, y + bar + bar // 2), fill=(0, 0, 0, 50))
    for x in xs:
        im.paste(timber(bar, gh), (x, frame))
    for y in ys:
        im.paste(timber(gw, bar), (frame, y))
    d = ImageDraw.Draw(im, "RGBA")
    d.rectangle((frame, frame, w - frame, frame + frame // 7), fill=(0, 0, 0, 90)); d.rectangle((frame, frame, frame + frame // 7, h - frame), fill=(0, 0, 0, 90))
    im.paste(timber(w - frame * 2, frame), (frame, 0)); im.paste(timber(w - frame * 2, frame), (frame, h - frame))
    im.paste(timber(frame, h), (0, 0)); im.paste(timber(frame, h), (w - frame, 0))
    return im


def main(out, hall=False):
    foot = int(H * (.86 if hall else .765))
    # 같은 크기의 창을 고르게 놓는다. 가운데가 솟으면 제단 그림처럼 보인다.
    books = (1, 19, 43, 40, 8) if not hall else (1, 8, 19, 43, 40, 44)
    wide = .152 if not hall else .134
    gap = (1 - wide * len(books)) / (len(books) + 1)
    plan = [(b, gap * (i + 1) + wide * (i + .5), wide, .655 if not hall else .74, 3, 5) for i, b in enumerate(books)]
    boxes = [(int(W * cx - W * w / 2), foot - int(H * h), int(W * w), int(H * h), b, c, r) for b, cx, w, h, c, r in plan]
    # 벽: 회벽 결 위로 볕이 비스듬히 지나간다
    plaster = np.asarray(tiled(Image.open(RES / "drawable-nodpi/plaster.webp").convert("RGBA"), W, H)).astype(np.float32)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    shade = 1 - .10 * np.clip(xx / W * .7 + yy / H * .5 - .2, 0, 1)
    wall = WALL[None, None] * shade[..., None]
    beam = Image.new("L", (W, H))
    d = ImageDraw.Draw(beam)
    for x, y, w, h, *_ in boxes:
        lean = .55
        for c in range(3):
            for r in range(3):
                px, pw = x + w * (c / 3 + .02), w * (1 / 3 - .04)
                y0, y1 = foot + (H * .42) * (r / 3 + .02), foot + (H * .42) * ((r + 1) / 3 - .02)
                d.polygon([(px + (y0 - foot) * lean, y0), (px + pw + (y0 - foot) * lean, y0), (px + pw + (y1 - foot) * lean, y1), (px + (y1 - foot) * lean, y1)], fill=235)
    beam = np.asarray(beam.filter(ImageFilter.GaussianBlur(3.2 * S))).astype(np.float32)[..., None] / 255
    beam *= np.clip(1 - (yy[..., None] - foot) / (H * .42), 0, 1) ** .6
    wall = wall * (1 - beam) + SUN * beam
    a = plaster[..., 3:] / 255
    img = Image.fromarray((wall * (1 - a) + plaster[..., :3] * a).clip(0, 255).astype(np.uint8))
    for x, y, w, h, book, c, r in boxes:
        sh = Image.new("L", (W, H))
        ImageDraw.Draw(sh).rectangle((x + 3 * S, y + 5 * S, x + w + 6 * S, y + h + 8 * S), fill=105)
        img.paste((52, 38, 24), (0, 0), sh.filter(ImageFilter.GaussianBlur(7 * S)))
        img.paste(window(book, w, h, c, r, 8 * S, 3 * S), (x, y))
    if hall:
        img.save(out, quality=84, method=6)
        return
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(str(RES / "font/scripture_bold.ttf"), 50 * S)
    d.text((W / 2, H * .885), "Veritas Bible", font=font, fill=(0x1D, 0x1B, 0x18), anchor="mm")
    img.resize((1024, 500), Image.LANCZOS).save(out)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:] == ["hall"])
