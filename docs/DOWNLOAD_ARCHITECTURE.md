# معماری مدیریت دانلودهای پایدار (`v0.4.0`)

این سند طراحی صف دریافت پس‌زمینه، ماندگاری وضعیت کارها در **Room (نسخهٔ ۲)**، سیاست‌های زمان‌بندی **WorkManager** و بازیابی خودکار دانلودها پس از بسته شدن برنامه در **چامه** را مستند می‌کند.

---

## ۱. جدول `download_tasks` و Migration نسخهٔ `1 -> 2`

در نسخهٔ دوم `ChamehDatabase`، جدول `download_tasks` (`DownloadTaskEntity`) بدون تغییر در چهار جدول کتابخانه (`poets`، `collections`، `poems`، `verses`) اضافه شده است:

- **ستون‌های کلیدی:** `id` (`PRIMARY KEY`)، `source_type` (`"ganjoor"`)، `ganjoor_poet_id`، `poet_name`، `scope` (`ALL_COLLECTIONS` / `SELECTED_COLLECTIONS`)، `selected_collections_json`، `selected_collections_label`، `total_available_collections`، `status`، شمارنده‌های واقعی (`processed_collections`، `total_collections`، `processed_poems`، `total_poems`، `processed_verses`)، `payload_bytes`، `error_message`، `local_poet_id`، `created_at`، `updated_at`، `completed_at`.
- **ایندکس‌ها:**
  - `index_download_tasks_status`
  - `index_download_tasks_ganjoor_poet_id_status`
  - `index_download_tasks_updated_at`
- **Migration صریح (`ChamehDatabase.MIGRATION_1_2`):**
  - تنها `download_tasks` و سه ایندکس آن را ایجاد می‌کند.
  - سیاست `fallbackToDestructiveMigration` در اپلیکیشن غیرفعال است و هر دو اسکیمای `1.json` و `2.json` با `MigrationTestHelper` در تست‌های خودکار اعتبارسنجی می‌شوند.

---

## ۲. چرخهٔ حیات و وضعیت‌های واقعی (`DownloadStatus`)

| وضعیت | معنا | فعال (`isActive`) |
| --- | --- | --- |
| `QUEUED` | در صف انتظار اجرای WorkManager | بله |
| `DOWNLOADING` | در حال کشف زیربخش‌ها و دریافت شعرها به فایل موقت | بله |
| `VERIFYING` | راستی‌آزمایی کامل ساختار فایل موقت پیش از Import | بله |
| `IMPORTING` | درج تراکنشی در Room | بله |
| `RETRYING` | خطای موقت شبکه/سرور و انتظار برای تلاش مجدد خودکار | بله |
| `COMPLETED` | Import موفق و ثبت نهایی در کتابخانه | خیر |
| `CANCELLED` | لغو شده توسط کاربر (بدون اثر ناقص در دیتابیس) | خیر |
| `FAILED` | خطای دائمی یا اتمام سقف تلاش‌ها، قابل Retry دستی | خیر |

### اصول شفافیت پیشرفت (بدون مقدار ساختگی)
- `realProgressFraction` در `DownloadTask` **تنها زمانی** مقدار عددی `[0f..1f]` برمی‌گرداند که `totalPoems > 0` باشد؛ در فاز کشف اولیه یا نامشخص بودن تعداد کل شعرها، `null` برمی‌گردد تا نوار پیشرفت به‌شکل نامعین (Indeterminate) نمایش داده شود.
- `payloadBytes` منحصراً برابر طول واقعی فایل موقت نوشته‌شده روی دیسک (`stagingFile.length()`) است و هیچ‌گونه حجم تخمینی یا ساختگی تولید نمی‌شود.

---

## ۳. زمان‌بندی پس‌زمینه (`WorkManager` + `GanjoorDownloadWorker`)

- **کلاس زمان‌بند:** `WorkManagerDownloadScheduler` (از طریق واسط `DownloadWorkScheduler`)
- **قید شبکه:** `NetworkType.CONNECTED`
- **سیاست یکتایی (`UniqueWork`):** `ganjoor_download_poet_<ganjoorPoetId>` با `ExistingWorkPolicy.REPLACE`
- **سیاست Backoff:** `BackoffPolicy.EXPONENTIAL` با شروع `15` ثانیه و سقف تلاش مجدد `MAX_WORK_ATTEMPTS = 2` (`GanjoorDownloadWorker`).
- **جلوگیری از کارهای تکراری:** `DownloadRepositoryImpl.enqueueDownload` تحت `Mutex` بررسی می‌کند آیا برای همان `(sourceType, ganjoorPoetId)` کاری در وضعیت فعال وجود دارد یا خیر؛ در صورت وجود، `EnqueueDownloadResult.DuplicateActive` برگردانده می‌شود.

---

## ۴. لغو، خطاهای موقت/دائمی و بازیابی در شروع برنامه

1. **لغو (Cancellation):** کاربر با فشردن لغو، هم کار WorkManager را Cancel می‌کند و هم وضعیت رکورد را به `CANCELLED` تغییر می‌دهد. حلقهٔ اجرا در هر شعر و زیربخش هم `isStopped`/`CancellationException` و هم وضعیت دیتابیس را چک می‌کند و در بلوک `finally` فایل موقت پاک می‌شود.
2. **تمایز خطای موقت از دائمی (`DownloadExecutionOutcome`):**
   - `TransientFailure` (`Offline`، `Timeout`، HTTP `429` و `5xx`): اگر `runAttemptCount < MAX_RUN_ATTEMPTS` باشد به وضعیت `RETRYING` منتقل و `Result.retry()` به WorkManager برگردانده می‌شود.
   - `PermanentFailure` (`404`، خطای ساختار یا اتمام سقف تلاش‌ها): به `FAILED` همراه با پیام فارسی ثبت می‌شود و دکمهٔ «تلاش مجدد» در دسترس قرار می‌گیرد.
3. **بازیابی هنگام راه‌اندازی (`recoverInterruptedTasks`):**
   - در `ChamehApplication.onCreate` درون یک Coroutine در `Dispatchers.IO` اجرا می‌شود.
   - برای کارهایی که در دیتابیس هنوز فعال‌اند ولی کار متناظرشان در WorkManager وجود ندارد (`QUEUED`/`RETRYING` یا `DOWNLOADING`/`VERIFYING`/`IMPORTING` ناتمام بر اثر کشته شدن فرآیند)، وضعیت به‌شکل تمیز به `QUEUED` با شمارنده‌های صفر بازنشانی و دوباره در `WorkManager` زمان‌بندی می‌شود.

---

## ۵. ایزوله‌سازی کامل حذف محتوا

- `deleteDownloadedCollection` و `deleteDownloadedPoet` پیش از هر حذفی بررسی می‌کنند `sourceType == "ganjoor"` باشد؛ آثار دستی یا سایر منابع (`manual`, `local`) هرگز حذف نمی‌شوند.
- حذف آخرین مجموعهٔ یک شاعر گنجوری، خود رکورد شاعر و `download_tasks` مرتبط با آن را نیز درون یک `database.withTransaction` حذف می‌کند و اطلاعات `selectedCollectionsJson` کارهای باقیمانده را به‌روز نگه می‌دارد.
