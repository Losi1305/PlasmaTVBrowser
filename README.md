# متصفح بلازما للتلفاز — PlasmaTV Browser

متصفح أصلي لنظام **Android TV / Google TV** بـ **Kotlin و WebView** وواجهة سطح مكتب مستوحاة من **KDE Plasma Breeze Dark**، مصمم للعمل بالماوس والكيبورد مع تشغيل المواقع كتطبيقات مستقلة وإجبار المواقع على وضع سطح المكتب.

## التحميل المباشر (APK — 4.3 MB)
**[تحميل PlasmaTVBrowser-v1.0.0.apk مباشرة](https://github.com/Losi1305/PlasmaTVBrowser/raw/main/releases/PlasmaTVBrowser-v1.0.0.apk)**

## أبرز المميزات
- نوافذ عائمة متعددة قابلة للسحب، التكبير/التصغير، الإغلاق، تغيير الحجم من الحواف والزوايا، والمحاذاة (Snap).
- قائمة تطبيقات (Kickoff) وشريط مهام سفلي (Panel) بأسلوب KDE Plasma Breeze Dark بدون أسطح مكتب افتراضية.
- **وضع سطح المكتب القسري** بهوية Chrome 131 على Linux x86_64 مع ضبط عرض الصفحة وUser-Agent مخصص.
- تشغيل الاختصارات والمواقع كتطبيقات مستقلة (Google Keep، Gemini، Google، YouTube، Gmail، Drive، GitHub، وأي موقع تضيفه).
- إضافة وتعديل الاختصارات من داخل التطبيق + تصدير واستيراد بصيغة JSON.
- تبويبات متعددة، بحث داخل الصفحة (`Ctrl+F`)، حظر إعلانات ومتتبعات، سجل تصفح، مدير تنزيلات، دعم الفيديو بملء الشاشة، واختصارات كيبورد كاملة.
- إعدادات مخصصة للمتصفح فقط.

## التثبيت على Android TV عبر ADB
```bash
adb connect <TV_IP>:5555
adb install -r PlasmaTVBrowser-v1.0.0.apk
```
