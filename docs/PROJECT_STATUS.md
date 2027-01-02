# وضعیت پروژهٔ چامه — به‌روزرسانی پایانی مأموریت (2027-01-02)

> این سند عکس فوری وضعیت در پایان اجرای 2027-01-02 است و فقط شواهد تأییدشده را ثبت می‌کند. هرجا کاری انجام نشده، صریحاً **NOT RUN** نوشته شده است. این سند مجوز حقوقی، انتشار عمومی یا تأیید فروشگاه نیست.

## خلاصه

- مخزن اپ: `yusi20006-max/CHAMEH`؛ نسخهٔ کد: **1.0.1 / versionCode 7** (`app/build.gradle.kts`). در این اجرا Release/tag عمومی یا آپلود فروشگاه انجام نشده است (Releaseهای موجود `v1.0.1` و `v1.0.0` پیشین‌اند).
- `main` پیش از PR همین مستندات: `855e71640c0be2c8a2ee78a9f7ee9a7583aa39b9` با CI سبز کامل (Build/Test/Lint، Instrumentation، OSV، Gitleaks، Cleartext).
- محتوای فعلی از Ganjoor API دریافت می‌شود. `BundleDataSource` فاز اول مرج شده اما پرچمش خاموش است (`CHAMEH_BUNDLE_DATA_ENABLED=false`) و بسته‌های `chameh-data` هنوز منبع پیش‌فرض اپ نیستند.
- اعتبارسنج manifest اپ حالا هر دو `schemaVersion` ۱ و ۲ را می‌پذیرد؛ گزارش حذف‌های v2 (`poet` و `skippedByReason`/`skippedRecords` در هر ورودی، `skippedPoets` در سطح manifest) parse و هم‌خوانی‌اش اعتبارسنجی می‌شود (PR #93).
- مخزن داده: `yusi20006-max/chameh-data`، `main=2e74283bb2e0bd60a08b44074fa5076d6d6b5a76` با manifest نسخهٔ ۲؛ هنوز هیچ Release داده‌ای منتشر نشده است (۰ Release) و ساخت/انتشار بستهٔ نهایی **NOT RUN** است.

## PRهای این اجرا

قاعدهٔ ثابت: مرج فقط با CI سبز روی head دقیق PR پس از update-branch روی main جاری، و بررسی CI `main` پس از مرج.

| PR | موضوع | head دقیق بررسی‌شده | CI روی head | نتیجه |
|---|---|---|---|---|
| #93 | سازگاری manifest v2 (گزارش حذف‌ها) | `e87eac686bf993d615cd063b485f3a303e30296a` | سبز کامل | مرج `9047f8c3e8b40c9e7db770d0a4f7b6806026bd1c`؛ CI main سبز؛ کامنت شواهد روی #79 |
| #86 | actions/checkout 4→7 | `06152cedddf3ad9677c019441e198b2d58cc5d17` | سبز کامل | مرج `b8456d638bd4bfd7d44ea58ddf6510c9c6a4c25d`؛ CI main سبز |
| #87 | osv-scanner-action 2.7.1→2.8.1 | `e0679c1e689a6a398d86208ac44596174933119c` | سبز کامل | مرج `b5211da1c103bdaae43cce39ed336c940d0ae6b1`؛ CI main سبز |
| #88 | actions/setup-python 5→7 | `40d449edc3479800189c8f934ee458829c0f29d4` | سبز کامل | مرج `69ac049e7ffaa1ab57c855ced0bffe11c3540a64`؛ CI main سبز |
| #89 | KSP 2.3.5→2.3.16 | `c1b39a7a07708bd6fca88f3177695b1a90108008` | سبز کامل | مرج `3466e7c54e35f499c2125f241198c81c2b5a2e41`؛ CI main سبز |
| #90 | serialization-json-jvm 1.8.1→1.13.0 | `81c6e960e21f757dab6996a4727cc08112fb8fa2` | سبز کامل | **مرج نشد، باز است**؛ فقط یک آرتیفکت از pin هم‌نسخهٔ آگاهانهٔ 1.8.1 (هم‌نسخه با Room 2.8.5) جدا می‌شد و سه آرتیفکت دیگر روی 1.8.1 می‌ماندند؛ کامنت شواهد روی خود PR |
| #91 | AGP 9.1.1→9.5.3 | `e1f3c79dfa00661061f6a2bdd6fcb281a66de071` | سبز کامل (پیش از update-branch، Build قرمز بود) | مرج `855e71640c0be2c8a2ee78a9f7ee9a7583aa39b9`؛ CI main سبز |

## پیشرفت‌های مرج‌شدهٔ پیش از این اجرا (پس از اسناد مرحلهٔ صفر)

- #82 فاز اول Content Rights Registry (#60–#66)؛ ایشوهای #61–#66 بسته شده‌اند و #60 باز است.
- #83 `BundleDataSource` با پرچم خاموش (#79).
- #84 هم‌ترازسازی آرتیفکت‌های Room روی 2.8.5 و رفع flaky بودن pagination شاعران (#23)؛ #23 بسته شده و PRهای تکی #48/#68 بدون مرج بسته شده‌اند.
- #85 جایگزینی N+1 نشانه‌گذاری‌ها با یک JOIN (#10)؛ #10 برای ادامهٔ ممیزی کارایی باز است.
- #92 سیاست صریح cleartext/backup و شواهد ممیزی (#12)؛ #12 باز است.

## ایشوها و PRهای باز

- PR باز: فقط #90 (serialization؛ دلیل مرج‌نشدن در جدول بالا).
- #79 مهاجرت به بسته‌های نسخه‌بندی‌شدهٔ chameh-data با fallback به API (Stage 7) — باز؛ گیت‌های Release داده، حقوق و فعال‌سازی پرچم باقی است.
- #60 Content Rights Registry (زیرپروژهٔ مستقل؛ پیش‌نیاز اپ نیست) — باز.
- #13 اعتبارسنجی دستگاه واقعی و شبکهٔ زنده — باز، **NOT RUN**.
- #12 امنیت/حریم خصوصی/مجوز/وابستگی‌ها — باز.
- #10 کارایی و مقیاس کتابخانهٔ بزرگ — باز؛ اندازه‌گیری واقعی روی دادهٔ بزرگ **NOT RUN**.

## قابلیت‌های موجود (1.0.1)

کتابخانهٔ آفلاین Room (اسکیما ۴)، مرور شاعر/مجموعه/شعر، جست‌وجوی تمام‌متن فارسی FTS4، نشانه‌گذاری (Bookmark)، تنظیمات مطالعه، چهار تم، کاتالوگ گنجور و دانلود انتخابی با WorkManager، staging NDJSON، راستی‌آزمایی پیش از import و ورود تراکنشی، `BundleDataSource` خاموش‌به‌صورت‌پیش‌فرض با پذیرش manifest نسخهٔ ۱ و ۲، ذکر منبع گنجور در About و غیرتجاری بودن فعلی. جزئیات: [ARCHITECTURE.md](ARCHITECTURE.md).

## NOT RUNها و گیت‌ها

- تست روی گوشی/تبلت واقعی، TalkBack واقعی و شبکهٔ زندهٔ گنجور: **NOT RUN** (#13).
- ساخت Release دادهٔ chameh-data، تأیید SHA/manifest روی Release واقعی و روشن‌کردن پرچم BundleDataSource: **NOT RUN**.
- بیلد/تست محلی روی ماشین عامل در این اجرا: **NOT RUN**؛ فقط CI ابری روی headهای دقیق.
- انتشار عمومی تازه، tag، امضای انتشار و آپلود فروشگاه: **NOT RUN** و نیازمند تأیید جداگانهٔ مالک.
- داوری حقوقی قطعی محتوا: انجام نشده؛ اسناد حقوق فقط شواهد و پرسش‌های باز را ثبت می‌کنند.
- به‌روزرسانی هم‌نسخهٔ هر چهار آرتیفکت serialization یا ثبت قاعدهٔ ignore برای pin آن در Dependabot: انجام نشده (#90 باز است).

## اسناد

[ROADMAP.md](ROADMAP.md) · [ARCHITECTURE.md](ARCHITECTURE.md) · [DATA_MIGRATION.md](DATA_MIGRATION.md) · [CONTENT_RIGHTS.md](CONTENT_RIGHTS.md) · [RELEASE_PROCESS.md](RELEASE_PROCESS.md) · [TEST_STRATEGY.md](TEST_STRATEGY.md)
