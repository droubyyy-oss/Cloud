# Cloud

مستودع إضافات لتطبيق [CloudStream](https://github.com/recloudstream/cloudstream).

## التثبيت

في CloudStream: **الإعدادات ← الإضافات ← إضافة مستودع**، ثم الصق الرابط:

```
https://raw.githubusercontent.com/droubyyy-oss/Cloud/builds/repo.json
```

## الإضافات

| الإضافة | المحتوى |
|---|---|
| InternetArchiveProvider | أفلام من archive.org صرّح رافعوها بأنها ملكية عامة أو برخصة Creative Commons |

## تعديل إضافة

1. عدّل الكود داخل مجلد الإضافة.
2. زِد رقم `version` في ملف `build.gradle.kts` داخل المجلد نفسه، وإلا لن يظهر التحديث في التطبيق.
3. ارفع التعديل إلى `main`. يبني GitHub Actions ملفات `.cs3` وينشرها على فرع `builds`.

لا تعدّل فرع `builds` يدويًا، لأنه يُستبدل بالكامل مع كل بناء.

## إضافة مصدر جديد

عندك رابط `repo.json`؟ الصقه في [repos.txt](repos.txt) وتُحمَّل كل إضافاته. الخطوات كاملة، ومنها إضافة موقع عادي، في [ADD_SOURCE.md](ADD_SOURCE.md).

## البناء على جهازك

يحتاج JDK 17 وAndroid SDK:

```
./gradlew make makePluginsJson
./gradlew testDebugUnitTest
```

الاختبارات تتصل بموقع archive.org الحقيقي.

## استخدام المحتوى في تطبيق آخر

كل 6 ساعات تُشغَّل الإضافات على GitHub ويُنشر محتواها كملف JSON يمكن لأي تطبيق قراءته، دون إدخال كود CloudStream فيه:

```
https://raw.githubusercontent.com/droubyyy-oss/Cloud/catalog/catalog.json
```

شكل البيانات وتعليمات الربط الجاهزة موجودة في [APP_PROMPT.md](APP_PROMPT.md).
أي إضافة جديدة في هذا المستودع تدخل في الملف تلقائيًا، بشرط أن يكون فيها `isCrossPlatform = true`.
لزيادة عدد العناوين غيّر `PAGES` في `.github/workflows/build.yml`.
