"""예배당 돌벽 질감(이어 붙는 512px 타일)을 만든다. python tools/windows/stone.py"""
import os
import numpy as np
from PIL import Image
from scipy import ndimage as nd
N = 512
r = np.random.default_rng(66)
def octave(s):
    return nd.gaussian_filter(r.standard_normal((N, N)), s, mode="wrap")
h = sum(w * (o - o.mean()) / o.std() for w, o in ((1.0, octave(46)), (.8, octave(18)), (.55, octave(6)), (.38, octave(2)), (.30, octave(.8))))
pits = octave(1.6); h -= 2.6 * np.clip((pits / pits.std()) - 2.5, 0, 1)
h /= h.std()
sh = np.clip(h + .9 * (nd.shift(h, (1.2, 1.2), mode="wrap") - h) * -1.6, -2.6, 2.6) / 2.6
rgba = np.zeros((N, N, 4), np.uint8); rgba[..., :3] = np.where(sh[..., None] > 0, 255, 0); rgba[..., 3] = (np.abs(sh) * 62).astype(np.uint8)
p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "res", "drawable-nodpi", "stone.webp")
Image.fromarray(rgba).save(p, quality=60, method=6); print(os.path.getsize(p) // 1024, "KB")
