# Chameh UI Architecture (`v0.3.0`)

این سند معماری رابط کاربری، جریان داده، ساختار ViewModelها، مسیریابی و طراحی شعرخوان فارسی در مرحلهٔ سوم توسعهٔ **چامه (Chameh)** را مستند می‌کند.

---

## ۱. ساختار ماژولار صفحات (`features/`)

هر بخش مرور و مطالعهٔ کتابخانه به شکل مستقل با سه فایل `UiState`، `ViewModel` و `Screen/Route` پیاده‌سازی شده است:

```text
ir.chameh.app/
├── components/
│   ├── AppTopBar.kt            # نوار بالای مینیمال، تخت و RTL
│   ├── BidiText.kt             # ایزوله‌سازی رشته‌های فنی LTR
│   ├── LibraryStateViews.kt    # نماهای یکپارچه Loading / Empty / Error / PaginationFooter
│   ├── PersianFormatters.kt    # ارقام فارسی، قالب سال تولد/وفات، اعتبارسنجی URL تصویر
│   └── ThemeSelector.kt        # انتخاب‌گر چهار تم ثابت
├── core/settings/
│   ├── AppSettings.kt          # وضعیت تم + اندازهٔ قلم شعر
│   ├── PoetryFontSize.kt       # چهار سطح اندازهٔ قلم شعرخوان (کوچک، متوسط، بزرگ، خیلی بزرگ)
│   ├── SettingsRepository.kt   # ذخیره‌سازی دائمی با DataStore Preferences
│   └── ChamehViewModel.kt      # نگهداری State تنظیمات در سطح اپلیکیشن
├── navigation/
│   └── AppNavigation.kt        # گراف ناوبری با آرگومان‌های ID پایدار (Long)
└── features/
    ├── home/                   # صفحهٔ خانه متصل به LibraryStats (با حفظ Empty State واقعی)
    ├── poets/                  # فهرست صفحه‌بندی‌شدهٔ شاعران
    │   ├── PoetsUiState.kt
    │   ├── PoetsViewModel.kt
    │   └── PoetsScreen.kt
    ├── poetdetail/             # صفحهٔ اختصاصی شاعر و مجموعه‌ها
    │   ├── PoetDetailUiState.kt
    │   ├── PoetDetailViewModel.kt
    │   └── PoetDetailScreen.kt
    ├── collectionpoems/        # فهرست صفحه‌بندی‌شدهٔ اشعار هر مجموعه
    │   ├── CollectionPoemsUiState.kt
    │   ├── CollectionPoemsViewModel.kt
    │   └── CollectionPoemsScreen.kt
    ├── poemreader/             # صفحهٔ اختصاصی مطالعهٔ شعر فارسی
    │   ├── PoemReaderUiState.kt
    │   ├── PoemReaderViewModel.kt
    │   └── PoemReaderScreen.kt
    ├── settings/               # تنظیمات چهار تم و اطلاعات نسخه
    └── about/                  # دربارهٔ چامه
```

---

## ۲. جریان داده (Unidirectional Data Flow)

- تمام صفحات کتابخانه صرفاً از طریق `LibraryRepository` به **Room Database** متصل هستند؛ هیچ Composableای مستقیماً به DAO یا Database دسترسی ندارد.
- هر صفحه `StateFlow<*UiState>` را از ViewModel خود با `collectAsStateWithLifecycle()` مصرف می‌کند.
- **پرهیز از N+1**:
  - `PoetsViewModel` از `observePoetSummariesPage(limit, offset)` (کوئری واحد SQL با شمارش زیرکوئری‌های ایندکس‌شدهٔ مجموعه‌ها و اشعار برای همان صفحه) استفاده می‌کند.
  - `PoetDetailViewModel` از `observeCollectionSummariesByPoet(poetId)` (کوئری واحد شامل تعداد اشعار هر مجموعه) استفاده می‌کند.
