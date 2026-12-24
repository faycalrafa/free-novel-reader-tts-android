# دليل واجهة السكربتات والتطوير في BookReader

مرحبًا بك في **محرك السكربتات في BookReader**! تتيح لك السكربتات تخصيص مواقع قراءة الروايات وأتمتتها وتغيير مظهرها وتحسينها مباشرة في متصفح BookReader المدمج.

---

## 1. ترويسة بيانات السكربت

يجب أن يبدأ كل سكربت بترويسة بيانات بين `// ==UserScript==` و `// ==/UserScript==`. يقرأ BookReader هذه التوجيهات ليعرف متى يعمل السكربت وأين وكيف.

```javascript
// ==UserScript==
// @name         My Novel Helper
// @version      1.0.0
// @description  Custom userscript for enhanced reading
// @author       BookReader
// @match        *://novelbin.me/*
// @match        *://*.novelfull.com/*
// @run-at       document-end
// @grant        GM_notification
// ==/UserScript==
```

### مفاتيح الترويسة المدعومة

- `@name` : اسم السكربت الظاهر في إدارة السكربتات. مثال: `// @name Novel Cleaner`
- `@version` : رقم إصدار السكربت (semver). مثال: `// @version 1.2.0`
- `@description` : شرح قصير لما يفعله السكربت. مثال: `// @description Removes sidebars and ads.`
- `@author` : اسم المؤلف. مثال: `// @author JohnDoe`
- `@match` : نمط العناوين التي يعمل فيها السكربت، ويقبل الرمز `*` بدل أي نص. مثال: `// @match *://*.novelbin.*/*`
- `@include` : صيغة بديلة للنمط، وتُعامَل مثل `@match`. مثال: `// @include https://wuxiaworld.com/*`
- `@run-at` : وقت التشغيل: `document-start` أو `document-end` أو `document-idle`. مثال: `// @run-at document-end`
- `@grant` : أذونات الواجهة المطلوبة (مثل `GM_notification`). مثال: `// @grant GM_notification`

### صيغة أنماط العناوين
- `*://*/*` : يطابق كل مواقع HTTP وHTTPS.
- `*://*.novelbin.*/*` : يطابق `novelbin.com` و `novelbin.me` و `novelbin.net` وغيرها.
- `https://site.com/chapter-*` : يطابق الفصول في `site.com`.

---

## 2. الواجهات المدعومة ودوال الربط

### `GM_notification(details, ondone)`
تعرض رسالة Android قصيرة (Toast) على شاشة المستخدم.
- **بنص مباشر**:
  ```javascript
  GM_notification("Chapter 42 cleaned and ready!");
  ```
- **بكائن**:
  ```javascript
  GM_notification({
      text: "Next chapter detected automatically.",
      title: "BookReader"
  });
  ```

---

### `GM_registerToolbarButton(options, callback)` / `GM_addButton(options, callback)`
تضيف زرًا مخصصًا إلى شريط أدوات المتصفح في BookReader وتربطه بإجراء في السكربت.

- **المعاملات (`options`)**:
  - `id` *(نص، اختياري)*: معرّف فريد للزر. يُنشأ تلقائيًا إذا لم تحدده.
  - `title` *(نص، مطلوب)*: عنوان الزر وتلميحه الظاهران للمستخدم.
  - `icon` *(نص، اختياري)*: اسم الأيقونة. القيمة الافتراضية: `'Extension'`.
  - `badge` *(نص، اختياري)*: نص الشارة أو علامة فوق الزر.
  - `onClick` *(دالة، اختياري)*: الإجراء المنفَّذ عند الضغط على الزر (يمكن أيضًا تمريره في المعامل الثاني `callback`).
- **أسماء الأيقونات المدعومة**:
  `CloudDownload` و `Repeat` و `Star` و `Bookmark` و `Code` و `Link` و `Mouse` و `Play` و `Filter` و `Refresh` و `Save` و `Tune` و `Headphones` و `MenuBook` و `ChevronLeft` و `ChevronRight` و `FindInPage` و `Extension`.
- **القيمة المُعادة**: معرّف الزر `id` (نص).
- **مثال: إضافة زر للتنزيل المتتابع إلى شريط الأدوات**:
  ```javascript
  // ==UserScript==
  // @name         Batch Downloader
  // @version      1.0.0
  // @match        *://*/*
  // @grant        GM_registerToolbarButton
  // ==/UserScript==

  GM_registerToolbarButton({
      id: 'custom_action',
      title: 'Action Button',
      icon: 'CloudDownload',
      onClick: function() {
          if (typeof GM_notification === 'function') {
              GM_notification('Custom button tapped!');
          }
      }
  });
  ```

