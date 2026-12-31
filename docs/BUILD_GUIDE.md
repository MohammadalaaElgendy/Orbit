# دليل بناء وتوقيع تطبيق Orbit (Android)

يوضّح هذا الدليل أوامر البناء الجاهزة (Copy & Paste) محلياً وعلى GitHub Actions لنسختي **الإنتاج الرسمي (Release)** و**التجارب المعزولة (Dev)** بنظام **Split APKs لكل معمارية تلقائياً**.

---

## 1) البناء المحلي — نسخة التجارب المعزولة (Signed Dev)

تُثبّت نسخة التجارب **جنباً إلى جنب** مع التطبيق الرسمي بدون تعارض أو مسح بيانات:
- **Application ID:** `com.mohammad.alaa.orbit.dev`
- **اسم التطبيق:** `Orbit Dev`
- **رقم الإصدار:** `<version>-dev`
- **التوقيع:** مفتاح تجارب مستقل (`android/dev_key.properties` ← `android/app/orbit_dev_key.jks`)، مع الرجوع تلقائياً لمفتاح `debug` على أي جهاز لا يملك ملفات التوقيع.

### بناء الـ 3 Split APKs لنسخة Dev (تلقائياً بدون الحاجة لـ `--split-per-abi`):
```powershell
flutter build apk --release --dart-define=APP_ENV=dev
```

### مكان حفظ الملفات الناتجة:
```text
build/app/outputs/flutter-apk/dev/
├── Orbit Dev <version>-dev-armeabi-v7a.apk
├── Orbit Dev <version>-dev-arm64-v8a.apk
└── Orbit Dev <version>-dev-x86_64.apk
```

---

## 2) البناء المحلي — النسخة الرسمية (Official Release)

تُوقّع النسخة الرسمية بمفتاح الإنتاج (`android/key.properties` ← `android/app/orbit-keystore.jks`):
- **Application ID:** `com.mohammad.alaa.orbit`
- **اسم التطبيق:** `Orbit`
- **رقم الإصدار:** `<version>`

### بناء الـ 3 Split APKs الرسمية (تلقائياً بدون الحاجة لـ `--split-per-abi`):
```powershell
flutter build apk --release
```

### أو بشكل صريح مع `--split-per-abi` (يعطي نفس الناتج ونفس `versionCode`):
```powershell
flutter build apk --release --split-per-abi
```

### مكان حفظ الملفات الناتجة:
```text
build/app/outputs/flutter-apk/release/
├── Orbit <version>-armeabi-v7a.apk
├── Orbit <version>-arm64-v8a.apk
└── Orbit <version>-x86_64.apk
```

### بناء معمارية واحدة فقط (اختياري — مثلاً لأجهزة ARM64 الحديثة):
```powershell
flutter build apk --release --target-platform android-arm64
```

### بناء App Bundle (`.aab`) لرفعها على Google Play:
```powershell
flutter build appbundle --release
```
> يستخدم `appbundle` و`flutter run` قيمة `versionCode` الأساسية من `pubspec.yaml` بشكل طبيعي بدون تفعيل Split APKs.

---

## 3) توحيد `versionCode` للمعماريات (منع خطأ Downgrade)

يتم توحيد `versionCode` في البناء المحلي وعلى GitHub Actions بنفس معادلة Flutter الرسمية:
- `armeabi-v7a`: `1000 + flutterVersionCode`
- `arm64-v8a`: `2000 + flutterVersionCode`
- `x86_64`: `4000 + flutterVersionCode`

---

## 4) البناء عبر GitHub Actions (`.github/workflows/release-apk.yml`)

- **البناء التلقائي مع `push` و`pull_request` معطّل تماماً** لتوفير دقائق GitHub Actions المجانية.
- يعمل Workflow باسم **`Build & Publish Signed Release APK`** في حالتين فقط:
  1. **نشر GitHub Release جديد (`release: published`):** يبني الـ 3 Split APKs للـ `release` تلقائياً، يرفعها كـ Artifact لمدة 14 يوماً، ويرفقها بصفحة الـ Release.
  2. **التشغيل اليدوي (`workflow_dispatch`) من تبويب Actions:**
     - `env`: اختر `release` (الافتراضي) أو `dev`.
     - `tag` (اختياري): اسم التاج المراد إرفاق ملفات `release` به (يُتجاهل دائماً عند اختيار `dev`، ونسخ `dev` لا تُرفق أبداً بأي GitHub Release وتُرفع كـ Artifact فقط).

### الأسرار (GitHub Actions Secrets) المطلوبة:
- **مفتاح الإنتاج الرسمي (Release):**
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- **مفتاح التجارب المعزول (Dev):**
  - `DEV_KEYSTORE_BASE64`
  - `DEV_KEYSTORE_PASSWORD`
  - `DEV_KEY_ALIAS`
  - `DEV_KEY_PASSWORD`
- **متغيرات البيئة للتطبيق (`.env`):**
  - `SUPABASE_URL` و`SUPABASE_ANON_KEY` (مطلوبان على GitHub Actions لأن ملف `.env` محجوب في `.gitignore` ومدرج ضمن أصول `pubspec.yaml`).
