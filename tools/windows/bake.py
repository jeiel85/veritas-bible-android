"""책 창 그림을 앱 자료로 굽는다.

    python tools/windows/bake.py <그림 폴더> [책 번호 ...]

그림의 납선(어두운 선)으로 유리 조각을 가르고, 조각을 책의 장 수만큼 이웃끼리 묶는다.
창은 뾰족한 아치라 아치 안에 드는 유리만 장으로 센다(바깥 모서리는 곁의 장에 딸린다).
큰 조각을 나눠야 하면 그림의 명암을 따라 휘게 나누고 그 자리에 납선을 새로 긋는다. 나오는 것:
  assets/windows/NN.webp     창 그림(800x1200)
  assets/windows/NN.png      장 번호 지도(200x300, 회색값 = 장 번호)
  assets/windows/windows.json 책마다 빛 색 셋과 장마다 글자 자리·둘레·유리 색
"""
import json, os, sys
from multiprocessing import Pool
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage as nd

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets")
OUT = os.path.join(ROOT, "windows")
W, H = 800, 1200
MW, MH = 400, 600


def arch(k=0.80, margin=0.047):
    """앱이 그리는 아치(GlassWindow.lancetPath) 안쪽. 회랑·장 고르기 어느 틀에서도 보이는 자리만."""
    ys, xs = np.mgrid[0:MH, 0:MW]
    x = np.abs((xs + .5) / MW - .5)
    y = (ys + .5) / MW
    half = .5 - margin
    r = 2 * half * k
    rise = np.sqrt(r * r - (r - half) ** 2)
    top = margin
    inside = (x + r - half) ** 2 + (np.minimum(y - top - rise, 0)) ** 2 <= r * r
    return inside & (x <= half) & (y >= top) & (y <= MH / MW - margin)


ARCH = arch()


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


def split_big(lab, limit, rng, tone):
    """아치 안 넓이가 limit 보다 큰 조각을 나눈다. 자리와 명암을 함께 보아 나눈 선이 그림의 결을 따라 휜다."""
    out = lab.copy()
    nxt = lab.max() + 1
    ys, xs = np.mgrid[0:MH, 0:MW].astype(np.float32)
    def drift():
        n = nd.gaussian_filter(rng.standard_normal((MH, MW)), 26)
        return (n / n.std() * 7).astype(np.float32)
    feature = np.stack([ys + drift(), xs + drift(), tone[..., 0], tone[..., 1], tone[..., 2]], -1)
    sizes = np.bincount(lab.ravel(), weights=ARCH.ravel())
    for c in np.nonzero(sizes > limit * 1.35)[0]:
        whole = lab == c
        inside = whole & ARCH
        p = feature[inside]
        k = int(np.ceil(len(p) / limit))
        # 서로 멀리 떨어진 자리에서 시작한다.
        cen = [p[rng.integers(len(p))]]
        for _ in range(k - 1):
            d = np.min([((p - q) ** 2).sum(1) for q in cen], axis=0)
            cen.append(p[d.argmax()])
        cen = np.array(cen)
        for _ in range(14):
            a = np.stack([((p - q) ** 2).sum(1) for q in cen], 1).argmin(1)
            for i in range(k):
                if (a == i).any():
                    cen[i] = p[a == i].mean(0)
        # 조각마다 번지게 해 가장 짙은 쪽을 고르면 선이 매끈해진다.
        y0, y1 = np.nonzero(whole.any(1))[0][[0, -1]]; x0, x1 = np.nonzero(whole.any(0))[0][[0, -1]]
        box = (slice(y0, y1 + 1), slice(x0, x1 + 1))
        f, w = feature[box], whole[box]
        a = np.stack([((f - q) ** 2).sum(-1) for q in cen], -1).argmin(-1)
        for sigma in (2.5, 4.0):
            soft = np.stack([nd.gaussian_filter(((a == i) & w).astype(np.float32), sigma) for i in range(k)], -1)
            a = np.where(w, soft.argmax(-1), a)
        # 떨어져 나간 부스러기는 곁의 조각에 붙인다.
        keep = np.zeros_like(w)
        for i in range(k):
            part, n = nd.label((a == i) & w)
            if n:
                keep |= part == 1 + np.argmax(nd.sum(part > 0, part, np.arange(1, n + 1)))
        near = nd.distance_transform_edt(~keep, return_distances=False, return_indices=True)
        a = a[near[0], near[1]]
        ids = np.concatenate([[c], np.arange(nxt, nxt + k - 1)])
        nxt += k - 1
        view = out[box]
        view[w] = ids[a[w]]
    return out


def group(lab, n):
    """조각을 위에서 아래, 왼쪽에서 오른쪽 차례로 n묶음으로."""
    ids = np.unique(lab)
    area = nd.sum(ARCH, lab, ids)
    ids, area = ids[area >= 90], area[area >= 90]
    cy, cx = np.array(nd.center_of_mass(ARCH, lab, ids)).T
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
    ch = res[lab]
    near = nd.distance_transform_edt(ch == 0, return_distances=False, return_indices=True)
    return ch[near[0], near[1]]


