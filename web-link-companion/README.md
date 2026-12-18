# صفحة ربط تطبيق Sham AI (Companion Web Page)

هذا المجلد يحتوي على صفحة ويب مستقلة وجاهزة للنشر (`link-app.html`) لربط موقع **Sham AI** الخارجي بتطبيق **Sham AI** على أندرويد باستخدام نظام رمز الربط المؤقت الآمن.

> **ملاحظة مهمة:** مستودع موقع Sham AI الخارجي غير موجود داخل مساحة العمل الحالية (المشروع هنا هو تطبيق Android فقط)، لذلك لا يمكن تعديل الموقع أو نشره مباشرة من هنا. ارفع `link-app.html` إلى موقعك بالمسار المناسب (مثل `/link-app`).

## خطوات التفعيل على موقعك

1. افتح لوحة **Firebase Console** لمشروعك نفسه (`gen-lang-client-0183007718`) وأضف تطبيق Web (أو انسخ إعدادات تطبيق الويب الحالي لديك).
2. تأكد من إضافة نطاق موقعك (مثل `shamai.example.com`) ضمن **Authentication → Settings → Authorized domains**.
3. قبل تحميل `<script type="module">` في `link-app.html`، مرّر إعدادات Firebase Web من بيئة موقعك (دون إدراج أي مفاتيح خاصة أو أسرار سيرفر):

```html
<script>
  window.SHAM_FIREBASE_CONFIG = {
    apiKey: "YOUR_FIREBASE_WEB_API_KEY",
    authDomain: "YOUR_PROJECT.firebaseapp.com",
    projectId: "gen-lang-client-0183007718",
    appId: "YOUR_FIREBASE_WEB_APP_ID"
  };
  window.SHAM_FIRESTORE_DATABASE_ID = "ai-studio-android-shamai-cb500bf3-8086-41d9-8b23-340797ef915f";
  window.SHAM_REDIRECT_URL = "/account";
</script>
```

> **تحذير أمني:** لا تضع أي مفاتيح سرية (مثل Service Account أو Admin SDK أو كلمات مرور) داخل الواجهة الأمامية.

## كيف يعمل الربط والأمان

- يُنشئ التطبيق رمزاً عشوائياً مشفراً بصيغة `SHAM-XXXXX-XXXXX-XXXXX` (75 بت إنتروبي) صالحاً لمدة **10 دقائق** (حد أقصى **15 دقيقة** في قواعد Firestore) وللاستخدام **مرة واحدة فقط**.
- يُخزَّن في Firestore **التجزئة المشفّرة SHA-256 فقط** كمُعرّف للمستند تحت `web_link_codes/{codeHash}` دون تخزين النص الأصلي أو البريد الإلكتروني.
- عند تسجيل الدخول على الموقع **بنفس حساب Google**: يتم التحقق فوراً وتحديث الرمز إلى `consumed` وتسجيل الجلسة في `users/{uid}/linked_web_sessions/{sessionId}` مع مشاركة `users/{uid}/conversations` و `users/{uid}/ai_memory` و `users/{uid}/synced_favorites` و `users/{uid}`.
- عند تسجيل الدخول على الموقع **بحساب Google مختلف**: لا يتم الربط تلقائياً؛ ينتقل الرمز إلى `awaiting_consent` وتظهر مطالبة موافقة صريحة داخل تطبيق Android.
- **ملاحظة حول الدخول بدون حساب أو بين حسابين مختلفين:** قراءة بيانات مستخدم آخر أو إصدار `Custom Token` لجلسة متصفح غير مسجّلة يتطلب **Firebase Admin SDK / Cloud Function** على خادم موثوق (ولم يُنشأ خادم جديد التزاماً بعدم إنشاء خدمات سحابية جديدة بدون موافقتك).
