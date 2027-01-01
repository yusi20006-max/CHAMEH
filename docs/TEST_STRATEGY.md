# استراتژی تست چامه

## موجودی فعلی (ممیزی مرحلهٔ صفر)

- ۴۰ فایل تست واحد/Robolectric با ۱۳۳ تست در `app/src/test/` و ۱۱ فایل Instrumentation با ۲۰ تست در `app/src/androidTest/`.
- زیرساخت: MockWebServer، `work-testing`، `room-testing`، Compose UI test و Robolectric.
- پوشش کلیدی موجود: pipeline و rollback، مدیریت دانلود و Worker و لغو/retry، import تراکنشی و update درجا با sourceId یکسان، Bookmark و Migrationها، شبکه و نگاشت گنجور، FTS فارسی و صفحه‌ها.
- شکاف: هیچ تست BundleDataSource/manifest/SHA/gzip/fallback بسته وجود ندارد، چون هنوز پیاده نشده است؛ تست Instrumentation برای دانلود/Import/Worker هم وجود ندارد.

## CI و قاعدهٔ سبز

هر PR و هر `main` پس از مرج باید روی SHA دقیق سبز باشد: `Build, Test, and Lint`، `Instrumentation (Android Emulator)`، OSV، Gitleaks و Cleartext. مرج با CI قرمز ممنوع است. شکست‌ها با شواهد (head، run/job، چک قرمز) روی PR و در صورت ارتباط احتمالی با flaky روی #23 کامنت می‌شوند؛ علت ریشه‌ای #23 (pagination شاعران و یک اجرای Instrumentation) هنوز اثبات نشده و تست‌ها غیرفعال یا ضعیف نمی‌شوند.

## آزمون‌های الزامی مهاجرت بسته (#79)

همه بدون شبکهٔ زنده در CI، با MockWebServer و fixture کوچک:

1. نگاشت و فیلتر مجموعه‌ها بر اساس catId و شمارندهٔ پس از فیلتر.
2. رد بستهٔ خراب پیش از import: SHA ناهم‌خوان، gzip بریده، NDJSON خراب، schema/format/license ناشناخته؛ صفر تغییر در Room و Bookmark سالم.
3. رجوع API→bundle: همان idهای شاعر/مجموعه/شعر، Bookmark سر جا، تعداد شعر ثابت.
4. Idempotency: import دوباره بدون ردیف تکراری؛ انتخاب بزرگ‌تر فقط مجموعهٔ جدید را اضافه کند.
5. تطبیق شناسه و slug در هر پنج شاعر allowlist و `sourceType="ganjoor"` در همهٔ ردیف‌ها.
6. Fallback: شاعر خارج از manifest و خطای manifest به API؛ SHA خراب بدون fallback خاموش.
7. محدودیت و امنیت ورودی: مسیر `../`، URL مطلق، اندازه و نسبت فشردگی غیرعادی، خط بلند، رکورد ناشناخته، poemId تکراری.
8. لغو و retry و پاک‌سازی فایل‌های موقت؛ سقف تلاش Worker.
9. پیشرفت و گذار وضعیت تسک با شمارندهٔ واقعی؛ پیشرفت جعلی ممنوع.
10. Emulator سرتاسری با MockWebServer: دانلود بسته، جست‌وجوی فارسی، Bookmark، خواندن آفلاین و حذف با cascade.

تست‌های موجود pipeline/download/library/bookmark/migration باید سبز بمانند و رگرسیون را بگیرند.

## NOT RUNها

- دستگاه واقعی، TalkBack واقعی، تبلت واقعی و شبکهٔ زندهٔ گنجور: **NOT RUN** (#13) و جدا از نتایج Emulator گزارش می‌شوند.
- اندازه‌گیری کارایی و مقیاس: **NOT RUN** (#10)؛ عدد ساختگی گزارش نمی‌شود.
- نمونه‌گیری واقعی شناسهٔ API در برابر ganjoor-data پیش‌نیاز انتشار داده است، نه تست CI.
