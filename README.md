# چامه (Chameh)

**کتابخانهٔ شعر فارسی** — اپلیکیشن اندرویدی مینیمال، فارسی‌محور و آفلاین برای خواندن، نگهداری و همراه داشتن شعر فارسی.

## هدف پروژه

هدف چامه فراهم‌کردن تجربه‌ای ساده، آرام، بی‌حاشیه و دسترس‌پذیر برای مطالعهٔ شعر فارسی است؛ با تمرکز بر متن، انتخاب آزادانهٔ محتوا و استفادهٔ کامل آفلاین پس از دریافت آثار، بدون نیاز به حساب کاربری یا وابستگی دائمی به اینترنت.

## وضعیت فعلی (`0.1.0`)

این نسخه، **زیرساخت و نسخهٔ پایهٔ اپلیکیشن (Foundation)** است. در این مرحله، چارچوب پروژه، معماری، پشتیبانی سراسری از فارسی و RTL، سیستم چهار تم اختصاصی، ذخیره‌سازی تنظیمات، مسیریابی، صفحات پایه، تست‌ها و پایپ‌لاین CI پیاده‌سازی شده‌اند.

### قابلیت‌های پیاده‌سازی‌شده
- **هویت و زیرساخت پایه:** پکیج `ir.chameh.app`، `minSdk = 26`، نسخهٔ مرکزی `0.1.0` (`versionCode = 1`) و اجرای کاملاً آفلاین بدون مجوزهای غیرضروری.
- **پشتیبانی کامل از فارسی و RTL:** اعمال سراسری `LayoutDirection.Rtl`، استفاده از `Start`/`End`، و کنترل جهت متون لاتین و شمارهٔ نسخه (Bidi/LTR).
- **چهار تم ثابت و اختصاصی:** تغییر آنی تم در کل برنامه بدون نیاز به راه‌اندازی مجدد و ذخیره‌سازی دائمی با `DataStore Preferences`.
- **سیستم تایپوگرافی متمرکز:** تعریف سبک‌های `Display`, `Headline`, `Title`, `BodyLarge`, `Body`, `BodySmall`, `Label` و `PoetryText` (آماده برای فونت مطالعهٔ فارسی در مراحل بعدی).
- **صفحات اولیه و Navigation:**
  - صفحهٔ اصلی (`Home`) با عنوان، نوار جست‌وجوی اولیه، بخش‌های «کتابخانه»، «شاعران» و «دریافت‌شده‌ها» و وضعیت‌های خالی (Empty States) بدون دیتای ساختگی.
  - صفحهٔ تنظیمات (`Settings`) شامل انتخابگر تم (`ThemeSelector`) و اطلاعات نسخه از `BuildConfig`.
  - صفحهٔ دربارهٔ چامه (`About`).
- **تست و CI:** تست‌های واحد (JUnit + Coroutines Test + DataStore)، تست‌های رابط کاربری (Robolectric + Compose UI Test) و GitHub Actions (`.github/workflows/android.yml`).

### قابلیت‌های آینده (خارج از محدودهٔ `0.1.0`)
- فهرست شاعران فارسی و اطلاعات زندگینامه
- مرور آثار هر شاعر و نمایشگر اختصاصی شعر
- جست‌وجوی واقعی در شاعران و ابیات
- دریافت انتخابی محتوا و پایگاه دادهٔ آفلاین (Room)
- نشانه‌گذاری (Bookmarks) و مدیریت محتوای دریافت‌شده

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