- **صفحه‌بندی و پیشگیری از بارگذاری تکراری**:
  - `PoetsViewModel` (`pageSize = 20`) و `CollectionPoemsViewModel` (`pageSize = 30`) صفحات را به‌صورت تدریجی بارگذاری می‌کنند، پیش از ارسال درخواست جدید وضعیت `isLoadingMore`، `hasMore` و فعال بودن `loadJob` را بررسی می‌کنند و هنگام بازگشت از صفحات فرزند به لطف نگهداری ViewModel در `NavBackStackEntry` درخواست تکراری ارسال نمی‌کنند.

---

## ۳. گراف ناوبری و Back Stack

مسیرها در `ChamehRoute` بدون انتقال اشیای کامل و فقط با `Long` ID پایدار تعریف شده‌اند:

- `home` → صفحهٔ اصلی (`HomeScreen`)
- `poets` → فهرست شاعران (`PoetsRoute`)
- `poet/{poetId}` → صفحهٔ اختصاصی شاعر (`PoetDetailRoute`)
- `collection/{collectionId}` → فهرست اشعار مجموعه (`CollectionPoemsRoute`)
- `poem/{poemId}` → صفحهٔ شعرخوان (`PoemReaderRoute`)
- `settings` → تنظیمات (`SettingsScreen`)
- `about` → دربارهٔ چامه (`AboutScreen`)

جریان پیوستهٔ مطالعه و بازگشت:
`Home → Poets → Poet Detail → Collection Poems → Poem Reader` و بازگشت دقیق پله‌به‌پله با `popBackStack()` بدون اختلال در `Settings` و `About`.

---

## ۴. طراحی شعرخوان (`PoemReaderScreen`)

- **اشعار کلاسیک دومصراعی**: هنگامی که `firstHemistich` و `secondHemistich` هر دو مقدار معتبر داشته باشند:
  - در نمایشگرهای عریض (`maxWidth >= 560.dp`): نمایش دو‌ستونهٔ RTL با فاصلهٔ میانی `28.dp` بدون بریدگی متن.
  - در گوشی‌های عمودی (`maxWidth < 560.dp`): چیدمان پلکانی راست‌به‌چپ (مصرع اول تراز به راست، مصرع دوم با تورفتگی خوانا) با فاصلهٔ `6.dp` درون بیت و `22.dp` میان ابیات برای مطالعهٔ طولانی بدون شکستن ناخواستهٔ کلمات.
- **اشعار آزاد و نیمایی**: در صورت خالی بودن هر یک از فیلدهای مصرع، متن اصلی `Verse.text` در قالب تک‌ستونهٔ RTL نمایش داده می‌شود و هرگز به اجبار دو ستونه نمی‌شود.
- **کنترل اندازهٔ قلم**: دکمهٔ غیرمزاحم در نوار بالا یک نوار بازشوندهٔ تخت با ۴ سطح (`کوچک`، `متوسط`، `بزرگ`، `خیلی بزرگ`) نمایش می‌دهد که بلافاصله روی شعر اعمال و در `DataStore Preferences` ذخیره می‌شود.

---

## ۵. چهار تم و فارسی/RTL

- تمام صفحات جدید صرفاً از توکن‌های `ChamehTheme.colors` و `ChamehTheme.typography` استفاده می‌کنند و هیچ رنگ Hardcoded ندارند.
- چهار تم ثابت (`Minimal White`، `Dark Lapis`، `Dark Green`، `Cheerful Soft Colors`) بدون تغییر هویت و با کنتراست خوانا حفظ شده‌اند.
- جهت سراسری `LayoutDirection.Rtl`، آیکون‌های `Icons.AutoMirrored`، ارقام فارسی (`toPersianDigits`) و پنهان‌سازی فیلدهای اختیاری ناموجود (از جمله تصویر نامعتبر شاعر) در کل برنامه رعایت شده است.
