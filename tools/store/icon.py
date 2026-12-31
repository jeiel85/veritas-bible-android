"""art/icon-1024.png 하나로 앱·스토어·랜딩 페이지 아이콘을 모두 만든다.

사용: python tools/store/icon.py [미리보기.png]

그림은 한 가지 바탕색 위에 창 하나가 있는 정사각형이다. 적응형 아이콘은 108dp 가운데 66dp 원만 보이는 것이
보장되므로 창을 감싸는 원을 그 안에 맞추고, 둘레는 바탕색으로 채운다.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage as nd

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
GROUND = (0x15, 0x1E, 0x56)
SAFE = 0.284  # 창을 감싸는 원의 반지름(108dp 기준 비율). 약속된 원은 33/108 = .3056
SINK = 0.018  # 뾰족한 끝이 가벼워 보이므로 살짝 내려 앉힌다
SINK = 0.018  # 뾰족한 끝이 가벼워 보이므로 살짝 내려 앉힌다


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
    # 아래 두 모서리와 뾰족한 끝을 지나는 원
    half, tall = (r - l) / 2, b - t
    radius = (half * half + tall * tall) / (2 * tall)
    middle = b - tall + radius
    scale = size * reach / radius
    new = max(1, round(im.width * scale))
    small = im.resize((new, new), Image.LANCZOS)
    fade = Image.new("L", (new, new), 0)
    edge = round(new * .03)
    ImageDraw.Draw(fade).rectangle((edge, edge, new - edge, new - edge), fill=255)
    fade = fade.filter(ImageFilter.GaussianBlur(new * .015))
    out = Image.new("RGB", (size, size), GROUND)
    out.paste(small, (round(size / 2 - cx * scale), round(size * (.5 + SINK) - middle * scale)), fade)
    return out, scale, (cx, middle)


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

    # 테마 아이콘: 유리의 밝기를 불투명도로 옮긴다. 납선은 비어 조각이 드러난다.
    g = np.asarray(layer.convert("L"), np.float32)
    yy, xx = np.mgrid[0:432, 0:432]
    l, t, r, b = [(v - m) * scale + 216 + d for v, m, d in zip(box, middle * 2, (0, 432 * SINK) * 2)]
    inside = (xx >= l) & (xx <= r) & (yy >= t) & (yy <= b)
    base = np.sqrt(((np.asarray(layer, np.float32) - np.array(GROUND)) ** 2).sum(axis=2))
    arch = nd.gaussian_filter(nd.binary_fill_holes(inside & (base > 95)).astype(np.float32), .8)  # 창틀 바깥의 빛무리는 뺀다
    alpha = np.clip((g - 22) / 125, 0, 1) ** .7 * 255 * arch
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
        themed = rounded(Image.new("RGB", (288, 288), (52, 66, 90)), 144)
        themed.paste(Image.new("RGB", (288, 288), (206, 222, 250)), (0, 0), m.getchannel("A"))
        sheet.paste(themed.convert("RGB"), (16 + 912, 16), themed.getchannel("A"))
        for i, px in enumerate((48, 36)):
            s = rounded(mid, 144).resize((px, px), Image.LANCZOS)
            sheet.paste(s, (1180, 40 + i * 70), s)
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
