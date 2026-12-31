"""예배당 돌벽 질감(이어 붙는 640px 타일)을 만든다. python tools/windows/stone.py

알파에 음영을 담아 어느 돌색 위에나 얹는다. 큰 얼룩은 되풀이가 눈에 띄므로 아주 약하게만 둔다.
"""
import os

import numpy as np
from PIL import Image
from scipy import ndimage as nd

N = 640
r = np.random.default_rng(66)


def octave(sx, sy=None):
    o = nd.gaussian_filter(r.standard_normal((N, N)), (sy or sx, sx), mode="wrap")
    return (o - o.mean()) / o.std()


# 다듬은 석회암: 잔 알갱이가 주를 이루고, 결은 옆으로 눕고, 정으로 쫀 자국이 드문드문 있다.
h = .34 * octave(60) + .42 * octave(26, 9) + .55 * octave(7, 3) + .62 * octave(2.2) + .60 * octave(.8)
pits = octave(1.5)
h -= 2.2 * np.clip(pits - 2.7, 0, 1)
h /= h.std()
light = nd.shift(h, (1.1, 1.1), mode="wrap") - h
sh = np.clip(.62 * h - 1.15 * light, -2.6, 2.6) / 2.6
rgba = np.zeros((N, N, 4), np.uint8)
rgba[..., :3] = np.where(sh[..., None] > 0, 255, 0)
rgba[..., 3] = (np.abs(sh) * 66).astype(np.uint8)
p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "res", "drawable-nodpi", "stone.webp")
Image.fromarray(rgba).save(p, quality=40, alpha_quality=40, method=6)
print(os.path.getsize(p) // 1024, "KB")
