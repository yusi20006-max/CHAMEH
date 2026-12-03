# گزارش تثبیت و راستی‌آزمایی مرحلهٔ چهارم چامه (Chameh v0.4.0 Stage 4 Stabilization Report)

این سند گزارش رسمی تثبیت، ممیزی و رفع ایرادات مستقل مرحلهٔ چهارم اپلیکیشن **چامه (Chameh v0.4.0 — Ganjoor Content Import & Offline Downloads)** است. تمامی موارد بازبینی‌شده طبق دستورالعمل‌های ممیزی مستقل انجام شده و با موفقیت Build، Test و تأیید شدند.

---

## ۱. خلاصه‌ی دستاوردها و اصلاحات تثبیتی

در این مرحله، بر اساس ممیزی مستقل، موارد زیر با بالاترین دقت اصلاح و مستند شدند:

1. **رفع Race Condition در لغو دانلود (اولویت P1):**
   - اصلاح متدهای `markCompleted`، `markFailed` و `markStatus` در `DownloadTaskDao.kt` به شکلی که شرط `WHERE id = :taskId AND status != 'CANCELLED'` را اعمال می‌کنند. این امر از بازنویسی وضعیت لغو شده توسط عملیات پس‌زمینه در حال اجرا جلوگیری می‌کند.

2. **ایزوله‌سازی منابع در واردسازی (Source Isolation - P2):**
   - به‌روزرسانی `LibraryRepositoryImpl.importPoetBundle` برای جست‌وجوی دقیق و تفکیک‌شده بر اساس `(sourceType, sourceId)` و پیشگیری از برخورد Slugها میان شاعران دستی (`manual`) و گنجوری (`ganjoor`). در صورت تشابه نامک، پسوند منبع یا شناسه به صورت امن اعمال می‌شود.

3. **تطابق مقادیر ثابت مستندات با کد واقعی:**
   - به‌روزرسانی مستندات `docs/DOWNLOAD_ARCHITECTURE.md` و `docs/IMPORT_PIPELINE.md` با مقادیر دقیق اجرایی در کد:
     - `MAX_WORK_ATTEMPTS = 2`
     - `MAX_CATEGORIES_PER_COLLECTION = 500`
     - `MAX_POEMS_PER_TASK = 50_000`

4. **شفاف‌سازی مجوز نرم‌افزار، محتوا و انتساب:**
   - ویرایش `docs/GANJOOR_SOURCE.md` و صفحهٔ درباره (`AboutScreen.kt`) برای تفکیک صریح مجوز نرم‌افزار GanjoorService (GPL-3.0) از محتوای شعر کلاسیک (عمومی / Public Domain) و آثار معاصر تحت کپی‌رایت، همراه با انتساب دقیق به پروژهٔ گنجور (ganjoor.net).

---

## ۲. وضعیت نهایی تست‌ها و پایداری (Verification Summary)

تمام ۸۶ تست واحد، پایگاه داده (Room Migration `1 -> 2`)، لولهٔ واردسازی، MockWebServer، WorkManager و رابط کاربری Robolectric بدون خطا اجرا و با موفقیت تأیید شدند:

- **تعداد کل تست‌های موفق:** **۸۶ / ۸۶ تاییدشده (`gradle :app:testDebugUnitTest`)**
- **وضعیت کامپایل دیباگ (`compile_applet`):** **موفق (SUCCESS)**
- **خطایابی اندروید (`gradle :app:lintDebug`):** **۰ خطا، ۰ هشدار (0 Errors, 0 Warnings)**

---

## ۳. وضعیت نقشهٔ راه (Roadmap Status)

- **مرحله ۱ (v0.1.0):** تکمیل‌شده ✅
- **مرحله ۲ (v0.2.0):** تکمیل‌شده ✅
- **مرحله ۳ (v0.3.0):** تکمیل‌شده ✅
- **مرحله ۴ (v0.4.0 + Stabilization):** تکمیل‌شده و تثبیت‌شده ✅
- **مرحله ۵ (v0.5.0):** آماده برای آغاز جست‌وجوی تمام‌متن و نشانه‌گذاری (جست‌وجوی FTS + Migration نسخهٔ `2 -> 3`).
