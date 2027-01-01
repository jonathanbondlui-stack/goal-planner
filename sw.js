// Network first and past the browser's own cache, so updates arrive at once; saved copy when offline.
const C='habits-v23',own=u=>new URL(u).origin===location.origin;
self.addEventListener('install',e=>{self.skipWaiting();e.waitUntil(caches.open(C).then(c=>c.addAll(['./','manifest.webmanifest','icon-192.png','icon-512.png'].map(u=>new Request(u,{cache:'reload'})))))});
self.addEventListener('activate',e=>e.waitUntil((async()=>{const old=(await caches.keys()).filter(x=>x.startsWith('habits-')&&x!==C);await Promise.all(old.map(x=>caches.delete(x)));await clients.claim();
 // versions before 10 cannot refresh themselves, so do it for them once
 if(old.some(x=>+x.slice(8)<10))for(const c of await clients.matchAll({type:'window'}))c.navigate(c.url).catch(()=>{})})()));
self.addEventListener('fetch',e=>{if(e.request.method!=='GET'||/(^|\.)(wikimedia\.org|pixabay\.com)$/.test(new URL(e.request.url).hostname))return;e.respondWith(fetch(e.request,own(e.request.url)?{cache:'no-cache'}:{}).then(r=>{if(r.ok||r.type==='opaque'){const k=r.clone();e.waitUntil(caches.open(C).then(c=>c.put(e.request,k)))}return r}).catch(()=>caches.match(e.request,{ignoreSearch:true}).then(r=>r||Response.error())))});
