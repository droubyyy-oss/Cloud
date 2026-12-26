# كيف تضيف مصدرًا جديدًا

كل الشغل يكون في هذا المستودع (`Cloud`). **لا تغيّر شيئًا في تطبيقك**، لأنه يقرأ نفس الرابط دائمًا.

| ماذا عندك؟ | ماذا تفعل؟ |
|---|---|
| رابط ينتهي بـ `repo.json` | [الطريقة الأولى](#الطريقة-الأولى-عندك-رابط-repojson): الصق الرابط فقط |
| موقع عادي، مثل `https://mysite.com` | [الطريقة الثانية](#الطريقة-الثانية-عندك-موقع-عادي): اكتب له إضافة |

## الطريقة الأولى: عندك رابط repo.json

مثل: `https://raw.githubusercontent.com/USERNAME/REPO/builds/repo.json`

1. افتح ملف [`repos.txt`](https://github.com/droubyyy-oss/Cloud/edit/main/repos.txt).
2. الصق الرابط في سطر جديد. كل رابط في سطر.
3. اضغط **Commit changes**.

بعدها يفتح GitHub الرابط، ويحمّل **كل الإضافات** الموجودة فيه، ويوزّع محتواها على Live و Movies و Series و All.
يظهر المحتوى في تطبيقك خلال دقائق، ثم يتحدث كل 6 ساعات. وإذا أضاف صاحب الرابط إضافة جديدة تدخل تلقائيًا.

### لماذا لم تظهر إضافة معيّنة؟

افتح [صفحة Actions](https://github.com/droubyyy-oss/Cloud/actions)، ثم آخر عملية **Build**، وانزل إلى التقرير:

| الكلمة | المعنى |
|---|---|
| `LOADED` | الإضافة اشتغلت |
| `EXPORTED` | عدد العناوين التي وصلت إلى تطبيقك |
| `SKIPPED ... only works inside the Android app` | صاحبها لم يوفّر نسخة تعمل خارج CloudStream، فلا يمكن استخدامها هنا |
| `REMOVED ... links do not open` | روابط الفيديو فيها لا تعمل إلا داخل CloudStream |

إضافة عليها `LOADED` وليس لها `EXPORTED` تعني أنها لم تُرجع أي محتوى.

### حدود يجب أن تعرفها

- كثير من الإضافات ملف `.cs3` فقط، وهذه تعمل في **NemoStream** ولا تعمل في تطبيقك الآخر.
  لاستخدامها في NemoStream أضف الرابط من إعدادات التطبيق: **الإعدادات ← الإضافات ← إضافة مستودع**.
- بعض المواقع روابطها تنتهي بعد ساعات، فقد يتوقف الفيديو قبل التحديث التالي. وهذا يحدث كثيرًا في البث المباشر.
- أضف فقط روابط تثق بصاحبها ومحتواها مرخّص، لأن الملف الناتج منشور للجميع باسمك.

## الطريقة الثانية: عندك موقع عادي

وضع رابط الموقع وحده لا يكفي. كل موقع له شكل مختلف، فيحتاج إضافة صغيرة تعرف كيف تقرؤه.

### الأماكن التي تعدّلها

لنفترض أن المصدر الجديد اسمه `MySite`.

#### 1. انسخ المجلد

انسخ مجلد `InternetArchiveProvider` كاملًا وسمّه `MySiteProvider`، ثم احذف من النسخة مجلدي `build` و`src/test`.

```
Cloud/
 ├─ InternetArchiveProvider/   ← لا تلمسه
 └─ MySiteProvider/            ← الجديد
     ├─ build.gradle.kts                          ← المكان 2
     └─ src/main/kotlin/com/droubyyy/cloud/
         ├─ MySitePlugin.kt                       ← المكان 3
         └─ MySiteProvider.kt                     ← المكان 4 (الأهم)
```

#### 2. ملف `build.gradle.kts` داخل المجلد الجديد

| السطر | ماذا تكتب |
|---|---|
| `version` | `1` |
| `description` | وصف المصدر |
| `tvTypes` | `"Movie"` أو `"TvSeries"` أو `"Live"` |
| `language` | لغة المحتوى، مثل `"ar"` |
| `iconUrl` | غيّر `archive.org` إلى موقعك |
| `isCrossPlatform = true` | **اتركه كما هو**، بدونه لا يصل المحتوى إلى تطبيقك |

#### 3. ملف `MySitePlugin.kt`

غيّر اسم الملف، والاسمين داخله:

```kotlin
class MySitePlugin : BasePlugin() {
    override fun load() {
        registerMainAPI(MySiteProvider())
    }
}
```

#### 4. ملف `MySiteProvider.kt`

**هنا تضع الرابط**، في أول الكلاس:

```kotlin
class MySiteProvider : MainAPI() {
    override var mainUrl = "https://mysite.com"   // ← رابط الموقع
    override var name = "My Site"                 // ← اسم غير مستخدم في إضافة أخرى
    override var lang = "ar"
```

ثم عدّل هذه الأجزاء لتناسب الموقع:

| الجزء | وظيفته |
|---|---|
| `mainPage` | الأقسام: مسار كل قسم في الموقع واسمه |
| `getMainPage` | يقرأ قائمة العناوين في كل قسم |
| `search` | البحث |
| `load` | يقرأ تفاصيل العنوان |
| `loadLinks` | يعطي رابط الفيديو نفسه |

#### 5. ارفع التعديل إلى `main`

يبني GitHub الإضافة وينشر المحتوى خلال دقائق، ثم يظهر المصدر في تطبيقك و NemoStream.

### في أي قسم يظهر المحتوى؟

يتحدد من الدالة المستخدمة داخل `load`:

| القسم | الدالة |
|---|---|
| Movies | `newMovieLoadResponse` |
| Series | `newTvSeriesLoadResponse` |
| Live | `newLiveStreamLoadResponse` |

وقسم **All** يجمع كل شيء تلقائيًا.

### إذا لم يظهر المصدر

1. افتح [صفحة Actions](https://github.com/droubyyy-oss/Cloud/actions) وتأكد أن العلامة خضراء. إن كانت حمراء فافتحها وانسخ الخطأ.
2. تأكد من وجود `isCrossPlatform = true`.
3. تأكد أن `name` غير مكرر.
4. إذا عدّلت إضافة موجودة، فزِد رقم `version` فيها حتى يصل التحديث إلى NemoStream.

### مواقع لا تصلح

- المواقع التي تنتهي روابط الفيديو فيها بعد ساعات، لأن المحتوى يتحدث كل 6 ساعات.
- المواقع التي تحتاج تسجيل دخول أو تمنع البرامج.
- المواقع التي تعرض محتوى دون ترخيص.

### نص جاهز لأداة برمجة

غيّر السطرين الأولين والصقه في الأداة، مع فتح مجلد `Cloud`:

```
Source name: My Site
Source URL: https://mysite.com

Add this source to this repository as a new CloudStream extension.
Use InternetArchiveProvider as the example and follow ADD_SOURCE.md.
Do not change the existing extensions, the exporter or the workflow.
First check how the site lists its titles and video files, and prefer an official API.
Set isCrossPlatform = true and use a unique name.
Return movies, series and live channels with the matching load response type.
Then run "./gradlew make" and
"./gradlew :exporter:run --args='<repository folder> <empty output folder> 1'"
and check that titles from the new source are in catalog.json and that their video links open.
```
