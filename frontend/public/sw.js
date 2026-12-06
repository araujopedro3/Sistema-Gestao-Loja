/*
 * Service worker do PWA: guarda a "casca" do aplicativo (HTML, JS, CSS, ícones) para abrir sem conexão.
 * NUNCA guarda respostas da API (/api/**): os dados vêm do servidor ou da fila/cópia local em IndexedDB.
 */
const CACHE = 'loja-app-v1'
const CASCA = ['/', '/manifest.webmanifest', '/icone.svg', '/icone-192.png', '/icone-512.png']

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(CASCA)).then(() => self.skipWaiting()))
})

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()))
})

self.addEventListener('fetch', (e) => {
  const req = e.request
  const url = new URL(req.url)
  if (req.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return

  // Páginas: primeiro a rede (versão nova), sem rede a casca guardada.
  if (req.mode === 'navigate') {
    e.respondWith(
      fetch(req).then((r) => {
        if (r.ok) { const copia = r.clone(); void caches.open(CACHE).then((c) => c.put('/', copia)) }
        return r
      }).catch(() => caches.match('/').then((r) => r || Response.error())),
    )
    return
  }

  // Arquivos com hash no nome nunca mudam: cache primeiro.
  if (url.pathname.startsWith('/assets/')) {
    e.respondWith(caches.match(req).then((guardado) => guardado || fetch(req).then((r) => {
      if (r.ok) { const copia = r.clone(); void caches.open(CACHE).then((c) => c.put(req, copia)) }
      return r
    })))
    return
  }

  // Demais (ícones, manifesto): rede com atualização do cache; sem rede, o guardado.
  e.respondWith(fetch(req).then((r) => {
    if (r.ok) { const copia = r.clone(); void caches.open(CACHE).then((c) => c.put(req, copia)) }
    return r
  }).catch(() => caches.match(req).then((r) => r || Response.error())))
})
