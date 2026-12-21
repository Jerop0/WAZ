# دليل الاستيراد والتعديل

## إعادة توليد المحتوى
```bash
python3 -I tools/content/build_worship_content.py   # السجلات من tools/content/library/*.py (يحتاج الإنترنت أول مرة لتعبئة الذاكرة المؤقتة)
python3 -I tools/content/build_notifications.py     # المجموعات والقوالب وأمثلة الإشعارات
python3 -I tools/content/validate_content.py        # التحقق (يعمل بلا إنترنت، ويُشغَّل في CI)
python3 -I tools/content/build_review_files.py      # Excel و Markdown وحزمة الاستيراد والتقارير (يحتاج openpyxl)
```

## التعديل
- الكلام التحريري يُعدّل في `tools/content/library/*.py`. النصوص الشرعية لا تُكتب يدويًا: تُعدّل عبارتا البداية والنهاية في مواصفة المصدر (`Q` و`H` و`E` و`B` و`T` و`F`).
- ملف Excel للمراجعة فقط؛ قرارات المراجع تُنقل إلى اللوحة أو إلى المكتبة.

## الاستيراد في لوحة التحكم
- الحزمة: `content/ar/import_package.json` (`schema: wadhakkir.worship_content`, `schema_version: 1`).
- كل سجل يدخل `pending` و`enabled: false`، ولا يُنشر شيء بمجرد الاستيراد. الموافقة تحتاج مراجعًا مسمّى وتاريخًا.
- يُشغَّل الاستيراد أولًا بوضع التجربة (dry run) لعرض ما سيُضاف ويُحدّث دون كتابة.
