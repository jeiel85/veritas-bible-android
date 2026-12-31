"""art/icon-1024.png 하나로 앱·스토어·랜딩 페이지 아이콘을 모두 만든다.

사용: python tools/store/icon.py [미리보기.png]

그림은 한 가지 바탕색 위에 창 하나가 있는 정사각형이다. 적응형 아이콘은 108dp 가운데 66dp 원만 보이는 것이
보장되므로 창을 감싸는 원을 그 안에 맞추고, 둘레는 바탕색으로 채운다.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
GROUND = (0x2C, 0x4A, 0x38)  # 짙은 풀빛
CROSS = (.498, .316)  # 창 안에서 십자 살이 만나는 자리
SAFE = 0.296  # 창을 감싸는 원의 반지름(108dp 기준 비율). 약속된 원은 33/108 = .3056


def flat(im):
    """가장자리 바탕을 정확히 [GROUND] 로 맞추고, 창과 그 둘레의 빛만 남긴다."""
    a = np.asarray(im, np.float32)
    edge = np.concatenate([a[:14].reshape(-1, 3), a[-14:].reshape(-1, 3), a[:, :14].reshape(-1, 3), a[:, -14:].reshape(-1, 3)])
    return np.clip(a + (np.array(GROUND) - np.median(edge, axis=0)) * 1.0, 0, 255), np.median(edge, axis=0)


def subject(a, ground):
    """창틀의 상자(왼쪽, 위, 오른쪽, 아래)."""
    far = np.sqrt(((a - ground) ** 2).sum(axis=2)) > 95
    m = np.asarray(Image.fromarray((far * 255).astype(np.uint8)).filter(ImageFilter.MedianFilter(9))) > 0
    ys, xs = np.nonzero(m)
    return np.percentile(xs, .3), np.percentile(ys, .1), np.percentile(xs, 99.7), np.percentile(ys, 99.9)


def place(im, box, size, reach):
    """창을 감싸는 원의 반지름이 [size]*[reach] 가 되게 놓는다."""
    l, t, r, b = box
    cx, cy = (l + r) / 2, (t + b) / 2
    # 네 모서리를 지나는 원
    radius = np.hypot(r - l, b - t) / 2
    scale = size * reach / radius
    new = max(1, round(im.width * scale))
    small = im.resize((new, new), Image.LANCZOS)
    fade = Image.new("L", (new, new), 0)
    edge = round(new * .03)
    ImageDraw.Draw(fade).rectangle((edge, edge, new - edge, new - edge), fill=255)
    fade = fade.filter(ImageFilter.GaussianBlur(new * .015))
    out = Image.new("RGB", (size, size), GROUND)
    out.paste(small, (round(size / 2 - cx * scale), round(size / 2 - cy * scale)), fade)
    return out, scale, (cx, cy)


def rounded(im, radius):
    big = Image.new("L", (im.width * 4, im.height * 4), 0)
    ImageDraw.Draw(big).rounded_rectangle((0, 0, big.width - 1, big.height - 1), radius=radius * 4, fill=255)
    out = im.convert("RGBA")
    out.putalpha(big.resize(im.size, Image.LANCZOS))
    return out


def main():
    src = Image.open(ROOT / "art/icon-1024.png").convert("RGB").resize((1024, 1024), Image.LANCZOS)
    a, ground = flat(src)
    box = subject(np.asarray(src, np.float32), ground)
    im = Image.fromarray(a.astype(np.uint8))
    layer, scale, middle = place(im, box, 432, SAFE)
    layer.save(RES / "drawable-nodpi/ic_launcher_art.webp", quality=92, method=6)

    # 테마 아이콘: 틀과 창살만 남긴다. 십자 모양 살이 또렷하다.
    yy, xx = np.mgrid[0:432, 0:432].astype(np.float32)
    l, t, r, b = [(v - m) * scale + 216 for v, m in zip(box, middle * 2)]
    bar = (r - l) * .092
    # 세로 살의 가운데와 가로 살의 높이는 그림에서 잰 비율이다.
    cx, cy = l + (r - l) * CROSS[0], t + (b - t) * CROSS[1]

    def slab(x0, y0, x1, y1):
        return np.clip(np.minimum(np.minimum(xx - x0, x1 - xx), np.minimum(yy - y0, y1 - yy)) + .5, 0, 1)
    whole, hole = slab(l, t, r, b), slab(l + bar, t + bar, r - bar, b - bar)
    alpha = np.maximum(whole - hole, np.maximum(slab(cx - bar / 2, t, cx + bar / 2, b), slab(l, cy - bar / 2, r, cy + bar / 2)) * whole)
    alpha = np.maximum(alpha, hole * .16) * 255
    mono = np.full((432, 432, 4), 255, np.uint8)
    mono[..., 3] = alpha.astype(np.uint8)
    Image.fromarray(mono).save(RES / "drawable-nodpi/ic_launcher_art_mono.webp", quality=90, method=6)

    legacy, _, _ = place(im, box, 1024, .425)
    for name, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
        s = legacy.resize((px, px), Image.LANCZOS)
        rounded(s, px * .22).save(RES / f"mipmap-{name}/ic_launcher.webp", quality=92, method=6)
        rounded(s, px / 2).save(RES / f"mipmap-{name}/ic_launcher_round.webp", quality=92, method=6)
    store = legacy.resize((512, 512), Image.LANCZOS)
    for p in ("art/icon-512.png", "play_store/assets/play_store_icon_512.png", "docs/assets/veritas-icon.png"):
        store.save(ROOT / p, optimize=True)

    if len(sys.argv) > 1:
        mid = layer.crop((72, 72, 360, 360))
        sheet = Image.new("RGB", (1240, 320), (236, 236, 236))
        for i, tile in enumerate((rounded(mid, 144), rounded(mid, 66), rounded(store.resize((288, 288)), 62))):
            sheet.paste(tile, (16 + i * 304, 16), tile)
        m = Image.fromarray(mono).crop((72, 72, 360, 360))
        themed = rounded(Image.new("RGB", (288, 288), (58, 74, 62)), 144)
        themed.paste(Image.new("RGB", (288, 288), (214, 232, 214)), (0, 0), m.getchannel("A"))
        sheet.paste(themed.convert("RGB"), (16 + 912, 16), themed.getchannel("A"))
        for i, px in enumerate((48, 36)):
            s = rounded(mid, 144).resize((px, px), Image.LANCZOS)
            sheet.paste(s, (1180, 40 + i * 70), s)
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
