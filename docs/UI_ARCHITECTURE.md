# Chameh UI Architecture (`v0.4.0`)

این سند معماری رابط کاربری، جریان داده، ساختار ViewModelها، مسیریابی، طراحی شعرخوان فارسی و جریان دریافت محتوای گنجور را در مرحلهٔ چهارم توسعهٔ **چامه (Chameh)** مستند می‌کند.

---

## ۱. ساختار ماژولار صفحات (`features/`)

هر بخش مرور، دریافت و مطالعهٔ کتابخانه به شکل مستقل با سه فایل `UiState`، `ViewModel` و `Screen/Route` پیاده‌سازی شده است:

```text
ir.chameh.app/
├── components/
│   ├── AppTopBar.kt            # نوار بالای مینیمال، تخت و RTL
│   ├── BidiText.kt             # ایزوله‌سازی رشته‌های فنی LTR
│   ├── DownloadFormatters.kt   # برچسب وضعیت دانلود، قالب‌بندی تاریخ و حجم واقعی بایتی
│   ├── LibraryStateViews.kt    # نماهای یکپارچه Loading / Empty / Error / PaginationFooter
│   ├── PersianFormatters.kt    # ارقام فارسی، قالب سال تولد/وفات، اعتبارسنجی URL تصویر
│   └── ThemeSelector.kt        # انتخاب‌گر چهار تم ثابت
├── core/settings/
│   ├── AppSettings.kt          # وضعیت تم + تنظیمات مطالعه (قلم، فاصلهٔ خطوط و بیت‌ها، شماره‌ی بیت‌ها)
│   ├── ReadingPreferences.kt   # پیش‌تنظیم‌های LineSpacing و VerseSpacing
│   ├── ReadingLayout.kt        # مدل و کنشِ چیدمان مطالعه برای شعرخوان
│   ├── PoetryFontSize.kt       # چهار سطح اندازهٔ قلم شعرخوان (کوچک، متوسط، بزرگ، خیلی بزرگ)
│   ├── SettingsRepository.kt   # ذخیره‌سازی دائمی با DataStore Preferences
│   └── ChamehViewModel.kt      # نگهداری State تنظیمات در سطح اپلیکیشن
├── navigation/
│   └── AppNavigation.kt        # گراف ناوبری با آرگومان‌های ID پایدار (Long / Int)
└── features/
    ├── home/                   # صفحهٔ خانه متصل به LibraryStats و خلاصهٔ دانلودها
    ├── catalog/                # کاتالوگ گنجور و دریافت انتخابی آثار
    │   ├── GanjoorCatalogUiState.kt / ViewModel.kt / Screen.kt
    │   └── DownloadPoetDetailUiState.kt / ViewModel.kt / Screen.kt
    ├── downloads/              # مدیریت صف دریافت، لغو، تلاش مجدد و حذف آفلاین
    │   ├── DownloadsUiState.kt
    │   ├── DownloadsViewModel.kt
    │   └── DownloadsScreen.kt
    ├── poets/                  # فهرست صفحه‌بندی‌شدهٔ شاعران آفلاین
    ├── poetdetail/             # صفحهٔ اختصاصی شاعر آفلاین و مجموعه‌ها
    ├── collectionpoems/        # فهرست صفحه‌بندی‌شدهٔ اشعار هر مجموعه
    ├── poemreader/             # صفحهٔ اختصاصی مطالعهٔ شعر فارسی
    ├── settings/               # تنظیمات چهار تم و اطلاعات نسخه
    └── about/                  # دربارهٔ چامه
```

---

## ۲. جریان داده (Unidirectional Data Flow)

- صفحات کتابخانهٔ آفلاین از طریق `LibraryRepository`، صفحات کاتالوگ آنلاین از طریق `GanjoorRepository` و مدیریت دریافت‌ها از طریق `DownloadRepository` تغذیه می‌شوند؛ هیچ Composableای مستقیماً به DAO، Retrofit یا Database دسترسی ندارد.
- هر صفحه `StateFlow<*UiState>` را از ViewModel خود با `collectAsStateWithLifecycle()` مصرف می‌کند و رویدادهای یک‌باره (مانند نتیجهٔ حذف یا ثبت سفارش دانلود) از طریق `StateFlow<*FeedbackEvent?>` و `SnackbarHost` مدیریت می‌شوند.
- **پرهیز از N+1:**
  - `PoetsViewModel` از `observePoetSummariesPage(limit, offset)` و `PoetDetailViewModel` از `observeCollectionSummariesByPoet(poetId)` استفاده می‌کنند.
  - `DownloadsViewModel` با ترکیب جریان‌های `observeAllTasks()` و `observeDownloadedPoets()` وضعیت کارهای فعال و شاعران آفلاین را به‌صورت واکنش‌گرا به‌روز نگه می‌دارد.
