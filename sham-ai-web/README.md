# Sham AI — Web Platform (PWA)

نسخة ويب كاملة ومستقلة (React + TypeScript + Vite + PWA) مستنسخة من تطبيق **Sham AI** الأصلي لنظام أندرويد، **دون أي تعديل على ملفات تطبيق أندرويد**.

## التشغيل والبناء المحلي
```bash
cd sham-ai-web
npm install
cp .env.example .env
# أضف قيم تطبيق الويب من Firebase Console -> Project Settings -> Your apps -> Web app
npm run dev       # التطوير المحلي
npm run test      # اختبارات الوحدة
npm run build     # التحقق من TypeScript وبناء dist/
```

## الربط التلقائي مع تطبيق أندرويد (بدون أكواد ربط!)
تشارك منصة الويب نفس مشروع Firebase (`gen-lang-client-0183007718`) ونفس قاعدة Firestore المسماة (`ai-studio-android-shamai-cb500bf3-8086-41d9-8b23-340797ef915f`).
- عند تسجيل دخول المستخدم بنفس حساب **Google** على الويب وتطبيق أندرويد، يحصل على نفس `uid` وتتم مزامنة المحادثات، الذاكرة الموحدة، الملف الشخصي، الملاحظات، سجلات التاجر، المجتمع، والدردشة تلقائياً.
- أضف نطاق موقعك في **Firebase Console → Authentication → Settings → Authorized domains**.

## رفع ونشر ملف APK (صفحة «تحميل تطبيق Sham AI»)
لا يحتوي المستودع على أي ملف APK وهمي. لنشر النسخة الموقّعة:
1. سجّل الدخول بحساب مالك المنصة (`jaavv131@gmail.com`).
2. افتح صفحة **تحميل تطبيق Sham AI** (`#/download_app`).
3. اختر ملف `.apk` (يُحسب SHA-256 والحجم تلقائياً)، أو الصق رابط HTTPS مباشر.
4. اضغط **نشر إلى platform_settings/global** (مدعوم مباشرةً بقواعد Firestore الحالية دون تعديلها)، ونزّل ملف `latest.json` وضعه في `public/releases/latest.json` عند النشر الثابت.
