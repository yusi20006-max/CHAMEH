# معماری لایهٔ دادهٔ آفلاین چامه (`v0.2.0`)

این سند تصمیمات معماری، ساختار پایگاه دادهٔ محلی **Room**، الگوی Repository، قوانین نرمال‌سازی متن فارسی و مسیر آماده برای ورود داده‌های آینده (از جمله دیتاست گنجور) را در **چامه** مستند می‌کند.

---

## 1. ساختار لایه‌ها

لایهٔ داده به‌صورت مستقل از Jetpack Compose و رابط کاربری طراحی شده و به دو لایهٔ `domain` و `data/local` تفکیک شده است:

```text
ir.chameh.app/
├── domain/
│   ├── model/        # Poet, Collection, Poem, Verse, LibraryStats, ImportModels
│   ├── repository/   # LibraryRepository (رابط مستقل از پیاده‌سازی)
│   └── text/         # PersianTextNormalizer (خالص و بدون وابستگی به Android)
└── data/local/
    ├── entity/       # PoetEntity, CollectionEntity, PoemEntity, VerseEntity
    ├── dao/          # PoetDao, CollectionDao, PoemDao, VerseDao
    ├── database/     # ChamehDatabase, DatabaseModule, converters/DatabaseConverters
    ├── mapper/       # LibraryMappers (تبدیل Entity <-> Domain)
    └── repository/   # LibraryRepositoryImpl
```

---

## 2. مدل‌های داده و روابط پایگاه داده

پایگاه دادهٔ محلی در فایل `chameh_library.db` (نسخهٔ `1`) با چهار جدول اصلی تعریف شده است:

```text
poets (1) ──< collections (1) ──< poems (1) ──< verses (N)
```

| جدول | کلید اصلی | کلید خارجی و رفتار حذف | ایندکس‌ها و محدودیت‌های یکتایی |
| --- | --- | --- | --- |
| `poets` | `id` (`AUTOINCREMENT`) | — | `UNIQUE(slug)`, `UNIQUE(source_type, source_id)`, `INDEX(normalized_name)`, `INDEX(sort_order, id)` |
| `collections` | `id` (`AUTOINCREMENT`) | `poet_id -> poets(id)` (`CASCADE`) | `UNIQUE(poet_id, slug)`, `UNIQUE(poet_id, source_type, source_id)`, `INDEX(poet_id, sort_order, id)`, `INDEX(normalized_title)` |
| `poems` | `id` (`AUTOINCREMENT`) | `collection_id -> collections(id)` (`CASCADE`) | `UNIQUE(collection_id, slug)`, `UNIQUE(collection_id, source_type, source_id)`, `INDEX(collection_id, sort_order, id)`, `INDEX(normalized_title)` |
| `verses` | `id` (`AUTOINCREMENT`) | `poem_id -> poems(id)` (`CASCADE`) | `UNIQUE(poem_id, position)` (جست‌وجوی تمام‌متن ابیات در مرحلهٔ ۵ با FTS پیاده‌سازی می‌شود، نه با ایندکس حجیم B-Tree روی کل متن بیت) |

### نکات کلیدی طراحی
- **تفکیک شناسهٔ داخلی از شناسهٔ منبع داده:** `id` صرفاً شناسهٔ داخلی SQLite است، در حالی که `slug` و فیلدهای اختیاری `source_type`/`source_id` (در هر سه سطح شاعر، مجموعه و شعر) امکان ورود و به‌روزرسانی مجدد از چند منبع مختلف (مانند گنجور) را بدون تداخل شناسه‌ها و بدون ایجاد رکورد تکراری فراهم می‌کنند.
- **ساختار منعطف `Verse`:** فیلد `text` متن کامل بیت یا سطر را نگه می‌دارد و `first_hemistich` و `second_hemistich` اختیاری (`nullable`) هستند تا علاوه بر اشعار کلاسیک دو‌مصراعی، اشعار نیمایی، سپید و ساختارهای نامتقارن فارسی نیز بدون اجبار و تحریف ذخیره شوند.
- **پرهیز از `OnConflictStrategy.REPLACE` در جداول والد:** در SQLite، دستور `REPLACE` معادل `DELETE + INSERT` است و با وجود `ON DELETE CASCADE` باعث پاک‌شدن ناخواستهٔ کل زیرمجموعه‌ها می‌شود. تمام DAOها از `OnConflictStrategy.ABORT` استفاده می‌کنند و به‌روزرسانی هنگام Import ابتدا بر اساس `(source_type, source_id)` و سپس `slug` به‌صورت درجا (`update`) داخل Transaction انجام می‌شود.
- **اجرای `PRAGMA foreign_keys = ON`:** در `DatabaseModule` هنگام بازشدن دیتابیس تضمین می‌شود تا هیچ رکورد یتیمی امکان درج نداشته باشد.

