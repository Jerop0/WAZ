"""How to write the app's Quran text for madina_quran.ttf. The stored text (quran_uthmani.json) is never changed.
This replaces the file of the same name from the 1.1.0 pack: two shapes were not as the Madinah Mushaf writes them.

for_madina_font() is applied only at the moment of drawing. It changes no letter and no vowel. It
  - joins two signs that the font draws as one, and removes the space before a waqf sign;
  - NEW: seats a hamza on the joining line when letters join around it (al-aakhirah: 275 words);
  - NEW: seats the small high ya on the joining line inside a word (Ibrahim, an-nabiyyin: 38 words), and the small signs of 21:88 and 17:7.
Use it for every ayah drawn as text: cards, notifications, search results, the names, the fasting page.
  python3 -I display_rules.py quran_uthmani.json     -> checks all 6,236 ayat
"""
import json, re, sys

PAIRS = [("\u064B\u06ED", "\u08F0"), ("\u064C\u06ED", "\u08F1"), ("\u064D\u06E2", "\u08F2"),              # tanween followed by another sound
         ("\u064B\u06E2", "\u064E\u06E2"), ("\u064C\u06E2", "\u064F\u06E2"), ("\u064D\u06ED", "\u0650\u06ED"),  # tanween with small meem
         ("\u06EA", "\u065C"), ("\u06EB", "\u06EC")]                                                    # 11:41 and 12:11
WAQF = "\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC"
JOINS = "\u0628\u062A-\u062E\u0633-\u063A\u0641-\u0647\u064A\u0626"                                      # letters that join to the next one
VOWEL = "\u064B-\u0652"

def for_madina_font(ayah: str) -> str:
    for a, b in PAIRS:
        ayah = ayah.replace(a, b)
    ayah = re.sub("([" + JOINS + "][" + VOWEL + "]*)\u0621(?=\u064E\u0627)", "\\1\u0640\u0654", ayah)     # hamza between joined letters
    ayah = re.sub("([" + JOINS + "][" + VOWEL + "\u0670]*)\u06E6([" + VOWEL + "]*)(?=[\u0621-\u064A])", "\\1\u0640\\2\u06E7", ayah)  # small ya inside a word
    ayah = ayah.replace("\u0646\u064F\u06E8", "\u0646\u064F\u0640\u06E8").replace("\u06E5\u0653\u0640", "\u08F3\u0653\u0640")  # 21:88 and 17:7
    return re.sub(" (?=[" + WAQF + "])", "", ayah)

def letters(text: str) -> str:
    """The letters as read: a seated hamza and a hamza on the line are the same letter."""
    text = text.replace("\u0640\u0654", "\u0621").replace("\u0640", "")
    return re.sub("[^\u0621-\u063A\u0641-\u064A\u0670\u0671]", "", text)

if __name__ == "__main__":
    quran = json.load(open(sys.argv[1], encoding="utf-8")); n = hamza = ya = 0
    for surah in quran.values():
        for a in surah:
            b = for_madina_font(a)
            assert letters(a) == letters(b), a
            hamza += b.count("\u0640\u0654") - a.count("\u0640\u0654"); ya += b.count("\u06E7") - a.count("\u06E7"); n += 1
    assert n == 6236
    print("6236 ayat: not one letter changed; seated hamza", hamza, ", small ya", ya)
