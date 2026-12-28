"""The size rule of the Mushaf page, tried on every row. python3 -I check_lines.py   (run it in this folder)"""
import json, re, statistics
SPACE = 0.2197                                   # the font's own space, in em
hafs = json.load(open("quran_hafs20.json", encoding="utf-8")); pages = json.load(open("mushaf_lines.json", encoding="utf-8"))["pages"]
words = lambda s, a: [w for w in hafs[str(s)][a - 1].split() if re.search("[\u0621-\u064a]", w)]
flat = [(s, a, w) for s in range(1, 115) for a in range(1, len(hafs[str(s)]) + 1) for w in range(1, len(words(s, a)) + 1)]
at = {k: i for i, k in enumerate(flat)}

def page_size(widths, W):                        # one letter size for the page
    b = min(W / 16.7, max(W / 19.9, W / (1.04 * statistics.median(widths))))
    return min(b, W / (0.84 * max(widths)))

def row(width, words_on_row, b, W):              # -> letter size, gap between words in em, centred?
    size = min(1.07 * b, W / width)
    gap = SPACE + (W / size - width) / max(1, words_on_row - 1)
    return (size, 1.35, True) if gap > 1.35 else (size, gap, False)

if __name__ == "__main__":
    rows = [(p, r) for p, R in enumerate(pages, 1) for r in R if r[0] == "t"]; start = [at[tuple(r[1:4])] for _, r in rows] + [len(flat)]
    assert start[0] == 0 and all(x < y for x, y in zip(start, start[1:])), "a word is lost or doubled"
    W = 368; cut = tight = centred = 0; sizes = []; gaps = []
    for n, (p, r) in enumerate(rows):
        if p < 3: continue
        b = page_size([x[4] for x in pages[p - 1] if x[0] == "t"], W); s, g, c = row(r[4], start[n + 1] - start[n], b, W)
        cut += r[4] * s > W + .01; tight += g < SPACE - .001; centred += c; sizes.append(s); gaps.append(g)
    sizes.sort(); gaps.sort(); q = lambda v, x: round(v[int(len(v) * x)], 2)
    print(len(rows), "rows,", len(flat), "words, each once and in order")
    print("at", W, "wide: cut", cut, "| words closer than the font's space", tight, "| centred", centred)
    print("letter size: smallest", round(sizes[0], 1), "| 1%", q(sizes, .01), "| middle", q(sizes, .5), "| largest", round(sizes[-1], 1), "|| gap: middle", q(gaps, .5), "em, 95%", q(gaps, .95), "em")
    assert not cut and not tight
