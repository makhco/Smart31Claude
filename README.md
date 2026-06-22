# ICODE SLIX2 Provisioner

برنامهٔ اندروید (Kotlin) برای شخصی‌سازی و ریکاوری تگ‌های **NXP ICODE SLIX2**
(استاندارد ISO/IEC 15693 = NFC Type 5) از طریق NFC گوشی.

برنامه دو تب دارد:

* **Provision** – بلاک‌ها را می‌نویسد، تأیید می‌کند، کلیدها را عوض می‌کند و در آخر تگ را قفل (fuse) می‌کند.
* **Recovery** – برای تگ‌هایی که داده و کلیدشان عوض شده ولی هنوز فیوزبیت نخورده‌اند؛ کلیدها را به مقدار پیش‌فرض برمی‌گرداند.

---

## ⚠️ هشدار مهم

مرحلهٔ قفل در تب Provision (سه دستور `Write access condition`، `Password Protect`، `Write DSFID`)
عموماً **برگشت‌ناپذیر** است. تب Recovery فقط قبل از خوردن فیوزبیت‌ها کار می‌کند.
ابتدا روی یک تگ آزمایشی تست بگیرید.

---

## ساخت پروژه (Build)

### روش پیشنهادی: Android Studio
1. Android Studio را باز کنید → **Open** → پوشهٔ این پروژه.
2. منتظر Gradle Sync بمانید (به اینترنت برای دانلود وابستگی‌ها نیاز است).
3. گوشی را با حالت توسعه‌دهنده وصل کنید → **Run**.

### روش خط فرمان
```bash
./gradlew assembleDebug
# خروجی: app/build/outputs/apk/debug/app-debug.apk
```
(نیاز به JDK 17 و دسترسی اینترنت برای دانلود Gradle 8.7 و وابستگی‌ها.)

**مشخصات:** AGP 8.5.2 · Kotlin 1.9.24 · Gradle 8.7 · compileSdk 34 · minSdk 21.

---

## نحوهٔ استفاده
1. برنامه را اجرا کنید و تب موردنظر (Provision یا Recovery) را انتخاب کنید.
2. تگ ICODE SLIX2 را پشت گوشی نگه دارید و **ثابت** نگه دارید تا عملیات کامل شود.
3. نتیجهٔ هر مرحله در لاگ همان تب نمایش داده می‌شود (✓ موفق / ✗ خطا).

---

## فلوی Provision
1. نوشتن بلاک‌های `0..4` و `48..63` (بلاک‌های `5..47` نوشته نمی‌شوند).
2. خواندن مجدد همان بلاک‌ها و مقایسه با مقدار موردانتظار.
3. تغییر کلید خواندن: پیش‌فرض → `CF8B1B78`.
4. تغییر کلید نوشتن: پیش‌فرض → `F1B32A1D`.
5. تأیید کلیدهای جدید (Present Password با کلیدهای جدید).
6. قفل: `Write access condition 00 11` → `Password Protect` → `Write DSFID 03`.

## فلوی Recovery
1. احراز هویت کلید خواندن با **کلید جدید** سپس بازنویسی آن به پیش‌فرض.
2. احراز هویت کلید نوشتن با **کلید جدید** سپس بازنویسی آن به پیش‌فرض.
3. تأیید برگشت به پیش‌فرض.

---

## نگاشت دستورها (در `ICodeSlix2.kt`)
| عملیات | فریم (بدون CRC؛ اندروید خودش CRC می‌زند) |
|---|---|
| Get Random Number | `22 B2 04 UID` |
| Present Password | `22 B3 04 UID <pwd_id> <xor-key>` |
| Write Single Block | `60 21 UID <block> <4 bytes>` |
| Read Single Block | `22 20 UID <block>` |
| Write Password | `22 B4 04 UID <pwd_id> <new key>` |
| Write access condition | `22 B6 04 UID 00 11` |
| Password Protect | `22 BB 04 UID` |
| Write DSFID | `22 29 UID 03` |

محاسبهٔ XOR در Present Password طبق اسکیم NXP:
`x0=p0^r0, x1=p1^r1, x2=p2^r0, x3=p3^r1` (که `r0,r1` دو بایت Get Random Number هستند).

---

## فرض‌ها و کلیدهای تنظیم (در صورت نیاز تغییر دهید)

* **ترتیب بایت UID** — اندروید UID را به‌صورت MSB-first (شروع با `E0`) برمی‌گرداند و
  دستورهای addressed به LSB-first نیاز دارند، پس UID معکوس می‌شود.
  اگر روی دستگاه شما دستورهای addressed بلافاصله خطای error-flag دادند،
  مقدار `ICodeSlix2.REVERSE_UID` را برعکس کنید.
* **pwd_id** — طبق استاندارد NXP: خواندن `0x01`، نوشتن `0x02`
  (`Config.PWD_ID_READ` / `Config.PWD_ID_WRITE`).
* **Present قبل از Write Password** — روی تگ نو، کلید فعلی همان پیش‌فرض است؛ قبل از
  `Write Password` همان پیش‌فرض Present می‌شود (`Config.PRESENT_BEFORE_WRITE_KEY`).
* همهٔ داده‌ها/کلیدها/پارامترهای فیوز در `Config.kt` متمرکز شده‌اند.

---

## ساختار فایل‌ها
```
app/src/main/java/com/example/slix2/
  ├─ MainActivity.kt   ← NFC reader-mode، مدیریت تب‌ها، اجرای فلوها
  ├─ ICodeSlix2.kt     ← درایور سطح‌پایین دستورهای SLIX2 روی NfcV
  ├─ Flows.kt          ← فلوی Provision و Recovery
  ├─ Config.kt         ← داده بلاک‌ها، کلیدها، پارامترهای فیوز
  └─ Hex.kt            ← ابزار hex
```
