# وضعیت پروژهٔ چامه — مرحلهٔ صفر (2027-01)

> این سند عکس فوری وضعیت در آغاز ژانویهٔ ۲۰۲۷ است و فقط شواهد تأییدشده را ثبت می‌کند. هرجا کاری انجام نشده، صریحاً **NOT RUN** نوشته شده است. این سند مجوز حقوقی، انتشار عمومی یا تأیید فروشگاه نیست.

## خلاصه

- مخزن اپ: `yusi20006-max/CHAMEH`؛ نسخهٔ کد: **1.0.1 / versionCode 7** (`app/build.gradle.kts`). Release/tag عمومی یا آپلود فروشگاه در این مأموریت انجام نشده است.
- `main` پیش از PR همین مستندات: `ad69e530f8d112cef1cb5e4aa4d92513ce12855c` با CI سبز کامل (Build/Test/Lint، Instrumentation، OSV، Gitleaks، Cleartext).
- محتوای فعلی از Ganjoor API دریافت می‌شود؛ بسته‌های `chameh-data` هنوز منبع پیش‌فرض اپ نیستند (گیت حقوقی و Release داده برقرار نیست).
- مخزن داده: `yusi20006-max/chameh-data`، `main=3b4dcbcfe61a41ce4fb209bf122ccfcbcdcbcea0`؛ ممیزی منابع ثبت و PR #4 آن مرج شده، اما `approvedSourceNames` به علت حقوقی خالی است و ساخت/انتشار بسته **NOT RUN** است.

## PRهای این دور رسیدگی

| PR | موضوع | head دقیق بررسی‌شده | CI روی head | نتیجه |
|---|---|---|---|---|
| #41 | gradle/actions 4→6 | — | سبز | مرج‌شده (پیش از این دور) |
| #42 | setup-java 4→6 | — | سبز | مرج‌شده (پیش از این دور) |
| #43 | upload-artifact 4→7 | — | سبز | مرج‌شده (پیش از این دور) |
| #44 | WorkManager 2.10.1→2.12.0 | — | سبز | مرج‌شده (پیش از این دور) |
| #47 | camera-camera2 1.5.0→1.7.0 | — | سبز | مرج‌شده؛ main آن زمان `e9e503280d25f836fa9061a31dd0374c66fec24f` |
| #48 | room-ktx 2.7.0→2.8.5 | `10b6695159cab0882826a674fef225f1bc7cf596` | Build سبز، Instrumentation قرمز پس از یک rerun (run 53199434897، attempt 2) | **مرج نشد، باز است**؛ کامنت شواهد روی #48 و #23 |
| #59 | پروندهٔ حقوق محتوای حافظ (docs) | `514c886ad8c10483a263a0e03a3d6487d5e3f597` | سبز کامل | مرج `2995fab8d490b97fa20453ecb8b8e90dd9daba43`؛ CI main سبز |
| #80 | پاسخ دوم گنجور (docs) | `d175edc664081765c099c2b047b0c9a6da50c4dc` | سبز کامل | مرج `759b20b0b0abfda6b64d61b8526125624b94668e`؛ CI main سبز |
| #46 | gradle-wrapper 9.3.1→9.9.4 | `134dcf54c23e026bf04b8ba03fe24e072d366760` | سبز کامل | مرج `ad69e530f8d112cef1cb5e4aa4d92513ce12855c`؛ CI main سبز |
| #68 | room-runtime 2.7.0→2.8.5 | `eff00cd03dc358734169377ed88d709db05db5b8` | Build سبز، Instrumentation قرمز | **مرج نشد، باز است**؛ کامنت شواهد روی #68 و #23 |

قاعدهٔ ثابت: مرج فقط با CI سبز روی head دقیق PR و بررسی CI `main` پس از مرج. قرمز ماندن یعنی کامنت شواهد و باز ماندن، نه غیرفعال‌کردن تست.

## ایشوهای باز

- #79 مهاجرت به بسته‌های نسخه‌بندی‌شدهٔ chameh-data با fallback به API (Stage 7).
- #60–#66 Content Rights Registry (زیرپروژهٔ مستقل؛ پیش‌نیاز اپ نیست).
- #23 تست‌های flaky CI (pagination شاعران و Instrumentation)؛ علت ریشه‌ای هنوز اثبات نشده و شکست‌های #48/#68 به آن ارجاع داده شده‌اند، بدون ادعای اینکه حتماً همان علت است.
- #13 اعتبارسنجی دستگاه واقعی و شبکهٔ زنده — **NOT RUN**.
- #12 امنیت/حریم خصوصی/مجوز/وابستگی‌ها — باز.
- #10 کارایی و مقیاس کتابخانهٔ بزرگ — اندازه‌گیری واقعی **NOT RUN**.

## قابلیت‌های موجود (1.0.1)

کتابخانهٔ آفلاین Room (اسکیما ۴)، مرور شاعر/مجموعه/شعر، جست‌وجوی تمام‌متن فارسی FTS4، نشانه‌گذاری (Bookmark)، تنظیمات مطالعه، چهار تم، کاتالوگ گنجور و دانلود انتخابی با WorkManager، staging NDJSON، راستی‌آزمایی پیش از import و ورود تراکنشی، ذکر منبع گنجور در About و غیرتجاری بودن فعلی. جزئیات: [ARCHITECTURE.md](ARCHITECTURE.md).

## NOT RUNها و گیت‌ها

- تست روی گوشی/تبلت واقعی، TalkBack واقعی و شبکهٔ زندهٔ گنجور: **NOT RUN** (#13).
- ساخت Release دادهٔ chameh-data، تأیید SHA/manifest و فعال‌سازی BundleDataSource: **NOT RUN**؛ `approvedSourceNames=[]`.
- انتشار عمومی، tag، امضای انتشار و آپلود فروشگاه: **NOT RUN** و نیازمند تأیید جداگانهٔ مالک.
- داوری حقوقی قطعی محتوا: انجام نشده؛ اسناد حقوق فقط شواهد و پرسش‌های باز را ثبت می‌کنند.

## اسناد مرحلهٔ صفر

[ROADMAP.md](ROADMAP.md) · [ARCHITECTURE.md](ARCHITECTURE.md) · [DATA_MIGRATION.md](DATA_MIGRATION.md) · [CONTENT_RIGHTS.md](CONTENT_RIGHTS.md) · [RELEASE_PROCESS.md](RELEASE_PROCESS.md) · [TEST_STRATEGY.md](TEST_STRATEGY.md)
