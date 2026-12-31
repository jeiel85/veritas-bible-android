"""예배당의 벽·나무·십자가 그림을 앱 자료로 굽는다.

    python tools/windows/room.py <그림 폴더>

  plaster.png  흰 회벽    → drawable-nodpi/plaster.webp  이어 붙는 512px 타일. 알파에 음영만 담아 어느 벽색 위에나 얹는다.
  oak.png      참나무 판  → drawable-nodpi/oak.webp      창틀과 번호판의 결
  first.png    첫 화면    → drawable-nodpi/cross.webp    낮 벽(#EAE6DF)에 맞춰 밝히고, 아래와 옆이 벽으로 스러진다
"""
import os, sys
import numpy as np
from PIL import Image
from scipy import ndimage as nd

SRC = sys.argv[1]
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "res", "drawable-nodpi")
WALL = np.array([0xEA, 0xE6, 0xDF], np.float32)


def load(name):
    return np.asarray(Image.open(os.path.join(SRC, name)).convert("RGB")).astype(np.float32)


def save(a, name, **kw):
    path = os.path.join(RES, name)
    Image.fromarray(a.clip(0, 255).astype(np.uint8)).save(path, method=6, **kw)
    print(name, a.shape, os.path.getsize(path) // 1024, "KB")


def plaster():
    g = load("plaster.png").mean(2)
    n = 512
    g = np.asarray(Image.fromarray(g).resize((640, 640), Image.LANCZOS))
    g = g - nd.gaussian_filter(g, 60, mode="reflect")
    # 양 끝 128px 을 겹쳐 이어 붙는 타일로 만든다.
    m = 640 - n
    k = np.linspace(0, 1, m)
    g[:, :m] = g[:, :m] * k + g[:, n:] * (1 - k); g = g[:, :n]
    g[:m] = g[:m] * k[:, None] + g[n:] * (1 - k[:, None]); g = g[:n]
    h = nd.gaussian_filter(np.random.default_rng(66).standard_normal((n, n)), 34, mode="wrap")
    g = g / g.std() + .22 * h / h.std()
    sh = np.clip(g, -2.8, 2.8) / 2.8
    out = np.zeros((n, n, 4))
    out[..., :3] = np.where(sh[..., None] > 0, 255, np.array([70, 54, 36]))
    out[..., 3] = np.abs(sh) * 20
    save(out, "plaster.webp", quality=45, alpha_quality=55)


def oak():
    a = load("oak.png")
    a = np.asarray(Image.fromarray(a.astype(np.uint8)).resize((768, 512), Image.LANCZOS)).astype(np.float32)
    a -= nd.gaussian_filter(a, (70, 70, 0)) - a.mean((0, 1))
    # 창밖이 밝아 틀은 조금 가라앉아 보인다.
    save((a - a.mean((0, 1))) * 1.35 + np.array([193, 152, 104]), "oak.webp", quality=72)


def cross():
    a = load("first.png")[:1090]
    # 십자가와 볕은 두고 벽만 흰 벽으로: 벽의 누런 기를 빼고 볕 들지 않은 자리가 WALL 이 되게 한다.
    shade = np.median(a[430:760, 800:960].mean(2))
    lum = nd.gaussian_filter(a.mean(2), .8)[..., None] / shade
    warm = (a[..., :1] - a[..., 2:3]) / np.maximum(a.max(2, keepdims=True), 1)
    wood = np.clip((nd.gaussian_filter(warm, (1.2, 1.2, 0)) - .22) / .10, 0, 1)
    wood[:134] = wood[820:] = wood[:, :306] = wood[:, 712:] = 0  # 십자가 바깥의 그늘을 나무로 잘못 보지 않게
    lit = 1 - np.exp(-np.clip(lum - 1.02, 0, None) / .20)
    wall = np.where(lum > 1.02, WALL + (np.array([255, 252, 243]) - WALL) * lit, WALL * (1 - (1.02 - lum).clip(0, None) * .62))
    out = wall * (1 - wood) + np.clip(a * np.array([1.05, 1.03, 1.00]), 0, 255) * wood
    h, w = out.shape[:2]
    y = np.linspace(0, 1, h)[:, None]
    x = np.abs(np.linspace(-1, 1, w))[None]
    fade = np.clip((1 - y) / .20, 0, 1) * np.clip((1 - x) / .10, 0, 1)
    fade = fade * fade * (3 - 2 * fade)
    save(np.concatenate([out, fade[..., None] * 255], 2), "cross.webp", quality=84, alpha_quality=90)


plaster(); oak(); cross()
