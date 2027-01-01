// The guests' page (opened from the link or QR code of their booking). Romanian and English.
// Everything personal is loaded by the page itself from /g/<token>/data.
const CSS = `
:root{--bg:#0A111D;--ink:#F3F6FB;--muted:#9FABBF;--heat:#F59A45;--line:rgba(255,255,255,.08);--card:linear-gradient(180deg,#1B2538,#141D2C);--sh:0 14px 30px -10px rgba(0,0,0,.75),0 3px 8px rgba(0,0,0,.35),inset 0 1px 0 rgba(255,255,255,.07)}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;-webkit-text-size-adjust:100%}
button{font:inherit;color:inherit;border:0;background:none;cursor:pointer}
a{color:#FFC07A}
:focus-visible{outline:2px solid var(--heat);outline-offset:2px}
main{max-width:560px;margin:0 auto;padding:0 16px 48px;display:flex;flex-direction:column;gap:14px}
.hero{position:relative;margin:0 -16px;height:300px;background:#0E1A33 center/cover no-repeat;background-position:78% 50%;display:flex;flex-direction:column;justify-content:flex-end;padding:20px}
.hero[data-pic=hero]{background-image:url(/img/hero.jpg)}.hero[data-pic=hero-dawn]{background-image:url(/img/hero-dawn.jpg)}.hero[data-pic=hero-day]{background-image:url(/img/hero-day.jpg)}.hero[data-pic=hero-dusk]{background-image:url(/img/hero-dusk.jpg)}
.hero:before{content:"";position:absolute;inset:0;background:linear-gradient(180deg,rgba(10,17,29,.35),rgba(10,17,29,0) 35%,rgba(10,17,29,.55) 72%,#0A111D)}
.hero>*{position:relative}
.brand{position:absolute;left:20px;top:18px;font:600 22px Georgia,"Times New Roman",serif;text-shadow:0 2px 8px rgba(0,0,0,.6)}
.lang{position:absolute;right:16px;top:14px;display:flex;padding:3px;border-radius:12px;background:rgba(10,17,29,.7)}
.lang button{min-width:44px;min-height:38px;border-radius:9px;font-size:14px;font-weight:600;color:#C9D3E2}
.lang button[aria-pressed=true]{background:#2A3750;color:#fff}
h1{margin:0;font:600 31px/1.15 Georgia,"Times New Roman",serif;text-wrap:balance;overflow-wrap:anywhere}
.sub{margin:6px 0 0;color:#D5DDE8}
section{background:var(--card);border:1px solid var(--line);border-radius:20px;box-shadow:var(--sh);padding:18px}
h2{margin:0 0 10px;font-size:18px;letter-spacing:-.2px}
p{margin:0}.muted{color:var(--muted)}.small{font-size:14px}
.stay{display:grid;grid-template-columns:1fr auto 1fr;align-items:center;gap:10px;text-align:center}
.stay b{display:block;font-size:18px}.stay i{width:1px;height:44px;background:var(--line)}
.row{display:flex;align-items:center;justify-content:space-between;gap:12px}
.row+.row{margin-top:10px}.row b{overflow-wrap:anywhere}
.btn{display:inline-flex;align-items:center;justify-content:center;min-height:48px;padding:0 18px;border-radius:14px;background:#25314A;border:1px solid var(--line);font-weight:600;text-decoration:none;color:var(--ink);white-space:nowrap}
.btn.main{background:linear-gradient(180deg,#FFB26A,#E8862F);color:#23130A;border:0}
.btns{display:flex;flex-wrap:wrap;gap:10px;margin-top:14px}.btns .btn{flex:1}
.zone{padding:14px 0;border-top:1px solid var(--line)}.zone:first-of-type{border-top:0;padding-top:4px}
.zone .now{font-size:14px;color:var(--muted)}
.step{display:flex;align-items:center;gap:6px}
.step button{width:50px;height:50px;border-radius:15px;background:#25314A;border:1px solid var(--line);font-size:25px;line-height:1}
.step button:disabled{opacity:.35}
.step b{min-width:76px;text-align:center;font-size:25px;font-variant-numeric:tabular-nums}
.pre{white-space:pre-line;overflow-wrap:anywhere}
.msg{min-height:21px;margin-top:8px;font-size:14px;color:#FFC07A}
footer{text-align:center;color:var(--muted);font-size:14px;padding-top:6px}
.center{min-height:100vh;display:grid;place-content:center;text-align:center;gap:10px;padding:24px}
`;
const SCRIPT = `
const T={ro:{hi:'Bun venit',stay:'Sejurul vostru',inn:'Sosire',out:'Plecare',from:'de la',till:'până la',arrival:'Cum ajungeți',map:'Deschide harta',call:'Sună gazda',wifi:'Wi-Fi',net:'Rețea',pass:'Parolă',copy:'Copiază',copied:'Copiat',heat:'Căldura',now:'Acum',warm:'încălzește',wait:'Se trimite…',sent:'Trimis. Camera se încălzește treptat.',slow:'Prea repede. Încearcă din nou peste un minut.',err:'Nu a mers. Încearcă din nou.',off:'Termostatul nu are semnal acum.',lim:'Între {a}° și {b}°.',lights:'Luminile și muzica',lt:'Aplicația pentru peretele de lumini merge pe telefoane Android, cât sunteți pe Wi-Fi-ul vilei.',lb:'Descarcă aplicația',rules:'Regulile casei',tips:'Ce recomandăm în zonă',later:'Parola Wi-Fi și reglarea căldurii apar aici în ziua sosirii.',over:'Mulțumim că ați stat la noi. Vă mai așteptăm!',gone:'Linkul nu mai e valabil.',net0:'Nu pot încărca pagina. Verifică internetul.',ppl:'persoane',down:'Mai rece',up:'Mai cald'},
en:{hi:'Welcome',stay:'Your stay',inn:'Arrival',out:'Departure',from:'from',till:'until',arrival:'Getting here',map:'Open map',call:'Call the host',wifi:'Wi-Fi',net:'Network',pass:'Password',copy:'Copy',copied:'Copied',heat:'Heating',now:'Now',warm:'heating',wait:'Sending…',sent:'Sent. The room warms up gradually.',slow:'Too fast. Try again in a minute.',err:'That did not work. Please try again.',off:'The thermostat has no signal right now.',lim:'Between {a}° and {b}°.',lights:'Lights and music',lt:'The app for the light wall works on Android phones while you are on the villa\\'s Wi-Fi.',lb:'Download the app',rules:'House rules',tips:'What we recommend nearby',later:'The Wi-Fi password and the heating controls appear here on your arrival day.',over:'Thank you for staying with us. Come back soon!',gone:'This link is no longer valid.',net0:'The page could not load. Check your connection.',ppl:'guests',down:'Cooler',up:'Warmer'}};
const Z=[[/parter/i,'Parter','Ground floor'],[/etaj/i,'Etaj 1','First floor'],[/mansard/i,'Mansardă','Attic'],[/casa\\s*mica/i,'Casa mică','Small house']];
let L=(()=>{try{return localStorage.getItem('gl')}catch{}})()||(/^ro/i.test(navigator.language)?'ro':'en'),D=null,W={},M={};
const $=document.getElementById('m'),e=s=>String(s??'').replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
const link=s=>e(s).replace(/https:\\/\\/[^\\s<]+/g,u=>'<a href="'+u+'" target="_blank" rel="noopener">'+u.slice(8).replace(/\\/$/,'')+'</a>');
const n=x=>x==null?'–':String(Math.round(x*10)/10).replace('.',L==='ro'?',':'.');
const day=d=>new Date(d+'T12:00:00Z').toLocaleDateString(L==='ro'?'ro-RO':'en-GB',{weekday:'short',day:'numeric',month:'long',timeZone:'UTC'});
const pick=a=>L==='en'?(a[1]||a[0]):a[0]||a[1];
const zn=g=>{const z=Z.find(z=>z[0].test(g));return z?z[L==='ro'?1:2]:g};
function draw(){const t=T[L];document.documentElement.lang=L;if(!D)return;const h=new Date().getHours(),pic=h<7||h>=20?'hero':h<10?'hero-dawn':h<17?'hero-day':'hero-dusk';
const sec=(h,b)=>'<section><h2>'+h+'</h2>'+b+'</section>',txt=(h,a,x='')=>pick(a)||x?sec(h,(pick(a)?'<p class="pre">'+link(pick(a))+'</p>':'')+x):'';
const btns=(D.map?'<a class="btn" href="'+e(D.map)+'" target="_blank" rel="noopener">'+t.map+'</a>':'')+(D.phone?'<a class="btn" href="tel:'+e(D.phone.replace(/[^\\d+]/g,''))+'">'+t.call+'</a>':'');
$.innerHTML='<div class="hero" data-pic="'+pic+'"><span class="brand">GeoVila</span><div class="lang">'+['ro','en'].map(l=>'<button data-l="'+l+'" aria-pressed="'+(l===L)+'">'+l.toUpperCase()+'</button>').join('')+'</div><h1>'+t.hi+(D.name?', '+e(D.name):'')+'</h1><p class="sub">'+e(D.unit)+(D.guests?' · '+D.guests+' '+t.ppl:'')+'</p></div>'
+(D.over?'<section><p>'+t.over+'</p></section>':'')
+'<section class="stay"><div><span class="small muted">'+t.inn+'</span><b>'+day(D.start)+'</b><span class="small muted">'+t.from+' '+e(D.checkin)+'</span></div><i></i><div><span class="small muted">'+t.out+'</span><b>'+day(D.end)+'</b><span class="small muted">'+t.till+' '+e(D.checkout)+'</span></div></section>'
+(D.wifi?sec(t.wifi,'<div class="row"><span><span class="small muted">'+t.net+'</span><br><b>'+e(D.wifi.name)+'</b></span></div>'+(D.wifi.pass?'<div class="row"><span><span class="small muted">'+t.pass+'</span><br><b>'+e(D.wifi.pass)+'</b></span><button class="btn" data-copy>'+t.copy+'</button></div>':'')):'')
+(D.zones.length?sec(t.heat,D.zones.map(z=>{const w=W[z.code]??z.setp,dead=z.online===false||w==null;return '<div class="zone"><div class="row"><div><b>'+e(zn(z.gateway))+'</b><div class="now">'+(dead?t.off:t.now+' '+n(z.temp)+'°'+(z.run?', '+t.warm:''))+'</div></div><div class="step"><button data-z="'+e(z.code)+'" data-d="-.5" aria-label="'+t.down+'"'+(dead||w<=D.min?' disabled':'')+'>−</button><b>'+n(w)+'°</b><button data-z="'+e(z.code)+'" data-d=".5" aria-label="'+t.up+'"'+(dead||w>=D.max?' disabled':'')+'>+</button></div></div><div class="msg" role="status">'+(M[z.code]?t[M[z.code]]:'')+'</div></div>'}).join('')+'<p class="small muted">'+t.lim.replace('{a}',n(D.min)).replace('{b}',n(D.max))+'</p>'):'')
+(!D.here&&!D.over?'<section><p class="muted">'+t.later+'</p></section>':'')
+(D.lights?sec(t.lights,'<p class="muted">'+t.lt+'</p><div class="btns"><a class="btn" href="'+e(D.lights)+'">'+t.lb+'</a></div>'):'')
+txt(t.arrival,D.arrival,btns?'<div class="btns">'+btns+'</div>':'')+txt(t.rules,D.rules)+txt(t.tips,D.tips)+'<footer>GeoVila · Moieciu de Sus</footer>'}
async function load(){try{const r=await fetch(location.pathname.replace(/\\/$/,'')+'/data',{cache:'no-store'});if(r.status===404){D=null;$.innerHTML='<div class="center"><p>'+T[L].gone+'</p></div>';return}if(!r.ok)throw 0;const d=await r.json();for(const z of d.zones)if(W[z.code]===z.setp){delete W[z.code];delete M[z.code]}D=d;draw()}catch{if(!D)$.innerHTML='<div class="center"><p>'+T[L].net0+'</p></div>'}}
const tm={};
async function send(c){M[c]='wait';draw();try{const r=await fetch(location.pathname.replace(/\\/$/,'')+'/heat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({zone:c,target:W[c]})});M[c]=r.ok?'sent':r.status===429?'slow':'err';if(!r.ok)delete W[c]}catch{M[c]='err';delete W[c]}draw();setTimeout(load,8000)}
document.addEventListener('click',ev=>{const b=ev.target.closest('button');if(!b)return;if(b.dataset.l){L=b.dataset.l;try{localStorage.setItem('gl',L)}catch{}draw()}
else if('copy' in b.dataset){const p=D.wifi.pass,ok=()=>{b.textContent=T[L].copied};if(navigator.clipboard)navigator.clipboard.writeText(p).then(ok,()=>{});}
else if(b.dataset.z){const c=b.dataset.z,z=D.zones.find(z=>z.code===c);W[c]=Math.min(D.max,Math.max(D.min,Math.round(((W[c]??z.setp)+Number(b.dataset.d))*2)/2));delete M[c];draw();clearTimeout(tm[c]);tm[c]=setTimeout(()=>send(c),1200)}});
load();setInterval(()=>{if(!document.hidden)load()},60000);
`;
const nonce = () => btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(12))));
function page(body, script, status = 200) {
  const k = nonce();
  return new Response(`<!doctype html><html lang="ro"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><meta name="theme-color" content="#0A111D"><title>GeoVila</title><style nonce="${k}">${CSS}</style></head><body>${body}${script ? `<script nonce="${k}">${script}</script>` : ''}</body></html>`, {
    status, headers: { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'Referrer-Policy': 'no-referrer', 'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY',
      'Content-Security-Policy': `default-src 'none'; img-src 'self'; style-src 'nonce-${k}'; script-src 'nonce-${k}'; connect-src 'self'; base-uri 'none'; form-action 'none'` } });
}
export const guestPage = () => page('<main id="m"><div class="center"><p class="muted">GeoVila…</p></div></main>', SCRIPT);
export const guestGone = () => page('<main><div class="center"><h1>GeoVila</h1><p class="muted">Linkul nu mai e valabil.<br>This link is no longer valid.</p></div></main>', '', 404);
