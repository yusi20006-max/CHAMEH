# نقشهٔ راه توسعهٔ چامه (Chameh Roadmap)

این سند نقشهٔ راه مرحله‌به‌مرحلهٔ توسعهٔ اپلیکیشن **چامه (کتابخانهٔ شعر فارسی)** تا نسخهٔ پایدار `1.0.0` است. مخزن GitHub مرجع کد و بازبینی مستقل است؛ تغییرات در شاخه‌های موضوعی، با CI و Pull Request کنترل می‌شوند.

---

## اصول توسعهٔ پیوسته
- توسعه روی شاخهٔ مستقل GitHub انجام می‌شود و هر مرحله بر پایهٔ کدهای واقعی و تست‌شدهٔ مرحلهٔ قبل ساخته می‌شود.
- پس از پایان هر مرحله: Build، Unit/Room/UI Tests و Android Lint اجرا و گزارش می‌شوند.
- هیچ مرحلهٔ جدیدی پیش از رفع خطاهای مرحلهٔ قبل آغاز نمی‌شود.
- هیچ دیتای ساختگی دائمی در اپلیکیشن رها نمی‌شود و تمام تصمیمات معماری در مستندات ثبت می‌گردند.
- تغییرات فقط پس از Build، تست، Lint و بازبینی PR وارد `main` می‌شوند؛ انتشار نسخهٔ نهایی جداگانه انجام خواهد شد.

---

## وضعیت مراحل

### مرحله ۱ — زیرساخت و نسخهٔ پایه (`v0.1.0`) — **تکمیل‌شده ✅**
- ساختار استاندارد Android (`ir.chameh.app`، `minSdk = 26`، Kotlin، Jetpack Compose، Material 3)
- پشتیبانی سراسری از فارسی و RTL و کنترل جهت متون فنی (Bidi/LTR)
- پیاده‌سازی دقیق چهار تم ثابت (`Minimal White`، `Dark Lapis`، `Dark Green`، `Cheerful Soft Colors`) با ۱۲ توکن رنگی مرکزی
- تایپوگرافی متمرکز شامل `PoetryText` آماده برای شعرخوان
- ذخیره‌سازی دائمی تم با `DataStore Preferences` و تغییر آنی بدون Restart
- صفحات `Home` (با وضعیت‌های خالی بدون دیتای ساختگی)، `Settings` و `About` با `Navigation Compose`
- تست‌های Unit و Compose UI (Robolectric) — ۱۷/۱۷ موفق، Android Lint با ۰ خطا
- تولید رسمی Gradle Wrapper، فایل CI (`.github/workflows/android.yml`)، `README.md` و `CHANGELOG.md`

---

### مرحله ۲ — هستهٔ دادهٔ آفلاین (`v0.2.0`) — **تکمیل‌شده ✅**
- مدل‌های دامنهٔ مستقل از فریم‌ورک: `Poet`، `Collection`، `Poem`، `Verse` (پشتیبانی از دو‌مصراعی و ساختارهای آزاد فارسی)، `LibraryStats` و قراردادهای `ImportModels`
- نرمال‌ساز مستقل و غیراختلالی متن فارسی (`PersianTextNormalizer`) با قواعد مستند برای `ي/ی`، `ك/ک`، اعراب، کشیده، Unicode NFC، ارقام و سیاست یکسان نیم‌فاصله (ZWNJ)
- پایگاه دادهٔ محلی **Room** (`ChamehDatabase` نسخهٔ ۱، `exportSchema = true` و تولید `app/schemas/.../1.json`) با روابط Foreign Key (`CASCADE`)، ایندکس‌های ترکیبی و محدودیت‌های یکتایی (`slug` و `source_type`/`source_id`)
- چهار DAO با ترتیب قابل پیش‌بینی، صفحه‌بندی (`LIMIT/OFFSET`)، جریان‌های `Flow` و استراتژی امن `ABORT`
- پیاده‌سازی `LibraryRepositoryImpl` با درج دسته‌ای ابیات و `importPoetBundle` اتمیک (`withTransaction` + Rollback خودکار)
- اتصال سبک و تنبل (Lazy Singleton) از طریق `DatabaseModule` و `ChamehApplication` بدون سربار Hilt
- مستند معماری `docs/DATA_ARCHITECTURE.md`
- **وضعیت واقعی Validation (پس از Targeted Quality Gate):**
  - Debug Build (`compile_applet`): **PASS**
  - Unit + Room + Compose UI Tests (`gradle :app:testDebugUnitTest`): **PASS (۴۲/۴۲ تست موفق — ۲۵ تست Stage 2 + ۱۷ تست Foundation v0.1.0)**
  - Android Lint (`gradle :app:lintDebug`): **PASS (۰ خطا، ۰ هشدار در کد و منابع)**
  - Instrumented Tests (`connectedDebugAndroidTest`): **NOT RUN** (نبود Emulator/ADB در محیط ابری)
