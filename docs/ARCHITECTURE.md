# معماری چامه (وضعیت 1.0.1)

> خلاصهٔ اجرایی بر پایهٔ ممیزی معماری مرحلهٔ صفر و کد `main`. اسناد جزئی موجود حفظ می‌شوند: `DATA_ARCHITECTURE.md`، `DOWNLOAD_ARCHITECTURE.md`، `IMPORT_PIPELINE.md`، `GANJOOR_SOURCE.md`، `UI_ARCHITECTURE.md` و `DATA_SOURCE_MIGRATION_PLAN.md` (برخی عنوان تاریخی v0.4.0 دارند).

## ساختار

- تک‌ماژول `:app`، پکیج `ir.chameh.app`، Kotlin + Jetpack Compose + Material 3، `minSdk=26`، `targetSdk=36`، Java 17.
- لایه‌ای سبک بدون Hilt؛ DI دستی و lazy در `ChamehApplication`.
- `domain/` مدل‌ها و قراردادهای Repository و نرمال‌سازی/جست‌وجوی فارسی، بدون وابستگی Android/Room/Retrofit.
- `data/local/` Room اسکیما ۴ (Migrationهای 1→2→3→4، بدون destructive fallback، `exportSchema=true`)، DAOها و `LibraryRepositoryImpl.importPoetBundle` تراکنشی.
- `data/remote/` Ganjoor API با Retrofit/Moshi/OkHttp، نگاشت سخت‌گیرانه و خطاهای تایپ‌دار فارسی.
- `data/download/` orchestration دانلود: `GanjoorImportPipeline`، Worker و Scheduler در WorkManager، `DownloadRepositoryImpl`.
- `features/` صفحه‌ها و ViewModelها (کاتالوگ، دانلودها، کتابخانه، خواننده، جست‌وجو، نشانه‌ها، تنظیمات و…)؛ `core/settings` با DataStore Preferences و `core/ui/theme` با چهار تم.
- مجوزها فقط `INTERNET` و `ACCESS_NETWORK_STATE`؛ `allowBackup=false`.

## هویت پایدار و Bookmark

هویت منبع در هر سه سطح شاعر/مجموعه/شعر زوج `(sourceType, sourceId)` است و فعلاً همیشه `("ganjoor", شناسهٔ عددی گنجور)`. Bookmark فقط به `poems.id` محلی وصل است و حذف شعر آن را cascade حذف می‌کند؛ پس حفظ Bookmark یعنی همان ردیف poem پیدا و درجا update شود. هر منبع تازه (بسته) باید همین `sourceType` و شناسه‌ها را بنویسد، وگرنه ردیف موازی ساخته می‌شود. جزئیات و ریسک‌ها: [DATA_MIGRATION.md](DATA_MIGRATION.md).

## جریان دانلود فعلی

کاتالوگ و جزئیات از API ← ثبت تسک و جلوگیری از تسک فعال تکراری ← WorkManager (قید شبکه، backoff، unique per poet) ← کشف BFS چرخه‌امن دسته‌ها (سقف ۵۰۰ دسته و ۵۰٬۰۰۰ شعر) ← staging NDJSON در `cacheDir/ganjoor_staging` ← `verifyAndBuildBundle` (راستی‌آزمایی کامل و شمارنده‌ها) ← import تراکنشی با rollback کامل ← پاک‌سازی staging در `finally`. لغو کاربر در DB برندهٔ مسابقه است و پیشرفت دیررس تسک لغوشده را زنده نمی‌کند. دانلود شعرها در مسیر API ترتیبی و N+1 است؛ انگیزهٔ اصلی بسته‌ها همین است.

## بدهی و ریسک‌های شناخته‌شده

- نام‌گذاری Ganjoor-محور در همهٔ لایه‌ها؛ تغییر نام اسکیما پرریسک است و در مهاجرت بسته دست نمی‌خورد.
- فایل‌های بزرگ (DownloadsScreen، Pipeline، PoemReaderScreen و…)؛ منطق بسته نباید بدون استخراج verifier به Pipeline اضافه شود.
- دو فناوری JSON (Moshi برای API، org.json برای staging/انتخاب‌ها).
- import فقط upsert می‌کند و دادهٔ کهنه را prune نمی‌کند؛ متادیتا در update کامل بازنویسی می‌شود.
- کش کاتالوگ/manifest، provenance نسخهٔ داده و resume دانلود وجود ندارد.
- قالب AI Studio در build و Compose BOM قدیمی‌تر نسبت به بقیه در بازبینی #12 باید دیده شود.
- هیچ TODO/FIXME/XXX/HACK در ممیزی مرحلهٔ صفر در کد و مستندات یافت نشد.
