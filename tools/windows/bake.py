"""책 창 그림을 앱 자료로 굽는다.

    python tools/windows/bake.py <그림 폴더> [책 번호 ...]

그림의 납선(어두운 선)으로 유리 조각을 가르고, 조각을 책의 장 수만큼 이웃끼리 묶는다.
큰 조각을 나눠야 하면 나눈 자리에 납선을 새로 긋는다. 나오는 것:
  assets/windows/NN.webp     창 그림(800x1200)
  assets/windows/NN.png      장 번호 지도(200x300, 회색값 = 장 번호)
  assets/windows/windows.json 책마다 빛 색 셋과 장마다 글자 자리·둘레
"""
import json, os, sys
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage as nd

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets")
OUT = os.path.join(ROOT, "windows")
W, H = 800, 1200
MW, MH = 400, 600


def cells_of(img):
    """납선으로 갈라진 유리 조각 번호(1..)."""
    a = np.asarray(img.resize((MW, MH), Image.LANCZOS)).astype(np.float32) / 255
    v = a.max(2)
    local = nd.uniform_filter(v, 41)
    # 둘레보다 뚜렷이 어두운 가는 선(밝은 유리 사이의 납선)도 잡는다.
    line = nd.grey_closing(v, size=(9, 9)) - v
    glass = (v > np.minimum(0.24, local * 0.52)) & (line < 0.17)
    lab, n = nd.label(glass)
    size = nd.sum(glass, lab, np.arange(n + 1))
    small = size < 70
    small[0] = True
    lab[small[lab]] = 0
    idx = nd.distance_transform_edt(lab == 0, return_distances=False, return_indices=True)
    lab = lab[idx[0], idx[1]]
    _, lab = np.unique(lab, return_inverse=True)
    return lab.reshape(MH, MW)


def split_big(lab, limit, rng):
    """limit 넓이보다 큰 조각을 k-평균으로 나눈다."""
    out = lab.copy()
    nxt = lab.max() + 1
    ys, xs = np.mgrid[0:MH, 0:MW]
    sizes = np.bincount(lab.ravel())
    for c in np.nonzero(sizes > limit * 1.35)[0]:
        m = lab == c
        p = np.stack([ys[m], xs[m]], 1).astype(np.float32)
        k = int(np.ceil(len(p) / limit))
        cen = p[rng.choice(len(p), k, replace=False)]
        for _ in range(12):
            d = ((p[:, None] - cen[None]) ** 2).sum(2)
            a = d.argmin(1)
            for i in range(k):
                if (a == i).any():
                    cen[i] = p[a == i].mean(0)
        ids = np.concatenate([[c], np.arange(nxt, nxt + k - 1)])
        nxt += k - 1
        out[m] = ids[a]
    return out