- **موارد باقیمانده برای مراحل بعدی:** جدول مجازی جست‌وجوی تمام‌متن (FTS) و Migration نسخهٔ `1 -> 2` (مرحلهٔ ۵)، اتصال UI به `LibraryRepository` (مرحلهٔ ۳)، و ورود دیتاست واقعی گنجور (مرحلهٔ ۴).

---

### مرحله ۳ — مرور شاعران، آثار و صفحهٔ شعرخوان (`v0.3.0`) — **تکمیل‌شده ✅**
- صفحهٔ فهرست شاعران (`PoetsScreen` + `PoetsViewModel`) با صفحه‌بندی تدریجی، ترتیب `sortOrder`، شمارش واقعی مجموعه‌ها/اشعار بدون N+1 و Empty State فارسی
- صفحهٔ اختصاصی شاعر (`PoetDetailScreen` + `PoetDetailViewModel`) با نمایش شرطی تصویر معتبر (Coil)، سال تولد/وفات به ارقام فارسی، معرفی اختیاری و فهرست مرتب مجموعه‌ها با تعداد اشعار
- صفحهٔ فهرست اشعار مجموعه (`CollectionPoemsScreen` + `CollectionPoemsViewModel`) با صفحه‌بندی، پیشگیری از درخواست تکراری، مدیریت مجموعهٔ خالی و مجموعهٔ ناموجود
- صفحهٔ اختصاصی مطالعهٔ شعر (`PoemReaderScreen` + `PoemReaderViewModel`) با پشتیبانی هم‌زمان قالب کلاسیک دومصراعی (واکنش‌گرا برای موبایل و تبلت) و شعر آزاد/نیمایی (`Verse.text`)، کنترل غیرمزاحم ۴ سطح اندازهٔ قلم با ذخیرهٔ دائمی در `DataStore Preferences`
- اتصال `HomeScreen` به `LibraryStats` واقعی دیتابیس (با حفظ کامل Empty State در نبود داده) و تکمیل گراف ناوبری (`Home` → `Poets` → `Poet Detail` → `Collection Poems` → `Poem Reader`، `Settings`، `About`)
- مستند معماری رابط کاربری در `docs/UI_ARCHITECTURE.md`
- **وضعیت واقعی Validation:**
  - Debug Build (`compile_applet`): **PASS**
  - Unit + Room + Repository + Robolectric UI & Navigation Tests (`gradle :app:testDebugUnitTest`): **PASS (۶۳/۶۳ تست موفق — ۲۱ تست جدید Stage 3 + ۴۲ تست حفظ‌شدهٔ Stage 1 و Stage 2)**
  - Android Lint (`gradle :app:lintDebug`): **PASS (۰ خطا، ۰ هشدار در کدهای Kotlin و منابع پروژه)**
  - Instrumented Tests (`connectedDebugAndroidTest`): **NOT RUN** (نبود Emulator/ADB در محیط ابری)

---

### مرحله ۴ — دریافت انتخابی محتوا و ورود دیتاست گنجور (`v0.4.0`) — **تکمیل‌شده ✅**

