# معماری لایهٔ دادهٔ چامه (`v0.4.0`)

این سند تصمیمات معماری، ساختار پایگاه دادهٔ محلی **Room (نسخهٔ ۲)**، الگوی Repository، قوانین نرمال‌سازی متن فارسی، جدول صف دانلودها و Migration رسمی را در **چامه** مستند می‌کند.

---

## ۱. ساختار لایه‌ها

لایهٔ داده به‌صورت مستقل از Jetpack Compose و رابط کاربری طراحی شده و به سه بخش `domain`، `data/local` و `data/download` تفکیک شده است:

```text
ir.chameh.app/
├── domain/
│   ├── model/        # Poet, Collection, Poem, Verse, LibraryStats, ImportModels, GanjoorCatalogModels, DownloadModels
│   ├── repository/   # LibraryRepository, GanjoorRepository, DownloadRepository
│   └── text/         # PersianTextNormalizer (خالص و بدون وابستگی به Android)
├── data/local/
│   ├── entity/       # PoetEntity, CollectionEntity, PoemEntity, VerseEntity, DownloadTaskEntity
│   ├── dao/          # PoetDao, CollectionDao, PoemDao, VerseDao, DownloadTaskDao
│   ├── database/     # ChamehDatabase (v2 + MIGRATION_1_2), DatabaseModule, converters/DatabaseConverters
│   ├── mapper/       # LibraryMappers, DownloadTaskMapper
│   └── repository/   # LibraryRepositoryImpl
└── data/download/    # DownloadRepositoryImpl, DownloadWorkScheduler, GanjoorDownloadWorker, GanjoorImportPipeline
```

---

## ۲. مدل‌های داده و روابط پایگاه داده

پایگاه دادهٔ محلی در فایل `chameh_library.db` (**نسخهٔ `2`**) دارای چهار جدول کتابخانه و یک جدول پایدار مدیریت دانلود است:

```text
poets (1) ──< collections (1) ──< poems (1) ──< verses (N)
download_tasks (صف و سابقهٔ مستقل کارهای دریافت)
```

| جدول | کلید اصلی | کلید خارجی و رفتار حذف | ایندکس‌ها و محدودیت‌های یکتایی |
| --- | --- | --- | --- |
| `poets` | `id` (`AUTOINCREMENT`) | — | `UNIQUE(slug)`, `UNIQUE(source_type, source_id)`, `INDEX(normalized_name)`, `INDEX(sort_order, id)` |
| `collections` | `id` (`AUTOINCREMENT`) | `poet_id -> poets(id)` (`CASCADE`) | `UNIQUE(poet_id, slug)`, `UNIQUE(poet_id, source_type, source_id)`, `INDEX(poet_id, sort_order, id)`, `INDEX(normalized_title)` |
| `poems` | `id` (`AUTOINCREMENT`) | `collection_id -> collections(id)` (`CASCADE`) | `UNIQUE(collection_id, slug)`, `UNIQUE(collection_id, source_type, source_id)`, `INDEX(collection_id, sort_order, id)`, `INDEX(normalized_title)` |
| `verses` | `id` (`AUTOINCREMENT`) | `poem_id -> poems(id)` (`CASCADE`) | `UNIQUE(poem_id, position)` (جست‌وجوی تمام‌متن ابیات در مرحلهٔ ۵ با FTS پیاده‌سازی می‌شود، نه با ایندکس حجیم B-Tree روی کل متن بیت) |
| `download_tasks` | `id` (`TEXT`) | — | `INDEX(status)`, `INDEX(ganjoor_poet_id, status)`, `INDEX(updated_at)` |

### نکات کلیدی طراحی
- **تفکیک شناسهٔ داخلی از شناسهٔ منبع داده:** `id` صرفاً شناسهٔ داخلی SQLite است، در حالی که `slug` و فیلدهای اختیاری `source_type`/`source_id` (در هر سه سطح شاعر، مجموعه و شعر) امکان ورود و به‌روزرسانی مجدد از چند منبع مختلف (از جمله `"ganjoor"`) را بدون تداخل شناسه‌ها، بدون ایجاد رکورد تکراری و با حذف کاملاً ایزوله‌شدهٔ هر منبع فراهم می‌کنند.
- **ساختار منعطف `Verse`:** فیلد `text` متن کامل بیت یا سطر را نگه می‌دارد و `first_hemistich` و `second_hemistich` اختیاری (`nullable`) هستند تا علاوه بر اشعار کلاسیک دو‌مصراعی، اشعار نیمایی، سپید و ساختارهای نامتقارن فارسی نیز بدون اجبار و تحریف ذخیره شوند.
- **پرهیز از `OnConflictStrategy.REPLACE` در جداول والد:** در SQLite، دستور `REPLACE` معادل `DELETE + INSERT` است و با وجود `ON DELETE CASCADE` باعث پاک‌شدن ناخواستهٔ کل زیرمجموعه‌ها می‌شود. تمام DAOهای کتابخانه از `OnConflictStrategy.ABORT` استفاده می‌کنند و به‌روزرسانی هنگام Import ابتدا بر اساس `(source_type, source_id)` و سپس `slug` به‌صورت درجا (`update`) داخل Transaction انجام می‌شود.
- **اجرای `PRAGMA foreign_keys = ON`:** در `DatabaseModule` هنگام بازشدن دیتابیس تضمین می‌شود تا هیچ رکورد یتیمی امکان درج نداشته باشد.

