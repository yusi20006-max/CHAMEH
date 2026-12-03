# چامه (Chameh)

**کتابخانهٔ شعر فارسی** — اپلیکیشن اندرویدی مینیمال، فارسی‌محور و آفلاین برای خواندن، نگهداری و همراه داشتن شعر فارسی.

## هدف پروژه

هدف چامه فراهم‌کردن تجربه‌ای ساده، آرام، بی‌حاشیه و دسترس‌پذیر برای مطالعهٔ شعر فارسی است؛ با تمرکز بر متن، انتخاب آزادانهٔ محتوا و استفادهٔ کامل آفلاین پس از دریافت آثار، بدون نیاز به حساب کاربری یا وابستگی دائمی به اینترنت.

## وضعیت فعلی کد (`0.4.0`)

نسخهٔ کد فعلی همچنان `0.4.0` با `versionCode = 4` است. تثبیت Stage 4.1 در PR #1 ادغام شده، اما این تغییر به‌تنهایی انتشار نسخهٔ `0.4.1` محسوب نمی‌شود؛ هنوز Release یا Tag جدیدی منتشر نشده است. قابلیت‌های موجود شامل زیرساخت، کتابخانهٔ آفلاین Room، مرور شاعران و اشعار، شعرخوان واکنش‌گرا و دریافت انتخابی محتوا از API گنجور با WorkManager و ورود تراکنشی است.

### قابلیت‌های پیاده‌سازی‌شده
- **هویت و زیرساخت پایه:** پکیج `ir.chameh.app`، `minSdk = 26`، نسخهٔ `0.4.0` (`versionCode = 4`)؛ محتوای دریافت‌شده پس از دانلود به‌صورت آفلاین در دسترس است.
- **پشتیبانی کامل از فارسی و RTL:** اعمال سراسری `LayoutDirection.Rtl`، استفاده از `Start`/`End`، و کنترل جهت متون لاتین و شمارهٔ نسخه (Bidi/LTR).
- **چهار تم ثابت و اختصاصی:** تغییر آنی تم در کل برنامه بدون نیاز به راه‌اندازی مجدد و ذخیره‌سازی دائمی با `DataStore Preferences`.
- **سیستم تایپوگرافی متمرکز:** تعریف سبک‌های `Display`, `Headline`, `Title`, `BodyLarge`, `Body`, `BodySmall`, `Label` و `PoetryText` (آماده برای فونت مطالعهٔ فارسی در مراحل بعدی).
- **صفحات اولیه و Navigation:**
  - صفحهٔ اصلی (`Home`) با عنوان، نوار جست‌وجوی اولیه، بخش‌های «کتابخانه»، «شاعران» و «دریافت‌شده‌ها» و وضعیت‌های خالی (Empty States) بدون دیتای ساختگی.
  - صفحهٔ تنظیمات (`Settings`) شامل انتخابگر تم (`ThemeSelector`) و اطلاعات نسخه از `BuildConfig`.
  - صفحهٔ دربارهٔ چامه (`About`).
- **تست و CI:** تست‌های واحد (JUnit + Coroutines Test + DataStore)، تست‌های رابط کاربری محلی با Robolectric + Compose UI Test و GitHub Actions (`.github/workflows/android.yml`). اجرای Instrumentation روی Emulator هنوز به CI افزوده نشده و در Issue #15 پیگیری می‌شود.

### قابلیت‌های پیاده‌سازی‌شده در نسخهٔ `0.4.0`
- پایگاه دادهٔ Room با Migration رسمی نسخهٔ ۱ به ۲ و داده‌های منبع‌دار
- مرور شاعران، مجموعه‌ها و اشعار با صفحه‌بندی و حالت‌های خالی/خطا
- شعرخوان کلاسیک و آزاد/نیمایی با چهار سطح اندازهٔ قلم
- کاتالوگ گنجور، دریافت انتخابی و مدیریت دانلود با WorkManager
- staging در NDJSON، اعتبارسنجی پیش از ورود و Import تراکنشی

