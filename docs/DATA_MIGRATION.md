# مهاجرت منبع داده به بسته‌های chameh-data

> مرجع اجرایی: ایشو #79 و `DATA_SOURCE_MIGRATION_PLAN.md`. وضعیت: **BundleDataSource فاز اول پیاده‌سازی شده ولی با پرچم `CHAMEH_BUNDLE_DATA_ENABLED=false` به‌صورت پیش‌فرض خاموش است**؛ Release داده و فعال‌سازی **NOT RUN** است، اپ فعلاً از Ganjoor API می‌گیرد و نباید به منبع منتشرنشده وابسته شود. کاتالوگ و انتخاب مجموعه روی API می‌ماند چون manifest فعلی فهرست مجموعه‌ها را ندارد.

## قالب بسته و انطباق با staging

بستهٔ هر شاعر `<slug>.ndjson.gz` با رکوردهای `meta/collection/poem` و همان نام فیلدهای staging فعلی (`ganjoorId/catId/poemId/p/t/h1/h2`) است. مسیر کم‌تغییر: دانلود gzip ← بررسی SHA-256 ← بازکردن و فیلتر بر اساس catIdهای انتخاب‌شده در همان فایل staging ← `verifyAndBuildBundle` و `importPoetBundle` موجود. Worker، DownloadRepository، Room، UI و قرارداد executor در فاز اول دست نمی‌خورند.

`manifest.json` فعلی فقط اطلاعات سطح شاعر و شمارنده دارد و فهرست مجموعه‌ها، `rootCatId`، توضیح، تصویر و سال‌ها را ندارد؛ پس کاتالوگ و انتخاب مجموعه را نمی‌توان از آن تغذیه کرد. یا manifest به‌صورت افزایشی گسترش می‌یابد، یا فاز اول فقط اجرای دانلود بسته‌ای و کاتالوگ روی API می‌ماند (ترتیب پیشنهادی ممیزی: هر دو، مرحله‌ای).

## شرط‌های حفظ Bookmark

1. `sourceType` در همهٔ سطوح دقیقاً `"ganjoor"` بماند.
2. `sourceId`های شاعر/مجموعه/شعر همان شناسه‌های عددی API باشند (نمونه‌گیری در چند شاعر، نه فقط حافظ).
3. catId مجموعهٔ هر شعر با API یکی باشد؛ جابه‌جایی بین مجموعه‌ها ردیف تازه می‌سازد.
4. prune اضافه نشود؛ حذف آبشاری Bookmark را از بین می‌برد.

با این شرط‌ها Migration تازهٔ Room لازم نیست. تفاوت‌های معنایی کوچک API و بسته (نام از Nickname، slug از سگمنت آخر URL، تصویر فقط HTTPS، excerpt از بیت اول، رد شعر بی‌بیت، dedupe سراسری در برابر محلی) باید آگاهانه تست و پذیرفته شوند.

## گیت داده و حقوق

- فقط دادهٔ `ganjoor-data`؛ هرگز Ganjoor Desktop. رعایت CC BY-NC-SA 4.0، غیرتجاری بودن، attribution و NOTICE/LICENSE؛ خلاصه‌های AI وارد بسته نشوند.
- allowlist اولیه پنج شاعر: hafez, saadi, moulavi, khayyam, ferdousi.
- ممیزی منابع chameh-data ثبت و PR #4 آن مرج شده، اما `approvedSourceNames=[]` به علت حقوقی خالی است و builder در این حالت از انتشار خودداری می‌کند؛ ساخت بسته و Release **NOT RUN**.
- بررسی `literary-sources.json` و `SourceName` هر شعر پیش از تأیید هر منبع لازم است؛ وضعیت نامشخص هرگز خودکار مجاز نیست.

## رفتار خطا و fallback (پیاده‌سازی‌شده در فاز اول)

- شاعر خارج از manifest یا manifest در دسترس نیست (404/شبکه/timeout/5xx پس از retry محدود داخلی): fallback به API.
- فایل بسته 404/408/429/5xx یا قطع شبکه/timeout: retry محدود داخلی، سپس Transient و retry Worker؛ پس از سقف تلاش، FAILED با پیام فارسی. fallback خودکار به API در همان تسک انجام نمی‌شود.
- SHA نامعتبر، قالب/schema/license/upstream/attribution ناشناخته، شمارش ناهم‌خوان یا نقض سقف‌ها: Permanent، بدون fallback خاموش و بدون import؛ دادهٔ قبلی و Bookmark دست‌نخورده می‌مانند.
- manifest فقط از HTTPS و URL ثابت (`CHAMEH_BUNDLE_BASE_URL`)؛ `entry.file` باید دقیقاً `<slug>.ndjson.gz` باشد و به پایهٔ ثابت چسبانده می‌شود، نه URL دلخواه از manifest. ریدایرکت https به http رد می‌شود. سقف حجم manifest (۱ مگابایت)/بستهٔ فشرده/بازشده، طول خط و نسبت فشردگی اعمال می‌شود و اندازه و SHA-256 و شمارش رکوردها با manifest تطبیق داده می‌شود.
- پیشرفت جعلی ساخته نمی‌شود؛ در دانلود فقط بایت واقعی و پس از فیلتر شمارنده‌های دقیق گزارش می‌شوند و `payloadBytes` مسیر بسته بایت فشردهٔ دانلودشده است.
- نسخهٔ بستهٔ واردشده (schema/format/upstreamCommit/license/attribution/SHA-256) پس از commit تراکنش در فایل خصوصی `bundle/bundle-versions.json` ثبت می‌شود؛ اسکیمای Room و Migration تغییر نکرده است.
- allowlist پنج شاعر در اعتبارسنجی manifest اعمال می‌شود؛ گسترش آن تصمیم حقوقی جدا می‌خواهد.

## ترتیب تحویل

مرحلهٔ ۰ داده (source_policy، Release، SHA، نمونه‌گیری شناسه) ← پیاده‌سازی خاموش‌به‌صورت‌پیش‌فرض و تست‌های فیلتر/خرابی/idempotency/محدودیت/لغو و اثبات Bookmark و fallback و Emulator با MockWebServer (**انجام‌شده در کد و CI؛ نمونه‌گیری شناسهٔ واقعی و Release داده NOT RUN**) ← کاتالوگ بسته‌ای پس از گسترش manifest ← فعال‌سازی و 1.1.0 فقط با تأیید مالک و طبق [RELEASE_PROCESS.md](RELEASE_PROCESS.md) پس از Release واقعی داده. آزمون‌ها: [TEST_STRATEGY.md](TEST_STRATEGY.md).