---

## 3. قوانین نرمال‌سازی متن فارسی (`PersianTextNormalizer`)

**اصل کلیدی:** متن اصلی شعر، عنوان و نام شاعر هرگز به‌صورت مخرب تغییر نمی‌کند. خروجی نرمال‌ساز صرفاً در ستون‌های `normalized_*` برای مقایسه، ایندکس و جست‌وجو ذخیره می‌شود.

قواعد به‌ترتیب اجرا:
1. نرمال‌سازی Unicode با فرم `NFC`.
2. حذف نویسه‌های کنترلی نامرئی (BOM، نشانگرهای جهت متن، Soft Hyphen و اتصال مجازی `ZWJ / U+200D` بدون شکستن کلمه).
3. حذف اعراب و نشانه‌های حرکت‌گذاری عربی/فارسی (فتحه، کسره، ضمه، تشدید، سکون، تنوین و ...).
4. حذف کشیدهٔ عربی (`ـ` / Tatweel).
5. یکسان‌سازی حروف: `ي`/`ى` ← `ی`، `ك` ← `ک`، `ۀ`/`ة` ← `ه`، `أ`/`إ`/`ٱ` ← `ا`، `ؤ` ← `و` (با حفظ تمایز `آ` از `ا`) و یکسان‌سازی ارقام فارسی/عربی به `0-9`.
6. **سیاست نیم‌فاصله (ZWNJ / `\u200C`):** در متن نرمال‌شده، نیم‌فاصله و تمام انواع فضای سفید به یک فاصلهٔ معمولی (`' '`) تبدیل و فضاهای متوالی ادغام می‌شوند تا جست‌وجوی «می روم» و «می‌روم» نتیجهٔ یکسان بدهد، در حالی که نیم‌فاصلهٔ اصلی در فیلدهای نمایشی کاملاً حفظ می‌شود.

---

## 4. استراتژی Migration، Schema و تزریق وابستگی (DI)

- **Schema Export:** گزینهٔ `exportSchema = true` فعال است و خروجی JSON نسخهٔ ۱ توسط KSP در `app/schemas/` ذخیره می‌شود تا تمام Migrationهای آینده قابل بازبینی و تست باشند.
- **Migration Policy:** در نسخهٔ `1` هنوز Migrationای وجود ندارد (`ChamehDatabase.MIGRATIONS = emptyArray()`). استفاده از `fallbackToDestructiveMigration` در کد Production مجاز نیست.
- **تزریق وابستگی (DI):** مطابق الگوی سبک نسخهٔ `0.1.0` (`ChamehApplication`)، از Singleton کنترل‌شده در `DatabaseModule` و تزریق سازنده (Constructor Injection) به‌جای افزودن Hilt استفاده شده است. این تصمیم پیچیدگی ابزارهای Build را کم نگه می‌دارد و در صورت نیاز در مراحل بزرگ‌تر قابل مهاجرت به Hilt بدون تغییر رابط‌های Domain است.

---

## 5. آمادگی برای عملکرد در حجم بالا و Import آینده

- کوئری‌های صفحه‌بندی (`observePoetsPage`، `observePoemsPageByCollection`) از ابتدا پیاده‌سازی شده‌اند تا از بارگذاری کل اشعار در حافظه جلوگیری شود.
- متد `LibraryRepository.importPoetBundle` ورود کامل یک شاعر و آثارش را داخل `database.withTransaction` اجرا می‌کند:
  - درج ابیات به‌صورت دسته‌ای (`VERSE_BATCH_SIZE = 500`) انجام می‌شود.
  - گزارش پیشرفت (`ImportProgress`) پشتیبانی می‌شود.
  - در صورت هرگونه خطا، کل تراکنش به‌صورت اتمیک Rollback می‌شود.

### محدودیت‌های فعلی (`v0.2.0`)
- هنوز جدول مجازی جست‌وجوی تمام‌متن (FTS4/FTS5) ایجاد نشده و در مرحلهٔ جست‌وجو (Stage 5) بر پایهٔ همین ستون‌های `normalized_*` و Migration نسخهٔ `1 -> 2` افزوده خواهد شد.
- هنوز هیچ دیتاست یا Importer متصل به گنجور در برنامه وجود ندارد و پایگاه داده پس از نصب کاملاً خالی است.
