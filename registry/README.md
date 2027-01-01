# Content Rights Registry — فاز اول (#60–#66)

زیرپروژهٔ مستقل ثبت منبع، نسخه، شواهد و وضعیت حقوقی محتوای چامه. این ابزار
**مجوز یا تضمین حقوقی ایجاد نمی‌کند** و جایگزین مشاور حقوقی نیست؛ فقط شواهد و
تصمیم‌ها را قابل ممیزی ثبت می‌کند.

## مرز پروژه (#61)

- پیاده‌سازی: دایرکتوری مستقل `registry/` در همین مخزن، Python با کتابخانهٔ
  استاندارد و SQLite، بدون هیچ وابستگی خارجی و بدون کد Android.
- چامه بدون Registry کاملاً build/test/اجرا می‌شود؛ هیچ gating یا وابستگی
  runtime به اپ اضافه نشده و اتصال آینده فقط از راه قرارداد نسخه‌دار زیر و در
  PR جداگانه انجام می‌شود.
- حقوق شعر اصلی از تصحیح، مقدمه، شرح، خوشنویسی، تصویر، صوت و خلاصهٔ AI جداست
  (`content_kind`های جدا) و مجوز نرم‌افزار/API/مجموعه‌داده مجوز محتوا نیست.
- شناسه‌ها رشته‌ای و پایدارند؛ `ganjoor_id` فقط ارجاع اختیاری است، نه کلید و
  نه وابستگی سخت.
- حریم خصوصی/تهدید: دادهٔ حساس، اسکن، تصویر یا صوت ذخیره نمی‌شود؛ فقط
  فراداده و ارجاع (URL/شناسهٔ snapshot) ثبت می‌شود. فایل SQLite محلی است و
  انتشار عمومی دادهٔ آن تصمیم جداگانه‌ای می‌خواهد.

موجودیت‌ها (ER به‌صورت متنی):

```
Poet 1─* Collection 1─* Work *─* Source(Edition)   (work_sources)
Assessment ──(scope: poet|collection|work|source, content_kind)──> Decision (append-only)
Assessment *─* Evidence        Assessment *─1 License (اختیاری)
History: گزارش append-only همهٔ تغییرات و تصمیم‌ها
```

وضعیت‌ها: `approved`، `approved_with_conditions`، `pending_review`
(معادل `needs_review` در متن ایشوها؛ هر دو در ورودی پذیرفته می‌شوند)،
`restricted`، `rejected`، `unknown`. فقط دو وضعیت اول قابل انتشارند.

## مدل داده و ذخیره‌سازی (#62)

جدول‌ها: `poets`، `collections`، `works`، `sources` (نسخه/منبع با ناشر، تاریخ
انتشار، URL، شناسهٔ نسخه و provenance: `source_name`، `source_url_slug`،
`upstream`، `upstream_commit`، `retrieved_at`)، `work_sources` (چند منبع برای
یک اثر و چند اثر در یک منبع)، `evidence`، `licenses` (قلمرو، نوع استفاده،
شرط، بازهٔ اعتبار و تفکیک `content/software/api/dataset`)، `assessments`،
`assessment_evidence`، `decisions`، `history`، `meta(schema_version)`.

- کلید اصلی هر موجودیت `id` رشته‌ای است؛ `(source_name, source_url_slug)` یکتا
  است و ارجاع‌ها با foreign key اجباری‌اند.
- `decisions` و `history` با trigger فقط‌افزودنی‌اند: update/delete رد می‌شود و
  اصلاح یعنی رکورد جدید؛ تصمیم تاریخی بازنویسی نمی‌شود.
- migration نسخهٔ ۱ idempotent است (`Registry.migrate`) و تست دارد.
- export/import JSON ساختاریافته با `schema_version` برای پشتیبان/انتقال.

## شواهد و provenance (#63)

انواع مدرک: قانون، مجوز مستقیم، صفحهٔ ناشر، شناسنامهٔ چاپ، منبع دانشگاهی،
مکاتبه، اعلامیهٔ حذف، مجوز مجموعه‌داده، گزارش ممیزی. هر ارزیابی باید دست‌کم به
یک مدرک با `source_ref` و `observed_at` متصل باشد، وگرنه ثبت نمی‌شود. مدرک‌های
متعارض (`stance=supports/contradicts/neutral`) کنار هم می‌مانند؛ خرابی لینک با
`link_status` علامت می‌خورد و سابقه حذف نمی‌شود. اسکن/صوتِ فاقد مجوز ذخیره
نمی‌شود؛ فقط ارجاع و فرادادهٔ snapshot.

## موتور قواعد و وضعیت انتشار (#64)

خروجی قطعی (deterministic) و fail-closed است. جدول تصمیم:

