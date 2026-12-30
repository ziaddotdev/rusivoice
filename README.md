# قولها روسي — RusiVoice

تطبيق أندرويد: تتكلم عربي في المايك، ويطلع الكلام روسي **مكتوب** و**منطوق**، وتقدر تنسخ النص أو تحفظ الصوت كملف WAV وتشغّله بره التطبيق.

Pipeline: **SpeechRecognizer (ar-EG) → ML Kit Translation (ar→ru) → TextToSpeech (ru-RU)**

## الحالة

MVP شغال. شاشة واحدة، أسود وأصفر، Material 3، عربي RTL، خط IBM Plex Sans Arabic.

- **المايك:** `SpeechRecognizer` المدمج في أندرويد، لغة `ar-EG`. محتاج خدمة كلام على الجهاز (غالباً Google) ومحتاج نت.
- **الترجمة:** `com.google.mlkit:translate` — on-device، مجاني، بدون مفتاح API. أول مرة ينزّل موديل العربي والروسي (~60 ميجا) على النت، وبعدها شغال أوفلاين.
- **النطق:** `TextToSpeech` بصوت `ru-RU`. أوفلاين بعد تثبيت بيانات الصوت الروسي.
- **الحفظ:** الملف بيتحفظ في `Music/RusiVoice/rusi-voice-<timestamp>.wav` عن طريق MediaStore، فبيظهر في تطبيق الملفات وأي مشغل.
- **المشاركة:** زرار شارك يفتح شيت المشاركة بملف الصوت.
- **النسخ:** زرار نسخ للنص الروسي، والنص نفسه قابل للتحديد.

## لو حاجة مش شغالة على الجهاز

| المشكلة | اللي يحصل |
| --- | --- |
| الجهاز مفيهوش خدمة تعرّف كلام (بعض نسخ ColorOS) | التطبيق يقول كده ويظهر خانة تكتب/تلزق فيها العربي. الترجمة والنطق شغالين عادي. |
| بيانات الصوت الروسي مش متثبتة | بانر فيه «ثبّت» يفتح شاشة تثبيت بيانات TTS، و«إعدادات الصوت» تفتح إعدادات TTS. |
| مفيش نت أول مرة | رسالة واضحة إن موديل الترجمة محتاج نت، مش تعليق. |
| مفيش إذن مايك | التطبيق يطلب الإذن، ولو اترفض يقول إنه يقدر يشتغل بالكتابة. |

## المتطلبات

- Android 10 (API 29) أو أحدث. `minSdk 29`, `targetSdk 34`.
- ABI: `arm64-v8a` و`armeabi-v7a`.
- JDK 17، Android SDK 34، Gradle 8.7.

## البناء

```bash
./gradlew :app:assembleRelease
```

الناتج: `app/build/outputs/apk/release/app-release.apk`

التوقيع بيقرأ من `signing/keystore.properties` (مش مرفوع على git):

```properties
storeFile=signing/rusivoice-release.jks
storePassword=...
keyAlias=rusivoice
keyPassword=...
```

من غير الملف ده البناء بيكمل بس من غير توقيع release. على GitHub Actions حط `KEYSTORE_BASE64` و`KEYSTORE_PASSWORD` و`KEY_ALIAS` كـsecrets وفكّها قبل البناء.

## الاختبارات

```bash
./gradlew :app:testDebugUnitTest
```

## الحزمة

`com.ziadev.rusivoice`

## الترخيص

GPL-3.0 (نفس ترخيص تطبيق LOADERS للأندرويد). غيّره لو حبيت.