- اتصال واقعی HTTPS به API عمومی گنجور (`https://api.ganjoor.net/`) با Retrofit + OkHttp + Moshi (`GanjoorApi`، `GanjoorRemoteDataSource`، `GanjoorMappers`، `GanjoorRepositoryImpl`) و انتساب صریح منبع در UI
- صفحات کاتالوگ گنجور (`GanjoorCatalogScreen`) با جست‌وجوی نرمال‌شدهٔ فارسی، صفحه‌بندی و وضعیت دانلود، و صفحهٔ جزئیات دریافت شاعر (`DownloadPoetDetailScreen`) با انتخاب دسته‌ای یا تکی مجموعه‌ها
- مدیریت پایدار دانلودها (`ChamehDatabase` نسخهٔ ۲ با `DownloadTaskEntity`، `DownloadTaskDao` و Migration رسمی `MIGRATION_1_2` تست‌شده با `MigrationTestHelper`)، صف پس‌زمینه با `WorkManager` (`GanjoorDownloadWorker`)، محدودیت شبکه و بازیابی خودکار در شروع برنامه (`recoverInterruptedTasks`)
- خط لولهٔ مرحله‌ای و اتمیک (`GanjoorImportPipeline`): پیمایش بدون چرخهٔ زیربخش‌ها، ذخیرهٔ جریانی در فایل موقت `ganjoor_staging`، راستی‌آزمایی ساختار و شمارش، Import تراکنشی با `LibraryRepository.importPoetBundle` و پاک‌سازی قطعی فایل موقت در `finally`
- صفحهٔ مدیریت دانلودها (`DownloadsScreen`) برای پیگیری پیشرفت واقعی، لغو، تلاش مجدد و حذف ایمن و ایزوله‌شدهٔ هر مجموعه یا شاعر گنجوری بدون تأثیر بر آثار دستی/محلی
- مستندات جدید و به‌روزشده: `docs/GANJOOR_SOURCE.md`، `docs/DOWNLOAD_ARCHITECTURE.md`، `docs/IMPORT_PIPELINE.md`، `docs/DATA_ARCHITECTURE.md`، `docs/UI_ARCHITECTURE.md`
- **وضعیت واقعی Validation:**
  - Debug Build (`compile_applet`): **PASS**
  - Unit + Room Migration (`1 -> 2`) + WorkManager + Pipeline + MockWebServer + Robolectric Compose E2E Tests (`gradle :app:testDebugUnitTest`): **PASS (۸۶/۸۶ تست موفق — ۲۳ تست جدید Stage 4 + ۶۳ تست حفظ‌شدهٔ Stage 1 تا ۳)**
  - Android Lint (`gradle :app:lintDebug`): **PASS (۰ خطا)**
  - Instrumented Tests (`connectedDebugAndroidTest`): **NOT RUN** (نبود Emulator/ADB در محیط ابری)

---

### مرحلهٔ ۴.۱ — تثبیت مستقل نسخهٔ `v0.4.1` — **در حال اجرا 🔧**
- اصلاح CI برای ساخت keystore موقت Debug بدون افزودن کلید انتشار به مخزن.
- جلوگیری از بازنویسی وضعیت `CANCELLED` توسط به‌روزرسانی دیررس پیشرفت.
- انتقال اتمیک و شرطی وضعیت دانلود به `CANCELLED` پیش از توقف WorkManager، بدون امکان تبدیل وظیفهٔ تکمیل‌شده به لغوشده.
- اصلاح ذخیره‌سازی Slug رفع‌تداخل‌شدهٔ شعر و تست رگرسیون برای برخورد منبع دستی/گنجور.
- تکمیل Attribution و تفکیک مجوز کد سرویس از حقوق متن شعرها.
- اصلاح README و مقادیر مستندات.
- معیار خروج: Build + تمام Unit/Robolectric tests + Lint سبز در CI و بازبینی PR.

### مرحله ۵ — جست‌وجوی واقعی فارسی، نشانه‌گذاری و تنظیمات مطالعه (`v0.5.0`) — **پس از تثبیت ۴.۱ ⏭️**
- افزودن جست‌وجوی تمام‌متن آفلاین (FTS4/FTS5 + Migration تست‌شدهٔ `2 -> 3`) بر پایهٔ `PersianTextNormalizer`
- امکان نشانه‌گذاری اشعار (`Bookmarks`) و دسترسی سریع از کتابخانه
- تنظیمات مطالعه (اندازهٔ قلم شعر، نمایش شماره‌بیت، فاصلهٔ خطوط) با ذخیره در `DataStore Preferences`

---

### مرحله ۶ — یکپارچه‌سازی نهایی، بازبینی و بسته‌بندی (`v1.0.0`)
- ممیزی کامل عملکرد، دسترس‌پذیری (Accessibility/TalkBack)، RTL و خوانایی در هر چهار تم
- بررسی امنیت، حریم خصوصی، مجوزها و رعایت کامل سیاست‌های انتشار اندروید
- اجرای نهایی Build، تمام تست‌ها و Android Lint بدون خطا
- به‌روزرسانی کامل `README.md`، `CHANGELOG.md` و تحویل کامل برای انتقال نهایی به GitHub