def group(lab, n):
    """조각을 위에서 아래, 왼쪽에서 오른쪽 차례로 n묶음으로."""
    ids = np.unique(lab)
    area = nd.sum(np.ones_like(lab), lab, ids)
    cy, cx = np.array(nd.center_of_mass(np.ones_like(lab), lab, ids)).T
    rows = max(1, int(round(np.sqrt(n * MH / MW * 0.8))))
    per = [n // rows + (1 if i < n % rows else 0) for i in range(rows)]
    order = np.argsort(cy)
    res = np.zeros(lab.max() + 1, np.int32)
    ch = 1
    pos = 0
    left = area.sum()
    for r, k in enumerate(per):
        need = left * k / sum(per[r:])
        row, got = [], 0
        remain = sum(per[r + 1:])
        while pos < len(order) and (len(row) < k or got + area[order[pos]] / 2 < need) and len(order) - pos > remain:
            row.append(order[pos]); got += area[order[pos]]; pos += 1
        if r == len(per) - 1:
            row += list(order[pos:]); pos = len(order); got = area[row].sum()
        left -= got
        row.sort(key=lambda i: cx[i])
        p = 0
        rest = got
        for j in range(k):
            want = rest / (k - j)
            take, g = [], 0
            while p < len(row) and (not take or g + area[row[p]] / 2 < want) and len(row) - p > k - j - 1:
                take.append(row[p]); g += area[row[p]]; p += 1
            if j == k - 1:
                take += row[p:]; p = len(row)
            rest -= g
            for i in take:
                res[ids[i]] = ch
            ch += 1
    return res[lab]


def lead(img, before, after):
    """새로 나눈 자리에 납선을 긋는다."""
    def edges(l):
        e = np.zeros(l.shape, bool)
        e[:, 1:] |= l[:, 1:] != l[:, :-1]
        e[1:] |= l[1:] != l[:-1]
        return e
    new = edges(after) & ~nd.binary_dilation(edges(before), iterations=3)
    if not new.any():
        return img
    m = Image.fromarray((new * 255).astype(np.uint8)).resize((W, H), Image.BICUBIC)
    m = np.asarray(m.filter(ImageFilter.GaussianBlur(1.6))).astype(np.float32) / 255
    k = np.clip(m * 4.2, 0, 1)[..., None]
    a = np.asarray(img).astype(np.float32)
    return Image.fromarray((a * (1 - k) + np.array([16, 15, 18]) * k).astype(np.uint8))


def lights(img):
    """빛 색 셋: 벽에 떨어질 색, 깊은 색, 도드라지는 색."""
    a = np.asarray(img.resize((80, 120), Image.BOX)).reshape(-1, 3).astype(np.float32) / 255
    mx, mn = a.max(1), a.min(1)
    sat = (mx - mn) / np.maximum(mx, 1e-3)
    def pick(w):
        c = (a * w[:, None]).sum(0) / w.sum()
        return "#%02X%02X%02X" % tuple(int(round(x * 255)) for x in c)
    glow = pick(mx ** 4 + 1e-6)
    deep = pick(sat * (mx < 0.62) * (mx > 0.15) + 1e-6)
    hue_w = sat ** 3 * mx ** 2
    top = hue_w >= np.quantile(hue_w, 0.965)
    accent = pick(top * hue_w + 1e-9)
    return [glow, deep, accent]


def bake(src, book, n):
    img = Image.open(src).convert("RGB")
    w, h = img.size
    img = img.crop((int(w * .012), int(h * .012), int(w * .988), int(h * .988))).resize((W, H), Image.LANCZOS)
    rng = np.random.default_rng(book)
    base = cells_of(img)
    lab = split_big(base, MW * MH / n * 0.95, rng) if n > 1 else base
    tries = 0
    while len(np.unique(lab)) < n:
        tries += 1
        lab = split_big(base, MW * MH / n * (0.95 - 0.12 * tries), rng)
    img = lead(img, base, lab)
    ch = group(lab, n)
    assert sorted(np.unique(ch)) == list(range(1, n + 1)), (book, n, len(np.unique(ch)))
    img.save(os.path.join(OUT, "%02d.webp" % book), quality=76, method=6)
    small = ch[1::2, 1::2]
    missing = set(range(1, n + 1)) - set(np.unique(small))
    assert not missing, (book, missing)
    Image.fromarray(small.astype(np.uint8)).save(os.path.join(OUT, "%02d.png" % book), optimize=True)
    spots = []
    for c in range(1, n + 1):
        m = np.pad(ch == c, 1)
        d = nd.distance_transform_edt(m)
        y, x = np.unravel_index(d.argmax(), d.shape)
        ys, xs = np.nonzero(ch == c)
        spots.append([round(v, 3) for v in ((x - .5) / MW, (y - .5) / MH, d.max() / MW,
                      xs.min() / MW, ys.min() / MH, (xs.max() + 1) / MW, (ys.max() + 1) / MH)])
    return {"light": lights(img), "panes": spots}


if __name__ == "__main__":
    src = sys.argv[1]
    only = [int(x) for x in sys.argv[2:]]
    os.makedirs(OUT, exist_ok=True)
    books = {b["id"]: b["chapters"] for b in json.load(open(os.path.join(ROOT, "bible.json"), encoding="utf8"))["books"]}
    path = os.path.join(OUT, "windows.json")
    data = json.load(open(path)) if os.path.exists(path) else {}
    for b, n in books.items():
        f = os.path.join(src, "%02d.png" % b)
        if (only and b not in only) or not os.path.exists(f):
            continue
        data[str(b)] = bake(f, b, n)
        print(b, n, data[str(b)]["light"], os.path.getsize(os.path.join(OUT, "%02d.webp" % b)) // 1024, "KB")
    json.dump(dict(sorted(data.items(), key=lambda t: int(t[0]))), open(path, "w"), separators=(",", ":"))
