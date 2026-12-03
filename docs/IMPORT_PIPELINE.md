# معماری خط لولهٔ راستی‌آزمایی و Import اتمیک (`v0.4.0`)

این سند سازوکار دریافت ایمن، فایل‌بندی موقت (`Staging`)، اعتبارسنجی کامل پیش از لمس پایگاه داده و درج اتمیک محتوای گنجور در `GanjoorImportPipeline` را شرح می‌دهد.

---

## ۱. مراحل اجرای `GanjoorImportPipeline`

کل فرآیند دریافت هر وظیفه به ۵ فاز پیاپی تقسیم می‌شود که کوچک‌ترین خطایی در فازهای ۱ تا ۴ هیچ داده‌ای را وارد `ChamehDatabase` نمی‌کند:

1. **فاز ۱ — دریافت فرادادهٔ شاعر:** فراخوانی `ganjoorRepository.fetchPoetDetail(ganjoorPoetId)` و دریافت مشخصات شاعر (`RemotePoetSummary`) به‌همراه فهرست گره‌های مجموعه.
2. **فاز ۲ — پیمایش بدون چرخهٔ درخت زیربخش‌ها (`traverseCategoryTree`):**
   - استفاده از جست‌وجوی سطح‌به‌سطح (`BFS` با `ArrayDeque`) و مجموعهٔ `visitedCats` برای پیشگیری از حلقه‌های نامتناهی در دسته‌بندی‌های تو در تو.
   - یکتاسازی اشعار هر مجموعه با `seenPoemIds` و محدودیت ایمنی `MAX_CATEGORIES_PER_COLLECTION = 250` و `MAX_POEMS_PER_TASK = 25_000`.
3. **فاز ۳ — دریافت جریانی اشعار و ذخیره در فایل موقت (`ganjoor_staging`):**
   - هر شعر به‌صورت ترتیبی دریافت و ابیات آن با `GanjoorMappers.mapVersesToImportInputs` به `VerseImportInput` تبدیل می‌شوند.
   - رکوردهای متادیتا، مجموعه و شعر خط‌به‌خط در قالب NDJSON (`UTF-8`) در `cacheRootDir/ganjoor_staging/<safeTaskId>.ndjson` نوشته می‌شوند (`BufferedWriter`) تا رم دستگاه با انباشت هزاران شعر اشباع نشود.
   - نام فایل موقت پیش از ساخت با `resolveSafeStagingFile` ضدعفونی و مسیر `canonicalFile` از نظر قرارداشتن درون `stagingDir` بررسی می‌شود (پیشگیری از Path Traversal).
4. **فاز ۴ — راستی‌آزمایی کامل پیش از تراکنش (`verifyAndBuildBundle`):**
   - وضعیت وظیفه به `VERIFYING` تغییر می‌یابد و فایل موقت خط‌به‌خط بازخوانی می‌شود.
   - وجود متادیتای معتبر شاعر، یکتایی شناسه‌ها و `slug` مجموعه‌ها و اشعار، تطابق شمارش کل (`expectedCollections`، `expectedPoems`، `expectedVerses`)، پیوسته بودن `position` ابیات (`0..n-1`) و غیرخالی بودن متن تمام ابیات بررسی می‌شود.
   - در صورت کوچک‌ترین تناقض، فایل موقت در `finally` حذف و پیام `PermanentFailure` ثبت می‌شود؛ **هیچ رکوردی در دیتابیس کتابخانه تغییر نمی‌کند.**
5. **فاز ۵ — درج اتمیک در Room (`importPoetBundle`):**
   - با تأیید کامل ساختار، بستهٔ نهایی (`PoetImportBundle`) به `LibraryRepository.importPoetBundle` تحویل داده می‌شود که تمام درج‌ها و به‌روزرسانی‌های شاعر، مجموعه‌ها، اشعار و دسته‌های ۵۰۰تایی ابیات را داخل `database.withTransaction` اجرا می‌کند.
   - در صورت خطا در لایهٔ Room، کل تراکنش خودکار Rollback می‌شود و `finally` فایل موقت `ganjoor_staging` را پاک می‌کند.

---

## ۲. همزمانی ایمن، تکرارپذیری (Idempotency) و حذف

- **بدون تکرار در دانلود مجدد:** به‌دلیل نگاشت `sourceType = "ganjoor"` و `sourceId = ganjoorId.toString()` در هر سه سطح شاعر، مجموعه و شعر، دانلود مجدد همان شاعر یا تکمیل مجموعه‌های باقیماندهٔ او رکوردهای موجود را درجا به‌روزرسانی (`upsert`) می‌کند و شناسه‌های `poet_id` / `collection_id` محلی برای صفحهٔ شعرخوان پایدار می‌مانند.
- **پاک‌سازی قطعی فایل‌های موقت:** بلوک `finally` در `GanjoorImportPipeline.execute` در همهٔ حالات (`Success`، `Cancelled`، `TransientFailure`، `PermanentFailure` و `CancellationException`) فایل موقت وظیفه را از کش خصوصی برنامه پاک می‌کند.
- **حذف ایزوله‌شده:** هنگام حذف از بخش «مدیریت دانلودها»، تنها ردیف‌های با `source_type = "ganjoor"` حذف می‌شوند و هیچ اثری بر داده‌های سایر منابع وارد نمی‌شود.