| وضعیت در سطح دقیق (اثر/منبع + نوع محتوا) | محدودیت در سطح بالاتر | نتیجه | انتشار |
|---|---|---|---|
| `approved` | — | approved | بله |
| `approved_with_conditions` (شرط ثبت‌شده الزامی) | — | approved_with_conditions | بله، با شرط |
| `pending_review` / `restricted` / `rejected` / `unknown` | هر | همان وضعیت | **نه** |
| تصمیمی نیست (حتی اگر شاعر approved باشد) | — | unknown | **نه** |
| هر وضعیت، از جمله approved | `restricted`/`rejected` در شاعر/مجموعه | همان محدودیت | **نه** |
| approved برای `poem_text` | — | برای image/audio/شرح: unknown | **نه** |

- تأیید ارث نمی‌رسد: از شاعر به همهٔ آثار، از اثر به تصویر/صوت/شرح، و از مجوز
  API/مجموعه‌داده به محتوا سرایت نمی‌کند. محدودیت برعکس، رو به پایین اعمال
  می‌شود.
- آخرین تصمیم معتبر در سطح دقیق برنده است؛ هر خروجی دلیل و شناسهٔ تصمیم دارد.
- override دستی (`manual_override`) از تصمیم ارزیابی جداست و دلیل، مسئول و
  تاریخ انقضا/بازبینی الزامی دارد؛ پس از انقضا نادیده گرفته می‌شود.
- هیچ gating در مسیر اصلی اپ در این فاز اضافه نشده است.

## نمونهٔ اولیه و ابزار مدیریت (#65)

```bash
cd registry
python3 registry.py --db registry.sqlite3 init
python3 registry.py --db registry.sqlite3 seed seed_sources.json
python3 registry.py --db registry.sqlite3 list sources
python3 registry.py --db registry.sqlite3 evaluate poem_text source:src-wikidorj
# کد خروج 3 یعنی منتشرنشدنی (fail-closed)؛ 0 یعنی قابل انتشار
python3 registry.py --db registry.sqlite3 history
python3 registry.py --db registry.sqlite3 export backup.json
python3 -m unittest discover -s tests -v
```

دادهٔ اولیه (`seed_sources.json`) از ممیزی chameh-data در 2027-01-01 آمده:
هشت `SourceName` (ویکی‌درج، ویکی‌نبشته، محمودرضا رجایی، حمیدرضا محمدی،
سیاوش جعفری، حامد اشراقی، سایر، امیرحسین شقاقی) با شواهد ممیزی؛ هفت منبع
`pending_review` و «سایر» `unknown` است و **هیچ‌کدام approved نیست**
(`approvedSourceNames=[]` و گیت همه‌یا‌هیچ بسته همچنان بسته است). پروندهٔ
نمونهٔ حافظ (PR #59) هم به‌عنوان شاعر نمونه با وضعیت `pending_review` ثبت شده،
بدون تصویر/صوت. دادهٔ seed نمونه است: با حذف فایل SQLite و اجرای دوبارهٔ seed
بازسازی می‌شود و با دادهٔ عملیاتی اشتباه گرفته نمی‌شود.

## قرارداد اتصال اختیاری به چامه (#66)

قرارداد تبادل حداقلی و نسخه‌دار (`contract_version: 1`) از
`Registry.contract(chain, content_kind, attribution)`:

```json
{"contract_version": 1, "scope": [{"type": "work", "id": "w1"}],
 "content_kind": "poem_text", "status": "pending_review",
 "publishable": false, "conditions": "", "attribution": "گنجور",
 "generated_at": "2027-01-01T00:00:00+00:00"}
```

- فیلدهای لازم: نسخه، scope، نوع محتوا، وضعیت، شرط‌ها، attribution و زمان تولید.
- رفتار مصرف‌کننده (`resolve_contract_status`): نبود Registry، خطای شبکه،
  payload خراب، نسخهٔ ناشناخته یا دادهٔ کهنه (پیش‌فرض بیش از ۹۰ روز) یعنی
  `unknown` و هرگز approved خودکار نیست. خاموش/در دسترس نبودن Registry
  قابلیت‌های اصلی اپ را مختل نمی‌کند و رفتار فعلی اپ بدون آن ادامه دارد.
- cache/fallback اختیاری است و وابستگی runtime اجباری ساخته نمی‌شود؛ rollout
  باید backward-compatible باشد و نسخهٔ قرارداد فقط با تغییر ناسازگار بالا برود.
- اتصال واقعی به اپ در این فاز انجام نشده و فقط در PR جداگانه پس از بررسی اثر
  بر محصول انجام می‌شود (**NOT RUN**).

## آزمون‌ها و CI

تست‌های واحد در `tests/test_registry.py` (فقط unittest) قواعد fail-closed،
عدم ارث‌بری تأیید، ارث‌بری محدودیت، شواهد الزامی، append-only بودن تصمیم‌ها،
CRUD/ارجاع/migration، export/import، seed هشت منبع و fallback قرارداد را پوشش
می‌دهند. workflow جدا `.github/workflows/registry.yml` فقط با تغییر
`registry/**` اجرا می‌شود تا CI اندروید کند نشود.