### مرحله‌های بعدی
- جست‌وجوی تمام‌متن آفلاین فارسی (FTS و Migration نسخهٔ ۲ به ۳)
- نشانه‌گذاری اشعار و تنظیمات تکمیلی مطالعه
- ممیزی دسترس‌پذیری، امنیت، کارایی و تست روی دستگاه واقعی

### وضعیت کیفیت و محدودیت‌های اعتبارسنجی
- گزارش تاریخی Stage 4، اجرای ۸۶ تست واحد/Room/Robolectric و Lint را ثبت کرده است؛ این عدد نتیجهٔ همان اجرای تاریخی است و نباید به‌عنوان شمار تست اجرای فعلی CI تعبیر شود.
- آخرین اجرای تأییدشدهٔ CI روی `main` (Run `47032867117`) شامل Debug Build، `testDebugUnitTest` و Android Lint بوده و هر سه موفق شده‌اند. Workflow برای Build Debug یک keystore موقت CI تولید می‌کند؛ کلید انتشار در مخزن قرار نمی‌گیرد.
- Workflow فعلی هنوز `connectedDebugAndroidTest` را اجرا نمی‌کند. افزودن Emulator و نگهداری گزارش Instrumentation در Issue #15 پیگیری می‌شود؛ تست دستگاه واقعی و آزمون شبکهٔ زنده نیز اعتبارسنجی‌های جداگانه‌اند.
- مجوز کد GanjoorService به‌تنهایی مجوز بازنشر همهٔ اشعار نیست؛ وضعیت حقوقی هر اثر باید مستقل بررسی شود.

## چهار تم چامه

| شناسه | نام فارسی | ویژگی‌ها |
| --- | --- | --- |
| `minimal_white` | **سفید مینیمال** (پیش‌فرض) | پس‌زمینهٔ سفید تمیز، خاکستری‌های بسیار ملایم، متن تیره با خوانایی بالا |
| `dark_lapis` | **لاجوردی تیره** | پس‌زمینهٔ مشکی و ذغالی با اکسنت آبی لاجوردی کنترل‌شده، مناسب مطالعهٔ طولانی |
| `dark_green` | **سبز تیره** | زمینهٔ بسیار تیرهٔ ذغالی با سبز تیرهٔ آرام و کم‌اشباع |
| `cheerful_soft` | **رنگ‌های ملایم و شاد** | پالت گرم و پاستلی هماهنگ با حس آرامش و کنتراست خوانا |

## فناوری‌ها

- **Kotlin** & **Jetpack Compose**
- **Material Design 3**
- **AndroidX Navigation Compose**
- **AndroidX DataStore Preferences**
- **Kotlin Coroutines & Flow**
- **JUnit 4**, **Robolectric**, **Compose UI Test**
- **Gradle (Kotlin DSL)** & **GitHub Actions**

## ساختار پروژه

```text
app/src/main/java/ir/chameh/app/
├── ChamehApp.kt
├── ChamehApplication.kt
├── MainActivity.kt
├── components/
│   ├── AppTopBar.kt
│   ├── BidiText.kt
│   └── ThemeSelector.kt
├── core/
│   ├── settings/
│   │   ├── AppSettings.kt
│   │   ├── AppVersionInfo.kt
│   │   ├── ChamehViewModel.kt
│   │   └── SettingsRepository.kt
│   └── ui/
│       └── theme/
│           ├── ChamehTheme.kt
│           ├── ThemeColors.kt
│           ├── ThemeMode.kt
│           └── ThemeTypography.kt
├── features/
│   ├── about/
│   │   └── AboutScreen.kt
│   ├── home/
│   │   └── HomeScreen.kt
│   └── settings/
│       └── SettingsScreen.kt
└── navigation/
    └── AppNavigation.kt
```

## راهنمای Build، Test و ساخت APK

پیشنیاز: JDK 21 (سازگار با Gradle 9.3.1 و AGP 9.1.1) و Android SDK.

### ساخت Debug APK
```bash
./gradlew assembleDebug
```
خروجی APK در مسیر زیر ایجاد می‌شود:
`app/build/outputs/apk/debug/app-debug.apk`

### اجرای Unit Tests و Compose UI Tests (Robolectric)
```bash
./gradlew testDebugUnitTest
```

### اجرای Android Lint
```bash
./gradlew lintDebug
```
