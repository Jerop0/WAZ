#!/usr/bin/env python3
"""Extend app/src/main/assets/prayer/cities.json with GeoNames cities (offline city picker).

Source: GeoNames cities15000 (CC BY 4.0, https://www.geonames.org) through the MIT `geonamescache` package.
The curated cities already in the file keep their names, order and coordinates and come first.

Usage: python3 tools/build_cities.py path/to/geonamescache/data/cities15000.json
"""
import json
import math
import re
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/prayer/cities.json"
ARAB = {
    "EG": "مصر", "SA": "السعودية", "AE": "الإمارات", "KW": "الكويت", "QA": "قطر", "BH": "البحرين", "OM": "عُمان",
    "YE": "اليمن", "IQ": "العراق", "SY": "سوريا", "LB": "لبنان", "JO": "الأردن", "PS": "فلسطين", "SD": "السودان",
    "LY": "ليبيا", "TN": "تونس", "DZ": "الجزائر", "MA": "المغرب", "MR": "موريتانيا", "SO": "الصومال",
    "DJ": "جيبوتي", "KM": "جزر القمر",
}
OTHER = {
    "TR": "تركيا", "PK": "باكستان", "ID": "إندونيسيا", "MY": "ماليزيا", "BD": "بنغلاديش", "IN": "الهند",
    "AF": "أفغانستان", "UZ": "أوزبكستان", "KZ": "كازاخستان", "AZ": "أذربيجان", "NG": "نيجيريا", "SN": "السنغال",
    "ML": "مالي", "NE": "النيجر", "TD": "تشاد", "ET": "إثيوبيا", "KE": "كينيا", "TZ": "تنزانيا", "ZA": "جنوب أفريقيا",
    "GB": "المملكة المتحدة", "FR": "فرنسا", "DE": "ألمانيا", "IT": "إيطاليا", "ES": "إسبانيا", "NL": "هولندا",
    "BE": "بلجيكا", "SE": "السويد", "NO": "النرويج", "DK": "الدنمارك", "AT": "النمسا", "CH": "سويسرا",
    "GR": "اليونان", "RU": "روسيا", "UA": "أوكرانيا", "PL": "بولندا", "PT": "البرتغال", "IE": "أيرلندا",
    "FI": "فنلندا", "BA": "البوسنة والهرسك", "AL": "ألبانيا", "XK": "كوسوفو", "RO": "رومانيا", "US": "الولايات المتحدة",
    "CA": "كندا", "AU": "أستراليا", "NZ": "نيوزيلندا", "BR": "البرازيل", "AR": "الأرجنتين", "CN": "الصين",
    "JP": "اليابان", "KR": "كوريا الجنوبية", "SG": "سنغافورة", "TH": "تايلاند", "PH": "الفلبين", "LK": "سريلانكا",
    "MV": "المالديف", "CY": "قبرص", "GH": "غانا", "CI": "ساحل العاج", "GM": "غامبيا", "GN": "غينيا", "SL": "سيراليون",
    "UG": "أوغندا", "TJ": "طاجيكستان", "TM": "تركمانستان", "KG": "قيرغيزستان", "BN": "بروناي",
}
CLEAN = re.compile(r"^[\u0621-\u063A\u0641-\u064A ]{2,28}$")  # Arabic letters only: no Persian or Urdu forms


def arabic_name(names):
    names = [re.sub("[\u064B-\u0652\u0640]", "", n).strip() for n in names]
    names = [re.sub(r"^(مدينة|محافظة|ولاية) ", "", n) for n in names if CLEAN.match(n)]
    if not names:
        return None
    def score(n):
        return ((n.endswith("ة") * 2) - (n.endswith("ه") * 1) + n.startswith("ال") * 2 + n.startswith("الإ") + n.startswith("أ")
                + ("ى" in n[-1:]) * 0.5 - len(n) * 0.01)
    return max(names, key=score)


def near(a, b):
    return math.hypot(a["lat"] - b["lat"], (a["lon"] - b["lon"]) * math.cos(math.radians(a["lat"]))) < 0.04


def main(path):
    base = [c for c in json.loads(OUT.read_text(encoding="utf-8")) if not c.get("geonames")]
    rows = sorted(json.loads(Path(path).read_text(encoding="utf-8")).values(), key=lambda r: -r["population"])
    seen = {(c["nameAr"], c["countryAr"]) for c in base}
    out = list(base)
    for r in rows:
        cc = r["countrycode"]
        country = ARAB.get(cc) or OTHER.get(cc)
        name = arabic_name(r["alternatenames"])
        if not country or not name or (cc in OTHER and r["population"] < 100_000) or (name, country) in seen:
            continue
        c = {"nameAr": name, "countryAr": country, "lat": round(r["latitude"], 4), "lon": round(r["longitude"], 4),
             "nameEn": r["name"], "geonames": True}
        if any(near(b, c) for b in base):
            continue
        seen.add((name, country))
        out.append(c)
    OUT.write_text("[\n" + ",\n".join(json.dumps(c, ensure_ascii=False, separators=(",", ":")) for c in out) + "\n]\n", encoding="utf-8")
    print(len(base), "curated,", len(out), "in all")


if __name__ == "__main__":
    main(sys.argv[1])
