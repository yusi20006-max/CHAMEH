# معماری منبع گنجور و لایهٔ شبکه (`v0.4.0`)

این سند قراردادهای واقعی اتصال به سرویس عمومی **گنجور (`https://api.ganjoor.net`)**، نگاشت داده‌ها، قواعد تبدیل ابیات و مدیریت خطا در اپلیکیشن **چامه (Chameh)** را مستند می‌کند.

---

## ۱. منبع تأییدشده و انتساب

- **آدرس پایه (الزام HTTPS):** `https://api.ganjoor.net/` (`GanjoorSourceMetadata.BASE_URL`)
- **سایت مرجع:** `https://ganjoor.net` (`GanjoorSourceMetadata.WEB_URL`)
- **شناسهٔ منبع در دیتابیس محلی:** `sourceType = "ganjoor"` (`GanjoorSourceMetadata.SOURCE_TYPE`)
- **انتساب در رابط کاربری:** `منبع محتوا: گنجور (ganjoor.net)` (`GanjoorSourceMetadata.ATTRIBUTION_FA`)

کلاینت Retrofit (`GanjoorNetworkModule.createGanjoorApi`) در پیکربندی تولید به‌صورت صریح شروع URL با `https://` را الزامی می‌کند و هیچ هدر شناسایی شخصی یا کلید احراز هویت به درخواست‌ها نمی‌افزاید (`Accept: application/json` و `User-Agent: Chameh-Android/<versionName>`).

---

## ۲. Endpointهای واقعی مورد استفاده (`GanjoorApi`)

| عملیات | متد و مسیر HTTP | پارامترها | خروجی DTO |
| --- | --- | --- | --- |
| فهرست کاتالوگ شاعران | `GET api/ganjoor/poets` | — | `List<GanjoorPoetDto>` |
| جزئیات شاعر و فهرست بخش‌ها | `GET api/ganjoor/poet/{id}` | `catPoems = false` | `GanjoorPoetCompleteDto` |
| گره مجموعه/زیربخش و اشعار آن | `GET api/ganjoor/cat/{id}` | `poems = true` | `GanjoorCatResponseDto` |
| جزئیات شعر و ابیات | `GET api/ganjoor/poem/{id}` | — | `GanjoorPoemCompleteDto` |

تمام فراخوانی‌های شبکه از طریق `GanjoorRemoteDataSource` روی `Dispatchers.IO` اجرا می‌شوند و پیش از ارسال درخواست، در دسترس بودن اتصال اینترنت (`NetworkConnectivityChecker`) بررسی می‌شود.

**Timeoutهای `OkHttpClient` (`GanjoorNetworkModule`):**
- Connect Timeout: `15s`
- Read Timeout: `30s`
- Write Timeout: `15s`
- Overall Call Timeout: `45s`

---

## ۳. نگاشت DTO و حفظ ساختار ابیات (`GanjoorMappers`)

1. **شاعران و مجموعه‌ها:**
   - `imageUrl`های نسبی (مانند `/image/...`) به‌صورت امن به `https://api.ganjoor.net/...` حل می‌شوند و تصاویر نامعتبر یا خالی نادیده گرفته می‌شوند.
   - تاریخ تولد و وفات تنها زمانی پذیرفته می‌شوند که `validBirthDate` / `validDeathDate` برابر `true` باشند و سال معتبر (`> 0`) ثبت شده باشد.
   - اگر شاعر در بخش ریشه (`cat.poems`) اشعار مستقیم خارج از زیرمجموعه‌ها داشته باشد، گرهٔ مجازی با `isDirectRootPoems = true` برای دریافت آن‌ها ساخته می‌شود.
2. **ساختار ابیات (`RemoteVerse -> VerseImportInput`):**
   - جفت‌ابیات کلاسیک (`versePosition == 0` به‌همراه `versePosition == 1` با `coupletIndex` یکسان یا مجاورت مستقیم در مرتب‌سازی `vOrder`) بدون شکستن متن به یک `VerseImportInput` با `firstHemistich`، `secondHemistich` و `text = "$first / $second"` تبدیل می‌شوند.
   - ابیات منفرد، بندها یا سطرهای نیمایی/سپید (`versePosition == 4` و سایر حالت‌های غیرزوجی) به‌صورت سطر مستقل (`firstHemistich = null`, `secondHemistich = null`) و با حفظ نیم‌فاصله (`ZWNJ`) و کاراکترهای اصلی ثبت می‌شوند.
   - ایندکس `position` برای هر شعر به‌شکل پیوسته و صفرمبنا (`0..n-1`) بازشماری می‌شود.

---

## ۴. مدیریت خطاهای شبکه (`RemoteError`)

`GanjoorRemoteDataSource.executeSafe` تمام استثناهای انتقال، HTTP و JSON (Moshi) را به خطاهای تایپ‌شدهٔ لایهٔ دامنه نگاشت می‌کند:

| نوع خطا | علت | پیام فارسی کاربرپسند |
| --- | --- | --- |
| `RemoteError.Offline` | نبود شبکه، `UnknownHostException`، `ConnectException`، `IOException` | «اتصال اینترنت در دسترس نیست.» |
| `RemoteError.Timeout` | `SocketTimeoutException` | «پاسخ سرور گنجور بیش از حد طول کشید.» |
| `RemoteError.HttpError(code)` | پاسخ‌های غیرموفق HTTP (مانند `404`، `429`، `5xx`) | تفکیک‌شده بر اساس کد وضعیت |
| `RemoteError.MalformedPayload` | خطای ساختار Moshi (`JsonDataException` / `JsonEncodingException`)، `EOFException` یا شناسهٔ نامعتبر | «ساختار دادهٔ دریافت‌شده از گنجور معتبر نیست.» |
| `RemoteError.Unexpected` | خطاهای `SSLException` یا سایر موارد پیش‌بینی‌نشده | پیام کنترل‌شده بدون افشای جزئیات فنی |

---

## ۵. محدودیت‌های فعلی

- سرویس عمومی گنجور فاقد فیلتر سروری در endpoint `api/ganjoor/poets` است؛ بنابراین جست‌وجوی کاتالوگ به‌صورت محلی روی فهرست دریافت‌شده و بر پایهٔ `PersianTextNormalizer.normalizePoetName` اجرا می‌شود.
- برای دریافت کامل یک مجموعه، علاوه بر درخواست اولیهٔ شاعر، نیاز به پیمایش درخت زیربخش‌ها (`cat/{id}`) و دریافت هر شعر (`poem/{id}`) است که زمان آن متناسب با اندازهٔ مجموعه است.