def lead(img, before, after, rng):
    """새로 나눈 자리에 납선을 긋는다. 굵기는 그림의 납선처럼 고르지 않다."""
    def edges(l):
        e = np.zeros(l.shape, bool)
        e[:, 1:] |= l[:, 1:] != l[:, :-1]
        e[1:] |= l[1:] != l[:-1]
        return e
    new = edges(after) & ~nd.binary_dilation(edges(before))
    if not new.any():
        return img
    # 짧은 금은 굵으면 흠집처럼 보여서 길이만큼만 굵게 긋는다.
    runs, n = nd.label(new, np.ones((3, 3)))
    slim = np.clip(np.bincount(runs.ravel(), minlength=n + 1) / 85, .30, 1).astype(np.float32)
    far, near = nd.distance_transform_edt(~new, return_indices=True)
    far = far.astype(np.float32)
    slim = nd.gaussian_filter(slim[runs[near[0], near[1]]], 1.5)
    slim = np.asarray(Image.fromarray(slim).resize((W, H), Image.BICUBIC))
    far = np.asarray(Image.fromarray(far).resize((W, H), Image.BICUBIC)) * (W / MW)
    far = nd.gaussian_filter(far, 1.1)
    n = nd.gaussian_filter(rng.standard_normal((H // 4, W // 4)), 5)
    wide = 1.45 + .42 * np.asarray(Image.fromarray((n / n.std()).astype(np.float32)).resize((W, H), Image.BICUBIC))
    wide = wide * slim
    k = np.clip(wide - far + .5, 0, 1) * (.50 + .42 * slim)
    shade = np.clip(1 - (far - wide) / 5, 0, 1) * .22 * slim  # 납선 둘레로 유리가 살짝 어두워진다
    a = np.asarray(img).astype(np.float32) * (1 - shade[..., None])
    return Image.fromarray((a * (1 - k[..., None]) + np.array([17, 15, 17]) * k[..., None]).astype(np.uint8))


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


def tint(px):
    """유리 한 조각의 색. 짙고 밝은 데를 무겁게 쳐서 섞여 탁해지지 않게 한다."""
    mx, mn = px.max(1), px.min(1)
    w = ((mx - mn) / np.maximum(mx, 1e-3)) ** 2 * mx ** 2 + 1e-4
    c = (px * w[:, None]).sum(0) / w.sum()
    return "#%02X%02X%02X" % tuple(int(round(x * 255)) for x in c)


def bake(src, book, n):
    img = Image.open(src).convert("RGB")
    w, h = img.size
    img = img.crop((int(w * .012), int(h * .012), int(w * .988), int(h * .988))).resize((W, H), Image.LANCZOS)
    rng = np.random.default_rng(book)
    base = cells_of(img)
    tone = np.asarray(img.resize((MW, MH), Image.LANCZOS)).astype(np.float32)
    colors = tone / 255
    tone = nd.gaussian_filter(tone, (5, 5, 0)) * .42
    room = ARCH.sum() / n
    enough = lambda l: (np.bincount(l.ravel(), weights=ARCH.ravel()) >= 90).sum() >= n
    lab = split_big(base, room * 0.95, rng, tone) if n > 1 else base
    tries = 0
    while not enough(lab):
        tries += 1
        lab = split_big(base, room * (0.95 - 0.10 * tries), rng, tone)
    img = lead(img, base, lab, rng)
    ch = group(lab, n)
    assert sorted(np.unique(ch)) == list(range(1, n + 1)), (book, n, len(np.unique(ch)))
    img.save(os.path.join(OUT, "%02d.webp" % book), quality=76, method=6)
    small = ch[1::2, 1::2]
    missing = set(range(1, n + 1)) - set(np.unique(small))
    assert not missing, (book, missing)
    Image.fromarray(small.astype(np.uint8)).save(os.path.join(OUT, "%02d.png" % book), optimize=True)
    spots = []
    for c in range(1, n + 1):
        inside = (ch == c) & ARCH
        m = np.pad(inside, 1)
        d = nd.distance_transform_edt(m)
        y, x = np.unravel_index(d.argmax(), d.shape)
        ys, xs = np.nonzero(inside)
        spots.append([round(v, 3) for v in ((x - .5) / MW, (y - .5) / MH, d.max() / MW,
                      xs.min() / MW, ys.min() / MH, (xs.max() + 1) / MW, (ys.max() + 1) / MH)] + [tint(colors[inside])])
    return {"light": lights(img), "panes": spots}


if __name__ == "__main__":
    src = sys.argv[1]
    only = [int(x) for x in sys.argv[2:]]
    os.makedirs(OUT, exist_ok=True)
    books = {b["id"]: b["chapters"] for b in json.load(open(os.path.join(ROOT, "bible.json"), encoding="utf8"))["books"]}
    path = os.path.join(OUT, "windows.json")
    data = json.load(open(path)) if os.path.exists(path) else {}
    jobs = [(os.path.join(src, "%02d.png" % b), b, n) for b, n in books.items() if not only or b in only]
    with Pool(2) as pool:
        for (f, b, n), out in zip(jobs, pool.starmap(bake, jobs)):
            data[str(b)] = out
            print(b, n, out["light"], os.path.getsize(os.path.join(OUT, "%02d.webp" % b)) // 1024, "KB")
    json.dump(dict(sorted(data.items(), key=lambda t: int(t[0]))), open(path, "w"), separators=(",", ":"))
