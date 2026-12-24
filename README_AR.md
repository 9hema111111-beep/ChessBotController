# Chess Bot Controller (Android Kotlin)

مشروع أندرويد جاهز كبداية لبوت خارجي يتحكم في **تطبيق شطرنج واحد فقط** (مفتوح المصدر) عن طريق:
- `AccessibilityService` لإرسال الضغطات أو السحب (`dispatchGesture`) لتطبيق واحد محدد بالـ `package name` فقط.
- `MediaProjection` (`ScreenCaptureService`) لتصوير الشاشة لحظياً واقتصاص رقعة الشطرنج (8×8).
- `BoardRecognizer` لتحويل مربعات الرقعة إلى `FEN` بمطابقة قوالب القطع (Template Matching).
- `UciEngineClient` لتشغيل محرك **Stockfish** بصيغة UCI وحساب أفضل نقلة (`bestmove`).

## 1. إزاي تطلع ملف الـ `.apk` من غير Android Studio
1. ارفع محتويات الفولدر ده في مستودع (Repository) جديد على **GitHub**.
2. افتح تبويب **Actions** جوه المستودع، هتلاقي workflow اسمه **Build Debug APK** اشتغل لوحده (أو اضغط Run workflow).
3. بعد ما يخلص، حمّل الملف `ChessBotController-debug-apk` وفك الضغط عشان تاخد `app-debug.apk`.

## 2. التشغيل على أندرويد 13 أو أحدث
1. ثبّت `app-debug.apk`.
2. لو أندرويد منعك تفعّل صلاحية الوصول (Restricted Settings):
   افتح **الإعدادات ← التطبيقات ← Chess Bot Controller ← الثلاث نقط فوق ← السماح بالإعدادات المقيدة (Allow restricted settings)**.
3. فعّل **Chess Bot Controller** من إعدادات إمكانية الوصول (Accessibility).
4. اكتب الـ `package name` بتاع لعبة الشطرنج المفتوحة المصدر، وحدد إحداثيات الرقعة بالبكسل (`Left`, `Top`, `Size`).
5. اضغط **Queue Test Move (e2 -> e4)** وافتح اللعبة عشان تتأكد إن البوت بيحرك القطعة صح!

## 3. تفعيل اللعب الذكي (Stockfish + قوالب القطع)
- حط ملف **Stockfish** المبني لـ Android ARM64 باسم `libstockfish.so` داخل:
  `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
- سجّل 13 قالب صغير (الـ 12 قطعة + المربع الفاضي `.`) في `BoardRecognizer` عشان يقرأ الرقعة من ثيم اللعبة بتاعتك ويطلع `FEN` جاهز يبعته لـ `UciEngineClient`.
