"""نوايا ما بعد الصلاة: كلام تحريري قصير، لا يُنسب إلى أحد، يُلحق بإشعار «بعد الصلاة»."""
from build_worship_content import Q

FILE = "after_prayer_intentions"
_ROWS = [
    ("ap_istighfar", "نية الاستغفار بعد السلام", "انوِ باستغفارك بعد السلام جبر ما وقع في صلاتك من نقص.", ["name_ghaffar", "name_ghafur"]),
    ("ap_shukr", "نية الشكر", "انوِ بأذكارك شكر الله أن أقامك بين يديه وأعانك على الفريضة.", ["name_shakur", "name_asma_022"]),
    ("ap_tathbit", "نية الثبات", "انوِ أن يبقى أثر هذه الصلاة معك إلى الصلاة التي بعدها.", ["name_asma_017", "name_qayyum"]),
    ("ap_qurb", "نية القرب", "انوِ بجلوسك في مصلاك القرب من الله، لا مجرد إتمام العدد.", ["name_asma_053", "name_wadud"]),
    ("ap_ittiba", "نية الاتباع", "انوِ بهذه الأذكار اتباع النبي ﷺ فيما كان يقوله دبر صلاته.", ["name_asma_080"]),
    ("ap_qabul", "نية طلب القبول", "انوِ أن تسأل الله قبول صلاتك؛ فالعمل لا ينفع إلا بقبوله.", ["name_sami", "name_alim"]),
    ("ap_khuluq", "نية حسن الخلق", "انوِ أن يظهر أثر صلاتك في لسانك ومعاملتك للناس اليوم.", ["name_rahim", "name_asma_011"]),
    ("ap_tawakkul", "نية التوكل", "انوِ أن تخرج من صلاتك إلى عملك متوكلًا على الله.", ["name_asma_079", "name_razzaq"]),
    ("ap_dua", "نية الدعاء لغيرك", "انوِ أن تذكر في دعائك والديك ومن له حق عليك.", ["name_mujib", "name_asma_028"]),
    ("ap_intizar", "نية انتظار الصلاة", "انوِ من الآن الصلاة القادمة ليبقى قلبك معلّقًا بها.", ["name_wadud", "name_salam"]),
]
RECORDS = [{
    "id": i, "category": "after_prayer_intentions", "content_type": "suggested_intention", "title": t,
    "notification_title": "نية ما بعد الصلاة", "notification_short": s, "notification_expanded": s,
    "full_post": s + "\n\nوقد أمر الله بذكره بعد قضاء الصلاة:\n\n{s0}\n\nوالنية محلها القلب؛ يكفي أن تستحضر المعنى.",
    "practical_action": "استحضر هذه النية لحظة قبل أن تبدأ أذكار الصلاة.", "related_allah_names": n,
    "related_intentions": ["int_prayer_dhikr"], "events": ["after_prayer"], "sources": [Q("4:103")],
} for i, t, s, n in _ROWS]
