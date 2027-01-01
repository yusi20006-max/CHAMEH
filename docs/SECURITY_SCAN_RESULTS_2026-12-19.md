# گزارش شواهد اسکن امنیتی چامه — 2026-12-19

> این گزارش نتیجهٔ ابزارهای اجراشده در GitHub Actions را ثبت می‌کند. سبز بودن Workflow به‌تنهایی به‌معنای رفع همهٔ یافته‌ها نیست.

## نتایج

| کنترل | نتیجه | دامنه و محدودیت |
|---|---|---|
| Gitleaks | موفق، بدون یافته | اسکن تاریخچهٔ کامل Git با خروجی redacted؛ اسکن زمان‌بندی‌شده باید ادامه یابد. |
| بررسی هدفمند cleartext | ۱۰۶ فایل بررسی شد؛ URL ثابت HTTP/WS یا فلگ permissive پیدا نشد | این اسکن URLای را که به‌صورت پویا از پاسخ API دریافت می‌شود تشخیص نمی‌دهد. |
| OSV روی release runtime | گزارش بدون یافته | Gradle lockfile برای releaseRuntimeClasspath تولید شد و وجود OkHttp و Retrofit در آن تأیید شد. OSV برای همین lockfile یافته‌ای گزارش نکرد. |
| OSV روی گراف گستردهٔ Gradle | ۱۰۶ یافته، ۲۷ نسخهٔ بسته، ۵۵ شناسهٔ advisory | شامل پیکربندی‌های app، test و build/plugin است؛ معادل ۱۰۶ آسیب‌پذیری داخل APK نیست. |

### شدت یافته‌های گراف گسترده

| شدت CVSS | تعداد شناسه‌های متمایز |
|---|---:|
| بحرانی | ۳ |
| بالا | ۲۱ |
| متوسط | ۲۸ |
| پایین | ۲ |
| نامشخص | ۱ |

این موارد هنوز باید بر اساس مسیر وابستگی، پیکربندی و قابلیت بهره‌برداری در build/test/plugin طبقه‌بندی شوند. هیچ موردی صرفاً به‌دلیل قرارگرفتن در Verification Metadata به‌عنوان آسیب‌پذیری زمان اجرای APK معرفی نمی‌شود.

## اصلاح شبکهٔ کشف‌شده در بازبینی دستی

تابع `GanjoorMappers.resolveImageUrl` پیش از اصلاح، URL مطلق `http://` را در دادهٔ دریافتی از API می‌پذیرفت. بنابراین نتیجهٔ صفر در اسکن متنی ثابت به‌تنهایی تضمین‌کنندهٔ HTTPS بودن تمام URLهای پویا نبود.

PR #57 با موفقیت ادغام شد (commit `b2799710`). URL مطلق فقط با HTTPS پذیرفته می‌شود و مسیر نسبی فقط به Base URL ثابت HTTPS گنجور متصل می‌شود. Build، Unit Tests، Lint، Release Build و Instrumentation برای PR سبز شدند.

## Backup و حذف داده

PR #56 ادغام شد و CI آن سبز بود. آزمون Emulator:
- غیرفعال بودن پرچم Android Backup را کنترل می‌کند؛
- حذف شاعر و زنجیرهٔ مجموعه/شعر/بیت/نشانک و FTS را بررسی می‌کند.

این آزمون رفتار واقعی Cloud Backup/Restore یا تفاوت OEMها در Device Transfer را ثابت نمی‌کند.

## حریم خصوصی و حقوق محتوا

- PR #58 ادغام شد و دو سند داخلیِ پیش‌نویس و تأییدنشده را اضافه کرد: `docs/PRIVACY_POLICY_DRAFT.fa.md` و `docs/CONTENT_RIGHTS_DECISION.fa.md`.
- FAQ رسمی گنجور تصریح می‌کند که دسترسی رایگان به API یا داده، مجوز بازنشر همهٔ آثار و نسخه‌ها نیست: https://ganjoor.net/faq?id=21\n- مخزن عمومی `ganjoor/ganjoor-data` در GitHub API مقدار `license: null` دارد؛ README آن را یک export عمومی معرفی می‌کند، اما مجوز سراسری برای متن اشعار/نسخه‌ها اعلام نمی‌کند. این مقدار به‌تنهایی وضعیت مالکیت عمومی هر متن را تعیین نمی‌کند، ولی مجوز blanket برای بازنشر هم فراهم نمی‌کند.
- مدل‌های فعلی API در چامه مجوز یا وضعیت حقوقی قابل اتکا برای هر اثر ندارند؛ فیلتر خودکار آثار مجاز با دادهٔ فعلی ممکن نیست.
- انتشار سیاست حریم خصوصی به تکمیل ایمیل رسمی، بررسی ترافیک واقعی و تأیید مالک محصول نیاز دارد.
- انتشار گستردهٔ محتوای دارای وضعیت نامعلوم به تصمیم مالک و بررسی حقوقی نیاز دارد.

## موارد باز