---

## ۳. قوانین نرمال‌سازی متن فارسی (`PersianTextNormalizer`)

**اصل کلیدی:** متن اصلی شعر، عنوان و نام شاعر هرگز به‌صورت مخرب تغییر نمی‌کند. خروجی نرمال‌ساز صرفاً در ستون‌های `normalized_*` برای مقایسه، ایندکس و جست‌وجو ذخیره می‌شود.

قواعد به‌ترتیب اجرا:
1. نرمال‌سازی Unicode با فرم `NFC`.
2. حذف نویسه‌های کنترلی نامرئی (BOM، نشانگرهای جهت متن، Soft Hyphen و اتصال مجازی `ZWJ / U+200D` بدون شکستن کلمه).
3. حذف اعراب و نشانه‌های حرکت‌گذاری عربی/فارسی (فتحه، کسره، ضمه، تشدید، سکون، تنوین و ...).
4. حذف کشیدهٔ عربی (`ـ` / Tatweel).
5. یکسان‌سازی حروف: `ي`/`ى` ← `ی`، `ك` ← `ک`، `ۀ`/`ة` ← `ه`، `أ`/`إ`/`ٱ` ← `ا`، `ؤ` ← `و` (با حفظ تمایز `آ` از `ا`) و یکسان‌سازی ارقام فارسی/عربی به `0-9`.
6. **سیاست نیم‌فاصله (ZWNJ / `\u200C`):** در متن نرمال‌شده، نیم‌فاصله و تمام انواع فضای سفید به یک فاصلهٔ معمولی (`' '`) تبدیل و فضاهای متوالی ادغام می‌شوند تا جست‌وجوی «می روم» و «می‌روم» نتیجهٔ یکسان بدهد، در حالی که نیم‌فاصلهٔ اصلی در فیلدهای نمایشی کاملاً حفظ می‌شود.

---

## ۴. استراتژی Migration، Schema و تزریق وابستگی (DI)

- **Schema Export:** گزینهٔ `exportSchema = true` فعال است و فایل‌های اسکیما `app/schemas/.../1.json` تا `4.json` تولید شده‌اند. پوشهٔ `schemas` تنها در `debug` assets برای اجرای `MigrationTestHelper` متصل است تا حجم APK نهایی افزایش نیابد.
- **Migration رسمی `1 -> 2`:** `ChamehDatabase.MIGRATION_1_2` جدول `download_tasks` و سه ایندکس آن را ایجاد می‌کند و تمام داده‌های نسخهٔ ۱ را بدون تغییر حفظ می‌کند. استفاده از `fallbackToDestructiveMigration` در کد Production ممنوع است.
- **تزریق وابستگی (DI):** از Singletonهای تنبل (`lazy`) در `ChamehApplication` (`database`, `libraryRepository`, `ganjoorRepository`, `downloadTaskExecutor`, `downloadRepository`) و تزریق سازنده بدون سربار Hilt استفاده می‌شود.

---

## ۵. وضعیت عملکرد و محدودیت‌های فعلی (`0.5.0`)

- پایگاه داده پس از نصب تازه کاملاً خالی است و هیچ دیتای ساختگی ندارد؛ محتوای واقعی با انتخاب کاربر از طریق `GanjoorImportPipeline` و `LibraryRepository.importPoetBundle` (`VERSE_BATCH_SIZE = 500` درون `withTransaction`) وارد می‌شود.
- **نسخهٔ ۳:** جدول مجازی جست‌وجوی تمام‌متن (FTS4) با Migration `2 -> 3` (تصمیم در `docs/PERSIAN_FTS_DECISION.md`).
- **نسخهٔ ۴:** جدول `bookmarks` (کلید خارجی `poem_id -> poems(id)` با `CASCADE`، یکتا روی `poem_id`) با `MIGRATION_3_4` و تست Migration. حذف شاعر یا مجموعهٔ دریافت‌شده، نشانه‌های اشعار آن را هم حذف می‌کند.

