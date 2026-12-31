"""창밖 풍경을 앱 자료로 굽는다.

    python tools/windows/bake.py <그림 폴더> [책 번호 ...]

그림 폴더의 NN.png(2:3)를 읽어 다음을 만든다. 00 은 성경 전체를 담은 통독 창의 풍경이다.
  assets/windows/NN.webp       창밖 풍경(800x1200, 00 은 1000x1500)
  assets/windows/windows.json  책마다 풍경에서 온 빛깔 셋(밝은 빛, 깊은 빛, 도드라지는 빛)과 장 수
창살은 앱이 장 수를 보고 직접 나눈다(Sash.kt).
"""
import colorsys, json, os, sys
from multiprocessing import Pool
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets")
OUT = os.path.join(ROOT, "windows")


def lights(img):
    a = np.asarray(img.resize((80, 120), Image.BOX)).reshape(-1, 3).astype(np.float32) / 255
    mx, mn = a.max(1), a.min(1)
    sat = (mx - mn) / np.maximum(mx, 1e-3)

    def mix(w):
        return (a * w[:, None]).sum(0) / w.sum()
    glow = mix(mx ** 4 + 1e-6)
    deep = mix(sat * (mx < 0.55) * (mx > 0.10) + 1e-6)
    # 도드라지는 빛: 색상환을 24칸으로 나눠 색이 가장 많이 모인 데를 고른다. 단추와 글자에 쓰므로 너무 튀지 않게 누른다.
    hsv = np.array([colorsys.rgb_to_hsv(*p) for p in a])
    w = hsv[:, 1] ** 1.6 * (0.25 + hsv[:, 2])
    bins = np.bincount((hsv[:, 0] * 24).astype(int) % 24, weights=w, minlength=24)
    smooth = bins + .6 * (np.roll(bins, 1) + np.roll(bins, -1))
    k = int(smooth.argmax())
    near = np.minimum((hsv[:, 0] * 24 - k - .5) % 24, (k + .5 - hsv[:, 0] * 24) % 24) < 1.6
    h, s, v = colorsys.rgb_to_hsv(*mix(w * near + 1e-9))
    # 풀밭과 저녁 하늘이 섞이면 탁한 올리브빛이 된다. 그 언저리는 잎의 초록이나 호박색으로 옮긴다.
    h *= 360
    if 50 <= h < 95:
        h = 98 + (h - 50) * .6
    elif 38 <= h < 50:
        h = 26 + (h - 38) * .8
    accent = colorsys.hsv_to_rgb(h / 360, min(max(s, .42), .60), min(max(v, .42), .60))
    return ["#%02X%02X%02X" % tuple(int(round(float(x) * 255)) for x in c) for c in (glow, deep, accent)]


def bake(src, book):
    img = Image.open(src).convert("RGB")
    w, h = img.size
    # 가장자리에 이따금 생기는 얇은 테두리를 떼고 2:3 으로 맞춘다.
    img = img.crop((int(w * .008), int(h * .008), int(w * .992), int(h * .992))).resize((1000, 1500) if book == 0 else (800, 1200), Image.LANCZOS)
    path = os.path.join(OUT, "%02d.webp" % book)
    img.save(path, quality=74, method=6)
    return lights(img), os.path.getsize(path) // 1024


if __name__ == "__main__":
    src = sys.argv[1]
    only = [int(x) for x in sys.argv[2:]]
    os.makedirs(OUT, exist_ok=True)
    books = {b["id"]: b["chapters"] for b in json.load(open(os.path.join(ROOT, "bible.json"), encoding="utf8"))["books"]}
    index = os.path.join(OUT, "windows.json")
    data = json.load(open(index)) if only and os.path.exists(index) else {}
    jobs = [(b, n) for b, n in [(0, 0)] + sorted(books.items()) if not only or b in only]
    with Pool(3) as pool:
        done = pool.starmap(bake, [(os.path.join(src, "%02d.png" % b), b) for b, _ in jobs])
    for (b, n), (light, kb) in zip(jobs, done):
        if b:
            data[str(b)] = {"light": light, "chapters": n}
        print(b, n, light, kb, "KB")
    json.dump(dict(sorted(data.items(), key=lambda t: int(t[0]))), open(index, "w"), separators=(",", ":"))
