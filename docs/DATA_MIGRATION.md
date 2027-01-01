# مهاجرت منبع داده به بسته‌های chameh-data

> مرجع اجرایی: ایشو #79 و `DATA_SOURCE_MIGRATION_PLAN.md`. وضعیت: **پیاده‌سازی BundleDataSource و Release داده NOT RUN**؛ اپ فعلاً از Ganjoor API می‌گیرد و نباید به منبع منتشرنشده وابسته شود.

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

## رفتار خطا و fallback (پیشنهاد ممیزی، نیازمند تأیید محصول)

- شاعر خارج از manifest یا manifest در دسترس نیست: fallback به API.
- فایل بسته 404 یا قطع شبکه: Transient و retry Worker؛ پس از سقف تلاش، FAILED با پیام فارسی.
- SHA نامعتبر، قالب/schema/license ناشناخته یا نقض سقف‌ها: Permanent، بدون fallback خاموش و بدون import.
- manifest فقط از HTTPS و URL ثابت؛ `entry.file` اعتبارسنجی‌شده (فقط basename) به پایهٔ ثابت چسبانده می‌شود، نه URL دلخواه از manifest. سقف حجم manifest/بسته/بازشده، طول خط و نسبت فشردگی لازم است.
- پیشرفت جعلی ساخته نمی‌شود؛ شمارنده‌ها پس از فیلتر گزارش می‌شوند.

## ترتیب تحویل

مرحلهٔ ۰ داده (source_policy، Release، SHA، نمونه‌گیری شناسه) ← پیاده‌سازی خاموش‌به‌صورت‌پیش‌فرض و تست‌های فیلتر/خرابی/idempotency/محدودیت/لغو ← اثبات Bookmark و fallback و Emulator با MockWebServer ← کاتالوگ بسته‌ای پس از گسترش manifest ← فعال‌سازی و 1.1.0 فقط با تأیید مالک. آزمون‌ها: [TEST_STRATEGY.md](TEST_STRATEGY.md).
