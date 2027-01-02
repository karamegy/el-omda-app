const CACHE_NAME = 'el-omda-cache-v45';

const assetsToCache = [
  './',
  './index.html',
  './style.css',
  './app.js',
  './omda-admin-core.js',
  './omda-pro-core.js',
  './omda-addons-core.js',
  './omda-payments-core.js',
  './omda-export-core.js',
  './privacy-policy.html',
  './manifest.json',
  './icon1-192.png',
  './icon1-512.png',
  './export-container.jpg'
];

// تثبيت التخزين المؤقت الأساسي فوراً
self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(assetsToCache))
  );
  self.skipWaiting();
});

// تفعيل النسخة الجديدة وحذف أي كاش قديم فوراً
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((cacheNames) =>
      Promise.all(
        cacheNames.map((cache) => {
          if (cache !== CACHE_NAME) {
            return caches.delete(cache);
          }
        })
      )
    )
  );
  self.clientsClaim();
});

// استراتيجية ذكية هجينة: سرعة فورية + تحديث صامت + حماية بيانات Firestore ومنع تضخم كاش الخرائط
self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET' || !req.url.startsWith('http')) return;

  const url = new URL(req.url);

  // 1. عدم التدخل نهائياً في طلبات Firebase APIs و Auth و Cloudinary وبلاطات الخرائط الحية (OSM / Esri)
  const isFirebaseApi =
    url.hostname.includes('firestore.googleapis.com') ||
    url.hostname.includes('identitytoolkit.googleapis.com') ||
    url.hostname.includes('securetoken.googleapis.com') ||
    url.hostname.includes('firebaseinstallations.googleapis.com') ||
    url.hostname.includes('firebaseio.com') ||
    url.hostname.includes('firebaseapp.com') ||
    url.hostname.includes('cloudinary.com');

  const isMapTiles =
    url.hostname.includes('tile.openstreetmap.org') ||
    url.hostname.includes('arcgisonline.com');

  if (isFirebaseApi || isMapTiles) {
    return;
  }

  // 2. مكتبات Firebase ESM الثابتة والأيقونات والخطوط الخارجية (Cache-First لضمان الإقلاع أوفلاين وتوفير الباقة)
  if (url.origin !== self.location.origin) {
    const isCacheableCdn =
      (url.hostname === 'www.gstatic.com' && url.pathname.startsWith('/firebasejs/')) ||
      url.hostname === 'fonts.googleapis.com' ||
      url.hostname === 'fonts.gstatic.com' ||
      url.hostname === 'cdnjs.cloudflare.com' ||
      url.hostname === 'unpkg.com';

    if (!isCacheableCdn) return;

    event.respondWith(
      caches.match(req).then((cached) => {
        if (cached) return cached;
        return fetch(req)
          .then((netRes) => {
            if (netRes && (netRes.status === 200 || netRes.type === 'opaque')) {
              const clone = netRes.clone();
              event.waitUntil(caches.open(CACHE_NAME).then((cache) => cache.put(req, clone)));
            }
            return netRes;
          })
          .catch(() => new Response('', { status: 503, statusText: 'Offline' }));
      })
    );
    return;
  }

  // 3. صفحة HTML الرئيسية: الشبكة أولاً بحد أقصى 2.5 ثانية لضمان التحديث الفوري دون تعليق
  if (req.mode === 'navigate') {
    event.respondWith(
      fetchWithTimeout(req, 2500)
        .then((netRes) => {
          if (netRes && netRes.status === 200) {
            const clone = netRes.clone();
            event.waitUntil(caches.open(CACHE_NAME).then((cache) => cache.put(req, clone)));
          }
          return netRes;
        })
        .catch(() =>
          caches.match(req).then((cached) => cached || caches.match('./index.html'))
        )
    );
    return;
  }

  // 4. ملفات التطبيق (CSS / JS / JSON / PNG): فتح فوري من الكاش في 0ms + تحديث صامت مضمون في الخلفية
  event.respondWith(
    caches.match(req).then((cached) => {
      const networkUpdate = fetch(req)
        .then((netRes) => {
          if (netRes && netRes.status === 200) {
            const clone = netRes.clone();
            return caches.open(CACHE_NAME).then((cache) => cache.put(req, clone)).then(() => netRes);
          }
          return netRes;
        })
        .catch(() => cached || new Response('', { status: 503, statusText: 'Offline' }));

      if (cached) {
        event.waitUntil(networkUpdate.catch(() => {}));
        return cached;
      }
      return networkUpdate;
    })
  );
});

// دالة مساعدة لمنع انتظار الشبكة البطيئة (دون تعديل وضع طلب navigate)
function fetchWithTimeout(request, timeoutMs) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('Network timeout')), timeoutMs);
    fetch(request)
      .then((response) => {
        clearTimeout(timer);
        resolve(response);
      })
      .catch((err) => {
        clearTimeout(timer);
        reject(err);
      });
  });
}
