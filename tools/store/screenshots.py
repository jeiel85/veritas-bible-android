"""화면 시험이 남긴 그림을 스토어와 소개 페이지 자리에 옮긴다.

먼저: ./gradlew :app:testDebugUnitTest --tests "*ScreensTest" -Proborazzi.test.record=true
사용: python tools/store/screenshots.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SHOTS = ROOT / "app/build/shots"

PHONE = ["02_reader", "06_corridor", "07_window", "03_palette", "10_progress", "05_search", "30_study", "09_reader_day"]
TABLET = ["20_wide_reader", "21_wide_corridor", "31_wide_study"]
PAGE = {"reader": "02_reader", "corridor": "06_corridor", "rose": "10_progress", "study": "30_study"}


def put(names, folder):
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob("[0-9][0-9]_*.*"):
        old.unlink()
    for i, name in enumerate(names, 1):
        Image.open(SHOTS / f"{name}.png").convert("RGB").save(folder / f"{i:02d}_{name.split('_', 1)[1]}.jpg", quality=93, subsampling=0, optimize=True)


if __name__ == "__main__":
    put(PHONE, ROOT / "play_store/screenshots/phone")
    put(TABLET, ROOT / "play_store/screenshots/tablet")
    for name, shot in PAGE.items():
        img = Image.open(SHOTS / f"{shot}.png").convert("RGB")
        img.resize((720, 720 * img.height // img.width), Image.LANCZOS).save(ROOT / f"docs/assets/screenshot-{name}.webp", quality=84, method=6)