---

### `window.BrowserBridge` / `window.AndroidBridge`
يوفر BookReader واجهات JavaScript أصلية للربط مع التطبيق:

- `window.BrowserBridge.gmNotification(message: string)`
  تعرض رسالة Android قصيرة (Toast) مباشرة.

- `window.BrowserBridge.onParagraphClicked(index: number)`
  تطلب من محرك النطق الانتقال إلى الفقرة `index` وبدء القراءة منها.

- `window.BrowserBridge.onScrolledToBottom()`
  تخبر التطبيق بأن المستخدم أو الصفحة وصل إلى نهاية الفصل، فتبدأ القراءة التلقائية أو الانتقال إلى الفصل التالي.

- `window.BrowserBridge.saveDownloadedChapter(novelTitle: string, chapterTitle: string, chapterNumber: number, htmlContent: string)`
  تحفظ نص الفصل بصيغة HTML في `Downloads/NovelReader/<novelTitle>/` وتضيفه مباشرة إلى مكتبتك.

---

## 3. مكان حفظ الملفات

تخفي متصفحات أخرى السكربتات في قواعد بيانات داخلية، أما BookReader فيحفظ ملفات سكربتاتك مباشرة في مجلد **التنزيلات** العام:

```text
/storage/emulated/0/Download/BookReader_Scripts/
  ├── NovelBin_Cleaner.user.js
  ├── Auto_Scroller.user.js
  └── Font_Customizer.user.js
```

- يمكنك تعديل السكربتات داخل التطبيق في **محرر الشيفرة** المدمج (افتح سكربتًا واضغط **تعديل**)، أو في محرر آخر على هاتفك أو حاسوبك.
- يكتشف التطبيق تلقائيًا أي ملف `.user.js` تضعه في `Download/BookReader_Scripts/`.
- حذف سكربت من إدارة السكربتات يحذف سجله في قاعدة البيانات وملفه أيضًا.

---

## 4. أمثلة عملية

### المثال 1: إزالة الإعلانات والأشرطة الجانبية
```javascript
// ==UserScript==
// @name         Remove Novel Sidebars & Ads
// @version      1.0.0
// @match        *://*/*
// @run-at       document-end
// @grant        GM_notification
// ==/UserScript==

(function() {
    'use strict';
    const removeSelectors = [
        '.ads', '.ad-container', '#sidebar', 'aside',
        '.header-advert', '.footer-advert', 'iframe'
    ];
    let removedCount = 0;
    removeSelectors.forEach(sel => {
        document.querySelectorAll(sel).forEach(el => {
            el.remove();
            removedCount++;
        });
    });
    if (removedCount > 0) {
        GM_notification('Cleaned ' + removedCount + ' ad elements.');
    }
})();
```

### المثال 2: خط مخصص للقراءة ومظهر بني مريح
```javascript
// ==UserScript==
// @name         Sepia Reader Theme
// @version      1.0.0
// @match        *://*/*
// @run-at       document-end
// ==/UserScript==

(function() {
    'use strict';
    const style = document.createElement('style');
    style.textContent = `
        body, #chapter-content, .entry-content, article {
            background-color: #fbf0d9 !important;
            color: #5f4b32 !important;
            font-family: 'Georgia', serif !important;
            font-size: 19px !important;
            line-height: 1.8 !important;
        }
    `;
    document.head.appendChild(style);
})();
```

### المثال 3: الانتقال بين الفصول بمفاتيح الأسهم
```javascript
// ==UserScript==
// @name         Arrow Key Chapter Navigation
// @version      1.0.0
// @match        *://*/*
// @run-at       document-end
// ==/UserScript==

(function() {
    'use strict';
    window.addEventListener('keydown', function(e) {
        if (e.key === 'ArrowRight') {
            const nextBtn = document.querySelector('a.next, .btn-next, #next_chap, a[rel="next"]');
            if (nextBtn) nextBtn.click();
        } else if (e.key === 'ArrowLeft') {
            const prevBtn = document.querySelector('a.prev, .btn-prev, #prev_chap, a[rel="prev"]');
            if (prevBtn) prevBtn.click();
        }
    });
})();
```
