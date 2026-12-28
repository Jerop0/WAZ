"""How to write the app's Quran text for madina_quran.ttf. The stored text (quran_uthmani.json) is never changed.

for_madina_font() is applied only at the moment of drawing. It changes no letter: it joins two signs that the font draws as one,
and removes the space before a waqf sign. Use it for every ayah: the reader, the cards, the window, the names, the fasting page.
  python3 -I display_rules.py quran_uthmani.json     -> checks all 6,236 ayat
"""
import json, re, sys

PAIRS = [("\u064B\u06ED", "\u08F0"), ("\u064C\u06ED", "\u08F1"), ("\u064D\u06E2", "\u08F2"),              # tanween followed by another sound
         ("\u064B\u06E2", "\u064E\u06E2"), ("\u064C\u06E2", "\u064F\u06E2"), ("\u064D\u06ED", "\u0650\u06ED"),  # tanween with small meem
         ("\u06EA", "\u065C"), ("\u06EB", "\u06EC")]                                                    # 11:41 and 12:11
WAQF = "\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC"

def for_madina_font(ayah: str) -> str:
    for a, b in PAIRS:
        ayah = ayah.replace(a, b)
    return re.sub(" (?=[" + WAQF + "])", "", ayah)

def letters(text: str) -> str:
    return re.sub("[^\u0621-\u063A\u0641-\u064A\u0670\u0671]", "", text)

if __name__ == "__main__":
    quran = json.load(open(sys.argv[1], encoding="utf-8")); n = 0
    for surah in quran.values():
        for a in surah:
            assert letters(a) == letters(for_madina_font(a)); n += 1
    assert n == 6236
    print("6236 ayat: not one letter changed")
