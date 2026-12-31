"""앱에 넣을 글꼴을 줄인다(Noto Serif KR, SIL OFL 1.1).
    python tools/windows/fonts.py <NotoSerifKR-*.ttf 가 있는 폴더>
본문용은 KS X 1001 한글 2,350자와 성경 자료에 나오는 글자를 모두 담고, 표제용은 숫자·라틴·책 이름만 담는다."""
import json, os, sys
from fontTools import subset
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main")
bible = json.load(open(os.path.join(R, "assets", "bible.json"), encoding="utf8"))
ks = {bytes([a, b]).decode("euc-kr") for a in range(0xB0, 0xC9) for b in range(0xA1, 0xFF)}
latin = set(map(chr, range(0x20, 0x7F))) | set("‘’“”…–—·•‹›«»「」『』〈〉《》×÷°←→↑↓○●◦、。") | set("¹²³⁰⁴⁵⁶⁷⁸⁹")
text = {c for v in bible["verses"] for c in v["ko"] + v["en"]} | {c for b in bible["books"] for c in b["ko"] + b["en"]}
src = os.path.join(sys.argv[1], "NotoSerifKR-%s.ttf")
title = latin | {c for b in bible["books"] for c in b["ko"] + b["en"]} | set("구약신약장절율법역사시가선지서복음바울공동예언창성경통독연구노트검색설정하이라이트메모")
for weight, name, chars in (("Regular", "scripture", ks | latin | text), ("SemiBold", "scripture_bold", ks | latin | text), ("ExtraLight", "title_light", title)):
    o = subset.Options(); o.layout_features = ["kern", "liga", "ccmp", "locl", "mark", "mkmk", "lnum", "onum", "pnum", "tnum", "sups"]
    o.hinting = False; o.name_IDs = ["*"]; o.notdef_outline = True
    f = subset.load_font(src % weight, o); s = subset.Subsetter(o); s.populate(text="".join(chars)); s.subset(f)
    p = os.path.join(R, "res", "font", name + ".ttf"); subset.save_font(f, p, o); print(name, len(chars), os.path.getsize(p) // 1024, "KB")
