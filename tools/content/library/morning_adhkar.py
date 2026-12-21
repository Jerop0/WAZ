"""أذكار الصباح."""
from library._adhkar_me import ITEMS

FILE = "morning_adhkar"


def rec(it):
    r = {"id": f"am_{it['key']}", "category": "morning_adhkar", "content_type": "hadith", "title": it["title"],
         "notification_title": "أذكار الصباح", "notification_short": it["short"],
         "notification_expanded": it["short"] + "\n" + it["expanded"], "full_post": it["body"],
         "practical_action": "قل هذا الذكر في صباحك قبل أن تنشغل.", "meaning": it["meaning"], "count": it["count"],
         "count_note": it["count_note"], "occasion": "الصباح", "related_allah_names": it["names"],
         "related_intentions": ["int_daily_waking"], "events": ["morning", "fajr", "after_prayer"],
         "prayers": ["fajr"], "sources": it["sources"], "dhikr": it["dhikr"]}
    if it.get("hisn"):
        r["hisn_ref"] = it["hisn"]
    if it.get("narration_note"):
        r["narration_note"] = it["narration_note"]
    return r


RECORDS = [rec(it) for it in ITEMS if "morning" in it["sections"]]

HELD = [
    {"id": "held_ad_5090_afini", "title": "«اللهم عافني في بدني، اللهم عافني في سمعي...» ثلاثًا صباحًا ومساءً",
     "source": "سنن أبي داود (5090)", "status": "disputed_grade",
     "reason": "بيانات hadith-api: «حسن الإسناد» عند اثنين، و«ضعيف» عند ثالث؛ يُعرض على المراجع."},
    {"id": "held_ad_5073_ma_asbaha", "title": "«اللهم ما أصبح بي من نعمة أو بأحد من خلقك فمنك وحدك...»",
     "source": "سنن أبي داود (5073)", "status": "pending_grade", "reason": "لم يُتحقق من درجته بمصدر ثانٍ؛ لم يُستعمل."},
    {"id": "held_ad_5081_hasbiya", "title": "«حسبي الله لا إله إلا هو عليه توكلت...» سبعًا",
     "source": "سنن أبي داود (5081)", "status": "pending_grade",
     "reason": "يُنظر في رفعه ووقفه ودرجته عند المراجع؛ لم يُستعمل."},
    {"id": "held_tirmidhi_3392_alim_ghayb", "title": "«اللهم عالم الغيب والشهادة...» صباحًا ومساءً وعند النوم",
     "source": "جامع الترمذي (3392)، سنن أبي داود (5067)", "status": "pending_second_source",
     "reason": "بيانات hadith-api: صحيح/حسن صحيح عند المحققين، لكن لا مدخل له في الموسوعة الحديثية وتعذّر فتح الدرر آليًا. نصه وشرحه جاهزان في تاريخ library/_adhkar_me.py."},
    {"id": "held_ayat_kursi_morning", "title": "آية الكرسي صباحًا ومساءً", "source": "خارج الكتب الستة",
     "status": "pending_source", "reason": "لم يُعثر على مصدر متاح في أدوات التحقق؛ قراءتها دبر الصلاة ثابتة في سجل الأذكار بعد الصلاة."},
]