- **جست‌وجو و صفحه‌بندی کاتالوگ گنجور (`GanjoorCatalogViewModel`):**
  - با `PersianTextNormalizer.normalizePoetName` برش‌های صفحه‌بندی‌شده (`pageSize = 25`) را فیلتر و وضعیت هر شاعر (`NOT_DOWNLOADED`، `DOWNLOADING`، `PARTIAL`، `COMPLETE`، `DOWNLOADED`) را نمایش می‌دهد.

---

## ۳. گراف ناوبری و Back Stack

مسیرها در `ChamehRoute`:

- `home` → صفحهٔ اصلی (`HomeScreen`)
- `search` → جست‌وجوی تمام‌متن آفلاین
- `bookmarks` → شعرهای ذخیره‌شده (`BookmarksRoute`)
- `poets` → فهرست شاعران آفلاین (`PoetsRoute`)
- `poet/{poetId}` → صفحهٔ اختصاصی شاعر آفلاین (`PoetDetailRoute`)
- `collection/{collectionId}` → فهرست اشعار مجموعه (`CollectionPoemsRoute`)
- `poem/{poemId}` → صفحهٔ شعرخوان (`PoemReaderRoute`)
- `ganjoor_catalog` → کاتالوگ آنلاین گنجور (`GanjoorCatalogRoute`)
- `ganjoor_poet/{ganjoorPoetId}` → انتخاب آثار شاعر گنجوری و شروع دریافت (`DownloadPoetDetailRoute`)
- `downloads` → مدیریت دانلودها و حذف آفلاین (`DownloadsRoute`)
- `settings` → تنظیمات (`SettingsScreen`)
- `about` → دربارهٔ چامه (`AboutScreen`)

---

## ۴. دریافت انتخابی و مدیریت آفلاین (`DownloadPoetDetailScreen` و `DownloadsScreen`)

- **`DownloadPoetDetailScreen`:** نمایش مشخصات شاعر گنجوری، انتساب رسمی گنجور، چک‌باکس انتخاب یا لغو انتخاب مجموعه‌ها، نشان‌دادن وضعیت «موجود» برای مجموعه‌های قبلاً دریافت‌شده، و نمایش پیشرفت زندهٔ کار فعال با لغو یا تلاش مجدد.
- **`DownloadsScreen`:**
  - نمایش وظایف فعال، در انتظار، لغوشده یا ناموفق با پیشرفت واقعی (یا نوار Indeterminate پیش از مشخص شدن تعداد اشعار)، همراه با دکمه‌های لغو و تلاش مجدد.
  - نمایش شاعران و مجموعه‌های دریافت‌شدهٔ آفلاین همراه با دسترسی مستقیم به مطالعهٔ آفلاین و حذف ایمن با دیالوگ تأیید (`AlertDialog`).

---

## ۵. چهار تم، شعرخوان و فارسی/RTL

- **`PoemReaderScreen`:** پشتیبانی هم‌زمان از بیت‌های کلاسیک دو‌مصراعی (چیدمان پلکانی RTL در موبایل و دو‌ستونه در تبلت `>= 560.dp`) و سطرهای نیمایی/آزاد با کنترل ۴ سطح اندازهٔ قلم ذخیره‌شده در DataStore.
- تمام صفحات بدون رنگ Hardcoded از توکن‌های `ChamehTheme.colors` و `ChamehTheme.typography` استفاده می‌کنند و چهار تم ثابت (`Minimal White`، `Dark Lapis`، `Dark Green`، `Cheerful Soft Colors`)، جهت `LayoutDirection.Rtl` و ارقام فارسی (`toPersianDigits`) در کل برنامه رعایت شده‌اند.