- [ ] تعیین مسیر و قابلیت بهره‌برداری تمام ۳ مورد بحرانی و ۲۱ مورد بالا در گراف build/test/plugin؛ رفع یا ثبت استثنای مستند برای هر مورد.
- [ ] سبزشدن CI نهایی و ادغام Workflow امنیتی PR #55؛ اسکن runtime باید در صورت وجود یافته، CI را مسدود کند.
- [ ] سبزشدن CI و ادغام اصلاح HTTPS-only در PR #57.
- [ ] تأیید مالک محصول برای سیاست حریم خصوصی، اطلاعات تماس و مقصدهای شبکه.
- [ ] تعیین سیاست حقوق محتوا، مستندسازی حقوق هر اثر/نسخه و فرایند takedown.
- [ ] آزمون Backup/Restore و حذف داده روی دستگاه واقعی و APIهای مختلف.
- [ ] بررسی Security Alerts و تنظیمات Secret Scanning در رابط Security مخزن؛ دسترسی API این ممیزی به آن endpointها محدود بود.

## Logging, permissions, and release hardening\n\nGoogle Services Gradle plugin 4.6.0 was merged in PR #45 after successful CI. The Gradle wrapper upgrade proposed in PR #46 was not merged because its Instrumentation job failed.\n

A targeted repository code search returned no matches for `Log.v/d/i/w/e`, `println`, `printStackTrace`, `Timber`, `HttpLoggingInterceptor`, `FirebaseAnalytics`, or `Crashlytics`. This is a source search, not a proof that platform or third-party services never emit diagnostics.

The Android manifest currently declares only `INTERNET` and `ACCESS_NETWORK_STATE` permissions. No location, contacts, camera, microphone, or storage permission is declared. Release builds enable R8 minification and resource shrinking. Firebase dependencies are commented out; a Google Services Gradle plugin remains configured, but no `google-services.json` or Firebase analytics/crash SDK was found in the repository tree.

### Package/version inventory from the broad graph

The 27 affected coordinates were:

- Netty: `netty-codec-http`, `netty-codec-http2`, `netty-codec`, `netty-common`, `netty-handler`, `netty-handler-proxy` at `4.1.93.Final` and/or `4.1.110.Final`;
- Guava: `28.1-android`, `30.1.1-jre`, `32.0.1-jre`, `33.2.1-jre`, `33.3.1-jre`, `33.4.8-jre`;
- Bouncy Castle: `bcpkix-jdk18on@1.79`, `bcprov-jdk18on@1.79` and `1.81`;
- Other coordinates: `okio@3.0.0`, `commons-lang3@3.16.0`, `httpclient@4.5.6`, `jose4j@0.9.5`, `jdom2@2.0.6`, and `kotlin-gradle-plugin@2.2.10`.

None of these vulnerable coordinates/versions appeared in the verified 144-entry `releaseRuntimeClasspath` lockfile. That lockfile contains `okio@3.9.0`, not the vulnerable `3.0.0`. The findings therefore currently point to other resolved configurations (build plugins, build tooling, and/or test configurations), but the exact parent dependency path for each finding still needs to be established before remediation or risk acceptance.


## اصلاحات فنی Workflow پس از بازبینی اجرای PR #55

در اجرای قبلی Security Evidence Scan با شناسهٔ `50524377406`:

- اسکن `releaseRuntimeClasspath` با موفقیت اجرا شد و بدون یافتهٔ OSV پایان یافت.
- اسکن گسترده، ۱۴۴ بسته از Gradle lockfile و ۷۰۱ بسته از Gradle verification metadata را بررسی کرد و با exit code برابر ۱ پایان یافت. این نتیجه به‌عنوان گزارش triage نگهداری می‌شود و به‌تنهایی به معنای آسیب‌پذیری APK نیست.
- مرحلهٔ جمع‌آوری مسیر وابستگی‌ها یک نام پیکربندی نامعتبر، `androidTestRuntimeClasspath`، درخواست می‌کرد. چون اسکریپت با `set +e` اجرا می‌شد، خطا پنهان می‌ماند و گزارش ناقص با وضعیت موفق Job بارگذاری می‌شد.

اصلاحات اعمال‌شده در Workflow:

- خروجی OSV به گزینهٔ فعلی `--output-file` منتقل شد.
- اسکن Runtime به‌عنوان کنترل مسدودکننده حفظ شد؛ شکست اسکن یا وجود یافته در این بخش باید Job را ناموفق کند.
- اسکن گسترده با نام و پیام صریح «triage غیرمسدودکننده» از اسکن Runtime جدا شد.
- به‌جای نام‌گذاری دستی یک configuration ناموجود، خروجی کامل `:app:dependencies` برای تمام پیکربندی‌های قابل گزارش ذخیره می‌شود.
- جمع‌آوری خروجی‌های dependency و build environment دیگر خطاها را با `set +e` پنهان نمی‌کند و فایل‌های مورد انتظار را اعتبارسنجی می‌کند.

این اصلاحات فقط Workflow و کیفیت شواهد امنیتی را تغییر می‌دهند؛ هیچ dependency یا رفتار Runtime اپلیکیشن را تغییر نمی‌دهند. نتیجهٔ نهایی این اصلاحات منوط به اجرای مجدد CI روی Commit جدید است.
