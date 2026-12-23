// KCZ Launcher arayüz mantığı
const $ = (id) => document.getElementById(id);
const api = window.kcz;
let LINUX = false; // istemci_bilgi gelince ayarlanır

let ayarlar = {};
let girisli = false;
let hesapAdi = '';
let hesapUuid = '';
let benimKisi = ''; // sunucudaki kişi anahtarım (ID'nin sahibi); hesap değişse de aynı kalır
const oyunUuid = new Map(); // kişi anahtarı -> şu an kullandığı Minecraft hesabı (kafası ve skini için)
const oyunHesabi = (u) => oyunUuid.get(String(u || '').replace(/-/g, '').toLowerCase()) || u;
// İsimle (premium olmadan) giren arkadaşların Dolap skini: KCZ Core'dan (kişi ve oyun hesabı uuid'i -> data URL)
globalThis.kczSkin = new Map();
let kczSkinZaman = 0;
async function kczSkinleriAl(liste) {
  if (Date.now() - kczSkinZaman < 300000) return;
  const ids = [...new Set(liste.filter((x) => x.tur === 'arkadas').map((x) => x.mc_uuid))].slice(0, 60);
  if (!ids.length) return;
  kczSkinZaman = Date.now();
  const r = await api.sosyal('skin_al', { p_uuidler: ids }).catch(() => null);
  if (!r || !r.ok || !Array.isArray(r.veri)) { kczSkinZaman = 0; return; }
  kczSkin.clear();
  for (const s of r.veri) {
    const d = 'data:image/png;base64,' + s.png, u = String(s.uuid).toLowerCase(), o = oyunUuid.get(u);
    kczSkin.set(u, d);
    if (o) kczSkin.set(String(o).replace(/-/g, '').toLowerCase(), d);
  }
}
let oyunDurumu = 'bosta';   // bosta | acik
// "+ Bir oyun daha aç": kaç oyun açık, hangi hesaplarla; şu an açılmakta olan ikinci oyunun hesabı
let acikOyunSayisi = 0, acikHesaplar = [], ekOyunAciliyor = '', ekOyunZaman = 0;
let is = null;              // devam eden iş: { tur: 'oyna' | 'yukle', surum, yuzde, metin }
let sunucular = [];         // { ad, adres, ikon, veri? }
let surumVeri = { liste: [], enSon: {} };
let filtre = 'release';
let gosterilen = 80;

const TUR_ADI = { release: 'Sürüm', snapshot: 'Snapshot', old_beta: 'Beta', old_alpha: 'Alpha' };
const YUK_AD = { vanilla: 'Vanilla', fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge' };
const OYNA_SVG = '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>';

function yaz(id, metin) { $(id).textContent = metin; }
function el(etiket, sinif, metin) {
  const e = document.createElement(etiket);
  if (sinif) e.className = sinif;
  if (metin != null) e.textContent = metin;
  return e;
}
function tarihYaz(t) {
  try { return new Date(t).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', year: 'numeric' }); }
  catch { return ''; }
}
function sayiYaz(n) {
  if (n >= 1e6) return (n / 1e6).toFixed(1).replace('.0', '') + ' Mn';
  if (n >= 1e3) return Math.round(n / 1e3) + ' B';
  return String(n);
}

/* ---------- Bildirim ---------- */
let bildirimZaman = null;
function bildirim(metin, hata = false) {
  const b = $('bildirim');
  b.hidden = true;
  void b.offsetWidth;
  b.textContent = metin;
  b.classList.toggle('hata', hata);
  b.hidden = false;
  clearTimeout(bildirimZaman);
  bildirimZaman = setTimeout(() => { b.hidden = true; }, hata ? 6000 : 3000);
}

/* =========================================================
   TEMA, RENK, SAYDAMLIK
   ========================================================= */
const TEMALAR = {
  // Gri ayrı tema değil (12-07): Siyah'ın "Tema rengi" seçeneği (eski ayar launcher'da çevrilir)
  siyah: { ad: 'Siyah', alt: 'Koyu · Tema rengi seçilir', v: '#fafafa', v2: '#737373' },
  // Manzara temaları: arka planda çizilmiş blok dünyası, OYNA ana alanda (body.manzara).
  // 12-15: kimlikler eski (cam/sinema/gece, oyun içi mod da bunları tanır), görünen adlar Dünya / Nether / End.
  // Her birinin kendi logosu (logo-dunya.svg, logo.svg, logo-end.svg) ve logoyla aynı piksel bloklu arka planı var.
  gece: { ad: 'End', alt: 'Mor bloklar · Enderman', v: '#c084fc', v2: '#e9d5ff', manzara: true },
  sinema: { ad: 'Nether', alt: 'Kara taş ve lav · Ghast', v: '#ff7a1a', v2: '#ffc89a', manzara: true },
  cam: { ad: 'Dünya', alt: 'Çimen ve toprak · Creeper', v: '#7ed957', v2: '#c8ef8a', manzara: true },
  performans: { ad: 'Performans', alt: 'Animasyonsuz, en hafif', v: '#fafafa', v2: '#737373' },
  // Sade: ayrı kart değil, Performans'ın alt seçeneği (Performans seçiliyken altta "Sade görünüm")
  sade: { ad: 'Sade', alt: 'Sadece OYNA, en sade', v: '#fafafa', v2: '#a1a1aa', kartYok: true }
};
// Siyah temanın arka plan rengi ("Tema rengi"). taban: paneller (r, g, b), za/zb: pencere, canli: seçim
// düğmesinin rengi, vurgu: bu renge geçince (vurgu hâlâ öncekinin kendi rengiyse) gelen vurgu rengi.
// gri = eski Gri teması (kedi, yağmur, taş tuğla). Rust'taki ayarlar::TEMA_RENKLERI ile aynı kimlikler.
const TEMA_RENKLERI = [
  { id: 'siyah', ad: 'Siyah', taban: '0, 0, 0', za: '#050505', zb: '#000000', canli: '#000000', vurgu: '#fafafa' },
  { id: 'gri', ad: 'Gri', taban: '24, 24, 27', za: '#232328', zb: '#0d0d10', canli: '#71717a', vurgu: '#a1a1aa' },
  { id: 'lacivert', ad: 'Lacivert', taban: '12, 16, 40', za: '#151b42', zb: '#05071a', canli: '#1e3a8a', vurgu: '#fafafa' },
  { id: 'mavi', ad: 'Gece mavisi', taban: '8, 24, 46', za: '#0e2a4d', zb: '#030c19', canli: '#2563eb', vurgu: '#fafafa' },
  { id: 'petrol', ad: 'Petrol', taban: '6, 30, 34', za: '#0c3034', zb: '#021214', canli: '#0e7490', vurgu: '#fafafa' },
  { id: 'yesil', ad: 'Orman', taban: '10, 30, 18', za: '#13321f', zb: '#04120a', canli: '#15803d', vurgu: '#fafafa' },
  { id: 'mor', ad: 'Mor', taban: '26, 12, 44', za: '#281444', zb: '#0b0517', canli: '#7e22ce', vurgu: '#fafafa' },
  { id: 'gul', ad: 'Gül', taban: '40, 10, 30', za: '#3b1131', zb: '#140410', canli: '#be185d', vurgu: '#fafafa' },
  { id: 'bordo', ad: 'Bordo', taban: '42, 8, 16', za: '#3e0e19', zb: '#140306', canli: '#9f1239', vurgu: '#fafafa' },
  { id: 'kizil', ad: 'Kızıl', taban: '46, 8, 8', za: '#430d0b', zb: '#160302', canli: '#dc2626', vurgu: '#fafafa' },
  { id: 'kahve', ad: 'Kahve', taban: '34, 22, 12', za: '#352310', zb: '#120a04', canli: '#92400e', vurgu: '#fafafa' },
  { id: 'kehribar', ad: 'Kehribar', taban: '40, 28, 6', za: '#3d2a08', zb: '#140d02', canli: '#d97706', vurgu: '#fafafa' },
];
function temaRengi() {
  return TEMA_RENKLERI.find((r) => r.id === ayarlar.temaRengi) || TEMA_RENKLERI[0];
}
/** Ekranda görünen tema: Siyah + gri tema rengi eski Gri teması gibi (süsler, kedi, OYNA renkleri) */
function gorunenTema() {
  const t = ayarlar.tema || 'siyah';
  if (t === 'gri') return 'gri'; // launcher eski ayarı henüz çevirmediyse
  return t === 'siyah' && ayarlar.temaRengi === 'gri' ? 'gri' : t;
}
const RENKLER = [['Gri', '#a1a1aa'],['Beyaz', '#fafafa'], ['Mor', '#8b5cf6'], ['Mavi', '#3b82f6'], ['Turkuaz', '#06b6d4'],
  ['Yeşil', '#22c55e'], ['Sarı', '#eab308'], ['Turuncu', '#f97316'], ['Kırmızı', '#ef4444'], ['Pembe', '#ec4899']];
const SAYDAMLIK = [
  ['Opak', 'Pencere tamamen kapalı, arkası görünmez.'],
  ['Koyu cam', 'Siyah cam: arkası koyulaşmış görünür, yazılar çok rahat okunur.'],
  ['Saydam', 'Siyah saydam cam: arkadaki masaüstü ve pencereler net görünür.'],
  ['Tamamen saydam', 'Pencerenin zemini yok: arkadaki her şey görünür, sadece paneller ve yazılar kalır.']
];

function rgb(h) { h = h.replace('#', ''); return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16)); }
function acikMi(h) { const [r, g, b] = rgb(h); return 0.299 * r + 0.587 * g + 0.114 * b > 150; }
function kaydir(h, d) {
  let [r, g, b] = rgb(h).map((x) => x / 255);
  const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
  let hu = 0, sa = 0;
  const l = (mx + mn) / 2;
  if (mx !== mn) {
    const dd = mx - mn;
    sa = l > 0.5 ? dd / (2 - mx - mn) : dd / (mx + mn);
    hu = mx === r ? (g - b) / dd + (g < b ? 6 : 0) : mx === g ? (b - r) / dd + 2 : (r - g) / dd + 4;
    hu /= 6;
  }
  hu = (hu + d / 360 + 1) % 1;
  const q = l < 0.5 ? l * (1 + sa) : l + sa - l * sa, p = 2 * l - q;
  const f = (t) => { t = (t + 1) % 1; return t < 1 / 6 ? p + (q - p) * 6 * t : t < 0.5 ? q : t < 2 / 3 ? p + (q - p) * (2 / 3 - t) * 6 : p; };
  return '#' + [f(hu + 1 / 3), f(hu), f(hu - 1 / 3)].map((x) => Math.round(x * 255).toString(16).padStart(2, '0')).join('');
}

/* Oyuncu kafası: skin Mojang'dan alınır (yüz + şapka katmanı). Olmazsa mc-heads yedek. */
function kafaKoy(img, kimlik, boyut = 68) {
  if (!kimlik) return;
  img.style.imageRendering = 'pixelated';
  api.kafaDokusu(String(kimlik)).then((doku) => {
    if (!doku) { img.src = `https://mc-heads.net/avatar/${encodeURIComponent(kimlik)}/${boyut}`; return; }
    const r = new Image();
    r.onload = () => {
      const c = document.createElement('canvas');
      c.width = 8; c.height = 8;
      const g = c.getContext('2d');
      g.imageSmoothingEnabled = false;
      g.drawImage(r, 8, 8, 8, 8, 0, 0, 8, 8);
      g.drawImage(r, 40, 8, 8, 8, 0, 0, 8, 8);
      img.src = c.toDataURL();
    };
    r.onerror = () => { img.src = `https://mc-heads.net/avatar/${encodeURIComponent(kimlik)}/${boyut}`; };
    r.src = doku;
  }).catch(() => { img.src = `https://mc-heads.net/avatar/${encodeURIComponent(kimlik)}/${boyut}`; });
}

/* Hafif mod: Performans teması ya da Düşük / Çok düşük ayar seçiliyse launcher'daki tüm
   animasyonlar, bulanık cam ve süsler kapanır; skinler durur (zayıf bilgisayarda kasmasın). */
if (window.__KCZ_DUZ) document.documentElement.classList.add('duz');
if (/Linux/.test(navigator.userAgent) && !/Android/.test(navigator.userAgent)) document.documentElement.classList.add('linux');
function hafifMi() {
  return yavasEkran || ayarlar.tema === 'performans' || ayarlar.tema === 'sade' || ['cokdusuk', 'dusuk'].includes(ayarlar.performansSeviye)
    || (!ayarlar.performansSeviye && ayarlar.sistemZayif === true);
}
let hafifOnceki = null;
/* Linux'ta ekran kartı hızlandırması çalışmıyorsa süsler pencereyi dondurur (saniyede 1-2 kare).
   Açılışta kare hızı ölçülür; çok düşükse bu açılış için hafif moda geçilir. */
var yavasEkran = false;
function ekranHiziOlc() {
  if (!document.documentElement.classList.contains('linux') || hafifMi()) return;
  let n = 0, bas = 0;
  const kare = (ms) => {
    if (document.hidden || oyunDurumu === 'acik') { n = 0; bas = 0; setTimeout(() => requestAnimationFrame(kare), 2000); return; }
    if (!bas) bas = ms; else n++;
    if (ms - bas < 3000) { requestAnimationFrame(kare); return; }
    if (n / (ms - bas) * 1000 > 18 || hafifMi()) return;
    yavasEkran = true; hafifOnceki = null; hafifUygula();
    bildirim('Ekran kartı hızlandırması çalışmıyor: launcher akıcı olsun diye hafif moda geçti.');
  };
  requestAnimationFrame(kare);
}
setTimeout(ekranHiziOlc, 5000);
function hafifUygula() {
  const h = hafifMi();
  document.body.classList.toggle('hafif', h);
  // Pencerenin saydam/düz olması ancak launcher yeniden açılınca değişir
  if (hafifOnceki !== null && h !== hafifOnceki && typeof window.__KCZ_DUZ === 'boolean' && h !== window.__KCZ_DUZ) {
    bildirim(h ? 'Hafif mod açıldı. Pencere launcher yeniden açılınca tamamen hafifler.'
      : 'Hafif mod kapandı. Saydam pencere launcher yeniden açılınca geri gelir.');
  }
  hafifOnceki = h;
  // Tema maskotu (sol üst) ve sahne süsleri: hafif modda ve "Tema maskotu" kapalıyken yok
  if (window.kczMaskot) window.kczMaskot.uygula(gorunenTema(), ayarlar.maskot !== false, h);
  if (h) { try { vitrinGuncelle(); } catch { /* vitrin henüz kurulmadı */ } }
  if (h) document.querySelectorAll('.model3d').forEach((m) => {
    m.classList.remove('takip'); delete m.dataset.emote;
    m.style.setProperty('--bx', '0deg'); m.style.setProperty('--by', '0deg');
  });
}

function temaUygula() {
  const t = TEMALAR[ayarlar.tema] || TEMALAR.siyah;
  const v = ayarlar.vurgu || t.v;
  document.body.dataset.tema = gorunenTema();
  // Siyah'ın görünümü: Performans da aynı (12-19), sadece animasyon ve efektler kapalı
  document.body.classList.toggle('kara', ['siyah', 'performans'].includes(gorunenTema()));
  // Siyah'ın tema rengi: paneller, pencere ve sahne o renge bürünür (gri: eski Gri temasının kendi kuralları)
  const ton = ayarlar.tema === 'siyah' ? temaRengi() : null;
  const bs = document.body.style;
  if (ton && !['siyah', 'gri'].includes(ton.id)) {
    bs.setProperty('--taban', ton.taban);
    bs.setProperty('--cam', ton.taban);
    bs.setProperty('--ton', ton.taban);
    bs.setProperty('--za', ton.za);
    bs.setProperty('--zb', ton.zb);
  } else {
    ['--taban', '--cam', '--ton', '--za', '--zb'].forEach((x) => bs.removeProperty(x));
  }
  // Siyah: kendi görünümü, ama yerleşim End'deki gibi (OYNA sahnede sol altta, sunucu adı büyük, karakter sağda)
  manzaraYerlesim(!!t.manzara && TEMALAR[ayarlar.tema] === t, ['siyah', 'performans'].includes(ayarlar.tema));
  // Karakterin boyu temaya göre değişebilir (Siyah'ta küçük)
  try { if (skinler.length) vitrinGuncelle(); } catch { /* vitrin henüz kurulmadı */ }
  // Performans teması: saydamlık ve efektler kapalı (en az işlemci ve ekran kartı kullanımı)
  document.body.dataset.saydam = ayarlar.tema === 'performans' ? '0' : String(ayarlar.saydamlik ?? 1);
  hafifUygula();
  const kok = document.documentElement.style;
  kok.setProperty('--v', v);
  kok.setProperty('--v2', v.toLowerCase() === t.v ? t.v2 : v.toLowerCase() === '#a1a1aa' ? '#e4e4e7' : kaydir(v, 50));
  kok.setProperty('--vy', acikMi(v) ? '#0b0d10' : '#ffffff');
  logoUygula(t, v);
  temaPaneliCiz();
}

/* ---------- Logo: temaya ve vurgu rengine göre (12-16) ----------
   Sade: siyah zemin, beyaz KCZ. Vurgu rengi seçildiyse: düz logo o renkte, yanındaki KCZ yazısı da.
   Seçilmediyse temanın kendi logosu (End mor, Dünya yeşil, Siyah gümüş, Nether turuncu).
   Pencere / görev çubuğu / tepsi simgesi de aynı logoya döner. */
const LOGO_HARFLER = ['M274 276H312.5V490L477 276H524.5L387 457 488.5 584.6A117 117 0 0 0 674.3 581L705.2 603.6A155.3 155.3 0 0 1 458.6 608.5L362.5 489 312.5 553.5V747.5H274Z',
  'M428.3 480A155.3 155.3 0 0 1 646 371L625.5 404A117 117 0 0 0 463.5 522Z',
  'M549 276H750V315.5L567 608A97.5 97.5 0 0 1 529 595L704.5 314.5H520.5Z',
  'M488.5 660A174.5 174.5 0 0 0 522.5 676.5L503 708.7H750V747.5H458V708.5Z'];
function duzLogo(dis, harf, zemin, cizgi) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="112 112 800 800">`
    + `<rect x="117" y="117" width="790" height="790" rx="168" fill="${dis}"/>`
    + `<rect x="135" y="135" width="754" height="754" rx="150" fill="${zemin}"/>`
    + `<rect x="156.5" y="156.5" width="711" height="711" rx="136" fill="none" stroke="${cizgi}" stroke-width="5"/>`
    + `<g fill="${harf}">${LOGO_HARFLER.map((d) => `<path d="${d}"/>`).join('')}</g></svg>`;
  return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
}
const TEMA_LOGOSU = { gece: 'logo-end.svg', cam: 'logo-dunya.svg', siyah: 'logo-siyah.svg', performans: 'logo-siyah.svg', gri: 'logo-siyah.svg' };
let logoSon = '';
function logoUygula(t, v) {
  const gorunen = gorunenTema();
  const ozel = !!ayarlar.vurgu && ayarlar.vurgu.toLowerCase() !== String(t.v).toLowerCase();
  let src, yazi = '';
  if (gorunen === 'sade') {
    src = duzLogo('#2a2a2e', '#ffffff', '#050505', '#1c1c1f');
    yazi = '#ffffff';
  } else if (ozel) {
    src = duzLogo(v, v, '#0e0f11', kaydir(v, 0));
    yazi = v;
  } else {
    src = TEMA_LOGOSU[gorunen] || 'logo.svg';
  }
  document.documentElement.style.setProperty('--logo', `url("${src}")`);
  document.querySelectorAll('.logo, .acilis-logo, .giris-logo').forEach((i) => { if (i.getAttribute('src') !== src) i.src = src; });
  const y = $('logoYazi');
  if (y) y.style.color = yazi;
  // Görev çubuğu/pencere simgesi temaya göre değişmez: hep sade (siyah-beyaz) KCZ logosu
  if (!logoSon) pencereSimgesiYap(duzLogo('#2a2a2e', '#ffffff', '#050505', '#1c1c1f'));
  logoSon = src;
}
let simgeZaman = 0;
function pencereSimgesiYap(src) {
  clearTimeout(simgeZaman);
  // Renk seçerken her tıkta değil, durunca bir kez
  simgeZaman = setTimeout(() => {
    if (!api.pencereSimgesi) return;
    const r = new Image();
    r.onload = () => {
      try {
        const c = document.createElement('canvas');
        c.width = c.height = 256;
        c.getContext('2d').drawImage(r, 0, 0, 256, 256);
        api.pencereSimgesi(c.toDataURL('image/png').split(',')[1]);
      } catch { /* çizilemedi: simge eski haliyle kalır */ }
    };
    r.src = src;
  }, 600);
}

/* Manzara temaları (Cam, Sinema, Gece): OYNA ve sürüm menüsü sol panelden ana sahneye taşınır,
   başka temaya geçince sol paneldeki yerlerine döner. Olay dinleyicileri ve id'ler aynı kalır. */
const manzaraYer = { blok: null, acilir: null };
function manzaraYerlesim(acik, endDuzen = false) {
  document.body.classList.toggle('manzara', acik);
  document.body.classList.toggle('end-duzen', endDuzen && !acik);
  acik = acik || endDuzen;
  const blok = document.querySelector('.oyna-blok'), acilir = $('surumAcilir'), sahne = $('sahne');
  if (!blok || !acilir || !sahne) return;
  if (!manzaraYer.blok) {
    manzaraYer.blok = { ana: blok.parentNode, sonraki: blok.nextSibling };
    manzaraYer.acilir = { ana: acilir.parentNode, sonraki: acilir.nextSibling };
  }
  if (acik) {
    if (blok.parentNode !== sahne) sahne.append(blok);
    if (acilir.parentNode !== sahne) sahne.append(acilir);
  } else {
    if (blok.parentNode !== manzaraYer.blok.ana) manzaraYer.blok.ana.insertBefore(blok, manzaraYer.blok.sonraki);
    if (acilir.parentNode !== manzaraYer.acilir.ana) manzaraYer.acilir.ana.insertBefore(acilir, manzaraYer.acilir.sonraki);
  }
}

let temaKayit = null;
let temaBekleyen = {};
function temaKaydet(degisim) {
  Object.assign(ayarlar, degisim);
  Object.assign(temaBekleyen, degisim);
  temaUygula();
  clearTimeout(temaKayit);
  temaKayit = setTimeout(async () => {
    const giden = temaBekleyen;
    temaBekleyen = {};
    const a = await api.ayarlariKaydet(giden);
    ayarlar = { ...a, ...temaBekleyen };
  }, 200);
}

function temaPaneliCiz() {
  const tk = $('temalar');
  if (!tk.children.length) {
    for (const [id, t] of Object.entries(TEMALAR)) {
      if (t.kartYok) continue;
      const b = el('button', 'tema');
      b.dataset.tema = id;
      const on = el('span', 'tema-onizleme');
      on.append(el('i'), el('u'));
      const m = window.kczMaskot && window.kczMaskot.onizleme(id);
      if (m) {
        const s = el('span', 'tema-maskot');
        s.innerHTML = m;
        on.append(s);
      }
      b.append(on, el('b', '', t.ad), el('small', '', t.alt));
      b.addEventListener('click', () => {
        if (id === 'sade' && ayarlar.tema !== 'sade') try { localStorage.setItem('sadeOncekiTema', ayarlar.tema || 'siyah'); } catch { /* yok */ }
        // Siyah: seçili tema renginin vurgusuyla (gri tema rengi = gri vurgu)
        temaKaydet({ tema: id, vurgu: id === 'siyah' ? temaRengi().vurgu : t.v });
      });
      tk.append(b);
    }
    // Siyah'ın tema rengi: seçince arka plan o renge bürünür; vurgu hâlâ önceki rengin kendi vurgusuysa o da değişir
    for (const r of TEMA_RENKLERI) {
      const b = el('button', 'renk ton');
      b.title = r.ad;
      b.setAttribute('aria-label', r.ad);
      b.dataset.ton = r.id;
      b.style.background = `radial-gradient(circle at 32% 28%, ${r.canli}, ${r.za} 78%)`;
      b.addEventListener('click', () => {
        const onceki = temaRengi();
        const degisim = { temaRengi: r.id };
        if ((ayarlar.vurgu || '').toLowerCase() === onceki.vurgu) degisim.vurgu = r.vurgu;
        temaKaydet(degisim);
      });
      $('temaRenkleri').append(b);
    }
    for (const [ad, h] of RENKLER) {
      const b = el('button', 'renk');
      b.title = ad;
      b.setAttribute('aria-label', ad);
      b.dataset.renk = h;
      b.style.background = h;
      b.addEventListener('click', () => temaKaydet({ vurgu: h }));
      $('renkler').append(b);
    }
    SAYDAMLIK.forEach(([ad], i) => {
      const b = el('button', 'saydam-btn');
      b.dataset.s = i;
      b.append(el('i'), document.createTextNode(ad));
      b.addEventListener('click', () => temaKaydet({ saydamlik: i }));
      $('saydamlar').append(b);
    });
    $('ozelRenk').addEventListener('input', (e) => temaKaydet({ vurgu: e.target.value }));
    $('maskotSec').addEventListener('change', (e) => temaKaydet({ maskot: e.target.checked }));
    // Performans > Sade görünüm: açınca Sade tema, kapatınca önceki tema (bu bilgisayarda hatırlanır)
    const sadeDegis = (e) => {
      if (e.target.checked) {
        if (ayarlar.tema !== 'sade') try { localStorage.setItem('sadeOncekiTema', ayarlar.tema || 'siyah'); } catch { /* yok */ }
        temaKaydet({ tema: 'sade', vurgu: TEMALAR.sade.v });
      } else {
        let onceki = 'siyah';
        try { onceki = localStorage.getItem('sadeOncekiTema') || 'siyah'; } catch { /* yok */ }
        // Eski "gri" = Siyah + gri tema rengi
        if (onceki === 'gri') { temaKaydet({ tema: 'siyah', temaRengi: 'gri', vurgu: '#a1a1aa' }); return; }
        if (!TEMALAR[onceki] || onceki === 'sade') onceki = 'siyah';
        temaKaydet({ tema: onceki, vurgu: onceki === 'siyah' ? temaRengi().vurgu : TEMALAR[onceki].v });
      }
    };
    $('sadeSec').addEventListener('change', sadeDegis);
    $('sadeSec2').addEventListener('change', sadeDegis);
  }
  $('maskotSec').checked = ayarlar.maskot !== false;
  $('sadeSec').checked = ayarlar.tema === 'sade';
  document.querySelectorAll('.tema').forEach((b) => b.classList.toggle('aktif', b.dataset.tema === ayarlar.tema || (b.dataset.tema === 'performans' && ayarlar.tema === 'sade')));
  $('sadeAltKart').hidden = !['performans', 'sade'].includes(ayarlar.tema);
  $('sadeSec2').checked = ayarlar.tema === 'sade';
  document.querySelectorAll('.renk:not(.ton)').forEach((b) => b.classList.toggle('secili', b.dataset.renk === ayarlar.vurgu));
  // Tema rengi sadece Siyah'ta; Siyah kartının önizlemesi seçili renkte
  const ton = temaRengi();
  $('temaRengiKart').hidden = ayarlar.tema !== 'siyah';
  document.querySelectorAll('.renk.ton').forEach((b) => b.classList.toggle('secili', b.dataset.ton === ton.id));
  yaz('temaRengiAd', ton.ad);
  const siyahOn = document.querySelector('.tema[data-tema="siyah"] .tema-onizleme');
  if (siyahOn) siyahOn.style.background = ton.id === 'siyah' ? '' : `linear-gradient(140deg, ${ton.za}, ${ton.zb})`;
  document.querySelectorAll('.saydam-btn').forEach((b) => b.classList.toggle('aktif', Number(b.dataset.s) === ayarlar.saydamlik));
  $('ozelRenk').value = ayarlar.vurgu || '#a1a1aa';
  yaz('renkKodu', ayarlar.vurgu || '');
  yaz('saydamAciklama', (SAYDAMLIK[ayarlar.saydamlik] || SAYDAMLIK[1])[1]);
}

/* =========================================================
   AYARLAR: soldaki kategoriler ve arama
   ========================================================= */
let ayarBolumu = 'gorunum';
function ayarBolumAc(ad) {
  ayarBolumu = ad;
  document.querySelectorAll('.ayar-kategori').forEach((b) => b.classList.toggle('aktif', b.dataset.bolum === ad));
  document.querySelectorAll('.ayar-bolum').forEach((b) => b.classList.toggle('aktif', b.dataset.bolum === ad));
  $('ayarIcerik').scrollTop = 0;
}
// Türkçe harflere duyarsız arama: "kosma" yazınca "Koşmayı" da bulunur
const aramaSade = (s) => String(s || '').toLocaleLowerCase('tr-TR')
  .replace(/ı/g, 'i').replace(/ş/g, 's').replace(/ğ/g, 'g').replace(/ü/g, 'u').replace(/ö/g, 'o').replace(/ç/g, 'c')
  .replace(/\s+/g, ' ');
function ayarAra(metin) {
  const q = aramaSade(metin).trim();
  const ic = $('ayarIcerik');
  ic.classList.toggle('araniyor', !!q);
  $('ayarMenu').classList.toggle('araniyor', !!q);
  let toplam = 0;
  document.querySelectorAll('.ayar-bolum').forEach((bolum) => {
    let say = 0;
    bolum.querySelectorAll('.ayar-kart, [data-ara], details.kayit').forEach((k) => {
      if (k.parentElement.closest('.ayar-kart')) return;
      const uy = !q || q.split(' ').every((p) => aramaSade((k.dataset.ara || '') + ' ' + k.textContent).includes(p));
      k.classList.toggle('ara-gizli', !uy);
      if (uy && !k.hidden) say++;
    });
    bolum.querySelectorAll('.ayar-grup').forEach((g) => {
      g.classList.toggle('ara-gizli', ![...g.children].some((c) => !c.classList.contains('ara-gizli') && !c.hidden));
    });
    bolum.querySelectorAll('.alt-baslik').forEach((h) => {
      const sonraki = h.nextElementSibling;
      h.classList.toggle('ara-gizli', !!q && !(sonraki && !sonraki.classList.contains('ara-gizli')));
    });
    bolum.classList.toggle('ara-gizli', !!q && say === 0);
    const kat = document.querySelector(`.ayar-kategori[data-bolum="${bolum.dataset.bolum}"]`);
    if (kat) kat.classList.toggle('eslesti', !!q && say > 0);
    toplam += say;
  });
  $('ayarBos').hidden = !q || toplam > 0;
  if (!q) ayarBolumAc(ayarBolumu);
  else ic.scrollTop = 0;
}
document.querySelectorAll('.ayar-kategori').forEach((b) => b.addEventListener('click', () => {
  if ($('ayarAra').value) { $('ayarAra').value = ''; ayarAra(''); }
  ayarBolumAc(b.dataset.bolum);
}));
$('ayarAra').addEventListener('input', (e) => ayarAra(e.target.value));
$('ayarAra').addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && e.target.value) { e.stopPropagation(); e.target.value = ''; ayarAra(''); }
});
// Ayarlar açıkken Ctrl+F ya da / aramaya götürür
document.addEventListener('keydown', (e) => {
  if (!$('sayfa-ayarlar').classList.contains('aktif')) return;
  if ((e.ctrlKey && e.key.toLowerCase() === 'f') || (e.key === '/' && !/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName))) {
    e.preventDefault();
    $('ayarAra').focus();
    $('ayarAra').select();
  }
});

/* =========================================================
   SADE TEMA: OYNA'nın altındaki sunucu yazısına tıklayınca küçük sunucu listesi
   ========================================================= */
$('oynaAlt').addEventListener('click', (e) => {
  if (document.body.dataset.tema !== 'sade') return;
  e.stopPropagation();
  document.body.classList.toggle('sade-liste');
});
document.addEventListener('click', (e) => {
  if (!document.body.classList.contains('sade-liste')) return;
  // Sekmeler (Profiller/Sunucular/Arkadaşlar) ve formlar arasında gezinirken açık kalsın
  if (e.target.closest('.yan-baslik, .sunucu-form, #oynaAlt')) return;
  const listede = e.target.closest('.sunucular');
  if (listede && e.target.closest('button, input, .sunucu-ekle, .sk-ekle')) return;
  setTimeout(() => document.body.classList.remove('sade-liste'), listede ? 160 : 0);
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && document.body.classList.contains('sade-liste')) document.body.classList.remove('sade-liste');
});

/* =========================================================
   SEKMELER
   ========================================================= */
function sayfaAc(ad) {
  document.body.dataset.sayfa = ad;
  document.body.classList.remove('sade-liste');
  document.querySelectorAll('.sekme').forEach((x) => x.classList.toggle('aktif', x.dataset.sayfa === ad));
  document.querySelectorAll('.sayfa').forEach((s) => s.classList.toggle('aktif', s.id === 'sayfa-' + ad));
  if (ad === 'surumler') surumListesiCiz();
  if (ad === 'modlar') modSayfasiAc();
  if (ad === 'kasa' && window.KczKasa) KczKasa.ac();
  if (ad === 'yonetim') panelYukle();
  if (ad === 'galeri') galeriYukle(); else if (typeof galeriTemizle === 'function') galeriTemizle();
  if (ad === 'bildir') setTimeout(() => $('bildirMetin').focus(), 50);
  if (ad === 'afk' && window.KczAfk) KczAfk.ac();
  acilirKapat();
}
document.querySelectorAll('.sekme').forEach((b) => b.addEventListener('click', () => sayfaAc(b.dataset.sayfa)));

/* =========================================================
   HESAP
   ========================================================= */
function hesabiGoster(d) {
  const once = girisli;
  girisli = !!(d && d.girisli);
  hesapAdi = girisli ? d.ad || 'Oyuncu' : '';
  hesapUuid = girisli ? String(d.uuid || '').replace(/-/g, '').toLowerCase() : '';
  if (window.KczSosyal) KczSosyal.yenile(false); // çıkışta ve hesap değişince eski arkadaşlar ekranda kalmasın
  if (girisli) {
    yaz('hesapAd', hesapAdi);
    yaz('hesapTur', d.google ? 'Google · hesap değiştir' : d.cevrimdisi ? 'Misafir · hesap değiştir' : 'Microsoft hesabı · hesap değiştir');
    setTimeout(() => { kimlikGoster(''); kimlikYukle(); }, 0);
    $('hesapBtn').title = 'Hesaplar';
    $('hesapKart').classList.add('girisli');
    yaz('hesapHarf', hesapAdi[0].toUpperCase());
    if (d.uuid) {
      const img = $('hesapAvatar');
      img.onload = () => { img.hidden = false; $('hesapHarf').hidden = true; };
      img.onerror = () => { img.hidden = true; $('hesapHarf').hidden = false; };
      kafaKoy(img, d.cevrimdisi ? d.ad : d.uuid); // isimle eklenen hesabın UUID'si Mojang'da yok: kafa adına göre
    }
  } else {
    const kaydedilenAd = localStorage.getItem('kcz_cevrimdisi_ad') || '';
    yaz('hesapAd', kaydedilenAd || 'Giriş yapılmadı');
    yaz('hesapTur', kaydedilenAd ? 'Çevrimdışı Mod · Oyna\'ya bas' : 'Ad gir veya Microsoft ile giriş yap');
    $('hesapBtn').title = 'Giriş yap';
    $('hesapKart').classList.remove('girisli');
    $('hesapAvatar').hidden = true;
    $('hesapHarf').hidden = false;
    yaz('hesapHarf', kaydedilenAd ? kaydedilenAd[0].toUpperCase() : '?');
    $('cevrimdisiPanel').hidden = false;
    $('cevrimdisiPanel').style.display = 'flex';
    $('cevrimdisiAdInput').value = kaydedilenAd;
  }
  if ($('cevrimdisiPanel') && girisli) { $('cevrimdisiPanel').hidden = true; $('cevrimdisiPanel').style.display = 'none'; }
  if (once !== girisli) skinleriYukle();
  oynaGuncelle();
}

function girisEkrani(adim) {
  $('girisSecim').hidden = adim !== 'secim';
  $('girisKod').hidden = adim !== 'kod';
  $('girisGoogle').hidden = adim !== 'google';
}
function perdeyiAc() {
  girisEkrani('secim');
  yaz('girisHata', '');
  if (!$('cevrimdisiAd').value) $('cevrimdisiAd').value = localStorage.getItem('kcz_cevrimdisi_ad') || '';
  $('girisPerde').hidden = false;
  api.googleAcik().then((v) => { $('googleKutu').hidden = v !== true; }).catch(() => {}); // sunucuda kapalıysa gösterilmez
}
function girisSonucu(d) {
  if (d.girisli) {
    $('girisPerde').hidden = true;
    bildirim(`Giriş yapıldı: ${d.ad}`);
    if (girisli) setTimeout(() => skinleriYukle(), 300); // başka hesap eklendiyse skinleri yenile
  } else {
    girisEkrani('secim');
    if (d.hata) yaz('girisHata', d.hata);
  }
  hesabiGoster(d);
}

let tarayiciAdresi = null;
$('girisTarayiciBtn').addEventListener('click', async () => {
  const btn = $('girisTarayiciBtn');
  btn.disabled = true;
  btn.textContent = 'Hazırlanıyor…';
  yaz('girisHata', '');
  const r = await api.tarayiciGirisBaslat();
  btn.disabled = false;
  btn.textContent = 'Tarayıcıyla giriş yap';
  if (!r.ok) { yaz('girisHata', r.hata); return; }
  tarayiciAdresi = r.adres;
  yaz('kodYazi', r.kod);
  girisEkrani('kod');
});
api.girisSonucuDinle(girisSonucu);
$('kodKopyala').addEventListener('click', async () => {
  await api.panoyaYaz($('kodYazi').textContent);
  yaz('kodKopyala', 'Kopyalandı ✓');
  setTimeout(() => yaz('kodKopyala', 'Kodu kopyala'), 1500);
});
$('tarayiciTekrarBtn').addEventListener('click', () => { if (tarayiciAdresi) api.tarayiciAc(tarayiciAdresi); });
$('kodIptalBtn').addEventListener('click', () => { api.tarayiciGirisIptal(); girisEkrani('secim'); });
$('girisBtn').addEventListener('click', async () => {
  const btn = $('girisBtn');
  btn.disabled = true;
  btn.textContent = 'Giriş penceresi açık…';
  yaz('girisHata', '');
  const d = await api.girisYap();
  btn.disabled = false;
  btn.textContent = 'Bunun yerine launcher penceresinde giriş yap';
  girisSonucu(d);
});
/* ---------- Google ile giriş (misafir hesabı için, isteğe bağlı) ---------- */
let googleAdresi = null;
$('googleBtn').addEventListener('click', async () => {
  const btn = $('googleBtn');
  btn.disabled = true;
  yaz('girisHata', '');
  const r = await api.googleGiris($('cevrimdisiAd').value.trim());
  btn.disabled = false;
  if (!r.ok) { yaz('girisHata', r.hata); return; }
  googleAdresi = r.veri.adres;
  yaz('googleSayi', r.veri.kod);
  girisEkrani('google');
});
$('googleTekrarBtn').addEventListener('click', () => { if (googleAdresi) api.tarayiciAc(googleAdresi); });
$('googleIptalBtn').addEventListener('click', () => { api.tarayiciGirisIptal(); girisEkrani('secim'); });
$('gecBtn').addEventListener('click', () => { $('girisPerde').hidden = true; });

/* ---------- Çevrimdışı giriş ---------- */
$('cevrimdisiBtn').addEventListener('click', async () => {
  const ad = $('cevrimdisiAd').value.trim();
  if (!ad) { yaz('girisHata', 'Kullanıcı adı gir.'); return; }
  const btn = $('cevrimdisiBtn');
  btn.disabled = true;
  btn.textContent = 'Giriş yapılıyor…';
  yaz('girisHata', '');
  localStorage.setItem('kcz_cevrimdisi_ad', ad);
  const d = await api.cevrimdisiGiris(ad);
  btn.disabled = false;
  btn.textContent = 'Misafir olarak devam et';
  girisSonucu(d);
});
$('cevrimdisiAd').addEventListener('keydown', (e) => {
  if (e.key === 'Enter') $('cevrimdisiBtn').click();
});

// Alt paneldeki çevrimdışı ad kaydetme
$('cevrimdisiKaydetBtn').addEventListener('click', () => {
  const ad = $('cevrimdisiAdInput').value.trim();
  if (!ad) { bildirim('Kullanıcı adı gir.'); return; }
  if (ad.length < 3 || ad.length > 16 || !/^[a-zA-Z0-9_]+$/.test(ad)) {
    bildirim('Ad 3-16 karakter, sadece harf, rakam ve _ olmalı.');
    return;
  }
  localStorage.setItem('kcz_cevrimdisi_ad', ad);
  api.cevrimdisiGiris(ad).then((d) => {
    hesabiGoster(d);
    if (d.girisli) bildirim('Hesap eklendi: ' + ad + ' (çevrimdışı)');
    else bildirim(d.hata || 'Hesap eklenemedi.', true);
  });
});
$('cevrimdisiAdInput').addEventListener('keydown', (e) => {
  if (e.key === 'Enter') $('cevrimdisiKaydetBtn').click();
});

/* ---------- Birden fazla hesap ---------- */
async function hesapMenusuCiz() {
  const d = await api.hesapListesi();
  const k = $('hesapListe');
  k.textContent = '';
  (d.liste || []).forEach((h) => {
    const aktif = h.uuid === d.aktif && girisli;
    const s = el('div', 'hesap-satir' + (aktif ? ' aktif' : ''));
    const img = el('img', 'avatar');
    kafaKoy(img, h.cevrimdisi ? h.ad : h.uuid);
    img.alt = '';
    const ad = el('b', '', h.ad);
    s.append(img, ad, el('small', '', aktif ? 'Açık' : h.google ? 'Google' : h.cevrimdisi ? 'Misafir' : 'Geç'));
    const sil = el('button', 'mini-ikon', '×');
    sil.title = 'Bu hesabı launcher\'dan kaldır';
    sil.addEventListener('click', async (e) => {
      e.stopPropagation();
      if (!sil.classList.contains('emin')) { sil.classList.add('emin'); sil.textContent = '?'; sil.title = 'Kaldırmak için tekrar bas'; return; }
      hesabiGoster(await api.hesapUnut(h.uuid));
      bildirim(`${h.ad} launcher'dan kaldırıldı.`);
      hesapMenusuCiz();
    });
    s.append(sil);
    s.addEventListener('click', async () => {
      if (aktif) return;
      s.classList.add('bekliyor');
      const r = await api.hesapGec(h.uuid);
      hesabiGoster(r);
      if (r.girisli) { bildirim(`${r.ad} hesabına geçildi.`); $('hesapMenu').hidden = true; skinleriYukle(); }
      else { bildirim(r.hata || 'Hesaba geçilemedi, tekrar giriş yap.', true); hesapMenusuCiz(); }
    });
    k.append(s);
  });
}
$('hesapBtn').addEventListener('click', async (e) => {
  e.stopPropagation();
  const liste = await api.hesapListesi();
  // Hiç kayıtlı hesap yoksa doğrudan giriş
  if (!girisli && !(liste.liste || []).length) { perdeyiAc(); return; }
  const m = $('hesapMenu');
  m.hidden = !m.hidden;
  if (!m.hidden) hesapMenusuCiz();
});
// Kartın tamamı düğme: basınca hesaplar açılır
$('hesapKart').addEventListener('click', (e) => { if ($('hesapMenu').contains(e.target)) return; e.stopPropagation(); $('hesapBtn').click(); });
$('hesapKart').addEventListener('keydown', (e) => { if ((e.key === 'Enter' || e.key === ' ') && e.target === $('hesapKart')) { e.preventDefault(); $('hesapBtn').click(); } });
$('hesapMenu').addEventListener('click', (e) => e.stopPropagation());
document.addEventListener('click', () => { $('hesapMenu').hidden = true; });
$('hesapEkle').addEventListener('click', () => { $('hesapMenu').hidden = true; perdeyiAc(); });

/* =========================================================
   SUNUCULAR (oyunda eklenenler) ve sol kartlar
   ========================================================= */
// Alttaki OYNA butonu
const oynaRef = { btn: $('oynaBtn'), dolgu: $('oynaDolgu'), yazi: $('oynaYazi'), alt: $('oynaAlt') };

function seciliSunucu() {
  return sunucular.find((s) => s.adres === ayarlar.seciliSunucu) || sunucular[0] || null;
}
function seciliProfil() {
  return (ayarlar.profiller || []).find((p) => p.id === ayarlar.seciliProfil) || null;
}
// OYNA neyi açacak: seçili profil mi, seçili sunucu mu
function profilAktif() {
  return ayarlar.aktifSecim === 'profil' && !!seciliProfil();
}

// Kart: "Sunucu ekle" satırı gibi sade tek satır. Tıklayınca sadece seçilir; oyunu alttaki OYNA açar.
function sunucuKarti(s, sira, secili) {
  const d = s.veri;
  const kart = el('div', 'sk' + (secili ? ' secili' : '') + (d ? (d.durum === 'acik' ? ' acik' : ' kapali') : ''));
  kart.style.setProperty('--sira', sira);
  kart.setAttribute('role', 'button');
  kart.setAttribute('aria-label', `${s.ad} sunucusunu seç`);
  kart.title = d && d.durum === 'acik' && d.motd ? d.motd : s.adres;

  const ikonKap = el('span', 'sk-ikon-kap');
  const ikon = el('img', 'sk-ikon');
  ikon.alt = '';
  ikon.src = (d && d.ikon) || s.ikon || 'logo.svg';
  ikonKap.append(ikon, el('span', 'sk-nokta'));
  const bilgi = el('span', 'sk-bilgi');
  const durumYazi = !d ? 'Bakılıyor…' : d.durum === 'acik' ? `${d.oyuncu}/${d.maks} oyuncu · ${d.gecikme} ms` : KAPALI_SUNUCU;
  bilgi.append(el('b', '', s.ad), el('small', 'sk-durum', durumYazi));
  kart.append(ikonKap, bilgi);

  const sp = ayarlar.sunucuProfilleri && ayarlar.sunucuProfilleri[s.adres];
  const modSay = sunucuModlari[s.adres] || 0;
  const mod = el('button', 'sk-mod' + (sp ? ' var' : ''));
  mod.innerHTML = '<svg viewBox="0 0 24 24"><path d="M14 4h6v6l-2 2-2-2-6 6 2 2-2 2-6-6 2-2 2 2 6-6-2-2z"/></svg>';
  if (sp && modSay) mod.append(document.createTextNode(String(modSay)));
  mod.title = sp ? `${s.ad} sunucusuna özel modlar (${sp.surum} · ${YUK_AD[sp.yukleyici]})` : `${s.ad} sunucusuna özel mod kur`;
  mod.addEventListener('click', (e) => { e.stopPropagation(); sunucuModlariniAc(s); });
  kart.append(mod);

  // Masaüstü kısayolu: tek tıkla bu sunucuya bağlan
  const kis = el('button', 'sk-kisayol');
  kis.innerHTML = '<svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="12" rx="2"/><path d="M8 20h8M12 16v4"/></svg>';
  kis.title = 'Masaüstüne kısayol: tek tıkla bu sunucuya bağlan';
  kis.addEventListener('click', async (e) => {
    e.stopPropagation();
    const r = await api.kisayolOlustur(s.adres, s.ad);
    if (r.ok) bildirim(`Masaüstüne "${r.veri}" kısayolu eklendi. Tıklayınca launcher açılmadan ${s.ad} sunucusuna bağlanırsın.`);
    else bildirim(r.hata, true);
  });
  kart.append(kis);

  const sil = el('button', 'sk-sil');
  sil.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg>';
  sil.title = 'Listeden kaldır';
  sil.addEventListener('click', async (e) => {
    e.stopPropagation();
    if (!sil.classList.contains('emin')) {
      sil.classList.add('emin');
      sil.textContent = 'Sil?';
      setTimeout(() => { sil.classList.remove('emin'); sil.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg>'; }, 3000);
      return;
    }
    const r = await api.sunucuSil(s.adres);
    if (!r.ok) bildirim(r.hata, true);
    else { bildirim(`${s.ad} listeden kaldırıldı.`); sunuculariYukle(); }
  });
  kart.append(sil);
  if (!secili) kart.addEventListener('click', () => sunucuSec(s.adres));
  return kart;
}

function sunuculariCiz() {
  const kap = $('sunucular');
  const sec = seciliSunucu();
  kap.innerHTML = '';
  sunucular.forEach((s, i) => kap.append(sunucuKarti(s, i, !profilAktif() && s === sec)));
  if (!sunucular.length) kap.append(el('div', 'bos-yazi', 'Henüz sunucu yok. Aşağıdan ekleyebilirsin; OYNA oyunu ana menüde açar.'));
  const ekle = el('button', 'sk-ekle');
  const yazi = el('span');
  yazi.append(document.createTextNode('Sunucu ekle'), el('small', '', 'Adını ve adresini yaz'));
  ekle.append(el('span', 'arti', '+'), yazi);
  ekle.addEventListener('click', (e) => { e.stopPropagation(); sunucuFormuAc(); });
  kap.append(ekle);
  yaz('sunucuSayac', sunucular.length);
  requestAnimationFrame(() => setTimeout(() => kap.classList.add('sakin'), 700));
  $('surumSatir').textContent = `${ayarlar.mcSurum} · ${YUK_AD[ayarlar.yukleyici] || ''} ▾`;
  profilleriCiz();
  oynaGuncelle();
  sahneBilgisi();
  ozetCiz();
}

/* =========================================================
   PROFİLLER (kaydedilmiş sürümler: Vanilla, Fabric, Forge…)
   ========================================================= */
function profilAltYazi(p) {
  const n = sunucuModlari['profil:' + p.id] || 0;
  if (p.paket) return `Mod paketi · ${p.surum} · ${n} mod${paketGuncel[p.id] ? ' · güncelleme var' : ''}`;
  return `${p.surum} · ${YUK_AD[p.yukleyici]}${p.yukleyici !== 'vanilla' ? ` · ${n} mod` : ''}`;
}

/* Profil simgesi: mod paketiyse paketin kendi resmi, değilse seçilen ikon */
function profilIkonu(p, sinif) {
  const ikon = el('span', sinif);
  if (p.paket && p.paket.ikon) {
    const img = el('img', 'pk-resim');
    img.alt = '';
    img.src = p.paket.ikon;
    img.onerror = () => { ikon.innerHTML = Ikonlar.svg(p.ikon); };
    ikon.append(img);
  } else ikon.innerHTML = Ikonlar.svg(p.ikon);
  return ikon;
}

function profilKarti(p, sira, secili) {
  const kart = el('div', 'sk' + (secili ? ' secili' : ''));
  kart.style.setProperty('--sira', sira);
  kart.setAttribute('role', 'button');
  kart.setAttribute('aria-label', `${p.ad} profilini seç`);
  const ikon = profilIkonu(p, 'pk-ikon');
  const bilgi = el('span', 'sk-bilgi');
  bilgi.append(el('b', '', p.ad), el('small', 'sk-durum', profilAltYazi(p)));
  kart.append(ikon, bilgi);
  if (p.yukleyici !== 'vanilla') {
    const n = sunucuModlari['profil:' + p.id] || 0;
    const mod = el('button', 'sk-mod var');
    mod.innerHTML = '<svg viewBox="0 0 24 24"><path d="M14 4h6v6l-2 2-2-2-6 6 2 2-2 2-6-6 2-2 2 2 6-6-2-2z"/></svg>';
    if (n) mod.append(document.createTextNode(String(n)));
    mod.title = `${p.ad} profilinin modları`;
    mod.addEventListener('click', (e) => { e.stopPropagation(); profilModlariniAc(p); });
    kart.append(mod);
  }
  const duz = el('button', 'sk-duzenle');
  duz.innerHTML = '<svg viewBox="0 0 24 24"><path d="M4 20h4L19 9l-4-4L4 16zM14 6l4 4"/></svg>';
  duz.title = 'Düzenle';
  duz.addEventListener('click', (e) => { e.stopPropagation(); profilFormuAc(p); });
  kart.append(duz);
  if (!secili) kart.addEventListener('click', () => profilSec(p.id));
  return kart;
}

function profilleriCiz() {
  const kap = $('profiller');
  kap.innerHTML = '';
  const liste = ayarlar.profiller || [];
  const sec = profilAktif() ? seciliProfil() : null;
  liste.forEach((p, i) => kap.append(profilKarti(p, i, sec && sec.id === p.id)));
  if (!liste.length) kap.append(el('div', 'bos-yazi', 'İstediğin sürümü kaydet: Vanilla, Fabric, Forge… Seçip OYNA\'ya basınca o sürüm açılır.'));
  const ekle = el('button', 'sk-ekle');
  const yazi = el('span');
  yazi.append(document.createTextNode('Profil ekle'), el('small', '', 'Sürüm, yükleyici ve ikon seç'));
  ekle.append(el('span', 'arti', '+'), yazi);
  ekle.addEventListener('click', (e) => { e.stopPropagation(); profilFormuAc(null); });
  kap.append(ekle);
  yaz('profilSayac', liste.length);
  requestAnimationFrame(() => setTimeout(() => kap.classList.add('sakin'), 700));
}

async function profilSec(id) {
  ayarlar.seciliProfil = id;
  ayarlar.aktifSecim = 'profil';
  sunuculariCiz();
  ayarlar = await api.ayarlariKaydet({ seciliProfil: id, aktifSecim: 'profil' });
}

function solSekmeAc(ad, kaydet = true) {
  ayarlar.solSekme = ad;
  document.querySelectorAll('#solSekmeler button').forEach((b) => b.classList.toggle('aktif', b.dataset.sol === ad));
  $('sunucular').hidden = ad !== 'sunucu';
  $('profiller').hidden = ad !== 'profil';
  $('arkadaslar').hidden = ad !== 'arkadas';
  if (ad === 'arkadas') arkadaslariYukle();
  $('yenileBtn').hidden = ad === 'profil';
  if (kaydet) api.ayarlariKaydet({ solSekme: ad });
}
document.querySelectorAll('#solSekmeler button').forEach((b) => b.addEventListener('click', () => solSekmeAc(b.dataset.sol)));

/* ---------- Masaüstü kısayolu ile açılış ---------- */
// Launcher gizli açılır; sunucu listesi ve hesap hazır olunca seçili sunucuya bağlanır.
// Bir sorun olursa (giriş yok, sunucu listede yok, oyun açılamadı) pencere gösterilir.
async function kisayolOyna(adres) {
  for (let i = 0; i < 40 && !sunucular.length; i++) await bekle(250);
  const s = sunucular.find((x) => x.adres === adres) || sunucular.find((x) => x.adres.split(':')[0] === adres.split(':')[0]);
  const goster = (mesaj) => { api.pencereyiGoster(); if (mesaj) bildirim(mesaj, true); };
  if (oyunDurumu === 'acik') { bildirim('Oyun zaten açık.'); return; }
  if (!s) { goster(`Kısayoldaki sunucu (${adres}) listende yok. Önce sunucuyu ekle.`); return; }
  if (!girisli) { goster(); perdeyiAc(); return; }
  await sunucuSec(s.adres);
  $('oynaBtn').click();
  // Oyun açılmazsa pencereyi göster (indirme sürüyorsa bekler)
  const izle = setInterval(() => {
    if (oyunDurumu === 'acik') { clearInterval(izle); return; }
    if (!is) { clearInterval(izle); goster(sonHata || 'Oyun açılamadı.'); }
  }, 3000);
}
api.kisayolDinle((adres) => kisayolOyna(adres));
setTimeout(async () => {
  const a = await api.kisayolBekleyen();
  if (a) kisayolOyna(a);
}, 1500);

/* ---------- Arkadaşlar: kim çevrimiçi, hangi sunucuda ---------- */
function zamanOnce(t) {
  if (!t) return '';
  const dk = Math.round((Date.now() - new Date(t).getTime()) / 60000);
  if (dk < 60) return `${Math.max(1, dk)} dk önce`;
  const sa = Math.round(dk / 60);
  if (sa < 24) return `${sa} saat önce`;
  return `${Math.round(sa / 24)} gün önce`;
}
/* Arkadaşlar: 6 haneli ID ile istek; kabul edilince iki taraf da birbirini görür.
   Eskiden ada göre eklenenler de altta görünmeye devam eder. */
let benimKod = '';
function kimlikGoster(kod) {
  benimKod = kod || '';
  $('benimIdKutu').hidden = !benimKod;
  $('ruhKutu').hidden = !benimKod;
  if (!benimKod) { $('ruhPanel').hidden = true; ruhGoster(''); }
  yaz('benimId', benimKod);
  if (benimKod) api.profilAl(null).then((r) => { if (r && r.ok && r.veri) ruhGoster(r.veri.ruh || ''); }).catch(() => {});
}

/* ---------- Ruh hali: arkadaşların adının altında görür, 24 saat sonra kalkar ---------- */
const RUH_HAZIR = ['PvP arıyorum', 'AFK', 'Sohbete açığım', 'Takım arıyorum', 'Yapı yapıyorum', 'Maden kazıyorum', 'Rahatsız etme', 'Yeni sunucu arıyorum'];
let benimRuh = '';
function ruhGoster(m) {
  benimRuh = m || '';
  yaz('ruhYazi', benimRuh || 'Ruh hali ekle');
  $('ruhBtn').classList.toggle('dolu', !!benimRuh);
  $('ruhTemizle').hidden = !benimRuh;
  document.querySelectorAll('#ruhHazir button').forEach((b) => b.classList.toggle('secili', b.textContent === benimRuh));
}
RUH_HAZIR.forEach((m) => {
  const b = el('button', '', m);
  b.addEventListener('click', () => ruhKaydet(m));
  $('ruhHazir').append(b);
});
async function ruhKaydet(m) {
  m = String(m || '').replace(/\s+/g, ' ').trim();
  if ([...m].length > 40) { bildirim('En fazla 40 karakter yazabilirsin.', true); return; }
  ['ruhKaydet', 'ruhTemizle'].forEach((x) => { $(x).disabled = true; });
  const r = await api.sosyal('ruh_hali_kaydet', { p_metin: m });
  ['ruhKaydet', 'ruhTemizle'].forEach((x) => { $(x).disabled = false; });
  if (!r.ok) { bildirim(r.hata, true); return; }
  ruhGoster(m);
  $('ruhPanel').hidden = true;
  $('ruhGirdi').value = '';
  bildirim(m ? `Ruh halin: ${m}` : 'Ruh halin kaldırıldı.');
}
$('ruhBtn').addEventListener('click', () => {
  $('ruhPanel').hidden = !$('ruhPanel').hidden;
  if (!$('ruhPanel').hidden) { $('ruhGirdi').value = RUH_HAZIR.includes(benimRuh) ? '' : benimRuh; $('ruhGirdi').focus(); }
});
$('ruhKaydet').addEventListener('click', () => ruhKaydet($('ruhGirdi').value));
$('ruhGirdi').addEventListener('keydown', (e) => { if (e.key === 'Enter') ruhKaydet($('ruhGirdi').value); if (e.key === 'Escape') $('ruhPanel').hidden = true; });
$('ruhTemizle').addEventListener('click', () => ruhKaydet(''));
async function kimlikYukle() {
  if (!girisli) { kimlikGoster(''); return; }
  try { const r = await api.kimlikKodu(); kimlikGoster(r.ok ? r.veri : ''); } catch { /* sunucu yok */ }
}
$('benimIdKopyala').addEventListener('click', async () => {
  if (!benimKod) return;
  try { await navigator.clipboard.writeText(benimKod); bildirim(`ID kopyalandı: ${benimKod}`); } catch { bildirim(benimKod); }
});

function arkSatir(a, sinif, durum, sag) {
  const s = el('div', 'ark ' + sinif);
  const kap = el('span', 'ark-ikon-kap');
  const img = el('img', 'ark-ikon');
  img.alt = '';
  kafaKoy(img, oyunHesabi(a.mc_uuid) || a.uuid || a.ad);
  kap.append(img, el('i', 'ark-nokta'));
  const bilgi = el('span', 'ark-bilgi');
  const adi = el('b', '', a.ad || 'Oyuncu');
  if (window.KczSosyal && a.mc_uuid) adi.append(KczSosyal.oncuIsaret(a.mc_uuid));
  bilgi.append(adi, el('small', '', durum));
  if (a.ruh) { const h = el('span', 'ark-ruh', a.ruh); h.title = a.ruh; bilgi.append(h); }
  s.append(kap, bilgi);
  if (sag) s.append(sag);
  return s;
}
function silDugmesi(baslik, isle, kalici) {
  const sil = el('button', 'mini-ikon' + (kalici ? ' kalici' : ''), '×');
  sil.title = baslik;
  sil.addEventListener('click', async (e) => {
    e.stopPropagation();
    if (!sil.classList.contains('emin')) { sil.classList.add('emin'); sil.textContent = '?'; return; }
    sil.disabled = true;
    await isle();
    arkadaslariYukle();
  });
  return sil;
}
function arkDurum(a) {
  return a.oyunda ? (a.sunucu ? `Oyunda · ${a.sunucu}` : 'Oyunda')
    : a.cevrimici ? 'Launcher açık'
    : a.son ? `Çevrimdışı · ${zamanOnce(a.son)}` : 'Çevrimdışı';
}

let arkYukleniyor = false;
let arkIlk = true;
const arkOnceki = { gelen: new Set(), okunmamis: new Map(), oyunda: new Map() };
let arkSon = []; // son arkadaş listesi (sohbet paneli de kullanır)

function sunucuAdi(adres) {
  const s = sunucular.find((x) => x.adres === adres);
  return s ? s.ad : adres;
}

// Arkadaşın tek oyunculu dünyasının adresi mi (e4mc verir, her açılışta değişir)
function dunyaMi(adres) { return /\.e4mc\.link(:\d+)?$/i.test(String(adres || '')); }

/** Arkadaşın tek oyunculu dünyasına katıl: dünyanın sürümüne bakılır, oyun o sürümle açılıp bağlanır.
    Adres her seferinde değiştiği için sunucu listesine eklenmez. */
async function dunyayaKatil(adres, ad) {
  if (oyunDurumu === 'acik') { bildirim('Oyun zaten açık. Oyunda Esc > KCZ Menü > Arkadaşlar\'dan katıl.'); return; }
  bildirim('Arkadaşının dünyasına bakılıyor…');
  const v = await api.sunucuSorgula(adres);
  if (!v || v.durum !== 'acik') { bildirim('Arkadaşının dünyası şu an kapalı. Dünyadan çıkmış olabilir.', true); return; }
  oyunuAc(adres, ad || '', sunucuyaUygunSurum({ veri: v }) || ayarlar.mcSurum);
}

/** Arkadaşın sunucusuna katıl: listede yoksa önce eklenir, sonra oyun o sunucuya bağlanarak açılır */
async function sunucuyaKatil(adres) {
  if (!adres) return;
  if (dunyaMi(adres)) { dunyayaKatil(adres); return; }
  if (oyunDurumu === 'acik') { bildirim('Oyun zaten açık.'); return; }
  if (!sunucular.some((x) => x.adres === adres)) {
    const r = await api.sunucuEkle(adres.split(':')[0], adres);
    if (!r.ok && !/zaten/i.test(r.hata || '')) { bildirim(r.hata, true); return; }
    await sunuculariYukle();
  }
  bildirim(`${sunucuAdi(adres)} sunucusuna bağlanılıyor…`);
  kisayolOyna(adres);
}

async function arkadaslariYukle() {
  if (arkYukleniyor) return;
  arkYukleniyor = true;
  try {
    const [yeni, eski] = await Promise.all([
      girisli ? api.arkadasListesi().catch(() => null) : Promise.resolve(null),
      (ayarlar.arkadaslar || []).length ? api.arkadasDurumlari().catch(() => null) : Promise.resolve(null),
    ]);
    if (yeni && yeni.ok) { kimlikGoster(yeni.veri.kod); benimKisi = yeni.veri.kisi || hesapUuid; }
    const liste = yeni && yeni.ok && Array.isArray(yeni.veri.liste) ? yeni.veri.liste : [];
    for (const x of liste) if (x.oyun_uuid) oyunUuid.set(x.mc_uuid, x.oyun_uuid);
    // Kafalar çizilmeden önce (en çok 3 sn beklenir)
    await Promise.race([kczSkinleriAl(liste), new Promise((t) => setTimeout(t, 3000))]);
    const gelen = liste.filter((x) => x.tur === 'gelen');
    const giden = liste.filter((x) => x.tur === 'giden');
    const arkadas = liste.filter((x) => x.tur === 'arkadas')
      .sort((a, b) => (Number(b.okunmamis) - Number(a.okunmamis)) || (b.oyunda - a.oyunda) || (b.cevrimici - a.cevrimici)
        || String(a.ad).localeCompare(String(b.ad)));
    arkSon = arkadas;
    const yeniAdlar = new Set(arkadas.map((x) => String(x.ad).toLowerCase()));
    const eskiler = (eski && eski.ok && Array.isArray(eski.veri) ? eski.veri : [])
      .filter((x) => !yeniAdlar.has(String(x.ad).toLowerCase()));

    // Yeni istek ve mesajları bildir (ilk yüklemede değil)
    if (!arkIlk) {
      gelen.filter((x) => !arkOnceki.gelen.has(x.mc_uuid)).forEach((x) => bildirim(`${x.ad} sana arkadaşlık isteği gönderdi.`));
      arkadas.forEach((x) => {
        const n = Number(x.okunmamis) || 0;
        const acik = sohbetKim && sohbetKim.mc_uuid === x.mc_uuid && !$('sohbet').hidden;
        if (n > (arkOnceki.okunmamis.get(x.mc_uuid) || 0) && !acik) bildirim(`${x.ad} sana mesaj gönderdi.`);
      });
    }
    // Arkadaş oyuna girdi
    if (!arkIlk && (ayarlar.istemci || {}).arkadasBildirim !== false) {
      arkadas.filter((x) => x.oyunda && arkOnceki.oyunda.get(x.mc_uuid) === false).forEach((x) =>
        bildirim(x.sunucu ? `${x.ad} oyuna girdi · ${sunucuAdi(x.sunucu)}` : `${x.ad} oyuna girdi`));
    }
    arkOnceki.oyunda = new Map(arkadas.map((x) => [x.mc_uuid, !!x.oyunda]));
    arkIlk = false;
    arkOnceki.gelen = new Set(gelen.map((x) => x.mc_uuid));
    arkOnceki.okunmamis = new Map(arkadas.map((x) => [x.mc_uuid, Number(x.okunmamis) || 0]));

    const k = $('arkadasListe');
    k.textContent = '';
    if (gelen.length) {
      k.append(el('div', 'ark-baslik', `Gelen istekler · ${gelen.length}`));
      gelen.forEach((a) => {
        const btn = el('span', 'ark-btnler');
        // ✓ ✕ karakterleri bazı Linux yazı tiplerinde yok: çizim
        const kabul = el('button', 'ark-onay');
        const red = el('button', 'ark-red');
        kabul.innerHTML = '<svg viewBox="0 0 24 24"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>';
        red.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/></svg>';
        kabul.title = 'Kabul et'; red.title = 'Reddet';
        const yanitla = async (e, evet) => {
          e.stopPropagation();
          kabul.disabled = red.disabled = true;
          const r = await api.arkadasIstekYanit(a.mc_uuid, evet);
          if (!r.ok) bildirim(r.hata, true); else if (evet) bildirim(`${a.ad} ile artık arkadaşsınız.`);
          arkadaslariYukle();
        };
        kabul.addEventListener('click', (e) => yanitla(e, true));
        red.addEventListener('click', (e) => yanitla(e, false));
        btn.append(kabul, red);
        k.append(arkSatir(a, 'istek', `ID ${a.kod} · seni eklemek istiyor`, btn));
      });
    }
    if (arkadas.length || eskiler.length) {
      const cevrimici = arkadas.filter((x) => x.cevrimici).length;
      k.append(el('div', 'ark-baslik', `Arkadaşlar · ${cevrimici}/${arkadas.length} çevrimiçi`));
    }
    arkadas.forEach((a) => {
      const sag = el('span', 'ark-btnler');
      if (a.oyunda && a.sunucu) {
        const katil = el('button', 'ark-katil', 'Katıl');
        katil.title = `${sunucuAdi(a.sunucu)} sunucusuna katıl`;
        katil.addEventListener('click', (e) => { e.stopPropagation(); sunucuyaKatil(a.sunucu); });
        sag.append(katil);
      }
      const n = Number(a.okunmamis) || 0;
      if (n) sag.append(el('span', 'ark-rozet', n > 9 ? '9+' : String(n)));
      const durum = a.oyunda && a.sunucu ? `Oyunda · ${sunucuAdi(a.sunucu)}` : arkDurum(a);
      const satir = arkSatir(a, (a.oyunda ? 'oyunda' : a.cevrimici ? 'cevrimici' : '')
        + (sohbetKim && sohbetKim.mc_uuid === a.mc_uuid && !$('sohbet').hidden ? ' secili' : ''), durum, sag);
      satir.title = 'Mesaj göndermek için tıkla';
      satir.addEventListener('click', () => sohbetAc(a));
      k.append(satir);
    });
    eskiler.forEach((a) => {
      const durum = a.oyunda || a.cevrimici ? arkDurum(a) : 'Ada göre eklendi · ID ile yeniden ekle';
      k.append(arkSatir(a, a.oyunda ? 'oyunda' : a.cevrimici ? 'cevrimici' : '', durum,
        silDugmesi('Listeden kaldır', () => api.arkadasSil(a.ad))));
    });
    if (giden.length) {
      k.append(el('div', 'ark-baslik', 'Gönderilen istekler'));
      giden.forEach((a) => k.append(arkSatir(a, 'istek', `ID ${a.kod} · kabul etmesi bekleniyor`,
        silDugmesi('İsteği geri al', () => api.arkadasCikar(a.mc_uuid), true))));
    }
    if (!k.childElementCount) {
      const bos = el('div', 'ark-bos');
      bos.innerHTML = '<svg viewBox="0 0 24 24"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.8-3.6 3.4-5.5 6.5-5.5s5.7 1.9 6.5 5.5M17 8v6M14 11h6"/></svg>';
      bos.append(el('b', '', !girisli ? 'Giriş yapmadın' : yeni && !yeni.ok ? 'Arkadaşlar yüklenemedi' : 'Henüz arkadaşın yok'),
        el('span', '', !girisli ? 'Arkadaş eklemek için Microsoft hesabınla giriş yap.'
          : yeni && !yeni.ok ? yeni.hata : 'Arkadaşının 6 haneli ID\'sini yukarıya yazıp istek gönder.'));
      k.append(bos);
    }
    const okunmamis = arkadas.reduce((t, x) => t + (Number(x.okunmamis) || 0), 0);
    const cevrimiciSayi = arkadas.filter((x) => x.cevrimici).length + eskiler.filter((x) => x.cevrimici).length;
    const dikkat = gelen.length + okunmamis + (window.KczSosyal ? KczSosyal.okunmamis() : 0);
    const sayi = dikkat || cevrimiciSayi;
    yaz('arkadasSayac', String(sayi > 9 ? '9+' : sayi));
    $('arkadasSayac').classList.toggle('canli', sayi > 0);
    $('arkadasSayac').classList.toggle('istek-var', dikkat > 0);
    $('arkadasSayac').title = dikkat ? `${gelen.length} istek, ${okunmamis} okunmamış mesaj` : '';
    if (sohbetKim && !$('sohbet').hidden) sohbetUstGuncelle();
    if (window.KczSosyal) KczSosyal.yenile(!!(yeni && yeni.ok));
  } finally {
    arkYukleniyor = false;
  }
}


/* ---------- Profil ---------- */
let profilKim = null; // null: kendi profilim
function sureYazi(dk) {
  dk = Math.max(0, Math.round(Number(dk) || 0));
  if (dk < 60) return `${dk} dk`;
  const sa = Math.floor(dk / 60);
  return sa < 100 ? `${sa} sa ${dk % 60} dk` : `${sa.toLocaleString('tr-TR')} sa`;
}
async function profilAc(uuid) {
  if (!girisli) { bildirim('Önce Microsoft hesabınla giriş yap.', true); return; }
  profilKim = uuid || null;
  const ben = !uuid;
  const p = $('profilPerde');
  p.classList.remove('oyunda', 'cevrimici');
  yaz('profilAd', ben ? hesapAdi : (arkSon.find((x) => x.mc_uuid === uuid) || {}).ad || 'Oyuncu');
  yaz('profilId', '——————'); yaz('profilDurum', 'Yükleniyor…'); yaz('profilHakkinda', '');
  $('profilRuh').hidden = true;
  ['profilToplam', 'profilHafta', 'profilArkadas', 'profilKatilma'].forEach((x) => yaz(x, '…'));
  $('profilDuzenle').hidden = !ben;
  $('profilHakkinda').hidden = ben;
  $('profilDugmeler').hidden = ben;
  $('profilSite').hidden = !ben;
  $('siteKodu').hidden = true;
  $('profilHakkindaGirdi').value = '';
  $('profilKafa').removeAttribute('src');
  if (window.KczSosyal) KczSosyal.profil(null);
  p.hidden = false;
  const r = await api.profilAl(uuid || null);
  if (profilKim !== (uuid || null) || p.hidden) return;
  if (!r.ok) { yaz('profilDurum', r.hata); return; }
  const d = r.veri;
  if (d.oyun_uuid) oyunUuid.set(d.mc_uuid, d.oyun_uuid);
  kafaKoy($('profilKafa'), oyunHesabi(d.mc_uuid));
  yaz('profilAd', d.ad || 'Oyuncu');
  yaz('profilId', d.kod || '');
  yaz('profilRuh', d.ruh || ''); $('profilRuh').hidden = !d.ruh;
  if (ben) ruhGoster(d.ruh || '');
  if (window.KczSosyal) KczSosyal.profil(d, ben);
  p.classList.toggle('oyunda', !!d.oyunda);
  p.classList.toggle('cevrimici', !d.oyunda && !!d.cevrimici);
  yaz('profilDurum', d.oyunda ? (d.sunucu ? `Oyunda · ${sunucuAdi(d.sunucu)}` : 'Oyunda')
    : d.cevrimici ? 'Launcher açık' : d.son ? `Son görülme: ${zamanOnce(d.son)}` : 'Çevrimdışı');
  if (ben) {
    $('profilHakkindaGirdi').value = d.hakkinda || '';
    yaz('profilSayac', `${(d.hakkinda || '').length}/120`);
  } else {
    yaz('profilHakkinda', d.hakkinda || 'Henüz bir şey yazmamış.');
    $('profilKatil').hidden = !(d.oyunda && d.sunucu);
    profilKim = d.mc_uuid;
    $('profilKatil').dataset.sunucu = d.sunucu || '';
  }
  yaz('profilToplam', sureYazi(d.toplam_dk));
  yaz('profilHafta', sureYazi(d.hafta_dk));
  yaz('profilArkadas', String(d.arkadas_sayisi ?? 0));
  yaz('profilKatilma', d.katilma ? new Date(d.katilma).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', year: 'numeric' }) : '—');
}
function profilKapat() { $('profilPerde').hidden = true; if (window.KczSosyal) KczSosyal.profil(null); profilKim = null; }
$('profilKapat').addEventListener('click', profilKapat);
$('profilPerde').addEventListener('click', (e) => { if (e.target === $('profilPerde')) profilKapat(); });
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !$('profilPerde').hidden) profilKapat(); });
$('profilHakkindaGirdi').addEventListener('input', (e) => yaz('profilSayac', `${e.target.value.length}/120`));
$('profilKaydet').addEventListener('click', async () => {
  const b = $('profilKaydet');
  b.disabled = true;
  const r = await api.profilKaydet($('profilHakkindaGirdi').value);
  b.disabled = false;
  bildirim(r.ok ? 'Profilin kaydedildi ✓' : r.hata, !r.ok);
});
// Siteye giriş: şifre yok, launcher tek kullanımlık kod verir
async function siteKoduAl(ac) {
  const b = [$('siteGirBtn'), $('siteKodBtn')];
  b.forEach((x) => { x.disabled = true; });
  const r = await api.siteKodu(ac);
  b.forEach((x) => { x.disabled = false; });
  if (!r.ok) { bildirim(r.hata, true); return; }
  if (ac) { bildirim('Site tarayıcında açılıyor.'); return; }
  $('siteKodu').querySelector('b').textContent = r.veri;
  $('siteKodu').hidden = false;
}
$('siteGirBtn').addEventListener('click', () => siteKoduAl(true));
// Sitedeki "Launcher ile giriş": önce sor (başka bir site de bu düğmeyi açtırabilir; giriş her zaman kendi tarayıcında olur)
function siteGirisSor() {
  if (!hesapAdi) { bildirim('Siteye girmek için önce launcher\'da Microsoft hesabınla giriş yap.', true); return; }
  $('siteGirisYazi').textContent = dilT('kcz.com.tr tarayıcında {ad} hesabınla açılacak.').replace('{ad}', hesapAdi);
  $('siteGirisPerde').hidden = false;
}
$('siteGirisEvet').addEventListener('click', () => { $('siteGirisPerde').hidden = true; siteKoduAl(true); });
$('siteGirisHayir').addEventListener('click', () => { $('siteGirisPerde').hidden = true; });
api.siteGirisDinle(() => siteGirisSor());
setTimeout(async () => { if (await api.siteGirisBekleyen()) siteGirisSor(); }, 2500);
$('siteKodBtn').addEventListener('click', () => siteKoduAl(false));
$('profilMesaj').addEventListener('click', () => {
  const a = arkSon.find((x) => x.mc_uuid === profilKim);
  profilKapat();
  if (a) { solSekmeAc('arkadas'); sohbetAc(a); }
});
$('profilKatil').addEventListener('click', () => { const s = $('profilKatil').dataset.sunucu; profilKapat(); sunucuyaKatil(s); });
$('profilDavet').addEventListener('click', () => davetEt(profilKim));
$('profilimBtn').addEventListener('click', () => { $('hesapMenu').hidden = true; profilAc(null); });

/* ---------- Sunucuya davet ---------- */
async function davetEt(uuid) {
  if (!uuid) return;
  // Oyun açıksa yeri launcher bilir: dünyan arkadaşlara açıksa orası, değilse oyunun sunucusu
  const sunucu = oyunDurumu === 'acik' ? null : ayarlar.seciliSunucu;
  if (!sunucu && oyunDurumu !== 'acik') { bildirim('Önce soldan bir sunucu seç, arkadaşın oraya çağrılır.', true); return; }
  const r = await api.davetGonder(uuid, sunucu);
  const a = arkSon.find((x) => x.mc_uuid === uuid);
  const kim = a ? a.ad : 'Arkadaşın';
  if (!r.ok) { bildirim(r.hata, true); return; }
  bildirim(dunyaMi(r.veri) ? `${kim} dünyana davet edildi.` : `${kim} ${sunucuAdi(r.veri)} sunucusuna davet edildi.`);
}
let davetSira = [];
function davetGoster() {
  const d = davetSira[0];
  if (!d) { $('davetKutu').hidden = true; return; }
  kafaKoy($('davetKafa'), d.gonderen);
  yaz('davetAd', d.ad);
  yaz('davetSunucu', dunyaMi(d.sunucu) ? 'seni dünyasına çağırıyor' : `seni ${sunucuAdi(d.sunucu)} sunucusuna çağırıyor`);
  $('davetKutu').hidden = false;
}
$('davetKatil').addEventListener('click', () => {
  const d = davetSira.shift();
  davetGoster();
  if (!d) return;
  if (dunyaMi(d.sunucu)) dunyayaKatil(d.sunucu, d.ad);
  else sunucuyaKatil(d.sunucu);
});
$('davetKapat').addEventListener('click', () => { davetSira.shift(); davetGoster(); });
async function davetleriKontrol() {
  if (!girisli || oyunDurumu === 'acik') return;
  try {
    const r = await api.davetleriAl();
    if (!r.ok || !Array.isArray(r.veri) || !r.veri.length) return;
    davetSira.push(...r.veri);
    davetGoster();
    try { api.pencereyiGoster(); } catch { /* yok */ }
  } catch { /* sunucu yok */ }
}

/* ---------- Sohbet ---------- */
let sohbetKim = null;
let sohbetSonId = 0;
let sohbetSonGun = '';
let sohbetZaman = null;
let sohbetYukleniyor = false;

function gunAdi(t) {
  const g = new Date(t); const b = new Date();
  const ayni = (x, y) => x.toDateString() === y.toDateString();
  if (ayni(g, b)) return 'Bugün';
  const d = new Date(b); d.setDate(b.getDate() - 1);
  if (ayni(g, d)) return 'Dün';
  return g.toLocaleDateString('tr-TR', { day: 'numeric', month: 'long' });
}
function sohbetUstGuncelle() {
  const guncel = arkSon.find((x) => x.mc_uuid === sohbetKim.mc_uuid);
  if (guncel) sohbetKim = guncel;
  const a = sohbetKim;
  yaz('sohbetAd', a.ad || 'Oyuncu');
  yaz('sohbetDurum', a.oyunda && a.sunucu ? `Oyunda · ${sunucuAdi(a.sunucu)}` : arkDurum(a));
  $('sohbet').classList.toggle('oyunda', !!a.oyunda);
  $('sohbet').classList.toggle('cevrimici', !a.oyunda && !!a.cevrimici);
  $('sohbetKatil').hidden = !(a.oyunda && a.sunucu);
}
/* ---------- Konumlu anı (fotoğraf) ---------- */
const fotoOnbellek = new Map(); // id -> Promise<{resim, bilgi}>
function fotoIdBul(metin) { const e = /^\[foto:(\d+)\]$/.exec(metin || ''); return e ? Number(e[1]) : 0; }
function fotoGetir(id) {
  if (!fotoOnbellek.has(id)) {
    const p = api.fotoAl(id).then((r) => { if (!r.ok) { fotoOnbellek.delete(id); throw new Error(r.hata); } return r.veri; });
    fotoOnbellek.set(id, p);
  }
  return fotoOnbellek.get(id);
}
function boyutAdi(b) {
  return ({ 'minecraft:overworld': 'Overworld', 'minecraft:the_nether': 'Nether', 'minecraft:the_end': 'End' })[b] || (b || '').replace(/^.*:/, '');
}
function konumYazi(b) {
  if (!b || b.x == null) return '';
  const s = `X ${b.x} · Y ${b.y} · Z ${b.z}` + (b.boyut ? ` · ${boyutAdi(b.boyut)}` : '');
  return s + (b.sunucu ? ` · ${sunucuAdi(b.sunucu)}` : ' · tek oyunculu');
}
let fotoAcik = null;
async function fotoAc(id, kimin) {
  let v;
  try { v = await fotoGetir(id); } catch (e) { bildirim(e.message || 'Fotoğraf açılamadı.', true); return; }
  const b = v.bilgi || {};
  fotoAcik = b;
  $('fotoResim').src = v.resim;
  yaz('fotoBaslik', b.benden ? 'Senin gönderdiğin' : `${kimin || 'Arkadaşının'} anısı`);
  yaz('fotoNot', b.not ? `“${b.not}”` : '');
  yaz('fotoKonum', konumYazi(b) || 'Konum eklenmemiş');
  $('fotoKoordinat').hidden = b.x == null;
  $('fotoKatil').hidden = !b.sunucu;
  $('fotoPerde').hidden = false;
}
$('fotoKapat').addEventListener('click', () => { $('fotoPerde').hidden = true; });
$('fotoPerde').addEventListener('click', (e) => { if (e.target === $('fotoPerde')) $('fotoPerde').hidden = true; });
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !$('fotoPerde').hidden) { e.stopImmediatePropagation(); $('fotoPerde').hidden = true; } }, true);
$('fotoKatil').addEventListener('click', () => { if (fotoAcik && fotoAcik.sunucu) { $('fotoPerde').hidden = true; sunucuyaKatil(fotoAcik.sunucu); } });
$('fotoKoordinat').addEventListener('click', async () => {
  if (!fotoAcik) return;
  const t = `${fotoAcik.x} ${fotoAcik.y} ${fotoAcik.z}`;
  try { await navigator.clipboard.writeText(t); bildirim(`Koordinat kopyalandı: ${t}`); } catch { bildirim(t); }
});
function fotoBalonu(b, id, benden) {
  b.classList.add('foto');
  const kap = el('button', 'foto-kap');
  kap.type = 'button';
  const img = document.createElement('img');
  img.alt = '';
  kap.append(img);
  const alt = el('span', 'foto-alt', 'Yükleniyor…');
  kap.append(alt);
  b.append(kap);
  kap.addEventListener('click', () => fotoAc(id, sohbetKim && !benden ? sohbetKim.ad : null));
  fotoGetir(id).then((v) => {
    img.src = v.resim;
    const bi = v.bilgi || {};
    alt.textContent = bi.not || (bi.x != null ? `📍 ${konumYazi(bi)}` : 'Fotoğraf');
  }).catch((e) => { kap.classList.add('yok'); alt.textContent = e.message || 'Fotoğraf açılamadı'; });
}
async function fotoGonderBasla(uuid, dosya, not) {
  const r = await api.fotoGonder(uuid, dosya, not || null);
  if (!r.ok) { bildirim(r.hata, true); return false; }
  return true;
}
// Sohbetten: son ekran görüntülerinden seç
$('sohbetFoto').addEventListener('click', async (e) => {
  e.stopPropagation();
  const k = $('fotoSec');
  if (!k.hidden) { k.hidden = true; return; }
  const liste = (await api.ekranGoruntuleri()).slice(0, 12);
  const l = $('fotoSecListe');
  l.textContent = '';
  if (!liste.length) l.append(el('div', 'bos', 'Henüz ekran görüntüsü yok. Oyunda F2\'ye bas.'));
  for (const g of liste) {
    const b = el('button', 'foto-sec-oge');
    b.type = 'button';
    const img = document.createElement('img');
    img.alt = '';
    resimAdresi(g.ad).then((u) => { img.src = u; }).catch(() => {});
    b.append(img);
    b.title = g.ad;
    b.addEventListener('click', async () => {
      if (!sohbetKim) return;
      k.hidden = true;
      const not = $('sohbetGirdi').value.trim();
      $('sohbetGirdi').value = '';
      $('sohbetAkis').querySelectorAll('.sohbet-bos').forEach((x) => x.remove());
      const gecici = el('div', 'balon ben gidiyor', 'Fotoğraf gönderiliyor…');
      $('sohbetAkis').append(gecici);
      $('sohbetAkis').scrollTop = $('sohbetAkis').scrollHeight;
      const ok = await fotoGonderBasla(sohbetKim.mc_uuid, g.ad, not);
      if (!ok) { gecici.remove(); $('sohbetGirdi').value = not; return; }
      sohbetYukle();
    });
    l.append(b);
  }
  k.hidden = false;
});
document.addEventListener('click', (e) => { if (!e.target.closest('#fotoSec, #sohbetFoto')) $('fotoSec').hidden = true; });

function balonEkle(m) {
  const gun = gunAdi(m.zaman);
  if (gun !== sohbetSonGun) { $('sohbetAkis').append(el('div', 'sohbet-gun', gun)); sohbetSonGun = gun; }
  const b = el('div', 'balon ' + (m.benden ? 'ben' : 'o'));
  b.translate = false; // arkadaşın yazdığı çevrilmez
  const fid = fotoIdBul(m.metin);
  if (fid) fotoBalonu(b, fid, m.benden); else b.append(document.createTextNode(m.metin));
  b.append(el('small', '', new Date(m.zaman).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })));
  $('sohbetAkis').append(b);
  return b;
}
async function sohbetYukle() {
  if (!sohbetKim || sohbetYukleniyor) return;
  sohbetYukleniyor = true;
  const kim = sohbetKim.mc_uuid;
  try {
    const r = await api.mesajlariAl(kim, sohbetSonId);
    if (!sohbetKim || sohbetKim.mc_uuid !== kim) return;
    if (!r.ok) { if (!sohbetSonId) { $('sohbetAkis').textContent = ''; $('sohbetAkis').append(el('div', 'sohbet-bos', r.hata)); } return; }
    const yeni = Array.isArray(r.veri) ? r.veri.filter((m) => m.id > sohbetSonId) : [];
    if (!yeni.length) { if (!sohbetSonId && !$('sohbetAkis').querySelector('.balon')) { $('sohbetAkis').textContent = ''; $('sohbetAkis').append(el('div', 'sohbet-bos', `${sohbetKim.ad} ile henüz mesajlaşmadınız. İlk mesajı sen at!`)); } return; }
    const akis = $('sohbetAkis');
    const asagida = akis.scrollHeight - akis.scrollTop - akis.clientHeight < 60;
    akis.querySelectorAll('.sohbet-bos, .balon.gidiyor').forEach((x) => x.remove());
    yeni.forEach(balonEkle);
    sohbetSonId = yeni[yeni.length - 1].id;
    if (asagida || yeni.some((m) => m.benden)) akis.scrollTop = akis.scrollHeight;
    // okundu oldu: rozetleri tazele
    if (yeni.some((m) => !m.benden)) arkadaslariYukle();
  } finally {
    sohbetYukleniyor = false;
  }
}
function sohbetAc(a) {
  if (window.KczSosyal) KczSosyal.grupKapat();
  sohbetKim = a;
  sohbetSonId = 0;
  sohbetSonGun = '';
  $('sohbetAkis').textContent = '';
  $('sohbetAkis').append(el('div', 'sohbet-bos', 'Yükleniyor…'));
  $('sohbetMenu').hidden = true;
  $('sohbetCikar').classList.remove('emin'); $('sohbetCikar').textContent = 'Arkadaşlıktan çıkar';
  kafaKoy($('sohbetKafa'), oyunHesabi(a.mc_uuid));
  sohbetUstGuncelle();
  $('sohbet').hidden = false;
  document.querySelectorAll('#arkadasListe .ark').forEach((x) => x.classList.remove('secili'));
  setTimeout(() => $('sohbetGirdi').focus(), 50);
  sohbetYukle();
  clearInterval(sohbetZaman);
  sohbetZaman = setInterval(() => { if (!document.hidden && oyunDurumu !== 'acik') sohbetYukle(); }, 2500);
}
function sohbetKapat() {
  $('sohbet').hidden = true;
  clearInterval(sohbetZaman);
  sohbetKim = null;
  document.querySelectorAll('#arkadasListe .ark.secili').forEach((x) => x.classList.remove('secili'));
}
$('sohbetKapat').addEventListener('click', sohbetKapat);
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !$('sohbet').hidden) sohbetKapat(); });
$('sohbetKatil').addEventListener('click', () => { if (sohbetKim) sunucuyaKatil(sohbetKim.sunucu); });
$('sohbetMenuBtn').addEventListener('click', (e) => { e.stopPropagation(); $('sohbetMenu').hidden = !$('sohbetMenu').hidden; });
$('sohbet').addEventListener('click', (e) => { if (!e.target.closest('#sohbetMenu, #sohbetMenuBtn')) $('sohbetMenu').hidden = true; });
$('sohbetProfil').addEventListener('click', () => { $('sohbetMenu').hidden = true; if (sohbetKim) profilAc(sohbetKim.mc_uuid); });
$('sohbetDavet').addEventListener('click', () => { $('sohbetMenu').hidden = true; if (sohbetKim) davetEt(sohbetKim.mc_uuid); });
document.querySelectorAll('.sohbet-kafa, .sohbet-kim').forEach((x) => x.addEventListener('click', () => { if (sohbetKim) profilAc(sohbetKim.mc_uuid); }));
$('sohbetIdKopyala').addEventListener('click', async () => {
  if (!sohbetKim) return;
  try { await navigator.clipboard.writeText(sohbetKim.kod); bildirim(`ID kopyalandı: ${sohbetKim.kod}`); } catch { bildirim(sohbetKim.kod); }
  $('sohbetMenu').hidden = true;
});
$('sohbetCikar').addEventListener('click', async () => {
  const b = $('sohbetCikar');
  if (!sohbetKim) return;
  if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin? Tekrar bas'; return; }
  const ad = sohbetKim.ad;
  const r = await api.arkadasCikar(sohbetKim.mc_uuid);
  if (!r.ok) { bildirim(r.hata, true); return; }
  bildirim(`${ad} arkadaşlarından çıkarıldı.`);
  sohbetKapat();
  arkadaslariYukle();
});
$('sohbetForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const g = $('sohbetGirdi');
  const metin = g.value.trim();
  if (!metin || !sohbetKim) return;
  g.value = '';
  $('sohbetAkis').querySelectorAll('.sohbet-bos').forEach((x) => x.remove());
  const gecici = balonEkle({ benden: true, metin, zaman: new Date().toISOString() });
  gecici.classList.add('gidiyor');
  $('sohbetAkis').scrollTop = $('sohbetAkis').scrollHeight;
  const r = await api.mesajGonder(sohbetKim.mc_uuid, metin);
  if (!r.ok) { gecici.remove(); g.value = metin; bildirim(r.hata, true); return; }
  sohbetYukle();
});
$('arkadasAd').addEventListener('input', (e) => { e.target.value = e.target.value.replace(/\D/g, '').slice(0, 6); });
$('arkadasEkle').addEventListener('click', async () => {
  const kod = $('arkadasAd').value.trim();
  if (kod.length !== 6) { bildirim('Arkadaşının 6 haneli ID\'sini yaz.', true); return; }
  $('arkadasEkle').disabled = true;
  const r = await api.arkadasIstekGonder(kod);
  $('arkadasEkle').disabled = false;
  if (!r.ok) { bildirim(r.hata, true); return; }
  $('arkadasAd').value = '';
  bildirim(r.veri === 'kabul' ? 'O da seni eklemişti: artık arkadaşsınız!' : 'İstek gönderildi. Kabul edince listende görünecek.');
  arkadaslariYukle();
});
$('arkadasAd').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('arkadasEkle').click(); });
// Açıkken dakikada bir tazele (oyun açıkken ya da launcher arkadayken bakılmaz)
// İstek ve mesajlar beklemeden gelsin: launcher görünürken 5 sn'de bir, arkadayken dakikada bir bakılır
// (oyun açıkken hiç bakılmaz). Her bakış tek, çok küçük bir istek.
let arkSonBakis = 0;
setInterval(() => {
  if (oyunDurumu === 'acik' || !girisli) return;
  const aralik = document.hidden ? 60000 : 5000;
  if (Date.now() - arkSonBakis < aralik - 500) return;
  arkSonBakis = Date.now();
  arkadaslariYukle();
  davetleriKontrol();
}, 4000);
document.addEventListener('visibilitychange', () => { if (!document.hidden && girisli && oyunDurumu !== 'acik') { arkSonBakis = Date.now(); arkadaslariYukle(); } });
setTimeout(() => { kimlikYukle(); arkadaslariYukle(); }, 4000);

/* ---------- Profil formu ---------- */
let pfDuzenlenen = null;
let pfIkon = 'kup';
function pfSurumleriDoldur(secili) {
  const sec = $('pfSurum');
  sec.innerHTML = '';
  const snap = $('pfSnapshot').checked;
  const liste = surumVeri.liste.filter((v) => v.tur === 'release' || (snap && v.tur === 'snapshot')).slice(0, 400);
  if (secili && !liste.some((v) => v.id === secili)) liste.unshift({ id: secili, tur: 'release' });
  if (!liste.length) liste.push({ id: ayarlar.mcSurum, tur: 'release' });
  for (const v of liste) {
    const o = el('option', '', v.id + (v.yuklu ? ' ✓' : '') + (v.tur === 'snapshot' ? ' (snapshot)' : ''));
    o.value = v.id;
    sec.append(o);
  }
  sec.value = secili || ayarlar.mcSurum;
}
function pfIkonlariCiz() {
  const kap = $('pfIkonlar');
  kap.innerHTML = '';
  for (const id of Ikonlar.liste) {
    const b = el('button', id === pfIkon ? 'secili' : '');
    b.type = 'button';
    b.title = Ikonlar.ad(id);
    b.innerHTML = Ikonlar.svg(id);
    b.addEventListener('click', () => { pfIkon = id; pfIkonlariCiz(); });
    kap.append(b);
  }
}
function profilFormuAc(p) {
  pfDuzenlenen = p || null;
  pfIkon = p ? p.ikon : Ikonlar.liste[Math.floor(Math.random() * Ikonlar.liste.length)];
  yaz('pfBaslik', p ? 'Profili düzenle' : 'Profil ekle');
  $('pfAd').value = p ? p.ad : '';
  $('pfSnapshot').checked = false;
  pfSurumleriDoldur(p ? p.surum : ayarlar.mcSurum);
  $('pfYukleyici').value = p ? p.yukleyici : 'vanilla';
  $('pfSil').hidden = !p;
  $('pfKodKopyala').hidden = !p;
  $('pfKodAlan').hidden = !!p;
  $('pfKodGir').value = '';
  // Mod paketi: sürümü ve yükleyicisi paketin kendisinden gelir; yerine paket sürümü ve güncelleme
  const pk = !!(p && p.paket);
  $('pfSurum').closest('.satir').hidden = pk;
  $('pfSnapshot').closest('label').hidden = pk;
  $('pfPaket').hidden = !pk;
  if (pk) pfPaketCiz();
  pfIkonlariCiz();
  $('sunucuForm').hidden = true;
  $('profilForm').hidden = false;
  $('pfAd').focus();
}
$('pfSnapshot').addEventListener('change', () => pfSurumleriDoldur($('pfSurum').value));

/* Mod paketi güncellemeleri: { profilId: { surum, mc } } (açılışta bir kez + formdan elle) */
let paketGuncel = {};
async function paketGuncellemeleriBak() {
  try { paketGuncel = (await api.modpaketGuncellemeler()) || {}; } catch { paketGuncel = {}; }
  profilleriCiz();
}
function pfPaketCiz() {
  const p = pfDuzenlenen;
  if (!p || !p.paket) return;
  const g = paketGuncel[p.id];
  const kuruluyor = modpaketKurulan === p.paket.proje;
  $('pfPaket').classList.toggle('yeni', !!g);
  yaz('pfPaketYazi', g
    ? `Yeni sürüm var: ${g.surum} (sende ${p.paket.surum || '?'})`
    : `Paket sürümü ${p.paket.surum || '?'} · Minecraft ${p.surum} · kendi klasörü var`);
  const b = $('pfPaketGuncelle');
  b.disabled = kuruluyor;
  if (!kuruluyor) b.textContent = g ? 'Güncelle' : 'Güncellemeleri denetle';
}
$('pfPaketGuncelle').addEventListener('click', async () => {
  const p = pfDuzenlenen;
  if (!p || !p.paket) return;
  const b = $('pfPaketGuncelle');
  if (!paketGuncel[p.id]) {
    b.disabled = true;
    b.textContent = 'Denetleniyor…';
    await paketGuncellemeleriBak();
    pfPaketCiz();
    if (!paketGuncel[p.id]) bildirim(`${p.ad} güncel ✓`);
    return;
  }
  if (oyunDurumu === 'acik') { bildirim('Oyun açıkken paket güncellenemez. Önce oyunu kapat.', true); return; }
  if (modpaketKurulan) { bildirim('Başka bir paket kuruluyor, bitmesini bekle.', true); return; }
  // Aynı Minecraft sürümünde kalır: dünyaları ve ayarları korunur, sadece değişen dosyalar iner
  modpaketKurulan = p.paket.proje;
  b.disabled = true;
  b.textContent = 'Güncelleniyor…';
  const r = await api.modpaketKur(p.paket.proje, p.surum);
  modpaketKurulan = null;
  if (!r.ok) { pfPaketCiz(); bildirim(r.hata, true); return; }
  delete paketGuncel[p.id];
  ayarlar = await api.ayarlariGetir();
  try { sunucuModlari = await api.sunucuModSayilari(); } catch { /* yok */ }
  $('profilForm').hidden = true;
  sunuculariCiz();
  bildirim(`${r.veri.ad} güncellendi ✓ ${r.veri.paketSurumu} · ${r.veri.modSayisi} mod. Dünyaların ve ayarların yerinde.`);
});
$('profilForm').addEventListener('click', (e) => e.stopPropagation());
document.addEventListener('click', () => { $('profilForm').hidden = true; });
$('pfIptal').addEventListener('click', () => { $('profilForm').hidden = true; });
$('pfKaydet').addEventListener('click', async () => {
  const surum = $('pfSurum').value;
  const yukleyici = $('pfYukleyici').value;
  const ad = $('pfAd').value.trim() || `${YUK_AD[yukleyici]} ${surum}`;
  const liste = [...(ayarlar.profiller || [])];
  let id;
  if (pfDuzenlenen) {
    id = pfDuzenlenen.id;
    const i = liste.findIndex((x) => x.id === id);
    // Mod paketinin sürümü ve yükleyicisi paketin kendisinden gelir: değişirse paket açılmaz
    if (i >= 0) {
      const eski = liste[i];
      liste[i] = eski.paket ? { ...eski, ad } : { ...eski, id, ad, ikon: pfIkon, surum, yukleyici };
    }
  } else {
    id = Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
    liste.push({ id, ad, ikon: pfIkon, surum, yukleyici });
  }
  ayarlar = await api.ayarlariKaydet({ profiller: liste, seciliProfil: id, aktifSecim: 'profil' });
  $('profilForm').hidden = true;
  bildirim(pfDuzenlenen ? `${ad} güncellendi ✓` : `${ad} kaydedildi ✓ Seçip OYNA'ya basınca açılır.`);
  sunuculariCiz();
});
$('pfSil').addEventListener('click', async () => {
  const b = $('pfSil');
  if (!pfDuzenlenen) return;
  if (!b.classList.contains('emin')) {
    b.classList.add('emin');
    b.textContent = 'Emin misin? Tekrar bas';
    setTimeout(() => { b.classList.remove('emin'); b.textContent = 'Bu profili sil'; }, 3000);
    return;
  }
  if (pfDuzenlenen.paket) {
    // Mod paketi: modları ve klasörü silinir; dünyaları oyun klasöründe paket-dunyalari içinde saklanır
    const r = await api.modpaketSil(pfDuzenlenen.id);
    if (!r.ok) { bildirim(r.hata, true); return; }
    ayarlar = await api.ayarlariGetir();
    $('profilForm').hidden = true;
    const dunya = r.veri.dunya ? ` ${r.veri.dunya} dünyası silinmedi: oyun klasöründe "paket-dunyalari" içinde.` : '';
    bildirim(`${pfDuzenlenen.ad} silindi. Modları kaldırıldı${r.veri.geriDonen ? `, ${r.veri.geriDonen} ayar dosyan eski haline döndü` : ''}.${dunya}`);
    if (modKapsam === 'profil:' + pfDuzenlenen.id) modKapsam = null;
    sunuculariCiz();
    return;
  }
  const liste = (ayarlar.profiller || []).filter((x) => x.id !== pfDuzenlenen.id);
  const degisim = { profiller: liste };
  if (ayarlar.seciliProfil === pfDuzenlenen.id) { degisim.seciliProfil = ''; degisim.aktifSecim = 'sunucu'; }
  ayarlar = await api.ayarlariKaydet(degisim);
  $('profilForm').hidden = true;
  bildirim(`${pfDuzenlenen.ad} silindi. (İndirilen modları klasöründe duruyor.)`);
  if (modKapsam === 'profil:' + pfDuzenlenen.id) modKapsam = null;
  sunuculariCiz();
});

// Profilin Mod butonu: Modlar sayfasını o profil için aç
function profilModlariniAc(p) {
  modKapsam = 'profil:' + p.id;
  modSekme = 'kesfet';
  sayfaAc('modlar');
}

/* ---------- Sunucu ekleme formu ---------- */
async function sunucuFormuAc() {
  $('profilForm').hidden = true;
  $('sunucuForm').hidden = false;
  $('sfAd').value = '';
  $('sfAdres').value = '';
  $('sfAd').focus();
  const n = await api.disSunucuSayisi();
  const b = $('sfAktar');
  b.hidden = !n;
  b.textContent = `Minecraft'taki ${n} sunucunu içe aktar`;
}
$('sunucuForm').addEventListener('click', (e) => e.stopPropagation());
document.addEventListener('click', () => { $('sunucuForm').hidden = true; });
$('sfIptal').addEventListener('click', () => { $('sunucuForm').hidden = true; });
$('sfEkle').addEventListener('click', async () => {
  const r = await api.sunucuEkle($('sfAd').value, $('sfAdres').value);
  if (!r.ok) { bildirim(r.hata, true); return; }
  $('sunucuForm').hidden = true;
  ayarlar = await api.ayarlariKaydet({ seciliSunucu: r.veri.adres, aktifSecim: 'sunucu' });
  bildirim(`${r.veri.ad} eklendi ✓`);
  sunuculariYukle();
});
$('sfAdres').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('sfEkle').click(); });
$('sfAd').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('sfAdres').focus(); });
$('sfAktar').addEventListener('click', async () => {
  const r = await api.sunuculariIceAktar();
  if (!r.ok) { bildirim(r.hata, true); return; }
  $('sunucuForm').hidden = true;
  bildirim(r.veri ? `${r.veri} sunucu içe aktarıldı ✓` : 'Hepsi zaten listede.');
  sunuculariYukle();
});

// Sunucunun bildirdiği sürüm yazısından (ör. "Paper 1.21.4", "1.8.x-1.21.4") uygun sürümü bul.
// Birden fazla sürüm yazıyorsa listede olan en yenisi seçilir.
function sunucuyaUygunSurum(s) {
  const d = s && s.veri;
  if (!d || d.durum !== 'acik' || !d.surum) return null;
  const adaylar = String(d.surum).match(/\b\d+\.\d+(?:\.\d+)?\b/g) || [];
  const releaseler = surumVeri.liste.filter((v) => v.tur === 'release');
  const sira = (id) => releaseler.findIndex((v) => v.id === id); // liste yeniden eskiye
  let en = null;
  for (const a of adaylar) {
    const i = sira(a);
    if (i >= 0 && (en === null || i < sira(en))) en = a;
  }
  return en;
}

function uygunSurumGoster() {
  const b = $('uygunSurumBtn');
  const s = seciliSunucu();
  const id = sunucuyaUygunSurum(s);
  const ozelProfil = s && ayarlar.sunucuProfilleri && ayarlar.sunucuProfilleri[s.adres];
  // Oyun açıkken yerinde "+ Bir oyun daha aç" durur
  if (!id || id === ayarlar.mcSurum || ozelProfil || profilAktif() || oyunDurumu === 'acik') { b.hidden = true; return; }
  b.hidden = false;
  b.innerHTML = '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>';
  b.append(document.createTextNode(`${id} ile oyna`));
  b.title = `${s.ad} sunucusu ${s.veri.surum} kullanıyor. Oyunu bu açılış için ${id} ile açar; seçili sürümün değişmez.`;
  b.disabled = !!is || oyunDurumu === 'acik';
  b.dataset.surum = id;
}
$('uygunSurumBtn').addEventListener('click', () => {
  const s = seciliSunucu();
  if (s) oyunuAc(s.adres, s.ad, $('uygunSurumBtn').dataset.surum);
});

$('oynaBtn').addEventListener('click', async () => {
  if (!girisli) {
    const ad = localStorage.getItem('kcz_cevrimdisi_ad') || '';
    if (ad) {
      const d = await api.cevrimdisiGiris(ad);
      girisSonucu(d);
      if (!d.girisli) return;
    } else {
      perdeyiAc();
      return;
    }
  }
  if (profilAktif()) {
    const p = seciliProfil();
    oyunuAc(null, p.ad, p.surum, p.id);
    return;
  }
  const s = seciliSunucu();
  oyunuAc(s ? s.adres : null, s ? s.ad : null);
});
$('surumSatir').addEventListener('click', (e) => { e.stopPropagation(); acilirToggle(); });

async function sunucuSec(adres) {
  ayarlar.seciliSunucu = adres || '';
  ayarlar.aktifSecim = 'sunucu';
  sunuculariCiz();
  ayarlar = await api.ayarlariKaydet({ seciliSunucu: adres || '', aktifSecim: 'sunucu' });
}

async function sunucuyuSorgula(s) {
  s.veri = await api.sunucuSorgula(s.adres);
}

let sunucuYukleniyor = false;
let sunucuModlari = {}; // { adres: açık mod sayısı }
async function sunuculariYukle() {
  if (sunucuYukleniyor) return;
  sunucuYukleniyor = true;
  $('yenileBtn').classList.add('donuyor');
  const eski = new Map(sunucular.map((s) => [s.adres, s.veri]));
  sunucular = (await api.sunucuListesi()).map((s) => ({ ...s, veri: eski.get(s.adres) || null }));
  try { sunucuModlari = await api.sunucuModSayilari(); } catch { sunucuModlari = {}; }
  sunuculariCiz();
  await Promise.all(sunucular.map(sunucuyuSorgula));
  sunuculariCiz();
  $('yenileBtn').classList.remove('donuyor');
  sunucuYukleniyor = false;
}
$('yenileBtn').addEventListener('click', () => { if (ayarlar.solSekme === 'arkadas') arkadaslariYukle(); else sunuculariYukle(); });
api.sunucularDegisti(() => sunuculariYukle());

/* ---------- Sahnenin üstündeki sunucu bilgisi ---------- */
function sahneBilgisi() {
  if (profilAktif()) {
    const p = seciliProfil();
    yaz('secEtiket', 'SEÇİLİ PROFİL');
    yaz('secAd', p.ad);
    yaz('secDurum', profilAltYazi(p) + ' · Oyun ana menüde açılır');
    yaz('devYazi', p.ad.toLocaleUpperCase('tr').slice(0, 12));
    return;
  }
  yaz('secEtiket', 'SEÇİLİ SUNUCU');
  const s = seciliSunucu();
  if (!s) {
    yaz('secAd', 'Minecraft ' + ayarlar.mcSurum);
    yaz('secDurum', 'Henüz sunucu yok. Oyunda ekleyince burada görünür.');
    yaz('devYazi', 'KCZ');
    return;
  }
  const d = s.veri;
  yaz('secAd', s.ad);
  yaz('secDurum', !d ? 'Bakılıyor…' : d.durum === 'acik' ? `Çevrimiçi · ${d.oyuncu}/${d.maks} oyuncu · ${d.gecikme} ms` : KAPALI_SUNUCU);
  yaz('devYazi', s.ad.toLocaleUpperCase('tr').split(/\s+/).slice(0, 2).join(' ').slice(0, 12));
}

/* =========================================================
   ÖZET KUTULARI
   ========================================================= */
function ozetCiz() {
  if (profilAktif()) {
    const kap = $('cevrimici');
    kap.innerHTML = '';
    yaz('cevrimiciSayi', '');
    kap.append(el('span', 'bos-yazi', 'Profille oyun ana menüde açılır. Oyunda istediğin sunucuya girebilirsin.'));
    return;
  }
  const s = seciliSunucu();
  const d = s && s.veri;
  // Sunucuda kimler var
  const kap = $('cevrimici');
  kap.innerHTML = '';
  const oyuncular = (d && d.durum === 'acik' && d.oyuncular) || [];
  yaz('cevrimiciSayi', d && d.durum === 'acik' ? `${d.oyuncu} OYUNCU` : '');
  if (!oyuncular.length) {
    kap.append(el('span', 'bos-yazi', d && d.durum === 'acik' && d.oyuncu ? `${d.oyuncu} oyuncu var ama sunucu isimleri göstermiyor.` : 'Şu an sunucuda kimse yok. İlk giren sen ol!'));
  }
  oyuncular.slice(0, 3).forEach((ad) => {
    const satir = el('div', 'oyuncu');
    const k = el('img');
    kafaKoy(k, ad, 56);
    k.alt = '';
    const yazi = el('span');
    yazi.append(el('b', '', ad));
    const katil = el('button', '', 'Katıl');
    katil.disabled = !!is || oyunDurumu === 'acik';
    katil.addEventListener('click', () => oyunuAc(s.adres, s.ad));
    satir.append(k, yazi, katil);
    kap.append(satir);
  });
}

async function haftayiCiz() {
  let h;
  try { h = await api.haftalikSure(); } catch { return; }
  const sa = Math.floor(h.toplam / 60), dk = h.toplam % 60;
  const t = $('haftaToplam');
  t.innerHTML = '';
  if (sa) { t.append(document.createTextNode(`${sa} sa `), el('small', '', `${dk} dk`)); }
  else t.append(document.createTextNode(`${dk} dk`));
  let k = 'Oynadıkça burada görünür';
  if (h.onceki > 0) {
    const f = Math.round(((h.toplam - h.onceki) / h.onceki) * 100);
    k = f >= 0 ? `geçen haftadan %${f} fazla` : `geçen haftadan %${-f} az`;
  } else if (h.toplam > 0) k = 'son 7 gün';
  yaz('haftaKarsilastir', k);
  const g = $('grafik');
  g.innerHTML = '';
  const enCok = Math.max(30, ...h.gunler.map((x) => x.dk));
  for (const gun of h.gunler) {
    const kol = el('span', 'gun' + (gun.bugun ? ' bugun' : ''));
    const gunAd = dilT(gun.gun);
    kol.title = `${gunAd}: ${gun.dk} dk`;
    const kap = el('span', 'cubuk-kap');
    const c = el('span', 'cubuk');
    c.style.height = Math.max(3, (gun.dk / enCok) * 100) + '%';
    kap.append(c);
    kol.append(kap, el('small', '', gunAd[0]));
    g.append(kol);
  }
}

/* ---------- Öneri kartları (Modrinth) ---------- */
const ONERILER = [
  { tur: 'mod', etiket: 'MOD', proje: 'jei', ad: 'JEI', alt: 'Tüm tarifleri oyunun içinde gör', harf: 'J' },
  { tur: 'mod', etiket: 'MOD', proje: 'appleskin', ad: 'AppleSkin', alt: 'Açlık ve doygunluğu gör', harf: 'A' },
  { tur: 'mod', etiket: 'MOD', proje: 'modmenu', ad: 'Mod Menu', alt: 'Mod ayarlarını oyunun içinden aç', harf: 'M' }
];
let oneriSira = 0;
function oneriCiz() {
  const kap = $('oneri');
  kap.innerHTML = '';
  ONERILER.forEach((o, i) => {
    const k = el('div', 'oneri-kart' + (i === oneriSira ? ' aktif' : ''));
    const b = el('button', '', 'Kur');
    b.addEventListener('click', () => icerikKur(o.proje, o.tur, b));
    const alt = el('span', 'alt', o.alt);
    k.append(el('span', 'oneri-harf', o.harf), el('span', 'oneri-tur', dilT('ÖNERİ · ') + o.etiket), el('b', '', o.ad), alt, b);
    kap.append(k);
  });
  const n = el('span', 'oneri-noktalar');
  ONERILER.forEach((_, i) => n.append(el('i', i === oneriSira ? 'aktif' : '')));
  kap.append(n);
}
setInterval(() => {
  if (oyunDurumu === 'acik') return; // oyun açıkken launcher boşta beklesin
  if (document.querySelector('.oneri-kart button:hover')) return;
  oneriSira = (oneriSira + 1) % ONERILER.length;
  document.querySelectorAll('.oneri-kart').forEach((k, i) => k.classList.toggle('aktif', i === oneriSira));
  document.querySelectorAll('.oneri-noktalar i').forEach((k, i) => k.classList.toggle('aktif', i === oneriSira));
}, 4200);

/* =========================================================
   SKİN VİTRİNİ (3D, NPC animasyonlu)
   ========================================================= */
let skinler = [];
let skinSecili = 0;
// Vitrin yerleri: [x, y, z, ölçek]. Sahne büyüyünce hepsi orantılı büyür.
const YERLER = { 0: [0, 0, 0, 1.05], '-1': [-235, -4, -300, 0.7], 1: [235, -4, -300, 0.7], '-2': [-390, -10, -650, 0.6], 2: [390, -10, -650, 0.6] };
function vitrinOlcegi() {
  const sahne = $('sahne');
  const h = sahne ? sahne.clientHeight : 470;
  let w = sahne ? sahne.clientWidth : 800;
  // Dolap açıkken karakter dolabın solundaki daha dar alanda, biraz küçük durur
  const dolap = !!sahne && sahne.classList.contains('dolap-acik');
  if (dolap) w -= Math.min(440, w * 0.54) + 14;
  // Boyu esas al: pencere daralınca skin küçülmesin, sadece taşacak kadar dar olursa küçülsün
  const olcek = Math.max(dolap ? 0.8 : 1, Math.min(2.2, Math.min(h / 470, w / 600) * (dolap ? 0.88 : 1)));
  // Temanın çarpanı (Siyah: karakter Sinema'daki gibi sağda ve biraz küçük; dolapta çarpan yok)
  const carpan = sahne && !dolap ? parseFloat(getComputedStyle(sahne).getPropertyValue('--vitrin-olcek')) || 1 : 1;
  return olcek * carpan;
}
function yerDonusumu(o) {
  const [x, y, z, olc] = YERLER[o];
  const k = vitrinOlcegi();
  return `translate3d(${x * k}px, ${y * k}px, ${z}px) scale(${olc * k})`;
}
window.addEventListener('resize', () => { if (skinler.length) vitrinGuncelle(); });

async function skinleriYukle(seciliTur) {
  let liste = [];
  try { liste = await api.skinListesi(); } catch { liste = []; }
  const benim = liste.find((x) => x.tur === 'benim');
  aktifPelerin = benim && benim.pelerin ? benim.pelerin : null;
  const bilgiler = await Promise.all(liste.map((s) => Skin3D.dokuBilgi(s.doku)));
  skinler = liste.filter((_, i) => bilgiler[i].ok).map((s, i) => ({ ...s, eski: bilgiler.filter((b) => b.ok)[i].eski }));
  if (seciliTur === 'son') {
    // Yeni eklenen: listedeki son "ekli" skin (sondakiler hazır KCZ skinleri)
    let i = -1;
    skinler.forEach((x, j) => { if (x.tur === 'ekli') i = j; });
    skinSecili = i >= 0 ? i : 0;
  } else skinSecili = 0;
  vitrinKur();
}

function ofset(i) {
  const n = skinler.length;
  let o = i - skinSecili;
  if (o > n / 2) o -= n;
  if (o < -n / 2) o += n;
  return o;
}

/** Hesaptaki takılı pelerin: vitrindeki bütün karakterlerin sırtında görünür */
let aktifPelerin = null;

function modelYap(s, i) {
  const model = Skin3D.karakter(s.doku, s.ince, s.eski, aktifPelerin);
  model.querySelectorAll('.parca').forEach((p) => { p.style.animationDelay = `-${(i * 1.3).toFixed(1)}s`; });
  return model;
}

function vitrinKur() {
  const v = $('vitrin');
  v.innerHTML = '';
  skinler.forEach((s, i) => {
    const yer = el('div', 'skin-yer');
    const suzul = el('div', 'skin-suzul');
    suzul.style.animationDelay = `-${(i * 1.7).toFixed(1)}s`;
    const donus = el('div', 'skin-donus');
    if (s.inceIlk === undefined) s.inceIlk = !!s.ince;
    const model = modelYap(s, i);
    donus.append(model);
    suzul.append(el('div', 'golge3d'), el('div', 'kaide'), donus);
    yer.append(suzul);
    yer.addEventListener('click', () => { if (i !== skinSecili) skinSec(i); });
    s.el = { yer, donus, model };
    v.append(yer);
  });
  const kafalar = $('kafalar');
  kafalar.innerHTML = '';
  skinler.forEach((s, i) => {
    const k = el('button', 'kafa');
    k.title = s.ad;
    k.setAttribute('aria-label', s.ad);
    Skin3D.kafaStili(k, s.doku, 34);
    k.addEventListener('click', () => skinSec(i));
    s.kafa = k;
    kafalar.append(k);
  });
  dolapCiz();
  vitrinGuncelle();
}

function vitrinGuncelle() {
  const n = skinler.length;
  skinler.forEach((s, i) => {
    const o = ofset(i);
    const gorunur = Math.abs(o) <= 2;
    s.el.yer.hidden = !gorunur;
    if (!gorunur) return;
    s.el.yer.classList.toggle('on', o === 0);
    if (o !== 0 && !s.el.duz && document.body.classList.contains('hafif')) {
      s.el.duz = Skin3D.onResim(s.doku, s.ince, s.eski);
      s.el.yer.querySelector('.skin-suzul').append(s.el.duz);
    }
    s.el.yer.style.transform = yerDonusumu(o);
    s.el.yer.style.zIndex = String(10 - Math.abs(o));
    s.el.yer.style.setProperty('--k', [1, 0.55, 0.32][Math.abs(o)]);
    s.el.donus.style.transform = `rotateX(-6deg) rotateY(${o === 0 ? onAci : o < 0 ? 18 : -48}deg)`;
    s.kafa.classList.toggle('secili', i === skinSecili);
    const boyut = i === skinSecili ? 42 : 34;
    Skin3D.kafaStili(s.kafa, s.doku, boyut);
  });
  dolapSecimGuncelle();
  const s = skinler[skinSecili];
  if (!s) {
    yaz('skinAd', 'Skin yok');
    yaz('skinSira', '');
    yaz('skinAlt', '');
    return;
  }
  yaz('skinAd', s.ad);
  yaz('skinSira', `${skinSecili + 1} / ${n}`);
  yaz('skinAlt', s.alt || '');
  const giy = $('giyBtn');
  const benim = s.tur === 'benim' && !!s.ince === !!s.inceIlk;
  giy.textContent = benim ? 'Giyili ✓' : 'Giy';
  giy.classList.toggle('giyili', benim);
  giy.disabled = benim;
  const ince = $('inceBtn');
  ince.textContent = s.ince ? 'İnce kol' : 'Normal kol';
  ince.classList.toggle('ince', !!s.ince);
  $('skinKaldir').hidden = !(s.tur === 'ekli' || s.anahtar);
  $('skinKaldir').title = s.tur === 'ekli' ? 'Skini sil' : 'Dolaptan kaldır';
  const secKafa = s.kafa;
  if (secKafa) secKafa.scrollIntoView({ block: 'nearest', inline: 'nearest' });
}

function skinSec(i) {
  if (!skinler.length) return;
  const yeni = (i + skinler.length) % skinler.length;
  if (yeni !== skinSecili) onAci = -22;
  skinSecili = yeni;
  emoteBitir();
  vitrinGuncelle();
}

/* ---------- Ortadaki karakteri fareyle döndürme ---------- */
let onAci = -22;
(function dondurme() {
  let x0 = 0, aci0 = 0, aktif = null, oynadi = false;
  $('vitrin').addEventListener('pointerdown', (e) => {
    const yer = e.target.closest('.skin-yer.on');
    if (!yer || e.button !== 0) return;
    aktif = yer; x0 = e.clientX; aci0 = onAci; oynadi = false;
    yer.classList.add('ceviriliyor');
    try { yer.setPointerCapture(e.pointerId); } catch { /* yok */ }
  });
  $('vitrin').addEventListener('pointermove', (e) => {
    if (!aktif) return;
    const dx = e.clientX - x0;
    if (Math.abs(dx) > 3) oynadi = true;
    onAci = aci0 + dx * 0.8;
    const s = skinler[skinSecili];
    if (s) s.el.donus.style.transform = `rotateX(-6deg) rotateY(${onAci}deg)`;
  });
  const bitir = () => { if (aktif) aktif.classList.remove('ceviriliyor'); aktif = null; };
  $('vitrin').addEventListener('pointerup', bitir);
  $('vitrin').addEventListener('pointercancel', bitir);
  // Yandaki skinlere tıklayınca ona geç. 3D dönüşümlü öğelerde tıklama her zaman doğru öğeye
  // düşmediği için ekrandaki kutularına göre bulunur.
  $('vitrin').addEventListener('click', (e) => {
    if (e.target.closest('.skin-yer.on') || !skinler.length) return;
    let en = -1, enUzak = Infinity;
    skinler.forEach((x, i) => {
      if (i === skinSecili || !x.el) return;
      const r = x.el.yer.getBoundingClientRect();
      if (!r.width) return;
      const icinde = e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
      const uzak = Math.abs(e.clientX - (r.left + r.right) / 2) + (icinde ? -1000 : 0);
      if (uzak < enUzak && (icinde || Math.abs(e.clientX - (r.left + r.right) / 2) < r.width)) { enUzak = uzak; en = i; }
    });
    if (en >= 0) skinSec(en);
  });
  $('vitrin').addEventListener('dblclick', (e) => {
    if (!e.target.closest('.skin-yer.on')) return;
    onAci = -22;
    vitrinGuncelle();
  });
})();

/* ---------- Kafa fareyi takip etsin ---------- */
let takipKare = 0, takipOlay = null;
$('sahne').addEventListener('mousemove', (e) => {
  if (document.body.classList.contains('hafif')) return;
  takipOlay = e;
  if (!takipKare) takipKare = requestAnimationFrame(() => { takipKare = 0; kafaTakip(takipOlay); });
});
function kafaTakip(e) {
  const s = skinler[skinSecili];
  if (!s || s.el.yer.classList.contains('ceviriliyor')) return;
  const m = s.el.model;
  const r = m.getBoundingClientRect();
  const cx = r.left + r.width / 2, cy = r.top + r.height * 0.15;
  const bx = Math.max(-40, Math.min(40, ((e.clientX - cx) / 260) * 40));
  const by = Math.max(-25, Math.min(25, (-(e.clientY - cy) / 220) * 25));
  m.classList.add('takip');
  m.style.setProperty('--bx', bx.toFixed(1) + 'deg');
  m.style.setProperty('--by', by.toFixed(1) + 'deg');
}
$('sahne').addEventListener('mouseleave', () => {
  const s = skinler[skinSecili];
  if (!s) return;
  s.el.model.classList.remove('takip');
  s.el.model.style.setProperty('--bx', '0deg');
  s.el.model.style.setProperty('--by', '0deg');
});

/* ---------- Animasyonlar (emote) ---------- */
const EMOTE_SURE = { salla: 3200, yuru: 3600, dans: 4000, zipla: 2000, egil: 3600, don: 1600 };
let emoteZaman = null;
let sonEtkilesim = Date.now();
function emoteBitir() {
  clearTimeout(emoteZaman);
  skinler.forEach((s) => { if (s.el) delete s.el.model.dataset.emote; });
  document.querySelectorAll('#emoteler [data-emote]').forEach((b) => b.classList.remove('aktif'));
}
function emoteOynat(ad) {
  const s = skinler[skinSecili];
  if (!s) return;
  emoteBitir();
  void s.el.model.offsetWidth;
  s.el.model.dataset.emote = ad;
  const b = document.querySelector(`#emoteler [data-emote="${ad}"]`);
  if (b) b.classList.add('aktif');
  emoteZaman = setTimeout(emoteBitir, EMOTE_SURE[ad] || 3000);
}
document.querySelectorAll('#emoteler [data-emote]').forEach((b) => b.addEventListener('click', () => {
  sonEtkilesim = Date.now();
  emoteOynat(b.dataset.emote);
}));
let otoEmote = true;
$('otoEmote').addEventListener('click', () => {
  otoEmote = !otoEmote;
  $('otoEmote').classList.toggle('aktif', otoEmote);
  bildirim(otoEmote ? 'Karakter ara ara kendi kendine hareket edecek.' : 'Kendi kendine hareket kapalı.');
});
setInterval(() => {
  if (oyunDurumu === 'acik') return;
  if (!otoEmote || hafifMi() || !$('sayfa-ana').classList.contains('aktif')) return;
  if (Date.now() - sonEtkilesim < 9000) return;
  const s = skinler[skinSecili];
  if (!s || s.el.model.dataset.emote || s.el.yer.classList.contains('ceviriliyor')) return;
  const liste = Object.keys(EMOTE_SURE);
  emoteOynat(liste[Math.floor(Math.random() * liste.length)]);
}, 7000);
$('sahne').addEventListener('pointerdown', () => { sonEtkilesim = Date.now(); });

/* ---------- Kol tipi (normal / ince) ---------- */
$('inceBtn').addEventListener('click', () => {
  const s = skinler[skinSecili];
  if (!s) return;
  s.ince = !s.ince;
  s.kaynak = { ...s.kaynak, ince: s.ince };
  const yeni = modelYap(s, skinSecili);
  s.el.model.replaceWith(yeni);
  s.el.model = yeni;
  dolapCiz();
  vitrinGuncelle();
  bildirim(s.ince ? 'İnce kol (Alex tipi). Giy\'e basınca hesabına bu şekilde takılır.' : 'Normal kol (Steve tipi).');
});
$('skinSola').addEventListener('click', () => skinSec(skinSecili - 1));
$('skinSaga').addEventListener('click', () => skinSec(skinSecili + 1));

$('giyBtn').addEventListener('click', async () => {
  const s = skinler[skinSecili];
  if (!s || (s.tur === 'benim' && !!s.ince === !!s.inceIlk)) return;
  if (!girisli) { perdeyiAc(); return; }
  const b = $('giyBtn');
  b.disabled = true;
  b.textContent = 'Giyiliyor…';
  const r = await api.skinGiy(s.kaynak);
  if (r.ok) {
    // İsimle hesap: Mojang'a takılamaz; KCZ Client oyunda giydirir (sadece bu bilgisayarda görünür)
    bildirim(r.cevrimdisi
      ? `${s.ad} isimle hesabına giydirildi. Oyunu bir sonraki açışında böyle görünürsün (KCZ Client açıkken; sunucudaki diğer oyuncular sunucunun verdiği skini görür).`
      : `${s.ad} artık senin skinin. Oyunda ve sunucularda böyle görüneceksin.`);
    setTimeout(() => skinleriYukle(), 1500);
  } else {
    bildirim(r.hata || 'Skin değiştirilemedi.', true);
    vitrinGuncelle();
  }
});
$('skinKaldir').addEventListener('click', async () => {
  const s = skinler[skinSecili];
  if (!s || !(s.tur === 'ekli' || s.anahtar)) return;
  const b = $('skinKaldir');
  if (!b.classList.contains('emin')) {
    b.classList.add('emin'); b.title = 'Silmek için tekrar bas';
    bildirim(`"${s.ad}" silinsin mi? Silmek için çöp kutusuna tekrar bas.`);
    setTimeout(() => { b.classList.remove('emin'); b.title = 'Skini sil'; }, 3000);
    return;
  }
  b.classList.remove('emin');
  if (s.tur === 'ekli') {
    await api.skinKaldir(s.sira);
    bildirim(`"${s.ad}" silindi.`);
  } else {
    await api.skinGizle(s.anahtar);
    bildirim(`"${s.ad}" dolaptan kaldırıldı. Geri getirmek için Dolap > Skin ekle'deki "Kaldırılanları geri getir"e bas.`);
  }
  await skinleriYukle();
  ayarlar = await api.ayarlariGetir();
});
/* ---------- Dolap: skinler, pelerinler ve skin ekleme ----------
   Açılınca sahne giyinme odası olur: karakter sola kayar, sağda dolap; kartlar askıda asılı kıyafet gibi. */
const DOLAP_TUR = { benim: 'Şu an giyili', hesap: 'Minecraft hesabında', kutuphane: 'Minecraft Launcher kütüphanen' };
function dolapAcik() { return !$('dolap').hidden; }
function dolapAc(sekme) {
  const d = $('dolap');
  if (d.hidden) {
    d.hidden = false;
    $('sahne').classList.add('dolap-acik');
    $('dolapBtn').classList.add('aktif');
    d.classList.remove('aciliyor');
    void d.offsetWidth;
    d.classList.add('aciliyor');
    emoteBitir();
    vitrinGuncelle();
  }
  dolapSekme(sekme || 'skin');
}
function dolapKapat() {
  if (!dolapAcik()) return;
  $('dolap').hidden = true;
  $('sahne').classList.remove('dolap-acik');
  $('dolapBtn').classList.remove('aktif');
  vitrinGuncelle();
}
function dolapSekme(ad) {
  document.querySelectorAll('#dolap [data-dsekme]').forEach((b) => b.classList.toggle('aktif', b.dataset.dsekme === ad));
  document.querySelectorAll('#dolap [data-dbolum]').forEach((b) => b.classList.toggle('aktif', b.dataset.dbolum === ad));
  const b = document.querySelector(`#dolap [data-dsekme="${ad}"]`), isaret = document.querySelector('#dolap .dolap-isaret');
  if (b && isaret) { isaret.style.left = b.offsetLeft + 'px'; isaret.style.width = b.offsetWidth + 'px'; }
  if (ad === 'pelerin') {
    if (girisli) pelerinleriCiz();
    else {
      const k = $('pelerinler');
      k.textContent = '';
      const g = el('button', 'birincil kucuk', 'Giriş yap');
      g.addEventListener('click', () => perdeyiAc());
      k.append(el('small', 'bos-yazi', 'Pelerinler Minecraft hesabında durur. Görmek için giriş yap.'), g);
    }
  }
  if (ad === 'ekle') setTimeout(() => $('skinIsim').focus(), 60);
  if (ad === 'skin') dolapSecimGuncelle();
  if ((ad === 'kiyafet' || ad === 'pet') && window.dolapKozmetikAc) window.dolapKozmetikAc(ad);
}
function dolapCiz() {
  const raf = $('dolapRaf');
  raf.textContent = '';
  skinler.forEach((s, i) => {
    const k = el('div', 'dk' + (s.tur === 'benim' ? ' giyili' : ''));
    k.tabIndex = 0;
    k.setAttribute('role', 'button');
    k.style.setProperty('--sira', Math.min(i, 14));
    k.title = s.alt ? `${s.ad} · ${s.alt}` : s.ad;
    const aski = el('span', 'dk-aski');
    aski.innerHTML = '<svg viewBox="0 0 28 14"><path d="M14 5V3.6a1.8 1.8 0 1 0-1.8-1.8M14 5 2 12.6h24z"/></svg>';
    const resim = el('span', 'dk-resim');
    resim.append(Skin3D.onResim(s.doku, s.ince, s.eski));
    k.append(aski, resim, el('b', '', s.ad), el('small', '', DOLAP_TUR[s.tur] || s.alt || ''));
    if (s.tur === 'benim') k.append(el('span', 'dk-rozet', 'Giyili'));
    else {
      const giy = el('button', 'dk-giy', 'Giy');
      giy.addEventListener('click', (e) => { e.stopPropagation(); skinSec(i); $('giyBtn').click(); });
      k.append(giy);
    }
    k.addEventListener('click', () => { if (i !== skinSecili) skinSec(i); });
    k.addEventListener('keydown', (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); skinSec(i); } });
    s.dolapKart = k;
    raf.append(k);
  });
  const ekle = el('button', 'dk dk-ekle');
  ekle.style.setProperty('--sira', Math.min(skinler.length, 14));
  ekle.append(el('span', 'dk-arti', '+'), el('b', '', 'Skin ekle'), el('small', '', 'İsimden ya da dosyadan'));
  ekle.addEventListener('click', () => dolapSekme('ekle'));
  raf.append(ekle);
  yaz('dolapAlt', `${skinler.length} skin askıda`);
}
function dolapSecimGuncelle() {
  skinler.forEach((x, i) => { if (x.dolapKart) x.dolapKart.classList.toggle('secili', i === skinSecili); });
  const s = skinler[skinSecili];
  yaz('dolapSeciliAd', s ? s.ad : '');
  yaz('dolapSeciliTur', s ? (DOLAP_TUR[s.tur] || s.alt || '') : '');
  if (s && s.dolapKart && dolapAcik()) s.dolapKart.scrollIntoView({ block: 'nearest' });
}
$('dolapBtn').addEventListener('click', () => (dolapAcik() ? dolapKapat() : dolapAc('skin')));
$('dolapKapat').addEventListener('click', dolapKapat);
document.querySelectorAll('#dolap [data-dsekme]').forEach((b) => b.addEventListener('click', () => dolapSekme(b.dataset.dsekme)));

/* ---------- Pelerinler ---------- */
async function pelerinleriCiz() {
  const k = $('pelerinler');
  k.textContent = '';
  k.append(el('small', 'bos-yazi', 'Yükleniyor…'));
  const r = await api.pelerinListe();
  k.textContent = '';
  if (!r.ok) { k.append(el('small', 'bos-yazi', r.hata || 'Pelerinler alınamadı.')); return; }
  const liste = Array.isArray(r.veri) ? r.veri : [];
  const herhangiAktif = liste.some((p) => p.aktif);
  const oge = (ad, doku, aktif, id) => {
    const b = el('button', 'pelerin' + (aktif ? ' aktif' : ''));
    const res = el('span', 'pelerin-resim' + (doku ? '' : ' yok'));
    if (doku) res.style.backgroundImage = `url("${doku}")`;
    b.append(res, el('span', '', ad));
    b.title = aktif ? `${ad} (takılı)` : `${ad} tak`;
    b.addEventListener('click', async () => {
      if (aktif) return;
      k.querySelectorAll('.pelerin').forEach((x) => { x.disabled = true; });
      const s = await api.pelerinTak(id);
      if (s.ok) bildirim(id ? `${ad} pelerini takıldı.` : 'Pelerin çıkarıldı.'); else bildirim(s.hata, true);
      pelerinleriCiz();
      if (s.ok) { aktifPelerin = doku || null; const secili = skinSecili; vitrinKur(); skinSec(secili); }
    });
    k.append(b);
  };
  oge('Pelerinsiz', null, !herhangiAktif, '');
  liste.forEach((p) => oge(p.ad || 'Pelerin', p.doku, p.aktif, p.id));
  if (!liste.length) k.append(el('small', 'bos-yazi', 'Hesabında pelerin yok. Pelerinler Minecraft etkinliklerinden ve Minecraft Store\'dan kazanılıyor.'));
}
async function skinEkleSonuc(r) {
  if (r.ok) {
    $('skinIsim').value = '';
    if (dolapAcik()) dolapSekme('skin');
    await skinleriYukle('son');
    // Giriş yapılmışsa eklenen skin hemen Minecraft hesabına takılır
    const yeni = skinler[skinSecili];
    if (girisli && yeni && yeni.tur === 'ekli' && !$('giyBtn').disabled) $('giyBtn').click();
    else bildirim('Skin dolaba asıldı. Hesabına takmak için giriş yapıp "Giy"e bas.');
  } else if (r.hata) bildirim(r.hata, true);
}
$('skinIsimEkle').addEventListener('click', async () => {
  const isim = $('skinIsim').value.trim();
  if (!isim) return;
  $('skinIsimEkle').disabled = true;
  skinEkleSonuc(await api.skinIsimEkle(isim));
  $('skinIsimEkle').disabled = false;
});
$('skinYenileBtn').addEventListener('click', async () => {
  const b = $('skinYenileBtn');
  b.disabled = true; b.textContent = 'Microsoft\'tan alınıyor…';
  try {
    const r = await api.skinYenile();
    await skinleriYukle('benim');
    api.hesapDurumu().then(hesabiGoster).catch(() => {});
    if (dolapAcik()) dolapSekme('skin');
    bildirim(r.ok ? r.mesaj : r.hata, !r.ok);
  } finally {
    b.disabled = false; b.textContent = 'Hesabımdaki skini çek';
  }
});
$('skinGeriGetir').addEventListener('click', async () => {
  await api.skinGizlenenleriGeri();
  await skinleriYukle();
  if (dolapAcik()) dolapSekme('skin');
  ayarlar = await api.ayarlariGetir();
  bildirim('Kaldırılan skinler dolaba geri asıldı.');
});
$('skinIsim').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('skinIsimEkle').click(); });
$('skinDosyaKlasik').addEventListener('click', async () => skinEkleSonuc(await api.skinDosyaEkle(false)));
$('skinDosyaInce').addEventListener('click', async () => skinEkleSonuc(await api.skinDosyaEkle(true)));

/* =========================================================
   SÜRÜMLER
   ========================================================= */
function surumBilgi(id) {
  return surumVeri.liste.find((v) => v.id === id) || { id, tur: 'release', yuklu: false };
}

async function surumleriYukle() {
  surumVeri = await api.surumListesi();
  yaz('yukluSayi', surumVeri.liste.filter((v) => v.yuklu).length);
  if ($('sayfa-surumler').classList.contains('aktif')) surumListesiCiz();
  oynaGuncelle();
}

function filtreUygun(v) {
  if (filtre === 'release') return v.tur === 'release';
  if (filtre === 'snapshot') return v.tur === 'snapshot';
  if (filtre === 'eski') return v.tur === 'old_beta' || v.tur === 'old_alpha';
  if (filtre === 'yuklu') return v.yuklu;
  return true;
}

function surumSatiri(v, sira) {
  const secili = v.id === ayarlar.mcSurum;
  const satir = el('div', 'sr' + (secili ? ' secili' : ''));
  satir.dataset.id = v.id;
  satir.style.setProperty('--sira', Math.min(sira, 25));
  const bilgi = el('div', 'sr-bilgi');
  bilgi.append(el('b', '', v.id), el('small', '', `${TUR_ADI[v.tur] || v.tur} · ${tarihYaz(v.tarih)}`));
  const durum = el('div', 'sr-durum');
  const dugmeler = el('div', 'sr-dugmeler');
  const sec = el('button', 'sr-sec' + (secili ? ' secili' : ''), secili ? 'Seçili ✓' : 'Seç');
  sec.addEventListener('click', () => surumSec(v.id));
  dugmeler.append(sec);
  const buYukleniyor = is && is.surum === v.id;
  if (buYukleniyor) durum.textContent = `%${is.yuzde || 0} yükleniyor`;
  else if (v.yuklu) durum.append(el('span', 'rozet-yuklu', '✓ Yüklü'));
  if (v.yuklu) {
    const sil = el('button', 'sr-sil', 'Sil');
    sil.disabled = !!is;
    sil.addEventListener('click', () => surumSil(v.id, sil));
    dugmeler.append(sil);
  } else {
    const yukle = el('button', 'sr-yukle', buYukleniyor ? '…' : 'Yükle');
    yukle.disabled = !!is;
    yukle.addEventListener('click', () => surumYukle(v.id));
    dugmeler.append(yukle);
  }
  const cubuk = el('div', 'sr-ilerleme');
  if (buYukleniyor) cubuk.style.width = (is.yuzde || 0) + '%';
  satir.append(el('span', 'surum-ikon tur-' + v.tur), bilgi, durum, dugmeler, cubuk);
  return satir;
}

function surumListesiCiz() {
  const ara = $('surumAra').value.trim().toLowerCase();
  const liste = surumVeri.liste.filter((v) => filtreUygun(v) && (!ara || v.id.toLowerCase().includes(ara)));
  const kap = $('surumListesi');
  kap.innerHTML = '';
  if (!liste.length) {
    kap.append(el('div', 'bos', !surumVeri.liste.length
      ? 'Sürüm listesi alınamadı. İnternet bağlantını kontrol edip tekrar dene.'
      : filtre === 'yuklu' ? 'Henüz yüklü sürüm yok. Bir sürüm seçip OYNA\'ya bas ya da Yükle\'ye tıkla.' : 'Aramana uyan sürüm yok.'));
  }
  liste.slice(0, gosterilen).forEach((v, i) => kap.append(surumSatiri(v, i)));
  $('dahaBtn').hidden = liste.length <= gosterilen;
}

document.querySelectorAll('#filtreler .filtre').forEach((b) =>
  b.addEventListener('click', () => {
    filtre = b.dataset.filtre;
    gosterilen = 80;
    document.querySelectorAll('#filtreler .filtre').forEach((x) => x.classList.toggle('aktif', x === b));
    surumListesiCiz();
  })
);
$('surumAra').addEventListener('input', () => { gosterilen = 80; surumListesiCiz(); });
$('dahaBtn').addEventListener('click', () => { gosterilen += 120; surumListesiCiz(); });

async function surumSec(id) {
  ayarlar = await api.ayarlariKaydet({ mcSurum: id });
  surumListesiCiz();
  sunuculariCiz();
  acilirKapat();
  modProfiliYaz();
  if ($('sayfa-modlar').classList.contains('aktif')) modSayfasiAc();
  const v = surumBilgi(id);
  bildirim(v.yuklu ? `${id} seçildi. OYNA'ya basınca açılır.` : `${id} seçildi. OYNA'ya basınca önce yüklenir.`);
}

async function yukleyiciSec(y) {
  ayarlar = await api.ayarlariKaydet({ yukleyici: y });
  $('yukleyiciSec').value = y;
  sunuculariCiz();
  modProfiliYaz();
  acilirKapat();
  if ($('sayfa-modlar').classList.contains('aktif')) modSayfasiAc();
  bildirim(y === 'vanilla' ? 'Oyun modsuz açılacak.' : `Oyun ${YUK_AD[y]} ile açılacak. Modlar sayfasından mod kurabilirsin.`);
}

async function surumYukle(id) {
  if (is) return;
  is = { tur: 'yukle', surum: id, yuzde: 0, metin: `${id} hazırlanıyor…` };
  oynaGuncelle();
  surumListesiCiz();
  const r = await api.surumYukle(id);
  is = null;
  if (r.ok) bildirim(`${id} yüklendi ✓`);
  else bildirim(r.hata || 'Yüklenemedi.', true);
  await surumleriYukle();
  oynaGuncelle();
}

async function surumSil(id, btn) {
  if (!btn.classList.contains('emin')) {
    btn.classList.add('emin');
    btn.textContent = 'Emin misin?';
    setTimeout(() => { btn.classList.remove('emin'); btn.textContent = 'Sil'; }, 3000);
    return;
  }
  const r = await api.surumSil(id);
  if (r.ok) bildirim(`${id} silindi. Dünyaların silinmedi.`);
  else bildirim(r.hata, true);
  await surumleriYukle();
}

/* ---------- Sürüm açılır menüsü ---------- */
function acilirOge(v) {
  const b = el('button', 'acilir-oge' + (v.id === ayarlar.mcSurum ? ' secili' : ''));
  b.append(el('span', 'surum-ikon tur-' + v.tur), el('b', '', v.id), el('small', v.yuklu ? 'yuklu' : '', v.yuklu ? 'Yüklü' : TUR_ADI[v.tur]));
  b.addEventListener('click', () => surumSec(v.id));
  return b;
}
function acilirAc() {
  const yukluKap = $('acilirYuklu');
  yukluKap.innerHTML = '';
  const yuklu = surumVeri.liste.filter((v) => v.yuklu);
  if (!yuklu.length) yukluKap.append(el('div', 'acilir-bos', 'Henüz yüklü sürüm yok'));
  yuklu.forEach((v) => yukluKap.append(acilirOge(v)));
  const yeniKap = $('acilirYeni');
  yeniKap.innerHTML = '';
  const { release, snapshot } = surumVeri.enSon || {};
  [release, snapshot].filter(Boolean).forEach((id) => yeniKap.append(acilirOge(surumBilgi(id))));
  if (!yeniKap.children.length) yeniKap.append(el('div', 'acilir-bos', 'Liste alınamadı'));
  const yk = $('acilirYukleyici');
  yk.innerHTML = '';
  for (const [id, ad] of Object.entries(YUK_AD)) {
    const b = el('button', id === ayarlar.yukleyici ? 'aktif' : '', ad);
    b.addEventListener('click', () => yukleyiciSec(id));
    yk.append(b);
  }
  $('surumAcilir').hidden = false;
}
function acilirKapat() { $('surumAcilir').hidden = true; }
function acilirToggle() { if ($('surumAcilir').hidden) acilirAc(); else acilirKapat(); }
$('surumAcilir').addEventListener('click', (e) => e.stopPropagation());
document.addEventListener('click', acilirKapat);
$('tumSurumlerBtn').addEventListener('click', () => { acilirKapat(); sayfaAc('surumler'); });

/* =========================================================
   OYNA
   ========================================================= */
function oynaGuncelle() {
  const mesgul = !!is || oyunDurumu === 'acik';
  $('surumSatir').hidden = profilAktif();
  document.querySelectorAll('.oyuncu button').forEach((b) => { b.disabled = mesgul; });
  const { btn, dolgu, yazi, alt } = oynaRef;
  btn.classList.remove('yukleniyor', 'acik', 'giris');
  const v = surumBilgi(ayarlar.mcSurum);
  const s = seciliSunucu();
  alt.classList.remove('hata');

  if (is) {
    const y = is.yuzde || 0;
    btn.disabled = true;
    btn.classList.add('yukleniyor');
    dolgu.style.width = y + '%';
    yazi.textContent = is.tur === 'oyna' && y >= 100 ? 'BAŞLATILIYOR…' : `YÜKLENİYOR %${y}`;
    alt.textContent = is.metin || '';
  } else if (oyunDurumu === 'acik') {
    btn.disabled = true;
    btn.classList.add('acik');
    dolgu.style.width = '0';
    yazi.textContent = 'OYUN AÇIK';
    alt.textContent = acikOyunSayisi > 1 ? `${acikOyunSayisi} oyun açık · ${acikHesaplar.join(', ')}` : `${v.id} oynanıyor · İyi oyunlar!`;
  } else if (!girisli) {
    const kaydedilenAd = localStorage.getItem('kcz_cevrimdisi_ad') || '';
    btn.disabled = false;
    dolgu.style.width = '0';
    if (kaydedilenAd) {
      yazi.textContent = 'OYNA';
      alt.textContent = 'Çevrimdışı · ' + kaydedilenAd;
    } else {
      btn.classList.add('giris');
      yazi.textContent = 'GİRİŞ YAP';
      alt.textContent = 'Ad gir veya Microsoft ile giriş yap';
    }
  } else {
    btn.disabled = false;
    dolgu.style.width = '0';
    yazi.textContent = 'OYNA';
    const sp = s && ayarlar.sunucuProfilleri && ayarlar.sunucuProfilleri[s.adres];
    if (profilAktif()) {
      const p = seciliProfil();
      const pv = surumBilgi(p.surum);
      alt.textContent = `${p.ad} · ${profilAltYazi(p)}${pv.yuklu ? '' : ' · önce sürüm iner'}`;
    } else if (sp) {
      const n = sunucuModlari[s.adres] || 0;
      alt.textContent = `${s.ad} · ${sp.surum} ${YUK_AD[sp.yukleyici]} · ${n} modla bağlanır`;
    } else {
      alt.textContent = (s ? `${s.ad} sunucusuna bağlanır` : 'Oyun ana menüde açılır') + (v.yuklu ? '' : ' · önce sürüm iner');
    }
  }
  if (sonHata && !is && oyunDurumu !== 'acik') { alt.textContent = sonHata; alt.classList.add('hata'); }
  uygunSurumGoster();
  ekOyunGuncelle();
}
let sonHata = '';

/* ---------- "+ Bir oyun daha aç": oyun açıkken aynı profilden başka (ya da aynı) hesapla ikinci oyun ---------- */
function ekOyunGuncelle() {
  const b = $('ekOyunBtn');
  // Açılış haber vermeden takılırsa (2 dk) düğme yine kullanılabilsin
  if (ekOyunAciliyor && Date.now() - ekOyunZaman > 120000) ekOyunAciliyor = '';
  const goster = oyunDurumu === 'acik' && girisli;
  b.hidden = !goster;
  if (!goster) $('ekOyunMenu').hidden = true;
  b.disabled = !!ekOyunAciliyor;
  $('ekOyunYazi').textContent = ekOyunAciliyor ? `${ekOyunAciliyor} açılıyor…` : 'Bir oyun daha aç';
}
async function ekOyunMenusuCiz() {
  const d = await api.hesapListesi();
  const k = $('ekOyunListe');
  k.textContent = '';
  (d.liste || []).forEach((h) => {
    const oyunda = acikHesaplar.includes(h.ad);
    const s = el('button', 'hesap-satir' + (oyunda ? ' oyunda' : ''));
    const img = el('img', 'avatar');
    kafaKoy(img, h.cevrimdisi ? h.ad : h.uuid);
    img.alt = '';
    s.append(img, el('b', '', h.ad), el('small', '', oyunda ? 'Oyunda' : h.cevrimdisi ? 'İsimle' : 'Microsoft'));
    s.addEventListener('click', () => ekOyunAc(h));
    k.append(s);
  });
  if (!(d.liste || []).length) k.append(el('small', 'ek-oyun-not', 'Kayıtlı hesap yok. Hesap menüsünden ekle.'));
}
async function ekOyunAc(h) {
  if (ekOyunAciliyor) return;
  $('ekOyunMenu').hidden = true;
  ekOyunAciliyor = h.ad;
  ekOyunZaman = Date.now();
  ekOyunGuncelle();
  const r = await api.ekOyunAc(h.uuid);
  if (!r || !r.ok) {
    ekOyunAciliyor = '';
    bildirim((r && r.hata) || 'Oyun açılamadı.', true);
  }
  // Başladıysa: oyunun ilk satırı gelince "acik" olayı düğmeyi normale döndürür
  ekOyunGuncelle();
}
$('ekOyunBtn').addEventListener('click', (e) => {
  e.stopPropagation();
  const m = $('ekOyunMenu');
  m.hidden = !m.hidden;
  if (!m.hidden) ekOyunMenusuCiz();
});
$('ekOyunMenu').addEventListener('click', (e) => e.stopPropagation());
document.addEventListener('click', () => { $('ekOyunMenu').hidden = true; });

// hedefAdres boşsa oyun ana menüye açılır, doluysa direkt o sunucuya girer
async function oyunuAc(hedefAdres, hedefAd, surum, profilId, modsuz) {
  if (!girisli) { perdeyiAc(); return; }
  if (is || oyunDurumu === 'acik') return;
  sonHata = '';
  const id = surum || ayarlar.mcSurum;
  is = { tur: 'oyna', surum: id, yuzde: 0, metin: modsuz ? 'Modsuz deneme: oyun hiçbir mod olmadan açılacak' : hedefAdres ? (dunyaMi(hedefAdres) ? (hedefAd ? `${hedefAd} adlı arkadaşının dünyasına bağlanılacak` : 'Arkadaşının dünyasına bağlanılacak') : `${hedefAd} sunucusuna bağlanılacak`) : profilId ? `${hedefAd} profili hazırlanıyor…` : 'Hazırlanıyor…' };
  oynaRef.btn.classList.remove('patla');
  void oynaRef.btn.offsetWidth;
  oynaRef.btn.classList.add('patla');
  oynaGuncelle();
  if ($('sayfa-surumler').classList.contains('aktif')) surumListesiCiz();

  const s = await api.oyunuBaslat(hedefAdres || null, surum || null, profilId || null, !!modsuz);
  if (!s.ok) {
    is = null;
    sonHata = s.hata || 'Oyun başlatılamadı.';
    bildirim(sonHata, true);
  } else if (is && oyunDurumu !== 'acik') {
    is.yuzde = 100;
    is.metin = 'Oyun açılıyor…';
  }
  oynaGuncelle();
  surumleriYukle();
}

api.ilerlemeDinle((v) => {
  if (!is) return;
  is.yuzde = typeof v.yuzde === 'number' ? v.yuzde : is.yuzde;
  is.metin = v.metin || is.metin;
  oynaGuncelle();
  const satir = document.querySelector(`.sr[data-id="${CSS.escape(v.surum || '')}"]`);
  if (satir) {
    satir.querySelector('.sr-ilerleme').style.width = is.yuzde + '%';
    satir.querySelector('.sr-durum').textContent = `%${is.yuzde} yükleniyor`;
  }
});

api.durumDinle((d) => {
  if (typeof d.adet === 'number') acikOyunSayisi = d.adet;
  if (Array.isArray(d.hesaplar)) acikHesaplar = d.hesaplar;
  if (d.tur === 'acik' && d.ek) {
    // İkinci oyun açıldı (ilk oyun hâlâ açık)
    ekOyunAciliyor = '';
    bildirim(`${d.hesap} ile bir oyun daha açıldı.`);
  } else if (d.tur === 'kapandi' && d.kalan > 0) {
    // Oyunlardan biri kapandı, en az biri hâlâ açık: launcher "oyun açık" durumunda kalır
    if (d.ek && ekOyunAciliyor === d.hesap) ekOyunAciliyor = '';
    if (d.cokme) cokmeGoster(d.cokme);
    else bildirim(`${d.hesap} oyunu kapandı · ${d.kalan} oyun açık.`);
  } else if (d.tur === 'acik') {
    is = null;
    oyunDurumu = 'acik';
    document.body.classList.add('oyun-acik');
    if (!d.sessiz) bildirim(`${d.surum} açıldı. İyi oyunlar!`);
  } else if (d.tur === 'kapandi') {
    is = null;
    oyunDurumu = 'bosta';
    ekOyunAciliyor = '';
    document.body.classList.remove('oyun-acik');
    api.ayarlariGetir().then((a) => { ayarlar = a; oyunAyarlariniDoldur(); }).catch(() => {});
    if (d.javaGeriAlindi) {
      // Yeni Java ayarları bu bilgisayarda açılmadı: launcher kapattı, eski ayarlarla tekrar açılıyor
      bildirim('Java hızlandırmaları bu bilgisayarda çalışmadı ve kapatıldı. Oyun eski ayarlarla tekrar açılıyor…');
      setTimeout(() => sonAcilisiTekrarla(false), 900);
    } else {
      if (d.kod && d.kod !== 0) sonHata = 'Oyun bir hatayla kapandı. Ayrıntılar: Ayarlar > Oyun kaydı.';
      if (d.modHatasi) modHatasiGoster(d.modHatasi);
      else if (d.cokme) cokmeGoster(d.cokme);
      else if (d.performans) setTimeout(() => ozetGoster(d.performans, d.oncekiPerformans, d.sistem, d.otomatik), 600);
      else if (d.otomatik) bildirim(`${dilT('Otomatik ayar')}: ${degisimYazisi(d.otomatik)}`);
    }
    gecmisCiz();
    sunuculariYukle();
    haftayiCiz();
  }
  oynaGuncelle();
});

/* =========================================================
   OYUN SONU PERFORMANS ÖZETİ: KCZ Client'ın ölçümü + bilgisayara göre öneriler
   ========================================================= */
function akicilikPuani(p) {
  // En kötü %1 karelerin ortalamaya oranı ve dakikadaki takılma sayısı
  const oran = p.fps > 0 ? Math.min(1, (p.fps1 || 0) / p.fps) : 0;
  const dakika = Math.max(1, (p.sure || 60) / 60);
  const takilmaDk = (p.takilma || 0) / dakika;
  return Math.max(0, Math.min(100, Math.round(oran * 110 - takilmaDk * 6 - (p.cokBuyukTakilma || 0) * 2)));
}
function sureYazisi(sn) {
  const dk = Math.round(sn / 60);
  return dk < 60 ? `${dk} dk` : `${Math.floor(dk / 60)} sa ${dk % 60} dk`;
}
function oneriler(p, s) {
  const l = [];
  // Otomatik ayar açıksa görüş, simülasyon, RAM ve Düşük sistem önerilerini o yapıyor
  const oto = ayarlar.otomatikAyar !== false;
  const a = p.ayar || {}, i = ayarlar.istemci || {};
  const hz = a.ekranHz || 60;
  const sebep = p.sebep || {};
  const dakika = Math.max(1, (p.sure || 60) / 60);
  const takilmaDk = (p.takilma || 0) / dakika;
  if (!oto && p.fps < 30 && !i.dusukSistem) {
    l.push({ baslik: 'Düşük sistem modunu aç', aciklama: 'FPS düşük: parçacık, uzak yaratık ve animasyonlar kısılır.', uygula: () => istemciKaydet({ dusukSistem: true, gucluSistem: false }) });
  }
  if (oto) { /* otomatik ayar halleder */ } else if (p.fps < 50 && (a.gorus || 0) > 10) {
    const yeni = Math.max(8, a.gorus - 4);
    l.push({ baslik: `Görüş mesafesini ${yeni} yap`, aciklama: `Şu an ${a.gorus}. Görüş, FPS'i en çok etkileyen ayar.`, uygula: () => api.oyunSecenegiYaz('renderDistance', yeni) });
  } else if ((sebep.yukleme || 0) >= 5 && (a.gorus || 0) > 8) {
    const yeni = Math.max(8, a.gorus - 2);
    l.push({ baslik: `Görüş mesafesini ${yeni} yap`, aciklama: 'Hızlı giderken yeni bölge yüklenirken takılıyor.', uygula: () => api.oyunSecenegiYaz('renderDistance', yeni) });
  }
  if (!oto && a.tekOyunculu && (a.simulasyon || 0) > 8 && p.fps < 60) {
    l.push({ baslik: 'Simülasyon mesafesini 6 yap', aciklama: 'Tek oyunculuda işlemciyi en çok yoran ayarlardan biri.', uygula: () => api.oyunSecenegiYaz('simulationDistance', 6) });
  }
  const bellekSikinti = (sebep.gc || 0) >= 3 || ((p.bellek || {}).enCokYuzde || 0) >= 92;
  if (bellekSikinti && !oto) {
    const sistemRam = (s && s.ram) || 8;
    const yeni = Math.min(ayarlar.ram + 2, Math.max(4, Math.floor(sistemRam / 2)));
    if (yeni > ayarlar.ram) {
      l.push({ baslik: `Oyuna ${yeni} GB bellek ver`, aciklama: 'Takılmaların bir kısmı belleğin dolmasından (bellek temizliği).', uygula: async () => { ayarlar = await api.ayarlariKaydet({ ram: yeni }); oyunAyarlariniDoldur(); } });
    } else if (!ayarlar.javaYeni) {
      l.push({ baslik: 'Java hızlandırmalarını aç', aciklama: 'Bellek temizliği takılmalarını azaltır.', uygula: async () => { ayarlar = await api.ayarlariKaydet({ javaYeni: true }); oyunAyarlariniDoldur(); } });
    }
  }
  if (a.vsync && p.fps < hz * 0.9) {
    l.push({ baslik: 'VSync\'i kapat', aciklama: 'FPS ekranın Hz\'inin altında kalınca VSync takılma yapar.', uygula: () => api.oyunSecenegiYaz('enableVsync', 'false') });
  }
  if ((i.akilliFps || 'kapali') === 'kapali' && p.fps > hz * 1.6 && !a.vsync) {
    l.push({ baslik: 'Akıllı FPS sınırını aç', aciklama: `FPS ekranının gösterebileceğinden (${hz} Hz) çok fazla: sınırlamak daha akıcı ve daha az ısınır.`, uygula: () => istemciKaydet({ akilliFps: 'hz' }) });
  }
  if (s && (s.tur === 'hibrit' || s.tur === 'x3d') && !ayarlar.gucluCekirdek && takilmaDk > 1) {
    l.push({ baslik: 'Güçlü çekirdekleri kullan', aciklama: 'İşlemcinde güçlü çekirdekler var: takılmaları azaltır.', uygula: async () => { ayarlar = await api.ayarlariKaydet({ gucluCekirdek: true }); oyunAyarlariniDoldur(); } });
  }
  if (!l.length && takilmaDk > 3) {
    const sira = ['yuksek', 'orta', 'dusuk', 'cokdusuk'];
    const simdi = sira.indexOf(ayarlar.performansSeviye || 'yuksek');
    if (simdi >= 0 && simdi < sira.length - 1) {
      const yeni = sira[simdi + 1];
      l.push({ baslik: `Hazır ayarı "${SEVIYE_AD[yeni]}" yap`, aciklama: 'Sık takılıyor: bir kademe hafif ayar daha akıcı olur.', uygula: () => seviyeUygula(yeni) });
    }
  }
  return l.slice(0, 3);
}
function ozetGoster(p, once, s, otomatik) {
  if (!p || (p.sure || 0) < 60) return;
  const ok = $('ozetOtomatik');
  ok.replaceChildren();
  ok.hidden = !otomatik;
  if (otomatik) {
    const y = el('div', 'ozet-oneri-yazi');
    y.append(el('b', '', `${dilT('Otomatik ayarlandı')}: ${degisimYazisi(otomatik)}`),
      el('small', '', dilT(otomatik.sebep === 'rahat' ? 'Son oyunların çok rahat geçti, görüş biraz açıldı.' : otomatik.sebep === 'bellek' ? 'Takılmalar bellek yetmemesinden.' : 'FPS düşüktü ya da sık takıldı.')));
    const b = el('button', 'ikincil kucuk', 'Geri al');
    b.addEventListener('click', async () => {
      b.disabled = true;
      const r = await api.otomatikGeriAl(otomatik.tur, otomatik.eski).catch(() => null);
      if (r && r.ok) {
        b.textContent = 'Geri alındı ✓';
        ayarlar = await api.ayarlariGetir();
        oyunAyarlariniDoldur();
        gecmisCiz();
      } else { b.disabled = false; bildirim('Geri alınamadı.', true); }
    });
    ok.append(y, b);
  }
  yaz('ozetAlt', `${sureYazisi(p.sure)} oyun${p.ayar && p.ayar.gorus ? ` · görüş ${p.ayar.gorus}` : ''}`);
  yaz('ozetFps', Math.round(p.fps));
  yaz('ozetFps1', Math.round(p.fps1));
  yaz('ozetTakilma', p.takilma || 0);
  yaz('ozetEnUzun', p.enUzunMs ? `${p.enUzunMs} ms` : '—');
  const fark = $('ozetFark');
  fark.textContent = '';
  fark.className = '';
  if (once && once.fps > 0) {
    const yuzde = Math.round(((p.fps - once.fps) / once.fps) * 100);
    if (Math.abs(yuzde) >= 3) {
      fark.textContent = `${yuzde > 0 ? '+' : ''}%${yuzde} geçen sefere göre`;
      fark.className = yuzde > 0 ? 'iyi' : 'kotu';
    }
  }
  const puan = akicilikPuani(p);
  const cubuk = $('ozetCubuk');
  cubuk.style.width = puan + '%';
  cubuk.dataset.seviye = puan >= 80 ? 'cok-iyi' : puan >= 60 ? 'iyi' : puan >= 40 ? 'orta' : 'kotu';
  yaz('ozetNot', puan >= 80 ? 'Çok akıcı' : puan >= 60 ? 'İyi' : puan >= 40 ? 'Orta' : 'Takılıyor');
  const sebep = p.sebep || {};
  const parcalar = [];
  if (sebep.gc) parcalar.push(dilT(`${sebep.gc} tanesi bellek temizliğinden`));
  if (sebep.yukleme) parcalar.push(dilT(`${sebep.yukleme} tanesi hızlı giderken yeni bölge yüklenirken`));
  yaz('ozetSebep', p.takilma ? `${p.takilma} takılma${parcalar.length ? ': ' + parcalar.join(', ') : ''}.` : 'Hiç takılma olmadı.');
  const k = $('ozetOneriler');
  k.replaceChildren();
  const l = oneriler(p, s);
  if (!l.length) {
    k.append(el('div', 'ozet-tamam', 'Her şey yolunda: bilgisayarın bu ayarlarla rahat çalışıyor ✓'));
  } else {
    k.append(el('div', 'ozet-oneri-baslik', 'Öneriler'));
    for (const o of l) {
      const satir = el('div', 'ozet-oneri');
      const y = el('div', 'ozet-oneri-yazi');
      y.append(el('b', '', o.baslik), el('small', '', o.aciklama));
      const b = el('button', 'ikincil kucuk', 'Uygula');
      b.addEventListener('click', async () => {
        b.disabled = true;
        try { await o.uygula(); b.textContent = 'Uygulandı ✓'; b.classList.add('uygulandi'); } catch { b.disabled = false; bildirim('Uygulanamadı.', true); }
      });
      satir.append(y, b);
      k.append(satir);
    }
  }
  $('ozetPerde').hidden = false;
}
$('ozetTamam').addEventListener('click', () => { $('ozetPerde').hidden = true; });

/* =========================================================
   PERFORMANS GEÇMİŞİ: son 30 oyunun FPS'i (ortalama ve en kötü %1) + ayar değişikliklerinin etkisi
   ========================================================= */
const AYAR_ADI = {
  gorus: 'Görüş', simulasyon: 'Simülasyon', ram: 'RAM', dusukSistem: 'Düşük sistem', akilliFps: 'Akıllı FPS',
  javaYeni: 'Java hızlandırmaları', gucluCekirdek: 'Güçlü çekirdekler', vsync: 'VSync', fpsSiniri: 'FPS sınırı',
};
const DEGISIM_TUR = { gorus: 'gorus', sim: 'simulasyon', ram: 'ram', dusukSistem: 'dusukSistem' };
function ayarDegeri(k, v) {
  if (v === true) return dilT('açık');
  if (v === false) return dilT('kapalı');
  if (k === 'ram') return `${v} GB`;
  if (k === 'fpsSiniri') return v >= 260 ? dilT('Sınırsız') : String(v);
  if (k === 'akilliFps') return dilT(v === 'hz' ? 'Ekranın Hz\'i' : v === 'pil' ? 'Pil tasarrufu' : 'Kapalı');
  return String(v);
}
/** {tur, eski, yeni} → "Görüş 16 → 14" */
function degisimYazisi(o) {
  const k = DEGISIM_TUR[o.tur] || o.tur;
  return `${dilT(AYAR_ADI[k] || k)} ${ayarDegeri(k, o.eski)} → ${ayarDegeri(k, o.yeni)}`;
}
function ayarFarki(a, b) {
  const f = [];
  for (const k of Object.keys(AYAR_ADI)) {
    const x = (a || {})[k], y = (b || {})[k];
    if (x == null || y == null || x === y) continue;
    f.push(`${dilT(AYAR_ADI[k])} ${ayarDegeri(k, x)} → ${ayarDegeri(k, y)}`);
  }
  return f;
}
const ayniAyar = (a, b) => ayarFarki(a, b).length === 0;
const ortalama = (l, k) => l.reduce((t, x) => t + (x[k] || 0), 0) / l.length;
/** Her ayar değişikliği için önceki ve sonraki (en çok 3) oyunun ortalaması */
function etkiler(liste) {
  const sonuc = [];
  for (let i = 1; i < liste.length; i++) {
    const fark = ayarFarki(liste[i - 1].ayar, liste[i].ayar);
    if (!fark.length) continue;
    const once = [], sonra = [];
    for (let j = i - 1; j >= 0 && once.length < 3 && ayniAyar(liste[j].ayar, liste[i - 1].ayar); j--) once.push(liste[j]);
    for (let j = i; j < liste.length && sonra.length < 3 && ayniAyar(liste[j].ayar, liste[i].ayar); j++) sonra.push(liste[j]);
    const fo = ortalama(once, 'fps'), fs = ortalama(sonra, 'fps');
    const yo = ortalama(once, 'fps1'), ys = ortalama(sonra, 'fps1');
    const sunucular = new Set([...once, ...sonra].map((x) => x.sunucu || ''));
    sonuc.push({
      no: i, fark, otomatik: !!liste[i - 1].otomatik, once: once.length, sonra: sonra.length,
      fps: [fo, fs], fps1: [yo, ys], yuzde: fo > 0 ? Math.round(((fs - fo) / fo) * 100) : 0, karisik: sunucular.size > 1,
    });
  }
  return sonuc;
}
let gecmisVeri = [];
let gecmisTablo = false;
$('gecmisTabloBtn').addEventListener('click', () => { gecmisTablo = !gecmisTablo; gecmisCizIc(); });
async function gecmisCiz() {
  try { gecmisVeri = await api.performansGecmisi(); } catch { gecmisVeri = []; }
  if (!Array.isArray(gecmisVeri)) gecmisVeri = [];
  gecmisCizIc();
}
function gecmisCizIc() {
  const k = $('gecmisGovde');
  k.replaceChildren();
  const l = gecmisVeri.filter((x) => x && x.fps > 0);
  $('gecmisTabloBtn').hidden = l.length < 2;
  $('gecmisTabloBtn').textContent = dilT(gecmisTablo ? 'Grafik' : 'Tablo');
  if (l.length < 2) {
    k.append(el('div', 'gecmis-bos', l.length ? 'Bir oyun daha oyna, burada FPS grafiğin çıkacak.' : 'Birkaç oyun oynayınca burada FPS grafiğin ve ayar değişikliklerinin etkisi görünür.'));
    return;
  }
  const etki = etkiler(l);
  if (gecmisTablo) k.append(gecmisTablosu(l));
  else k.append(gecmisGrafigi(l, etki));
  // Değişikliklerin etkisi (en yeniler üstte)
  if (etki.length) {
    const kutu = el('div', 'gecmis-etkiler');
    kutu.append(el('div', 'ozet-oneri-baslik', 'Ayar değişikliklerinin etkisi'));
    for (const e of etki.slice(-5).reverse()) {
      const s = el('div', 'gecmis-etki');
      const sol = el('div', 'gecmis-etki-yazi');
      const ust = el('b', '');
      ust.append(el('span', 'gecmis-no', String(e.no)), document.createTextNode(e.fark.join(', ')));
      if (e.otomatik) ust.append(el('span', 'gecmis-oto', 'Otomatik'));
      const alt = `${dilT('Ortalama')} ${Math.round(e.fps[0])} → ${Math.round(e.fps[1])} FPS · ${dilT('en kötü %1')} ${Math.round(e.fps1[0])} → ${Math.round(e.fps1[1])}`
        + ` · ${e.once}+${e.sonra} ${dilT('oyun')}${e.karisik ? ' · ' + dilT('farklı sunucular') : ''}`;
      sol.append(ust, el('small', '', alt));
      const iyi = e.yuzde >= 0;
      const rozet = el('span', 'gecmis-yuzde ' + (Math.abs(e.yuzde) < 5 ? 'notr' : iyi ? 'iyi' : 'kotu'),
        `${Math.abs(e.yuzde) < 5 ? '≈' : iyi ? '▲' : '▼'} ${iyi && e.yuzde > 0 ? '+' : ''}${e.yuzde}%`);
      s.append(sol, rozet);
      kutu.append(s);
    }
    k.append(kutu);
  }
}
function gecmisTablosu(l) {
  const t = el('table', 'gecmis-tablo');
  const bas = el('tr', '');
  for (const h of ['Tarih', 'Süre', 'Ort. FPS', 'En kötü %1', 'Takılma', 'Görüş']) bas.append(el('th', '', h));
  t.append(bas);
  for (const x of [...l].reverse()) {
    const r = el('tr', '');
    const tarih = x.bitis ? new Date(x.bitis).toLocaleString(DIL.aktif === 'tr' ? 'tr-TR' : DIL.aktif, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '—';
    for (const v of [tarih, sureYazisi(x.sure || 0), Math.round(x.fps), Math.round(x.fps1 || 0), x.takilma ?? '—', (x.ayar || {}).gorus ?? '—']) r.append(el('td', '', String(v)));
    t.append(r);
  }
  return t;
}
function gecmisGrafigi(l, etki) {
  const NS = 'http://www.w3.org/2000/svg';
  const W = 560, H = 190, SOL = 34, SAG = 62, UST = 16, ALT = 22;
  const kap = el('div', 'gecmis-grafik');
  // Gösterge: iki seri (renk + çizgi deseni)
  const gosterge = el('div', 'gecmis-gosterge');
  const g1 = el('span', 'gg ort'); g1.append(el('i', ''), document.createTextNode(dilT('Ortalama FPS')));
  const g2 = el('span', 'gg dusuk'); g2.append(el('i', ''), document.createTextNode(dilT('En kötü %1')));
  gosterge.append(g1, g2);
  kap.append(gosterge);
  const svg = document.createElementNS(NS, 'svg');
  svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
  svg.setAttribute('class', 'gecmis-svg');
  svg.setAttribute('role', 'img');
  svg.setAttribute('aria-label', dilT('Son oyunların FPS grafiği'));
  const yap = (ad, oz) => { const e = document.createElementNS(NS, ad); for (const [a, v] of Object.entries(oz)) e.setAttribute(a, v); return e; };
  const enCok = Math.max(...l.map((x) => x.fps));
  const adim = enCok > 400 ? 100 : enCok > 160 ? 50 : enCok > 80 ? 20 : 10;
  const tepe = Math.ceil((enCok * 1.08) / adim) * adim;
  const x = (i) => SOL + (l.length === 1 ? 0 : (i * (W - SOL - SAG)) / (l.length - 1));
  const y = (v) => UST + (H - UST - ALT) * (1 - Math.min(v, tepe) / tepe);
  // Izgara ve eksen yazıları (sönük)
  for (let v = 0; v <= tepe; v += adim) {
    svg.append(yap('line', { x1: SOL, x2: W - SAG + 8, y1: y(v), y2: y(v), class: 'gc-izgara' }));
    const t = yap('text', { x: SOL - 6, y: y(v) + 3.5, class: 'gc-eksen', 'text-anchor': 'end' });
    t.textContent = v;
    svg.append(t);
  }
  // Ayar değişiklikleri: ince dikey çizgi + numara (aşağıdaki listeyle aynı)
  for (const e of etki) {
    const cx = (x(e.no - 1) + x(e.no)) / 2;
    svg.append(yap('line', { x1: cx, x2: cx, y1: UST, y2: H - ALT, class: 'gc-degisim' }));
    const c = yap('circle', { cx, cy: UST - 4, r: 7, class: 'gc-no-daire' });
    const t = yap('text', { x: cx, y: UST - 0.5, class: 'gc-no', 'text-anchor': 'middle' });
    t.textContent = e.no;
    svg.append(c, t);
  }
  // Alt eksen: ilk ve son oyunun tarihi
  const kisaTarih = (t) => (t ? new Date(t).toLocaleDateString(DIL.aktif === 'tr' ? 'tr-TR' : DIL.aktif, { day: 'numeric', month: 'short' }) : '');
  for (const [i, yon] of [[0, 'start'], [l.length - 1, 'end']]) {
    const t = yap('text', { x: x(i), y: H - 6, class: 'gc-eksen', 'text-anchor': yon });
    t.textContent = kisaTarih(l[i].bitis);
    svg.append(t);
  }
  const yol = (k) => l.map((s, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)},${y(s[k] || 0).toFixed(1)}`).join(' ');
  svg.append(yap('path', { d: yol('fps1'), class: 'gc-cizgi dusuk' }), yap('path', { d: yol('fps'), class: 'gc-cizgi ort' }));
  // Son noktalar ve doğrudan etiketler
  const son = l.length - 1;
  const ey1 = y(l[son].fps), ey2 = y(l[son].fps1 || 0);
  const ayir = Math.abs(ey1 - ey2) < 14 ? (14 - Math.abs(ey1 - ey2)) / 2 : 0;
  for (const [k, ey, kay] of [['ort', ey1, -ayir], ['dusuk', ey2, ayir]]) {
    svg.append(yap('circle', { cx: x(son), cy: ey, r: 4, class: 'gc-nokta ' + k }));
    const t = yap('text', { x: x(son) + 9, y: ey + 4 + kay, class: 'gc-etiket' });
    t.textContent = Math.round(k === 'ort' ? l[son].fps : l[son].fps1 || 0) + ' FPS';
    svg.append(t);
  }
  // Fareyle üzerine gelince: dikey çizgi + o oyunun bilgisi
  const imlec = yap('line', { x1: 0, x2: 0, y1: UST, y2: H - ALT, class: 'gc-imlec', visibility: 'hidden' });
  const n1 = yap('circle', { r: 4, class: 'gc-nokta ort', visibility: 'hidden' });
  const n2 = yap('circle', { r: 4, class: 'gc-nokta dusuk', visibility: 'hidden' });
  svg.append(imlec, n1, n2);
  const ipucu = el('div', 'gecmis-ipucu');
  ipucu.hidden = true;
  const alan = yap('rect', { x: SOL, y: 0, width: W - SOL - SAG + 8, height: H, fill: 'transparent' });
  svg.append(alan);
  const goster = (olay) => {
    const r = svg.getBoundingClientRect();
    const vx = ((olay.clientX - r.left) / r.width) * W;
    const i = Math.max(0, Math.min(son, Math.round(((vx - SOL) / (W - SOL - SAG)) * son)));
    const s = l[i];
    for (const [e, v] of [[imlec, null], [n1, s.fps], [n2, s.fps1 || 0]]) {
      e.setAttribute('visibility', 'visible');
      if (v == null) { e.setAttribute('x1', x(i)); e.setAttribute('x2', x(i)); } else { e.setAttribute('cx', x(i)); e.setAttribute('cy', y(v)); }
    }
    const tarih = s.bitis ? new Date(s.bitis).toLocaleString(DIL.aktif === 'tr' ? 'tr-TR' : DIL.aktif, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '';
    ipucu.replaceChildren(
      el('b', '', tarih + (s.sure ? ' · ' + sureYazisi(s.sure) : '')),
      el('span', 'gi ort', `${dilT('Ortalama FPS')}: ${Math.round(s.fps)}`),
      el('span', 'gi dusuk', `${dilT('En kötü %1')}: ${Math.round(s.fps1 || 0)}`),
      el('span', '', `${dilT('Takılma')}: ${s.takilma ?? 0} · ${dilT('Görüş')} ${(s.ayar || {}).gorus ?? '—'}`),
    );
    if (s.sunucu) ipucu.append(el('span', 'gi-sunucu', s.sunucu));
    if (s.otomatik) ipucu.append(el('span', 'gi-oto', `${dilT('Otomatik ayar')}: ${degisimYazisi(s.otomatik)}`));
    ipucu.hidden = false;
    const px = (x(i) / W) * r.width;
    // Noktaları örtmesin: imlecin sağına, sığmazsa soluna
    ipucu.style.left = (px + 14 + 190 <= r.width ? px + 14 : Math.max(0, px - 204)) + 'px';
  };
  alan.addEventListener('mousemove', goster);
  alan.addEventListener('mouseleave', () => { ipucu.hidden = true; for (const e of [imlec, n1, n2]) e.setAttribute('visibility', 'hidden'); });
  kap.append(svg, ipucu);
  return kap;
}
$('ozetGosterme').addEventListener('click', async () => {
  $('ozetPerde').hidden = true;
  ayarlar = await api.ayarlariKaydet({ performansOzeti: false });
  oyunAyarlariniDoldur();
  bildirim('Performans özeti kapatıldı. Ayarlar > Performans\'tan tekrar açabilirsin.');
});

/** Son açılışı aynı şekilde (sunucu, profil, sürüm) tekrar aç; modsuz: hiçbir mod olmadan dene */
async function sonAcilisiTekrarla(modsuz) {
  const a = await api.sonAcilis();
  if (!a) { oyunuAc(null, null, null, null, modsuz); return; }
  const p = a.profilId && (ayarlar.profiller || []).find((x) => x.id === a.profilId);
  const sv = a.hedefSunucu && sunucular.find((x) => x.adres === a.hedefSunucu);
  oyunuAc(a.hedefSunucu, p ? p.ad : sv ? sv.ad : null, p ? p.surum : a.surum, a.profilId, modsuz);
}

/* ---------- Onar: oyun açılmıyor ya da çöküyorsa ---------- */
async function oyunuOnar(dugme) {
  if (is || oyunDurumu === 'acik') { bildirim('Oyun açıkken onarılamaz.', true); return false; }
  const eski = dugme.textContent;
  dugme.disabled = true;
  dugme.textContent = 'Onarılıyor…';
  yaz('onarSonuc', 'Modlar, oyun dosyaları ve Java kontrol ediliyor…');
  const r = await api.oyunuOnar();
  dugme.disabled = false;
  dugme.textContent = eski;
  if (!r.ok) { yaz('onarSonuc', r.hata); bildirim(r.hata, true); return false; }
  yaz('onarSonuc', '');
  onarimOzeti(r.veri);
  return true;
}
/* Onarım özeti: yapılan her iş tek tek yazılır; oyuncu görüp öyle tekrar açar */
function onarimOzeti(adimlar) {
  const say = (d) => adimlar.filter((a) => a.d === d).length;
  const [yapilan, uyari] = [say('yapildi'), say('uyari')];
  yaz('onarimBaslik', uyari ? 'Bazı sorunlar düzelmedi' : yapilan ? 'Onarıldı' : 'Sorun bulunamadı');
  yaz('onarimAlt', uyari ? 'Aşağıdakiler için modu Modlar sayfasından kapatmayı ya da modsuz oynamayı dene.'
    : yapilan ? 'Yapılanlar:' : 'Her şey sağlam görünüyor. Oyun yine açılmazsa modsuz dene.');
  const kap = $('onarimListe');
  kap.innerHTML = '';
  // Önce düzelmeyenler, sonra yapılanlar, en sonda sağlam çıkanlar
  for (const d of ['uyari', 'yapildi', 'saglam']) {
    for (const a of adimlar.filter((x) => x.d === d)) {
      const s = el('div', d);
      s.append(el('i', '', d === 'uyari' ? '!' : '✓'), el('span', '', a.y));
      kap.append(s);
    }
  }
  $('onarimModsuz').hidden = !uyari && !!yapilan;
  $('cokmePerde').hidden = true;
  $('modHataPerde').hidden = true;
  $('onarimPerde').hidden = false;
  if (yapilan) { sonHata = ''; oynaGuncelle(); }
  api.sunucuModSayilari().then((m) => { sunucuModlari = m; }).catch(() => {});
}
$('onarimKapat').addEventListener('click', () => { $('onarimPerde').hidden = true; });
$('onarimOyna').addEventListener('click', () => { $('onarimPerde').hidden = true; sonAcilisiTekrarla(false); });
$('onarimModsuz').addEventListener('click', () => { $('onarimPerde').hidden = true; sonAcilisiTekrarla(true); });
$('onarBtn').addEventListener('click', () => oyunuOnar($('onarBtn')));
$('modsuzBtn').addEventListener('click', () => sonAcilisiTekrarla(true));
$('ayarSifirlaBtn').addEventListener('click', async () => {
  const b = $('ayarSifirlaBtn');
  if (!b.classList.contains('emin')) {
    b.classList.add('emin');
    b.textContent = 'Emin misin?';
    setTimeout(() => { b.classList.remove('emin'); b.textContent = 'Oyun ayarlarını sıfırla'; }, 3000);
    return;
  }
  b.classList.remove('emin');
  b.textContent = 'Oyun ayarlarını sıfırla';
  const r = await api.oyunAyarlariniSifirla();
  if (!r.ok) { bildirim(r.hata, true); return; }
  const m = r.veri.startsWith('options.txt.yedek')
    ? `Oyun ayarları sıfırlandı. Eskisi oyun klasöründe ${r.veri} adıyla duruyor.`
    : r.veri;
  yaz('onarSonuc', m);
  bildirim(m);
});
// Çökme penceresinden: onarıp özeti göster ya da modsuz dene
$('cokmeOnar').addEventListener('click', () => oyunuOnar($('cokmeOnar')));
$('cokmeModsuz').addEventListener('click', () => { $('cokmePerde').hidden = true; sonAcilisiTekrarla(true); });

/* ---------- Eksik mod hatası: düzelt ve tekrar oyna ---------- */
let modHatasi = null;
function eksikAdi(id) {
  if (/^fabric(-(?!language-)|$)|^fabric_api$/i.test(id)) return 'Fabric API\'nin parçası';
  if (/^(quilt|qsl|quilted)/i.test(id)) return 'Quilted Fabric API\'nin parçası';
  return 'Modrinth\'ten kurulacak';
}
function modHatasiGoster(h) {
  modHatasi = h;
  const kap = $('modHataListe');
  kap.innerHTML = '';
  for (const id of h.eksik) {
    const satir = el('div');
    satir.append(el('code', '', id), el('small', '', eksikAdi(id)));
    kap.append(satir);
  }
  for (const [a, b] of h.uyumsuz || []) {
    const satir = el('div');
    satir.append(el('code', '', `${a} + ${b}`), el('small', '', 'Birlikte çalışmıyor'));
    kap.append(satir);
  }
  yaz('modHataYazi', '');
  $('modHataDuzelt').disabled = false;
  $('modHataDuzelt').textContent = 'Onar';
  $('modHataPerde').hidden = false;
  sonHata = 'Uyumsuz ya da eksik mod yüzünden açılmadı.';
  oynaGuncelle();
}
$('modHataKapat').addEventListener('click', () => { $('modHataPerde').hidden = true; });
$('modHataDuzelt').addEventListener('click', async () => {
  if (!modHatasi) return;
  const b = $('modHataDuzelt');
  b.disabled = true;
  b.textContent = 'Modlar düzeltiliyor…';
  const r = await api.eksikModlariKur(modHatasi.eksik);
  if (!r.ok) { yaz('modHataYazi', r.hata); b.disabled = false; b.textContent = 'Tekrar dene'; return; }
  onarimOzeti(r.veri);
});

/* =========================================================
   MODLAR
   ========================================================= */
let modSekme = 'kesfet';
let modTur = 'mod';
let yukluTur = 'mod';
let modSayfa = 0;
let modAramaZaman = null;
let modIstek = 0;

let modKapsam = null; // null = genel modlar, yoksa sunucu adresi

function kapsamProfili() {
  if (modKapsam && modKapsam.startsWith('profil:')) {
    const pr = (ayarlar.profiller || []).find((x) => 'profil:' + x.id === modKapsam);
    if (pr) return { surum: pr.surum, yukleyici: pr.yukleyici };
  }
  const sp = modKapsam && ayarlar.sunucuProfilleri && ayarlar.sunucuProfilleri[modKapsam];
  return sp ? { surum: sp.surum, yukleyici: sp.yukleyici } : { surum: ayarlar.mcSurum, yukleyici: ayarlar.yukleyici };
}

function modProfiliYaz() {
  const p = kapsamProfili();
  $('modProfil').textContent = `${p.surum} · ${YUK_AD[p.yukleyici] || ''}${modKapsam ? '' : ' ▾'}`;
  $('modProfil').disabled = !!modKapsam;
  // Kapsam seçici: Genel + sunucu profilleri
  const k = $('modKapsam');
  k.innerHTML = '';
  const genel = el('button', 's2' + (modKapsam ? '' : ' aktif'), 'Genel modlar');
  genel.addEventListener('click', () => { modKapsam = null; modSayfasiAc(); });
  k.append(genel);
  for (const pr of (ayarlar.profiller || []).filter((x) => x.yukleyici !== 'vanilla')) {
    const anahtar = 'profil:' + pr.id;
    const b = el('button', 's2' + (modKapsam === anahtar ? ' aktif' : ''));
    b.append(profilIkonu(pr, 'pk-ikon kucuk-pk'), document.createTextNode(pr.ad));
    b.title = `${pr.ad} profilinin modları`;
    b.addEventListener('click', () => { modKapsam = anahtar; modSayfasiAc(); });
    k.append(b);
  }
  for (const adres of Object.keys(ayarlar.sunucuProfilleri || {})) {
    const sv = sunucular.find((x) => x.adres === adres);
    const b = el('button', 's2' + (modKapsam === adres ? ' aktif' : ''));
    const ikon = el('img', 'sk-mini-ikon');
    ikon.alt = '';
    ikon.src = (sv && ((sv.veri && sv.veri.ikon) || sv.ikon)) || 'logo.svg';
    b.append(ikon, document.createTextNode(sv ? sv.ad : adres));
    b.title = `${adres} sunucusuna özel modlar`;
    b.addEventListener('click', () => { modKapsam = adres; modSayfasiAc(); });
    k.append(b);
  }
  // Sunucu profili ayarları
  $('spSatir').hidden = !modKapsam;
  $('spSil').hidden = !!(modKapsam && modKapsam.startsWith('profil:'));
  if (modKapsam) {
    const sec = $('spSurum');
    sec.innerHTML = '';
    const releaseler = surumVeri.liste.filter((v) => v.tur === 'release').slice(0, 120);
    if (!releaseler.some((v) => v.id === p.surum)) releaseler.unshift({ id: p.surum });
    releaseler.forEach((v) => { const o = el('option', '', v.id); o.value = v.id; sec.append(o); });
    sec.value = p.surum;
    $('spYukleyici').value = p.yukleyici;
  }
}

async function sunucuProfiliKaydet(adres, deger) {
  if (adres && adres.startsWith('profil:')) {
    const liste = (ayarlar.profiller || []).map((x) => ('profil:' + x.id === adres && deger ? { ...x, surum: deger.surum, yukleyici: deger.yukleyici } : x));
    ayarlar = await api.ayarlariKaydet({ profiller: liste });
    return;
  }
  const profiller = { ...(ayarlar.sunucuProfilleri || {}) };
  if (deger) profiller[adres] = deger; else delete profiller[adres];
  ayarlar = await api.ayarlariKaydet({ sunucuProfilleri: profiller });
}

// Sunucu kartındaki Mod butonu: o sunucuya özel profil yoksa oluştur, Modlar sayfasını o sunucu için aç
async function sunucuModlariniAc(s) {
  if (!ayarlar.sunucuProfilleri || !ayarlar.sunucuProfilleri[s.adres]) {
    const surum = sunucuyaUygunSurum(s) || ayarlar.mcSurum;
    const yukleyici = ayarlar.yukleyici !== 'vanilla' ? ayarlar.yukleyici : 'fabric';
    await sunucuProfiliKaydet(s.adres, { surum, yukleyici });
    bildirim(`${s.ad} için mod profili açıldı: ${surum} · ${YUK_AD[yukleyici]}. Buraya kurduğun modlar sadece bu sunucuda kullanılır.`);
  }
  modKapsam = s.adres;
  modSekme = 'kesfet';
  sayfaAc('modlar');
  sunuculariCiz();
}

$('spSurum').addEventListener('change', async (e) => {
  const p = kapsamProfili();
  await sunucuProfiliKaydet(modKapsam, { surum: e.target.value, yukleyici: p.yukleyici });
  modSayfasiAc();
  sunuculariYukle();
});
$('spYukleyici').addEventListener('change', async (e) => {
  const p = kapsamProfili();
  await sunucuProfiliKaydet(modKapsam, { surum: p.surum, yukleyici: e.target.value });
  modSayfasiAc();
  sunuculariYukle();
});
$('spSil').addEventListener('click', async () => {
  const b = $('spSil');
  if (!b.classList.contains('emin')) {
    b.classList.add('emin');
    b.textContent = 'Emin misin?';
    setTimeout(() => { b.classList.remove('emin'); b.textContent = 'Profili kaldır'; }, 3000);
    return;
  }
  await sunucuProfiliKaydet(modKapsam, null);
  bildirim('Sunucu profili kaldırıldı. Bu sunucuya artık genel ayarlarla girilir. (İndirilen modlar klasöründe duruyor.)');
  modKapsam = null;
  modSayfasiAc();
  sunuculariYukle();
});
$('modProfil').addEventListener('click', (e) => { e.stopPropagation(); acilirAc(); });

function modSayfasiAc() {
  modProfiliYaz();
  modSekmeAc(modSekme);
}

function modSekmeAc(ad) {
  modSekme = ad;
  document.querySelectorAll('#modSekmeler .s2').forEach((b) => b.classList.toggle('aktif', b.dataset.modSekme === ad));
  $('mod-kesfet').hidden = ad !== 'kesfet';
  $('mod-yuklu').hidden = ad !== 'yuklu';
  $('mod-ayar').hidden = ad !== 'ayar';
  if (ad === 'kesfet') { modSayfa = 0; modAra(); }
  if (ad === 'yuklu') yukluCiz();
  if (ad === 'ayar') configCiz();
  yukluSayisiniGuncelle();
}
document.querySelectorAll('#modSekmeler .s2').forEach((b) => b.addEventListener('click', () => modSekmeAc(b.dataset.modSekme)));

async function yukluSayisiniGuncelle() {
  const r = await api.modListe({ tur: 'mod', sunucu: modKapsam });
  yaz('yukluModSayi', r.ok ? r.veri.length : 0);
}

function modUyarisi() {
  const u = $('modUyari');
  u.innerHTML = '';
  const yk = kapsamProfili().yukleyici;
  if (modTur === 'shader' && (yk === 'forge' || yk === 'neoforge')) {
    u.append(el('span', '', 'Shader\'lar Iris ile açılır, Iris de Fabric ve Quilt\'te çalışır. Bu profilde Fabric seç.'));
    u.hidden = false;
  } else if (modTur === 'modpaket') {
    u.append(el('span', '', 'Mod paketi kendi klasörüyle ayrı bir profil olarak kurulur: ayarları, dünyaları ve modları başka profillere karışmaz. KCZ\'nin çalıştığı sürümlerin (26.x, 1.21.1, 1.20.1) Fabric paketleri.'));
    u.hidden = false;
  } else if (modTur === 'mod' && kapsamProfili().yukleyici === 'vanilla') {
    u.append(el('span', '', 'Mod kurmak için bir mod yükleyici seçmelisin. Çoğu mod Fabric ile çalışır.'));
    const b = el('button', 'birincil kucuk', 'Fabric kullan');
    b.addEventListener('click', () => yukleyiciSec('fabric'));
    u.append(b);
    u.hidden = false;
  } else u.hidden = true;
}

function harfIkon(ad) {
  const s = el('span', 'mk-ikon', (ad || '?')[0].toUpperCase());
  return s;
}

function modKarti(m, sira) {
  const k = el('div', 'mk');
  k.style.setProperty('--sira', sira);
  let ikon;
  if (m.ikon) {
    ikon = el('img', 'mk-ikon');
    ikon.alt = '';
    ikon.src = m.ikon;
    ikon.onerror = () => ikon.replaceWith(harfIkon(m.ad));
  } else ikon = harfIkon(m.ad);
  const bilgi = el('div', 'mk-bilgi');
  bilgi.append(el('b', '', m.ad), el('small', '', `${m.yazar} · ${sayiYaz(m.indirme)} indirme`), el('p', '', m.aciklama));
  const sag = el('div', 'mk-sag');
  const b = el('button', 'mk-yukle' + (m.yuklu ? ' yuklu' : ''), m.yuklu ? 'Yüklü ✓' : 'Yükle');
  if (modTur === 'shader') {
    k._shaderYenile = () => shaderDugmesi(b, m);
    k._shaderYenile();
    b.addEventListener('click', async () => {
      const kurulu = kuruluShaderler.get(m.id);
      if (kurulu) { if (kurulu.dosya !== aktifShader()) shaderSec(kurulu.dosya, m.ad); return; }
      // İndirilince launcher onu seçer ve açar
      if (await icerikKur(m.id, 'shader', b)) {
        ayarlar = await api.ayarlariGetir();
        istemciDoldur();
        await shaderDurumuCiz();
        shaderDugmeleriniYenile();
      }
    });
  } else {
    b.addEventListener('click', async () => {
      const ok = await icerikKur(m.id, modTur, b);
      if (ok) { m.yuklu = true; b.classList.add('yuklu'); b.textContent = 'Yüklü ✓'; }
    });
  }
  const sayfa = el('button', 'mk-bag', 'Sayfası ↗');
  const yol = { mod: 'mod', shader: 'shader', paket: 'resourcepack' }[modTur];
  sayfa.addEventListener('click', () => api.disAc(`https://modrinth.com/${yol}/${m.slug}`));
  sag.append(b, sayfa);
  k.append(ikon, bilgi, sag);
  return k;
}

async function modAra(ekle = false) {
  modUyarisi();
  if (!ekle) shaderDurumuCiz();
  const no = ++modIstek;
  const kap = $('modSonuclar');
  if (!ekle) { kap.innerHTML = ''; kap.append(el('div', 'bos', 'Modrinth\'te aranıyor…')); }
  const paket = modTur === 'modpaket';
  const r = paket
    ? await api.modpaketAra({ sorgu: $('modAra').value, sira: $('modSira').value, sayfa: modSayfa })
    : await api.modAra({ sorgu: $('modAra').value, tur: modTur, sira: $('modSira').value, sayfa: modSayfa, sunucu: modKapsam });
  if (no !== modIstek) return;
  if (!ekle) kap.innerHTML = '';
  if (!r.ok) {
    kap.append(el('div', 'bos', `Modrinth'e ulaşılamadı: ${r.hata}`));
    $('modDaha').hidden = true;
    return;
  }
  const { sonuclar, toplam } = r.veri;
  if (modTur === 'shader') {
    await kuruluShaderleriAl();
    if (no !== modIstek) return;
  }
  if (!sonuclar.length && !ekle) {
    kap.append(el('div', 'bos', paket ? 'Uygun mod paketi yok. Başka bir arama dene.' : `${kapsamProfili().surum} için uygun sonuç yok. Başka bir arama ya da sürüm dene.`));
  }
  sonuclar.forEach((m, i) => kap.append(paket ? modpaketKarti(m, i) : modKarti(m, i)));
  $('modDaha').hidden = (modSayfa + 1) * 20 >= toplam;
}
$('modAra').addEventListener('input', () => { clearTimeout(modAramaZaman); modAramaZaman = setTimeout(() => { modSayfa = 0; modAra(); }, 350); });
$('modSira').addEventListener('change', () => { modSayfa = 0; modAra(); });
$('modDaha').addEventListener('click', () => { modSayfa++; modAra(true); });
const ARA_YAZI = {
  mod: 'Mod ara (ör. jei, journeymap)', shader: 'Shader ara (ör. complementary, bsl)', paket: 'Kaynak paketi ara (ör. faithful)',
  modpaket: 'Mod paketi ara (ör. fabulously optimized)'
};

/* ---------- Mod paketleri: Modrinth'teki hazır paketler, profil olarak kurulur ---------- */
let modpaketKurulan = null; // kurulmakta olan paketin proje kimliği

function modpaketKarti(m, sira) {
  const k = el('div', 'mk');
  k.style.setProperty('--sira', sira);
  k.dataset.proje = m.id;
  let ikon;
  if (m.ikon) {
    ikon = el('img', 'mk-ikon');
    ikon.alt = '';
    ikon.src = m.ikon;
    ikon.onerror = () => ikon.replaceWith(harfIkon(m.ad));
  } else ikon = harfIkon(m.ad);
  const bilgi = el('div', 'mk-bilgi');
  const surumler = (m.surumler || []).join(', ');
  bilgi.append(el('b', '', m.ad), el('small', '', `${m.yazar} · ${sayiYaz(m.indirme)} indirme${surumler ? ' · ' + surumler : ''}`), el('p', '', m.aciklama));
  const sag = el('div', 'mk-sag');
  const b = el('button', 'mk-yukle');
  // Paket birden çok sürümde varsa (26.x, 1.21.1, 1.20.1) hangisi kurulacak; ilk seçenek en yenisi
  let surumSec = null;
  if ((m.surumler || []).length > 1) {
    surumSec = el('select', 'secim kucuk-secim mk-surum');
    surumSec.title = 'Minecraft sürümü';
    for (const s of m.surumler) {
      const o = el('option', '', s);
      o.value = s;
      surumSec.append(o);
    }
  }
  const durum = () => {
    if (surumSec) surumSec.hidden = !!m.profil || modpaketKurulan === m.id;
    if (modpaketKurulan === m.id) { b.disabled = true; b.textContent = 'Kuruluyor…'; return; }
    const pr = m.profil && (ayarlar.profiller || []).find((x) => x.id === m.profil);
    if (!pr) m.profil = null;
    if (surumSec) surumSec.hidden = !!pr;
    b.disabled = false;
    b.classList.toggle('yuklu', !!pr);
    b.textContent = !pr ? 'Kur ve oyna' : (profilAktif() && ayarlar.seciliProfil === pr.id ? 'Seçili ✓' : 'Kurulu · Seç');
  };
  durum();
  b.addEventListener('click', async () => {
    if (m.profil) {
      await profilSec(m.profil);
      solSekmeAc('profil');
      durum();
      bildirim(`${m.ad} seçildi. OYNA'ya bas.`);
      return;
    }
    if (oyunDurumu === 'acik') { bildirim('Oyun açıkken paket kurulamaz. Önce oyunu kapat.', true); return; }
    if (modpaketKurulan) { bildirim('Başka bir paket kuruluyor, bitmesini bekle.', true); return; }
    modpaketKurulan = m.id;
    durum();
    const r = await api.modpaketKur(m.id, surumSec ? surumSec.value : '');
    modpaketKurulan = null;
    if (!r.ok) { durum(); bildirim(r.hata, true); return; }
    ayarlar = await api.ayarlariGetir();
    m.profil = r.veri.id;
    try { sunucuModlari = await api.sunucuModSayilari(); } catch { /* yok */ }
    solSekmeAc('profil', false);
    sunuculariCiz();
    durum();
    // Kurulum sürerken sayfadan çıkılıp geri gelindiyse kartlar yeniden çizilsin
    if (!k.isConnected && modTur === 'modpaket' && modSekme === 'kesfet') modAra();
    const ek = r.veri.atlanan ? ` (${r.veri.atlanan} dosya pakette bu launcher'a uygun değildi, alınmadı)` : '';
    bildirim(`${r.veri.ad} kuruldu ✓ ${r.veri.modSayisi} mod · Minecraft ${r.veri.surum}. Profillerde seçili, OYNA'ya bas.${ek}`);
  });
  const sayfa = el('button', 'mk-bag', 'Sayfası ↗');
  sayfa.addEventListener('click', () => api.disAc(`https://modrinth.com/modpack/${m.slug}`));
  if (surumSec) sag.append(surumSec);
  sag.append(b, sayfa);
  k.append(ikon, bilgi, sag);
  return k;
}

api.modpaketIlerlemeDinle((v) => {
  const yazi = v.toplam ? `%${Math.floor((v.bitti * 100) / v.toplam)} · ${v.bitti}/${v.toplam}` : v.metin;
  // Profil formundan güncelleme
  const pb = $('pfPaketGuncelle');
  if (pb.disabled && pfDuzenlenen && pfDuzenlenen.paket && pfDuzenlenen.paket.proje === v.proje) pb.textContent = yazi;
  const k = document.querySelector(`#modSonuclar .mk[data-proje="${CSS.escape(v.proje || '')}"]`);
  const b = k && k.querySelector('.mk-yukle');
  if (!b || !b.disabled) return;
  b.textContent = yazi;
});
document.querySelectorAll('#modTurler .filtre').forEach((b) => b.addEventListener('click', () => {
  modTur = b.dataset.tur;
  document.querySelectorAll('#modTurler .filtre').forEach((x) => x.classList.toggle('aktif', x === b));
  $('modAra').placeholder = ARA_YAZI[modTur] || ARA_YAZI.mod;
  modSayfa = 0;
  modAra();
}));

/* ---------- Shader: Modrinth'teki shader'lar Iris ile açılır ----------
   Iris'i (ve istediği Sodium'u) launcher kendisi kurar; sadece shader açıkken yüklenir. */
let kuruluShaderler = new Map(); // proje -> { dosya, ad }

async function kuruluShaderleriAl() {
  const r = await api.modListe({ tur: 'shader', sunucu: modKapsam });
  const liste = r.ok ? r.veri : [];
  kuruluShaderler = new Map(liste.filter((x) => x.proje).map((x) => [x.proje, x]));
  return liste;
}

function aktifShader() {
  const i = ayarlar.istemci || {};
  return i.shader && i.shaderPaketi ? i.shaderPaketi : null;
}

// Shader sekmesinin üstündeki şerit: hangi shader açık
async function shaderDurumuCiz() {
  const k = $('shaderDurum');
  if (modTur !== 'shader') { k.hidden = true; return; }
  const liste = await kuruluShaderleriAl();
  if (modTur !== 'shader') return;
  k.textContent = '';
  const aktif = aktifShader();
  const yazi = el('span');
  if (aktif) {
    const m = liste.find((x) => x.dosya === aktif);
    yazi.append(el('b', '', 'Açık shader: '), document.createTextNode(m ? m.ad : aktif), el('small', 'soluk', ' · oyunda O tuşuyla ayarlarını değiştirebilirsin'));
    const kapat = el('button', 'ikincil kucuk', 'Shader\'ı kapat');
    kapat.addEventListener('click', () => shaderSec(null));
    k.append(yazi, kapat);
  } else {
    yazi.textContent = 'Shader kapalı. Aşağıdan birini indir; Iris ve Sodium\'u launcher kendisi kurar, sen bir şey yapmazsın.';
    k.append(yazi);
  }
  k.hidden = false;
}

// Kart düğmesi: indirilmemişse Yükle, indirilmişse Kullan, açıksa Kullanılıyor
function shaderDugmesi(b, m) {
  const kurulu = kuruluShaderler.get(m.id);
  const aktif = !!kurulu && kurulu.dosya === aktifShader();
  b.className = 'mk-yukle' + (aktif ? ' yuklu' : '');
  b.textContent = aktif ? 'Kullanılıyor ✓' : kurulu ? 'Kullan' : 'Yükle';
}
function shaderDugmeleriniYenile() {
  document.querySelectorAll('#modSonuclar .mk').forEach((k) => { if (k._shaderYenile) k._shaderYenile(); });
}

async function shaderSec(dosya, ad) {
  ayarlar = await api.ayarlariKaydet({ istemci: { ...(ayarlar.istemci || {}), shader: !!dosya, ...(dosya ? { shaderPaketi: dosya } : {}) } });
  istemciDoldur();
  shaderDurumuCiz();
  shaderDugmeleriniYenile();
  if (yukluTur === 'shader' && !$('mod-yuklu').hidden) yukluCiz();
  if (!dosya) { bildirim('Shader kapatıldı.'); return; }
  bildirim(oyunDurumu === 'acik' ? `${ad} seçildi. Oyun açık: bir sonraki açılışta gelir.` : `${ad} seçildi ✓ Oyunu açınca hazır.`);
  if (tarama && (tarama.seviye === 'dusuk' || tarama.seviye === 'cokdusuk')) {
    bildirim('Uyarı: bilgisayarın shader için zayıf görünüyor, FPS düşebilir.', true);
  }
}

// Mod / shader / kaynak paketi kur (gerekli yan modlarla birlikte)
async function icerikKur(proje, tur, btn) {
  if (oyunDurumu === 'acik') { bildirim('Oyun açıkken mod kurulamaz. Önce oyunu kapat.', true); return false; }
  const eski = btn ? btn.textContent : '';
  if (btn) { btn.disabled = true; btn.textContent = 'Kuruluyor…'; }
  const r = await api.modYukle({ proje, tur, sunucu: modKapsam });
  if (btn) btn.disabled = false;
  if (!r.ok) {
    if (btn) btn.textContent = eski;
    bildirim(r.hata, true);
    return false;
  }
  if (btn) btn.textContent = 'Yüklü ✓';
  const kurulan = r.veri || [];
  if (tur === 'shader') bildirim(`${kurulan[0] || 'Shader'} indirildi ve seçildi ✓ Oyunu açınca Iris ile gelir.`);
  else bildirim(kurulan.length > 1 ? `${kurulan[0]} kuruldu (+${kurulan.length - 1} gerekli yan mod).` : `${kurulan[0] || 'İçerik'} kuruldu ✓`);
  yukluSayisiniGuncelle();
  if (modKapsam) { sunucuModlari = await api.sunucuModSayilari(); sunuculariCiz(); }
  return true;
}
api.modDurumDinle((m) => bildirim(m));

/* ---------- Yüklü içerik ---------- */
async function yukluCiz() {
  const kap = $('yukluListe');
  kap.innerHTML = '';
  const r = await api.modListe({ tur: yukluTur, sunucu: modKapsam });
  if (!r.ok) { kap.append(el('div', 'bos', r.hata)); return; }
  if (!r.veri.length) {
    kap.append(el('div', 'bos', yukluTur === 'mod'
      ? `${modKapsam ? 'Bu sunucu' : YUK_AD[ayarlar.yukleyici] + ' ' + ayarlar.mcSurum} için yüklü mod yok. Keşfet sekmesinden kurabilirsin.`
      : 'Henüz yüklü bir şey yok.'));
    return;
  }
  for (const m of r.veri) {
    const s = el('div', 'ym' + (m.acik ? '' : ' kapali'));
    s.dataset.dosya = m.dosya;
    let ikon;
    if (m.ikon) { ikon = el('img', 'mk-ikon'); ikon.alt = ''; ikon.src = m.ikon; ikon.onerror = () => ikon.replaceWith(harfIkon(m.ad)); }
    else ikon = harfIkon(m.ad);
    const bilgi = el('div', 'ym-bilgi');
    bilgi.append(el('b', '', m.ad), el('small', '', [m.surum, m.yan ? 'gerekli yan mod' : '', m.dosya].filter(Boolean).join(' · ')));
    const d = el('div', 'ym-dugmeler');
    if (yukluTur === 'mod') {
      const ayar = el('button', '', 'Ayarlar');
      ayar.addEventListener('click', () => { $('configAra').value = m.slug || m.ad.split(/\s+/)[0]; modSekmeAc('ayar'); });
      d.append(ayar);
    }
    const sil = el('button', 'sil', 'Sil');
    sil.addEventListener('click', async () => {
      if (!sil.classList.contains('emin')) {
        sil.classList.add('emin');
        sil.textContent = 'Emin misin?';
        setTimeout(() => { sil.classList.remove('emin'); sil.textContent = 'Sil'; }, 3000);
        return;
      }
      const x = await api.modSil({ tur: yukluTur, dosya: m.dosya, sunucu: modKapsam });
      if (!x.ok) bildirim(x.hata, true);
      // Açık shader silindiyse shader kapanır
      if (x.ok && yukluTur === 'shader' && m.dosya === aktifShader()) { await shaderSec(null); return; }
      yukluCiz();
      yukluSayisiniGuncelle();
    });
    const anahtar = el('input', 'anahtar');
    anahtar.type = 'checkbox';
    anahtar.checked = m.acik;
    anahtar.title = m.acik ? 'Açık (kapatmak için tıkla)' : 'Kapalı (açmak için tıkla)';
    anahtar.addEventListener('change', async () => {
      const x = await api.modAcKapat({ tur: yukluTur, dosya: m.dosya, acik: anahtar.checked, sunucu: modKapsam });
      if (!x.ok) bildirim(x.hata, true);
      s.classList.toggle('kapali', !anahtar.checked);
    });
    if (yukluTur === 'shader') {
      const aktif = m.dosya === aktifShader();
      const sec = el('button', aktif ? 'guncelle' : '', aktif ? 'Kullanılıyor ✓' : 'Kullan');
      sec.disabled = aktif;
      sec.addEventListener('click', () => shaderSec(m.dosya, m.ad));
      d.append(sec, sil);
    } else d.append(sil, anahtar);
    s.append(ikon, bilgi, d);
    kap.append(s);
  }
  if (yukluTur === 'mod') modGuncellemeleriGoster(kap);
}

/* ---------- Mod güncellemeleri ---------- */
let modGuncellemeIsi = false;
async function modGuncellemeleriGoster(kap) {
  const kapsam = modKapsam;
  const r = await api.modGuncellemeler({ tur: 'mod', sunucu: kapsam });
  // Bu arada sekme ya da kapsam değiştiyse eski listeye ekleme
  if (!r.ok || !r.veri.length || yukluTur !== 'mod' || kapsam !== modKapsam || !kap.isConnected) return;
  const liste = r.veri;
  for (const u of liste) {
    const satir = kap.querySelector(`.ym[data-dosya="${CSS.escape(u.dosya)}"]`);
    if (!satir) continue;
    const kucuk = satir.querySelector('.ym-bilgi small');
    if (kucuk) kucuk.prepend(el('span', 'yeni-surum', `Yeni: ${u.yeni} · `));
    const b = el('button', 'guncelle', 'Güncelle');
    b.addEventListener('click', () => { b.disabled = true; b.textContent = 'Güncelleniyor…'; modGuncelleCalistir([u]); });
    satir.querySelector('.ym-dugmeler').prepend(b);
  }
  const serit = el('div', 'guncelleme-serit');
  const p = el('p');
  p.append(el('b', '', `${liste.length} modun`), document.createTextNode(' güncellemesi var.'));
  const hepsi = el('button', 'birincil kucuk', 'Hepsini güncelle');
  hepsi.addEventListener('click', () => { hepsi.disabled = true; hepsi.textContent = 'Güncelleniyor…'; modGuncelleCalistir(liste); });
  serit.append(p, hepsi);
  kap.prepend(serit);
}
async function modGuncelleCalistir(liste) {
  if (modGuncellemeIsi) return;
  modGuncellemeIsi = true;
  let tamam = 0;
  const hatalar = [];
  for (const u of liste) {
    const r = await api.modGuncelle({ tur: 'mod', proje: u.proje, sunucu: modKapsam });
    if (r.ok) tamam++; else hatalar.push(`${u.ad}: ${r.hata}`);
  }
  modGuncellemeIsi = false;
  if (tamam) bildirim(`${tamam} mod güncellendi.`);
  if (hatalar.length) bildirim(hatalar[0] + (hatalar.length > 1 ? ` (+${hatalar.length - 1} hata daha)` : ''), true);
  yukluCiz();
  if (typeof yukluSayisiniGuncelle === 'function') yukluSayisiniGuncelle();
}
// Açılıştan kısa süre sonra bir kez: seçili sunucunun ya da genel profilin modlarında güncelleme varsa haber ver
setTimeout(async () => {
  try {
    const s = typeof seciliSunucu === 'function' ? seciliSunucu() : null;
    const kapsam = s && ayarlar.sunucuProfilleri && ayarlar.sunucuProfilleri[s.adres] ? s.adres : null;
    const r = await api.modGuncellemeler({ tur: 'mod', sunucu: kapsam });
    if (r.ok && r.veri.length) bildirim(`${r.veri.length} modun güncellemesi var. Modlar > Yüklü'den güncelleyebilirsin.`);
  } catch { /* sessiz */ }
}, 12000);
document.querySelectorAll('#yukluTurler .filtre').forEach((b) => b.addEventListener('click', () => {
  yukluTur = b.dataset.tur;
  document.querySelectorAll('#yukluTurler .filtre').forEach((x) => x.classList.toggle('aktif', x === b));
  yukluCiz();
}));
$('modKlasorBtn').addEventListener('click', () => api.modKlasoru({ tur: yukluTur, sunucu: modKapsam }));

/* ---------- Mod ayar dosyaları ---------- */
let configler = [];
let acikConfig = null;
async function configCiz(yenile = true) {
  if (yenile) {
    const r = await api.configListe();
    configler = r.ok ? r.veri : [];
  }
  const ara = $('configAra').value.trim().toLowerCase();
  const kap = $('configListe');
  kap.innerHTML = '';
  const liste = configler.filter((c) => !ara || c.yol.toLowerCase().includes(ara));
  if (!liste.length) {
    kap.append(el('div', 'bos', configler.length ? 'Aramana uyan ayar dosyası yok.' : 'Henüz mod ayar dosyası yok. Modlar ayarlarını oyun bir kez açılınca oluşturur.'));
    return;
  }
  liste.slice(0, 200).forEach((c) => {
    const b = el('button', 'cfg');
    b.append(el('span', '', c.yol), el('small', '', c.boyut < 1024 ? `${c.boyut} B` : `${Math.round(c.boyut / 1024)} KB`));
    b.addEventListener('click', () => configAc(c.yol));
    kap.append(b);
  });
}
$('configAra').addEventListener('input', () => configCiz(false));
$('configKlasorBtn').addEventListener('click', () => api.configKlasoru());
async function configAc(yol) {
  const r = await api.configOku(yol);
  if (!r.ok) { bildirim(r.hata, true); return; }
  acikConfig = yol;
  yaz('configAd', yol);
  $('configMetin').value = r.veri;
  $('configPerde').hidden = false;
  $('configMetin').focus();
}
$('configKaydet').addEventListener('click', async () => {
  if (!acikConfig) return;
  const r = await api.configYaz(acikConfig, $('configMetin').value);
  if (r.ok) { bildirim('Ayar kaydedildi ✓ (eski hali yedeklendi)'); $('configPerde').hidden = true; }
  else bildirim(r.hata, true);
});
$('configKapat').addEventListener('click', () => { $('configPerde').hidden = true; });
$('configMetin').addEventListener('keydown', (e) => {
  if (e.key === 'Tab') {
    e.preventDefault();
    const t = e.target, b = t.selectionStart;
    t.value = t.value.slice(0, b) + '  ' + t.value.slice(t.selectionEnd);
    t.selectionStart = t.selectionEnd = b + 2;
  }
  if (e.key === 's' && e.ctrlKey) { e.preventDefault(); $('configKaydet').click(); }
});

/* =========================================================
   AYARLAR (oyun)
   ========================================================= */
function oyunAyarlariniDoldur() {
  $('ramSec').value = ayarlar.ram;
  const ramOto = (ayarlar.istemci || {}).otomatikRam !== false;
  yaz('ramDeger', ramOto ? 'Otomatik' : `${ayarlar.ram} GB`);
  oyunAcilincaDoldur();
  $('yukleyiciSec').value = ayarlar.yukleyici;
  performansDoldur();
  istemciDoldur();
  $('tepsiSec').checked = !!ayarlar.tepsiyeKucult;
  $('istatistikSec').checked = !!ayarlar.istatistikGonder;
  $('discordSec').checked = ayarlar.discordDurum !== false;
  $('durumPaylasSec').checked = !!ayarlar.durumPaylas;
  $('yedekSec').checked = !!ayarlar.dunyaYedek;
  klipAyarDoldur();
  sifreListesiCiz();
}

/* Kayıtlı sunucu şifreleri: liste (şifre yıldızlı; "Göster" ile kasadan okunur), "+ Şifre ekle" / "Değiştir" formu.
   Oyun kayıtlı şifrenin tutmadığını bildirirse satırda "Tutmadı" yazar (yeni şifre kaydedilince kalkar). */
async function sifreListesiCiz() {
  let liste = [];
  try { liste = await api.sifreListesi(); } catch { /* boş */ }
  const kap = $('sifreListe');
  kap.textContent = '';
  $('sifreBos').hidden = liste.length > 0;
  for (const s of liste) {
    const satir = el('div', 'sifre-satir');
    const t = new Date(s.zaman);
    const yazi = el('div', 'sifre-yazi');
    const baslik = el('b', '', s.sunucu);
    if (s.yanlis) baslik.append(el('span', 'sifre-tutmadi', 'Tutmadı'));
    const alt = el('small', '', `${s.oyuncu} · ${t.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', year: 'numeric' })}`);
    const sifre = el('code', 'sifre-deger', '••••••••');
    sifre.setAttribute('translate', 'no');
    yazi.append(baslik, alt, sifre);
    const goster = el('button', 'ikincil kucuk', 'Göster');
    goster.addEventListener('click', async () => {
      if (goster.dataset.acik) {
        delete goster.dataset.acik;
        sifre.textContent = '••••••••';
        goster.textContent = 'Göster';
        return;
      }
      const p = await api.sifreGoster(s.sunucu, s.oyuncu).catch(() => null);
      if (!p) { bildirim('Şifre okunamadı.', true); return; }
      goster.dataset.acik = '1';
      sifre.textContent = p;
      goster.textContent = 'Gizle';
      // Açık kalmasın: 20 sn sonra kendiliğinden gizlenir
      setTimeout(() => { if (goster.dataset.acik) goster.click(); }, 20000);
    });
    const degistir = el('button', 'ikincil kucuk', 'Değiştir');
    degistir.addEventListener('click', () => sifreFormuAc(s.sunucu, s.oyuncu));
    const sil = el('button', 'ikincil kucuk', 'Sil');
    sil.addEventListener('click', async () => {
      if (!sil.classList.contains('emin')) { sil.classList.add('emin'); sil.textContent = 'Emin misin?'; return; }
      await api.sifreSil(s.sunucu, s.oyuncu);
      bildirim('Şifre silindi.');
      sifreListesiCiz();
    });
    satir.append(yazi, goster, degistir, sil);
    kap.append(satir);
  }
}
function sifreFormuAc(sunucu, oyuncu) {
  $('sifreForm').hidden = false;
  $('sifreEkleAc').hidden = true;
  $('sifreSunucu').value = sunucu || '';
  // Oyuncu adı boşsa seçili hesabın adı
  $('sifreOyuncu').value = oyuncu || hesapAdi || '';
  $('sifreSifre').value = '';
  $('sifreSifre').type = 'password';
  $('sifreGoz').textContent = 'Göster';
  (sunucu ? $('sifreSifre') : $('sifreSunucu')).focus();
}
function sifreFormuKapat() {
  $('sifreForm').hidden = true;
  $('sifreEkleAc').hidden = false;
  $('sifreSifre').value = '';
}
$('sifreEkleAc').addEventListener('click', () => sifreFormuAc('', ''));
$('sifreVazgec').addEventListener('click', sifreFormuKapat);
$('sifreGoz').addEventListener('click', () => {
  const k = $('sifreSifre');
  k.type = k.type === 'password' ? 'text' : 'password';
  $('sifreGoz').textContent = k.type === 'password' ? 'Göster' : 'Gizle';
});
$('sifreKaydet').addEventListener('click', async () => {
  const sunucu = $('sifreSunucu').value.trim(), oyuncu = $('sifreOyuncu').value.trim(), sifre = $('sifreSifre').value;
  if (!sunucu || !oyuncu || !sifre) { bildirim('Sunucu, oyuncu adı ve şifreyi yaz.', true); return; }
  try {
    await api.sifreEkle(sunucu, oyuncu, sifre);
    bildirim('Şifre kaydedildi.');
    sifreFormuKapat();
    sifreListesiCiz();
  } catch (e) {
    bildirim(String(e), true);
  }
});
$('sifreSifre').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('sifreKaydet').click(); });
let ramZaman = null;
$('ramSec').addEventListener('input', (e) => {
  yaz('ramDeger', `${e.target.value} GB`);
  clearTimeout(ramZaman);
  // Elle seçilince otomatik kapanır
  ramZaman = setTimeout(async () => {
    ayarlar = await api.ayarlariKaydet({ ram: e.target.value, istemci: { ...(ayarlar.istemci || {}), otomatikRam: false } });
    oyunAyarlariniDoldur();
    bildirim('Ayarlar kaydedildi ✓');
  }, 350);
});
/* Oyun açılınca launcher: açık kalsın / küçülsün / kapansın (uyku: oyun kapanınca kendiliğinden açılır) */
const OYUN_ACILINCA_YAZI = {
  acik: 'Launcher görünür kalır: güncellemeler, arkadaşlar ve sohbet oyundayken de çalışır. Güçlü bilgisayarlar için.',
  kucult: 'Görev çubuğuna küçülür, oyun kapanınca geri gelir.',
  kapat: 'Tamamen kapanır, belleği oyuna kalır (en çok FPS). Oyun kapanınca kendiliğinden açılır.',
};
function oyunAcilincaDeger() { return ayarlar.launcherUyusun ? 'kapat' : ayarlar.oyunAcilincaGizle ? 'kucult' : 'acik'; }
function oyunAcilincaDoldur() {
  const v = oyunAcilincaDeger();
  $('oyunAcilincaSec').value = v;
  yaz('oyunAcilincaAciklama', OYUN_ACILINCA_YAZI[v]);
}
// Oyunun içinden (KCZ Menü > Performans) değiştirilince seçim burada da güncellensin
api.ayarlarYenileDinle(async () => {
  ayarlar = await api.ayarlariGetir();
  oyunAcilincaDoldur();
  // Oyundaki Kayıt menüsünden (F9) değişen klip ayarları
  klipAyarDoldur();
});
$('oyunAcilincaSec').addEventListener('change', async (e) => {
  const v = e.target.value;
  ayarlar = await api.ayarlariKaydet({ launcherUyusun: v === 'kapat', oyunAcilincaGizle: v === 'kucult' });
  oyunAcilincaDoldur();
  bildirim('Ayarlar kaydedildi ✓');
});
$('yukleyiciSec').addEventListener('change', (e) => yukleyiciSec(e.target.value));
$('klasorBtn').addEventListener('click', () => api.klasoruAc());

/* =========================================================
   PERFORMANS
   ========================================================= */
const SEVIYE_AD = { cokdusuk: 'Çok düşük', dusuk: 'Düşük', orta: 'Orta', yuksek: 'Yüksek' };
/* ---------- Dil ---------- */
/** Parça parça kurulan yazılar için: her parçayı ayrı çevir (DOM çevirisi birleşik yazıyı tanımaz) */
const dilT = (s) => (window.DIL ? DIL.t(s) : s);
const KAPALI_SUNUCU = (window.DIL && { en: 'Offline', az: 'Oflayn', de: 'Offline' }[DIL.aktif]) || 'Kapalı';
$('dilSec').value = window.DIL ? DIL.aktif : 'tr';
$('dilSec').addEventListener('change', async (e) => {
  const yeni = ['en', 'az', 'de'].includes(e.target.value) ? e.target.value : 'tr';
  try { ayarlar = await api.ayarlariKaydet({ dil: yeni }); } catch { /* yine de değiştir */ }
  DIL.degistir(yeni);
});
let dilEsitlendi = false;
function dilEsitle() {
  if (dilEsitlendi || !window.DIL || !ayarlar) return;
  dilEsitlendi = true;
  DIL.esitle(ayarlar.dil, (d) => api.ayarlariKaydet({ dil: d }).then((a) => { ayarlar = a; }).catch(() => {}));
}

const PERFORMANS_ANAHTARLARI = [
  ['hafifSec', 'hafifMod'], ['sodiumSec', 'sodium'], ['ekranKartiSec', 'ekranKarti'], ['javaSec', 'javaAyar'],
  ['oncelikSec', 'oncelik'], ['gucSec', 'gucPlani'],
  ['gucluCekirdekSec', 'gucluCekirdek'], ['javaYeniSec', 'javaYeni'], ['dosyaIsitSec', 'dosyaIsit'], ['performansOzetiSec', 'performansOzeti'],
  ['otomatikAyarSec', 'otomatikAyar'],
];
// İşlemciye göre "Güçlü çekirdekleri kullan" açıklaması
let sistemBilgisi = null;
api.cekirdekBilgi().then((b) => {
  sistemBilgisi = b;
  if (!b) return;
  const yazi = b.tur === 'hibrit' ? `İşlemcin hibrit: oyun ${b.guclu} güçlü (P) çekirdekte çalışır, Windows'un oyunu yavaşlatması kapanır.`
    : b.tur === 'x3d' ? `İşlemcinde büyük önbellekli çekirdekler var: oyun bu ${b.guclu} çekirdekte çalışır.`
    : 'İşlemcinde ayrı güçlü çekirdek yok; sadece Windows\'un oyunu yavaşlatması (enerji kısıtlaması) kapanır.';
  yaz('cekirdekAciklama', yazi);
}).catch(() => {});
let tarama = null;

function performansDoldur() {
  for (const [id, k] of PERFORMANS_ANAHTARLARI) $(id).checked = !!ayarlar[k];
  istemciDoldur();
  document.querySelectorAll('#seviyeler .seviye').forEach((b) => {
    b.classList.toggle('aktif', b.dataset.seviye === ayarlar.performansSeviye);
    b.classList.toggle('onerilen', !!tarama && b.dataset.seviye === tarama.seviye);
  });
}

for (const [id, k] of PERFORMANS_ANAHTARLARI) {
  $(id).addEventListener('change', async (e) => {
    ayarlar = await api.ayarlariKaydet({ [k]: e.target.checked });
    bildirim('Ayarlar kaydedildi ✓');
  });
}

function taramaGoster(t) {
  const kap = $('taramaSonuc');
  kap.replaceChildren();
  for (const p of t.parcalar || []) {
    const satir = el('div', `tsatir ${p.durum}`);
    satir.append(el('i', 'nokta'), el('b', '', p.ad), el('span', '', p.deger));
    satir.title = p.deger;
    kap.append(satir);
  }
  const oneri = el('div', 'tarama-oneri');
  const yazi = el('div');
  yazi.append('Önerilen: ', el('b', '', `${SEVIYE_AD[t.seviye] || t.seviye} ayar`), ` · ${t.ram} GB RAM`);
  const btn = el('button', 'birincil kucuk', 'Uygula');
  btn.type = 'button';
  btn.addEventListener('click', () => seviyeUygula(t.seviye));
  oneri.append(yazi, btn);
  kap.append(oneri);
  for (const n of t.notlar || []) kap.append(el('div', 'tarama-not', `• ${n}`));
  kap.hidden = false;
}

$('taraBtn').addEventListener('click', async () => {
  const b = $('taraBtn');
  b.disabled = true; b.textContent = 'Taranıyor…';
  try {
    const t = await api.sistemiTara();
    if (!t || !t.ok) { bildirim((t && t.hata) || 'Sistem taranamadı.', true); return; }
    tarama = t;
    taramaGoster(t);
    performansDoldur();
    ayarlar = await api.ayarlariKaydet({ sistemZayif: t.seviye === 'dusuk' || t.seviye === 'cokdusuk' });
    hafifUygula();
  } catch (e) {
    bildirim('Sistem taranamadı.', true);
  } finally {
    b.disabled = false; b.textContent = 'Tekrar tara';
  }
});

// İlk açılış: hiç ayar seçilmemişse bilgisayarı bir kere tara; zayıfsa launcher kendiliğinden hafiflesin
setTimeout(async () => {
  if (ayarlar.performansSeviye || ayarlar.sistemZayif != null || oyunDurumu === 'acik') return;
  try {
    const t = await api.sistemiTara();
    if (!t || !t.ok) return;
    tarama = t;
    const zayif = t.seviye === 'dusuk' || t.seviye === 'cokdusuk';
    ayarlar = await api.ayarlariKaydet({ sistemZayif: zayif });
    hafifUygula();
    if (zayif) bildirim('Bilgisayarın zayıf görünüyor: launcher hafif moda geçti, bir sonraki açılışta tamamen hafifler. Ayarlar > Performans\'tan değiştirebilirsin.');
  } catch { /* tarama olmadı, sonra tekrar denenir */ }
}, 6000);

async function seviyeUygula(seviye) {
  const butonlar = document.querySelectorAll('#seviyeler .seviye');
  butonlar.forEach((b) => { b.disabled = true; });
  try {
    const r = await api.performansUygula(seviye);
    if (!r || !r.ok) { bildirim((r && r.hata) || 'Ayar uygulanamadı.', true); return; }
    ayarlar = r.ayarlar;
    oyunAyarlariniDoldur();
    hafifUygula();
    bildirim(`${SEVIYE_AD[seviye]} ayar uygulandı ✓`);
  } catch (e) {
    bildirim('Ayar uygulanamadı.', true);
  } finally {
    butonlar.forEach((b) => { b.disabled = false; });
  }
}
document.querySelectorAll('#seviyeler .seviye').forEach((b) => {
  b.addEventListener('click', () => seviyeUygula(b.dataset.seviye));
});

/* =========================================================
   KCZ CLIENT (oyun içi menü) ve eklentiler
   ========================================================= */
let istemciSurumleri = [];
api.istemciBilgi().then((b) => {
  istemciSurumleri = (b && b.surumler) || [];
  if (b && b.isletim === 'linux') linuxIcinDuzenle();
  istemciDoldur();
}).catch(() => {});

/* Linux: Edge/Windows'a özel yazılar ve ayarlar */
function linuxIcinDuzenle() {
  LINUX = true;
  document.body.dataset.isletim = 'linux';
  const g = $('girisTarayiciBtn');
  if (g) g.textContent = 'Tarayıcıyla giriş yap';
  document.querySelectorAll('.kucuk-not, .soluk').forEach((n) => {
    if (/Edge|Windows/.test(n.textContent)) {
      n.innerHTML = n.innerHTML
        .replace(/Windows'taki Microsoft hesabın Edge'de açıksa/g, 'Microsoft hesabın tarayıcında açıksa')
        .replace(/<b>Edge<\/b>'de/g, 'tarayıcında')
        .replace(/Edge'de/g, 'tarayıcıda')
        .replace(/, Windows Hello/g, '');
    }
  });
  const oncelik = $('oncelikSec');
  if (oncelik) oncelik.closest('.ayar-kart').hidden = true;
  const guc = $('gucSec');
  if (guc) guc.closest('.ayar-kart').querySelector('small').textContent = 'Oyun açıkken güç profilini "performance" yapar (powerprofilesctl), oyun kapanınca eski haline döner.';
}

function istemciDoldur() {
  const i = ayarlar.istemci || {};
  $('istAcikSec').checked = !!i.acik;
  document.querySelectorAll('[data-ist]').forEach((x) => { x.checked = !!i[x.dataset.ist]; });
  $('istZoomKat').value = String(Math.round(i.zoomKat || 4));
  $('istZoomBas').value = String(i.zoomBaslangic || 3);
  $('istKonum').value = i.konum === 'sag-ust' ? 'sag-ust' : 'sol-ust';
  $('istPetSiniri').value = String([4, 8, 12, 24].includes(i.petSiniri) ? i.petSiniri : 8);
  if ($('ramDeger')) yaz('ramDeger', i.otomatikRam !== false ? 'Otomatik' : `${ayarlar.ram} GB`);
  $('istAkilliFps').value = ['hz', 'pil'].includes(i.akilliFps) ? i.akilliFps : 'kapali';
  $('istAyarlar').classList.toggle('kapali', !i.acik);
  const destek = istemciSurumleri.length
    ? `Minecraft ${istemciSurumleri.join(', ')} · Fabric/Quilt (Vanilla dahil).`
    : 'Bu derlemede oyun içi menü yok (derleme kaydına bak).';
  $('istemciAciklama').textContent = `Oyunda Esc > KCZ Menü. Buradaki ayarlar orada da aynı, tema da. ${destek}`;
}

async function istemciKaydet(degisim) {
  const yeni = { ...(ayarlar.istemci || {}), ...degisim };
  ayarlar = await api.ayarlariKaydet({ istemci: yeni });
  istemciDoldur();
  bildirim('Ayarlar kaydedildi ✓');
}
$('istAcikSec').addEventListener('change', (e) => istemciKaydet({ acik: e.target.checked }));
// Düşük sistem ve Güçlü sistem aynı anda açık olmaz
async function sistemSec(ad, acik) {
  const degisim = { [ad]: acik };
  if (acik) degisim[ad === 'dusukSistem' ? 'gucluSistem' : 'dusukSistem'] = false;
  await istemciKaydet(degisim);
}
document.querySelectorAll('[data-ist]').forEach((x) => {
  x.addEventListener('change', (e) => {
    if (x.dataset.ist === 'shader' && e.target.checked && !(ayarlar.istemci || {}).shaderPaketi) {
      e.target.checked = false;
      bildirim('Önce Modlar > Shader\'dan bir shader indir.', true);
      return;
    }
    if (x.dataset.ist === 'shader' && e.target.checked && tarama && (tarama.seviye === 'dusuk' || tarama.seviye === 'cokdusuk')) {
      bildirim('Uyarı: bilgisayarın shader için zayıf görünüyor, FPS düşebilir.', true);
    }
    if (x.dataset.ist === 'dusukSistem' || x.dataset.ist === 'gucluSistem') { sistemSec(x.dataset.ist, e.target.checked); return; }
    istemciKaydet({ [x.dataset.ist]: e.target.checked });
  });
});
$('istZoomKat').addEventListener('change', (e) => istemciKaydet({ zoomKat: Number(e.target.value) }));
$('istZoomBas').addEventListener('change', (e) => istemciKaydet({ zoomBaslangic: Number(e.target.value) }));
$('istPetSiniri').addEventListener('change', (e) => istemciKaydet({ petSiniri: Number(e.target.value) }));
$('istKonum').addEventListener('change', (e) => istemciKaydet({ konum: e.target.value }));
$('istAkilliFps').addEventListener('change', (e) => istemciKaydet({ akilliFps: e.target.value }));

/* ---------- Tepsi ve yedek ---------- */
$('tepsiSec').addEventListener('change', async (e) => {
  ayarlar = await api.ayarlariKaydet({ tepsiyeKucult: e.target.checked });
  bildirim(e.target.checked ? 'Kapatınca saatin yanındaki simgeye küçülecek ✓' : 'Kapatınca tamamen kapanacak ✓');
});
$('yedekSec').addEventListener('change', async (e) => {
  ayarlar = await api.ayarlariKaydet({ dunyaYedek: e.target.checked });
  bildirim('Ayarlar kaydedildi ✓');
});
$('yedekBtn').addEventListener('click', () => api.yedekKlasoru());

/* ---------- Profil paylaşma kodu ---------- */
$('pfKodKopyala').addEventListener('click', async () => {
  if (!pfDuzenlenen) return;
  const r = await api.profilKodu(pfDuzenlenen.id);
  if (!r || !r.ok) { bildirim((r && r.hata) || 'Kod oluşturulamadı.', true); return; }
  await api.panoyaYaz(r.kod);
  bildirim('Paylaşma kodu kopyalandı ✓ Arkadaşın Profil ekle > Kodla ekle\'ye yapıştırsın.');
});
$('pfKodEkle').addEventListener('click', async () => {
  const kod = $('pfKodGir').value.trim();
  if (!kod) { $('pfKodGir').focus(); return; }
  const r = await api.profilKodEkle(kod);
  if (!r || !r.ok) { bildirim((r && r.hata) || 'Kod eklenemedi.', true); return; }
  ayarlar = await api.ayarlariGetir();
  $('profilForm').hidden = true;
  sunuculariCiz();
  bildirim(r.modSayisi ? `${r.ad} eklendi ✓ ${r.modSayisi} mod arka planda kuruluyor…` : `${r.ad} eklendi ✓`);
});
$('pfKodGir').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('pfKodEkle').click(); });

/* ---------- Kayıt (log) ---------- */
const logSatirlari = [];
api.logDinle((m) => {
  if (!m) return;
  logSatirlari.push(m);
  if (logSatirlari.length > 500) logSatirlari.splice(0, logSatirlari.length - 500);
  const pre = $('log');
  pre.textContent = logSatirlari.join('\n');
  pre.scrollTop = pre.scrollHeight;
});

/* =========================================================
   GÜNCELLEME (sol üstteki buton)
   ========================================================= */
let guncelleme = { tur: 'bilinmiyor' };
function guncellemeGoster(d) {
  guncelleme = d || guncelleme;
  const b = $('guncelleBtn');
  const goster = ['var', 'iniyor', 'hazir'].includes(guncelleme.tur);
  b.hidden = !goster;
  $('logoYazi').hidden = goster;
  $('logoResim').hidden = goster;
  b.classList.toggle('iniyor', guncelleme.tur === 'iniyor');
  let dolum = b.querySelector('.dolum');
  if (guncelleme.tur === 'iniyor') {
    if (!dolum) { dolum = el('i', 'dolum'); b.prepend(dolum); }
    dolum.style.width = (guncelleme.yuzde || 0) + '%';
    yaz('guncelleYazi', `%${guncelleme.yuzde || 0}`);
    b.disabled = true;
  } else {
    if (dolum) dolum.remove();
    b.disabled = false;
    yaz('guncelleYazi', guncelleme.tur === 'hazir' ? 'Kur' : 'Güncelle');
  }
  b.title = guncelleme.tur === 'hazir' ? `${guncelleme.surum} indi. Kurmak için tıkla, launcher yeniden açılır.` : `Yeni sürüm: ${guncelleme.surum || ''}`;
  const yazi = {
    bilinmiyor: 'Güncellemeler otomatik denetlenir.',
    bakiliyor: 'Yeni sürüm var mı diye bakılıyor…',
    yok: 'En son sürümü kullanıyorsun ✓',
    var: guncelleme.beta ? `Yeni beta sürümü var: ${guncelleme.surum}. Sol üstteki Güncelle'ye bas.` : `Yeni sürüm var: ${guncelleme.surum}. Sol üstteki Güncelle'ye bas.`,
    iniyor: `Yeni sürüm iniyor… %${guncelleme.yuzde || 0}`,
    hazir: `${guncelleme.surum} indi. Sol üstteki "Kur"a bas, launcher yeniden açılır.`,
    hata: `Güncelleme denetlenemedi: ${guncelleme.hata || ''}`,
    gelistirme: 'Güncelleme sadece kurulu launcher\'da çalışır (şu an deneme modundasın).'
  }[guncelleme.tur] || '';
  yaz('guncelleDurum', yazi);
}
api.guncellemeDinle((d) => {
  const once = guncelleme.tur;
  guncellemeGoster(d);
  if (d.tur === 'var' && once !== 'var') bildirim(d.beta ? `Yeni beta sürümü var: ${d.surum}. Sol üstteki Güncelle'ye bas.` : `Yeni sürüm var: ${d.surum}. Sol üstteki Güncelle'ye bas.`);
  if (d.tur === 'hazir' && once !== 'hazir') bildirim(`${d.surum} indi. Sol üstteki "Kur"a bas, launcher yeniden açılır.`);
});
$('guncelleBtn').addEventListener('click', async () => {
  if (guncelleme.tur === 'var') {
    const r = await api.guncellemeIndir();
    if (!r.ok) bildirim(r.hata, true);
  } else if (guncelleme.tur === 'hazir') {
    const r = await api.guncellemeKur();
    if (!r.ok) bildirim(r.hata, true);
  }
});
$('denetleBtn').addEventListener('click', () => api.guncellemeDenetle());

/* =========================================================
   ÖNERİ / HATA BİLDİR
   ========================================================= */
let bildirTur = 'oneri';
const BILDIR_IPUCU = { oneri: 'Ne eklenmesini istersin?', hata: 'Ne oldu? Ne yapıyordun, ne olmasını bekliyordun?' };
document.querySelectorAll('#bildirTur .filtre').forEach((b) => b.addEventListener('click', () => {
  bildirTur = b.dataset.tur;
  document.querySelectorAll('#bildirTur .filtre').forEach((x) => x.classList.toggle('aktif', x === b));
  $('bildirMetin').placeholder = BILDIR_IPUCU[bildirTur];
}));
$('bildirMetin').addEventListener('input', () => yaz('bildirSayac', `${$('bildirMetin').value.length} / 2000`));
$('bildirGonder').addEventListener('click', async () => {
  const metin = $('bildirMetin').value.trim();
  if (metin.length < 3) { bildirim('Biraz daha yaz.', true); return; }
  const b = $('bildirGonder');
  b.disabled = true; b.textContent = 'Gönderiliyor…';
  const r = await api.oneriGonder(bildirTur, metin, $('bildirIletisim').value);
  b.disabled = false; b.textContent = 'Gönder';
  if (!r.ok) { bildirim(r.hata, true); return; }
  $('bildirMetin').value = ''; yaz('bildirSayac', '0 / 2000');
  bildirim(bildirTur === 'hata' ? 'Teşekkürler! Hatayı aldık, bakacağız.' : 'Teşekkürler! Önerin bize ulaştı.');
});

/* ---------- Yönetici girişi ---------- */
let yonetici = null;
function yoneticiGoster(d) {
  yonetici = d && d.eposta !== undefined ? d : null;
  $('yonetimSekme').hidden = !yonetici;
  $('yoneticiGirisAc').textContent = yonetici ? 'Yönetim paneline git' : 'Yönetici girişi';
  if (!yonetici && document.querySelector('#sayfa-yonetim.aktif')) sayfaAc('bildir');
}
$('yoneticiGirisAc').addEventListener('click', () => {
  if (yonetici) { sayfaAc('yonetim'); return; }
  $('yoneticiGiris').hidden = !$('yoneticiGiris').hidden;
  if (!$('yoneticiGiris').hidden) $('ygEposta').focus();
});
function ygAdim(n) { $('ygAdim1').hidden = n !== 1; $('ygAdim2').hidden = n !== 2; if (n === 2) $('ygKod').focus(); }
$('ygKodIste').addEventListener('click', async () => {
  const e = $('ygEposta').value.trim();
  if (!e.includes('@')) { yaz('ygDurum', 'E-posta adresini yaz.'); return; }
  // KCZ Core mail göndermez: tek kullanımlık kod sunucudan alınır (araclar/giris-kodu.js)
  ygAdim(2);
  yaz('ygDurum', 'KCZ Core sunucusundan aldığın 8 haneli giriş kodunu yaz. Kod 10 dakika geçerli.');
});
api.yoneticiGirisDinle((r) => {
  if (!r.ok) { yaz('ygDurum', r.hata); bildirim(r.hata, true); return; }
  yaz('ygDurum', ''); $('yoneticiGiris').hidden = true;
  yoneticiGoster(r.veri);
  bildirim('Yönetim paneline giriş yapıldı.');
  sayfaAc('yonetim');
});
$('ygGiris').addEventListener('click', async () => {
  $('ygGiris').disabled = true; yaz('ygDurum', 'Kontrol ediliyor…');
  const r = await api.yoneticiKodDogrula($('ygEposta').value, $('ygKod').value);
  $('ygGiris').disabled = false;
  if (!r.ok) { yaz('ygDurum', r.hata); return; }
  yaz('ygDurum', ''); $('ygKod').value = ''; ygAdim(1); $('yoneticiGiris').hidden = true;
  yoneticiGoster(r.veri);
  sayfaAc('yonetim');
});
$('ygKod').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('ygGiris').click(); });
$('ygEposta').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('ygKodIste').click(); });
$('ygGeri').addEventListener('click', () => { ygAdim(1); yaz('ygDurum', ''); });

/* ---------- Yönetim paneli ---------- */
let ypOneriler = [];
let ypFiltre = 'yeni';
let ypZamanlayici = null;
const ypSayi = (n) => (n == null ? "–" : Number(n).toLocaleString("tr-TR"));

function panelHata(r) {
  if (r.hata === 'OTURUM' || /Yetkin yok/.test(r.hata || '')) {
    api.yoneticiCikis(); yoneticiGoster(null);
    bildirim('Yönetici oturumu kapandı, tekrar giriş yap.', true);
    return true;
  }
  bildirim(r.hata, true);
  return false;
}

async function panelYukle() {
  if (!yonetici) return;
  yaz('ypHesap', yonetici.eposta ? `${yonetici.eposta} olarak giriş yaptın` : '');
  const [ist, on, yon] = await Promise.all([api.yoneticiIstatistik(), api.yoneticiOneriler(), api.yoneticiListesi()]);
  if (!ist.ok) { panelHata(ist); return; }
  istatistikCiz(ist.veri || {});
  if (on.ok) { ypOneriler = Array.isArray(on.veri) ? on.veri : []; onerileriCiz(); }
  if (yon.ok) yoneticileriCiz(Array.isArray(yon.veri) ? yon.veri : []);
  panelDuyurulariYukle();
  ypSurumleriYukle();
  // Panel açıkken aktif sayısı 30 sn'de bir tazelenir; sayfadan çıkınca durur
  clearInterval(ypZamanlayici);
  ypZamanlayici = setInterval(async () => {
    if (!document.querySelector('#sayfa-yonetim.aktif') || document.hidden) { clearInterval(ypZamanlayici); return; }
    const r = await api.yoneticiIstatistik();
    if (r.ok) istatistikCiz(r.veri || {});
  }, 30000);
}

function istatistikCiz(d) {
  yaz('ypAktif', ypSayi(d.aktif));
  yaz('ypIndirme', ypSayi(d.indirme));
  yaz('ypToplam', ypSayi(d.toplam));
  yaz('ypGun', ypSayi(d.gun));
  yaz('ypHafta', ypSayi(d.hafta));
  yaz('ypYeni', ypSayi(d.yeni_hafta));
  yaz('ypYeniSayi', String(d.yeni_oneri || 0));
  $('yonetimNokta').hidden = !(d.yeni_oneri > 0);

  const g = $('ypGrafik'); g.textContent = '';
  const gunler = Array.isArray(d.gunluk) ? d.gunluk : [];
  const enCok = Math.max(1, ...gunler.map((x) => x.n || 0));
  gunler.forEach((x) => {
    const c = el('div', 'yp-cubuk');
    c.title = `${tarihYaz(x.gun)}: ${x.n} kişi`;
    c.append(el('em', '', String(x.n || 0)));
    const i = el('i'); i.style.height = `${Math.round(((x.n || 0) / enCok) * 100)}%`;
    c.append(i, el('span', '', String(new Date(x.gun).getDate())));
    g.append(c);
  });

  const dg = $('ypDagilim'); dg.textContent = '';
  const ekle = (onEk, nesne) => Object.entries(nesne || {}).sort((a, b) => b[1] - a[1]).forEach(([k, n]) => {
    const s = el('span', '', `${onEk}${k} `); s.append(el('b', '', String(n))); dg.append(s);
  });
  ekle('', d.sistemler);
  ekle('v', d.surumler);
}

function onerileriCiz() {
  const l = $('ypListe'); l.textContent = '';
  const liste = ypOneriler.filter((o) => ({
    yeni: o.durum === 'yeni', hepsi: true, hata: o.tur === 'hata', oneri: o.tur === 'oneri', cozuldu: o.durum === 'cozuldu',
  })[ypFiltre]);
  if (!liste.length) { l.append(el('div', 'bos', ypFiltre === 'yeni' ? 'Yeni bildirim yok.' : 'Burada bir şey yok.')); return; }
  liste.forEach((o) => {
    const k = el('div', `yp-oneri ${o.durum}`);
    const ust = el('div', 'yp-oneri-ust');
    ust.append(el('span', `etiket ${o.tur}`, o.tur === 'hata' ? 'Hata' : 'Öneri'));
    const z = new Date(o.zaman);
    ust.append(el('span', '', `${z.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' })} ${z.toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })}`));
    ust.append(el('span', '', [o.surum && `v${o.surum}`, o.os].filter(Boolean).join(' · ')));
    k.append(ust, el('p', '', o.metin));
    const alt = el('div', 'yp-oneri-alt');
    alt.append(el('span', 'iletisim', o.iletisim ? `İletişim: ${o.iletisim}` : ''));
    const dugme = (yazi, durum, sinif = 'ikincil') => {
      const b = el('button', sinif, yazi);
      b.addEventListener('click', async () => {
        if (durum === 'sil' && !b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; return; }
        b.disabled = true;
        const r = await api.yoneticiOneriDurum(o.id, durum);
        if (!r.ok) { b.disabled = false; panelHata(r); return; }
        if (durum === 'sil') ypOneriler = ypOneriler.filter((x) => x.id !== o.id); else o.durum = durum;
        yaz('ypYeniSayi', String(ypOneriler.filter((x) => x.durum === 'yeni').length));
        $('yonetimNokta').hidden = !ypOneriler.some((x) => x.durum === 'yeni');
        onerileriCiz();
      });
      alt.append(b);
    };
    if (o.kayit) {
      const kb = el('button', 'ikincil', 'Kaydı gör');
      kb.addEventListener('click', async () => {
        kb.disabled = true;
        const r = await api.yoneticiOneriKaydi(o.id);
        kb.disabled = false;
        if (!r.ok) { panelHata(r); return; }
        $('kayitMetin').textContent = r.veri || '(kayıt boş)';
        $('kayitPerde').hidden = false;
      });
      alt.append(kb);
    }
    if (o.durum === 'yeni') dugme('Okundu', 'okundu');
    if (o.durum !== 'cozuldu') dugme('Çözüldü', 'cozuldu', 'birincil');
    else dugme('Geri aç', 'okundu');
    dugme('Sil', 'sil');
    k.append(alt);
    l.append(k);
  });
}
document.querySelectorAll('#ypFiltre .filtre').forEach((b) => b.addEventListener('click', () => {
  ypFiltre = b.dataset.f;
  document.querySelectorAll('#ypFiltre .filtre').forEach((x) => x.classList.toggle('aktif', x === b));
  onerileriCiz();
}));

function yoneticileriCiz(liste) {
  const k = $('ypYoneticiler'); k.textContent = '';
  liste.forEach((y) => {
    const s = el('div', 'yp-yonetici');
    const sol = el('div'); sol.append(el('div', '', y.eposta));
    if (y.ekleyen && y.ekleyen !== 'kurulum') sol.append(el('small', '', `${y.ekleyen} ekledi`));
    s.append(sol);
    if (yonetici && y.eposta !== String(yonetici.eposta || '').toLowerCase()) {
      const b = el('button', 'bag', 'Kaldır');
      b.addEventListener('click', async () => {
        if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; return; }
        const r = await api.yoneticiKaldir(y.eposta);
        if (!r.ok) { panelHata(r); return; }
        const l = await api.yoneticiListesi(); if (l.ok) yoneticileriCiz(l.veri || []);
      });
      s.append(b);
    } else s.append(el('small', '', 'sen'));
    k.append(s);
  });
}
$('ypDavet').addEventListener('click', async () => {
  const e = $('ypDavetEposta').value.trim();
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(e)) { bildirim('Geçerli bir e-posta adresi yaz.', true); return; }
  $('ypDavet').disabled = true;
  const r = await api.yoneticiDavet(e);
  $('ypDavet').disabled = false;
  if (!r.ok) { panelHata(r); return; }
  $('ypDavetEposta').value = '';
  bildirim(`${e} yöneticilere eklendi. Launcher'da Öneri sayfasındaki "Yönetici girişi"nden girebilir.`);
  const l = await api.yoneticiListesi(); if (l.ok) yoneticileriCiz(l.veri || []);
});
/* ---------- Sürüm yayınlama ve beta ---------- */
let ypSurumler = [];
let ypEminZaman = null;
function surumKarsilastir(a, b) {
  const x = a.split('.').map(Number), y = b.split('.').map(Number);
  for (let i = 0; i < 3; i++) if (x[i] !== y[i]) return x[i] - y[i];
  return 0;
}
function yayinDugmesi() {
  clearTimeout(ypEminZaman);
  const b = $('ypSurumYayinla'), s = ypSurumler.find((x) => x.surum === $('ypSurumSec').value);
  b.classList.remove('emin');
  b.textContent = 'Herkese yayınla';
  b.disabled = !s || !s.hazir;
  $('ypSurumNot').hidden = !(s && s.notlar);
  $('ypSurumNot').textContent = s ? s.notlar : '';
  yaz('ypSurumDurum', !s ? 'Yayınlanacak yeni sürüm yok.'
    : !s.hazir ? 'Bu sürümün dosyaları henüz tamam değil.'
      : !s.linux ? 'Linux dosyası henüz yok. Şimdi yayınlarsan Linux kullananlar bitene kadar güncelleyemez.' : '');
}
function surumleriCiz(d) {
  const canli = String(d.canli || '');
  ypSurumler = [];
  yaz('ypCanliSurum', canli || '–');
  const sec = $('ypSurumSec'); sec.textContent = '';
  let eski = 0;
  (d.surumler || []).forEach((s) => {
    const fark = surumKarsilastir(s.surum, canli);
    // Yayındaki ve eski sürümler görünür ama seçilemez
    if (fark < 0 && ++eski > 5) return;
    const o = el('option', '', fark > 0 ? `${s.surum} · beta` : fark === 0 ? `${s.surum} · şu an yayında` : `${s.surum} · eski`);
    o.value = s.surum;
    o.disabled = fark <= 0;
    if (fark > 0) ypSurumler.push(s);
    sec.append(o);
  });
  sec.disabled = !ypSurumler.length;
  sec.value = ypSurumler.length ? ypSurumler[0].surum : canli;
  yayinDugmesi();
}
function betaKisileriCiz(liste) {
  const k = $('ypBetaKisiler'); k.textContent = '';
  if (!liste.length) { k.append(el('small', 'bos-yazi', 'Henüz kimseye izin vermedin.')); return; }
  liste.forEach((x) => {
    const s = el('div', 'yp-yonetici'), sol = el('div');
    sol.append(el('div', '', x.isim ? `${x.isim} · ${x.kod}` : x.kod));
    if (x.ekleyen) sol.append(el('small', '', `${x.ekleyen} ekledi`));
    const b = el('button', 'bag', 'Kaldır');
    b.addEventListener('click', async () => {
      if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; return; }
      b.disabled = true;
      const r = await api.yoneticiBetaSil(x.kod);
      if (!r.ok) { b.disabled = false; panelHata(r); return; }
      betaKisileriCiz(r.veri.kisiler || []);
    });
    s.append(sol, b);
    k.append(s);
  });
}
async function ypSurumleriYukle() {
  const r = await api.yoneticiSurumler();
  if (!r.ok) {
    ypSurumler = [];
    $('ypSurumSec').textContent = ''; $('ypSurumSec').disabled = true;
    yayinDugmesi();
    yaz('ypCanliSurum', '–');
    yaz('ypSurumDurum', r.hata === 'OTURUM' ? 'Yönetici oturumu kapandı, tekrar giriş yap.' : r.hata);
    return;
  }
  surumleriCiz(r.veri || {});
  betaKisileriCiz((r.veri && r.veri.kisiler) || []);
}
$('ypSurumSec').addEventListener('change', yayinDugmesi);
$('ypSurumYayinla').addEventListener('click', async () => {
  const b = $('ypSurumYayinla'), surum = $('ypSurumSec').value;
  if (!b.classList.contains('emin')) {
    b.classList.add('emin'); b.textContent = `Evet, ${surum} herkese gitsin`;
    ypEminZaman = setTimeout(yayinDugmesi, 6000);
    return;
  }
  clearTimeout(ypEminZaman);
  b.disabled = true; $('ypSurumSec').disabled = true; b.textContent = 'Yayınlanıyor…';
  const r = await api.yoneticiSurumYayinla(surum);
  if (r.ok) bildirim(`${surum} herkese yayınlandı.`); else panelHata(r);
  ypSurumleriYukle();
});
$('ypBetaEkle').addEventListener('click', async () => {
  const kod = $('ypBetaKod').value.replace(/\D/g, '');
  if (kod.length !== 6) { bildirim('Oyuncunun 6 haneli ID\'sini yaz.', true); return; }
  $('ypBetaEkle').disabled = true;
  const r = await api.yoneticiBetaEkle(kod, $('ypBetaIsim').value.trim());
  $('ypBetaEkle').disabled = false;
  if (!r.ok) { panelHata(r); return; }
  $('ypBetaKod').value = ''; $('ypBetaIsim').value = '';
  betaKisileriCiz(r.veri.kisiler || []);
  bildirim(`${kod} artık beta sürümleri alabilir.`);
});
$('ypIdVer').addEventListener('click', async () => {
  const eski = $('ypIdEski').value.replace(/\D/g, ''), yeni = $('ypIdYeni').value.replace(/\D/g, '');
  if (eski.length !== 6 || yeni.length !== 6) { bildirim('İki ID de 6 haneli olmalı.', true); return; }
  $('ypIdVer').disabled = true;
  const r = await api.yoneticiIdVer(eski, yeni);
  $('ypIdVer').disabled = false;
  if (!r.ok) { bildirim(r.hata || 'ID değiştirilemedi.', true); return; }
  $('ypIdEski').value = ''; $('ypIdYeni').value = '';
  bildirim(`${r.veri || 'Oyuncu'} artık ${yeni} ID'sini kullanıyor.`);
  // Kendi ID'mse hemen görünsün
  if (benimKod === eski) { kimlikYukle(); arkadaslariYukle(); }
});
$('ypYenile').addEventListener('click', panelYukle);
$('ypCikis').addEventListener('click', async () => { await api.yoneticiCikis(); yoneticiGoster(null); sayfaAc('bildir'); });

$('durumPaylasSec').addEventListener('change', async (e) => {
  ayarlar = await api.ayarlariKaydet({ durumPaylas: e.target.checked });
});
$('discordSec').addEventListener('change', async (e) => {
  ayarlar = await api.ayarlariKaydet({ discordDurum: e.target.checked });
});
$('istatistikSec').addEventListener('change', async (e) => {
  ayarlar = await api.ayarlariKaydet({ istatistikGonder: e.target.checked });
});
/* Gizlilik izni: yeni ve eski kullanıcılara bir kez sorulur; cevaplanana kadar hiçbiri gönderilmez */
function izinSor() {
  if (ayarlar.izinSoruldu) return;
  $('izinPerde').hidden = false;
  $('izinTamam').focus();
}
$('izinTamam').addEventListener('click', async () => {
  ayarlar = await api.ayarlariKaydet({
    izinSoruldu: true, durumPaylas: $('izinDurum').checked, istatistikGonder: $('izinSayim').checked,
  });
  $('durumPaylasSec').checked = !!ayarlar.durumPaylas;
  $('istatistikSec').checked = !!ayarlar.istatistikGonder;
  $('izinPerde').hidden = true;
});

// Sunucu bağlı değilse öneri sayfası bunu söyler; kayıtlı yönetici oturumu varsa sekme açılır
api.sunucuBagli().then((b) => {
  if (!b) {
    $('bildirGonder').disabled = true;
    $('bildirGonder').title = 'Sunucu henüz bağlanmadı';
    $('yoneticiGirisAc').hidden = true;
    return;
  }
  api.yoneticiDurum().then(yoneticiGoster);
});

/* =========================================================
   ÇÖKME YAKALAYICI
   ========================================================= */
let sonCokme = null;
function cokmeGoster(c) {
  sonCokme = c;
  yaz('cokmeBaslik', c.baslik || 'Oyun çöktü');
  yaz('cokmeAciklama', c.aciklama || '');
  yaz('cokmeOneri', c.oneri || '');
  $('cokmeNot').value = '';
  $('cokmeBildir').disabled = false; $('cokmeBildir').textContent = 'Hatayı bildir';
  $('cokmeOnar').disabled = false; $('cokmeOnar').textContent = 'Onar';
  $('cokmeRapor').hidden = !c.rapor;
  // Suçlu mod bulunduysa: "Şu mod çökertti" + tek tuşla kapatıp aynı şekilde tekrar aç
  const m = c.mod && c.mod.kapatilabilir ? c.mod : null;
  $('cokmeMod').hidden = !m;
  if (m) {
    yaz('cokmeModAd', m.ad || m.id);
    $('cokmeModKapat').disabled = false; $('cokmeModKapat').textContent = 'Kapat ve tekrar aç';
  }
  $('cokmePerde').hidden = false;
  sonHata = '';
}
$('cokmeModKapat').addEventListener('click', async () => {
  const m = sonCokme && sonCokme.mod;
  if (!m) return;
  const b = $('cokmeModKapat');
  b.disabled = true; b.textContent = 'Kapatılıyor…';
  const r = await api.cokmeModuKapat(m.id);
  if (!r.ok) { b.disabled = false; b.textContent = 'Kapat ve tekrar aç'; bildirim(r.hata, true); return; }
  $('cokmePerde').hidden = true;
  bildirim(`${r.veri.ad} kapatıldı. Geri açmak için: ${r.veri.nerede}.`);
  kapaliModlariCiz();
  sonAcilisiTekrarla(false);
});

/** Ayarlar > Oyun: çökme penceresinden kapatılan launcher modları (KCZ Optimizasyon / eklentiler) */
async function kapaliModlariCiz() {
  const kutu = $('kapaliModlar');
  if (!kutu) return;
  const l = await api.kapaliModlarListe();
  const liste = Array.isArray(l) ? l : [];
  kutu.hidden = !liste.length;
  const yer = $('kapaliModListe');
  yer.innerHTML = '';
  for (const m of liste) {
    const s = document.createElement('div');
    s.className = 'kapali-mod';
    const ad = document.createElement('span');
    ad.textContent = m.ad || m.id;
    const ac = document.createElement('button');
    ac.className = 'ikincil kucuk';
    ac.textContent = 'Aç';
    ac.addEventListener('click', async () => {
      ac.disabled = true;
      await api.kapaliModAc(m.id);
      bildirim(`${m.ad || m.id} tekrar açıldı. Oyunun bir sonraki açılışında yüklenir.`);
      kapaliModlariCiz();
    });
    s.append(ad, ac);
    yer.append(s);
  }
}
kapaliModlariCiz();
// Kurulu mod paketlerinin güncellemesi var mı? (açılıştan biraz sonra, bir kez)
setTimeout(() => { if ((ayarlar.profiller || []).some((p) => p.paket)) paketGuncellemeleriBak(); }, 6000);
$('cokmeBildir').addEventListener('click', async () => {
  const b = $('cokmeBildir');
  b.disabled = true; b.textContent = 'Gönderiliyor…';
  const r = await api.cokmeBildir($('cokmeNot').value, sonCokme ? sonCokme.baslik : '');
  if (!r.ok) { b.disabled = false; b.textContent = 'Hatayı bildir'; bildirim(r.hata, true); return; }
  b.textContent = 'Gönderildi ✓';
  bildirim('Teşekkürler! Çökme kaydı bize ulaştı.');
  setTimeout(() => { $('cokmePerde').hidden = true; }, 900);
});
$('cokmeRapor').addEventListener('click', () => api.cokmeRaporuAc());
$('cokmeKapat').addEventListener('click', () => { $('cokmePerde').hidden = true; });
$('kayitKapat').addEventListener('click', () => { $('kayitPerde').hidden = true; });
$('kayitKopyala').addEventListener('click', () => { api.panoyaYaz($('kayitMetin').textContent); bildirim('Kayıt kopyalandı.'); });

/* =========================================================
   DUYURULAR
   ========================================================= */
function kapatilanDuyurular() {
  try { return JSON.parse(localStorage.getItem('kapatilanDuyurular') || '[]'); } catch { return []; }
}
async function duyurulariYukle() {
  let liste = [];
  try { liste = await api.duyurular(); } catch {}
  const kapali = kapatilanDuyurular();
  const d = (Array.isArray(liste) ? liste : []).find((x) => !kapali.includes(x.id));
  $('ustDuyuru').hidden = !d;
  if (!d) return;
  yaz('ustDuyuruMetin', d.metin);
  $('ustDuyuru').dataset.id = d.id;
}
$('ustDuyuruKapat').addEventListener('click', () => {
  const id = Number($('ustDuyuru').dataset.id);
  const k = kapatilanDuyurular(); k.push(id);
  try { localStorage.setItem('kapatilanDuyurular', JSON.stringify(k.slice(-50))); } catch {}
  duyurulariYukle();
});
// Açılışta ve 15 dakikada bir (oyun açıkken bakılmaz)
setTimeout(duyurulariYukle, 3000);
setInterval(() => { if (oyunDurumu !== 'acik' && !document.hidden) duyurulariYukle(); }, 15 * 60 * 1000);

async function panelDuyurulariYukle() {
  const r = await api.yoneticiDuyurular();
  const k = $('ypDuyurular'); k.textContent = '';
  if (!r.ok) { if (!/oneri_|duyuru_|function/.test(r.hata || '')) panelHata(r); else k.append(el('small', 'bos-yazi', 'Duyurular için veritabanı güncellemesi (guncelleme-2.sql) gerekiyor.')); return; }
  const liste = Array.isArray(r.veri) ? r.veri : [];
  if (!liste.length) { k.append(el('small', 'bos-yazi', 'Henüz duyuru yok.')); return; }
  liste.forEach((d) => {
    const s = el('div', 'yp-yonetici yp-duyuru');
    const sol = el('div');
    sol.append(el('p', '', d.metin));
    const bitti = d.bitis && new Date(d.bitis) < new Date();
    sol.append(el('small', '', `${tarihYaz(d.zaman)} · ${d.bitis ? (bitti ? 'süresi doldu' : 'bitiş ' + tarihYaz(d.bitis)) : 'süresiz'}`));
    const b = el('button', 'bag', 'Sil');
    b.addEventListener('click', async () => {
      if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; return; }
      const x = await api.yoneticiDuyuruSil(d.id);
      if (!x.ok) { panelHata(x); return; }
      panelDuyurulariYukle(); duyurulariYukle();
    });
    s.append(sol, b);
    k.append(s);
  });
}
$('ypDuyuruEkle').addEventListener('click', async () => {
  const m = $('ypDuyuruMetin').value.trim();
  if (m.length < 2) { bildirim('Duyuru metnini yaz.', true); return; }
  $('ypDuyuruEkle').disabled = true;
  const r = await api.yoneticiDuyuruEkle(m, $('ypDuyuruGun').value);
  $('ypDuyuruEkle').disabled = false;
  if (!r.ok) { panelHata(r); return; }
  $('ypDuyuruMetin').value = '';
  bildirim('Duyuru yayınlandı.');
  panelDuyurulariYukle(); duyurulariYukle();
});

/* =========================================================
   YENİ NELER VAR (güncellemeden sonra bir kez)
   ========================================================= */
(async function yenilikler() {
  try {
    const v = await api.uygulamaSurumu();
    let once = null;
    try { once = localStorage.getItem('sonGorulenSurum'); localStorage.setItem('sonGorulenSurum', v); } catch {}
    // İlk kurulumda gösterme; sadece sürüm değiştiyse
    if (!once || once === v) return;
    const r = await api.surumNotlari(v, once);
    if (!r.ok || !Array.isArray(r.veri) || !r.veri.length) return;
    const l = $('yeniListe'); l.textContent = '';
    r.veri.forEach((m) => l.append(el('li', '', m)));
    yaz('yeniSurum', 'v' + v);
    setTimeout(() => { $('yeniPerde').hidden = false; }, 1800);
  } catch {}
})();
$('yeniTamam').addEventListener('click', () => { $('yeniPerde').hidden = true; });

/* =========================================================
   EKRAN GÖRÜNTÜLERİ
   ========================================================= */
let galeriListe = [];
let galeriGosterilen = 0;
let galeriSecili = null;
const galeriUrl = new Map(); // ad -> blob adresi (bellekte tekrar okunmasın)
let galeriGozcu = null;
let galeriSekme = 'resim'; // 'resim' (ekran görüntüleri) ya da 'klip'
const klipResimUrl = new Map(); // klip adı -> küçük resim blob adresi
let klipGozcu = null;
let klipDurumSon = null;
let klipVurgula = null; // oyundan "Launcher'da düzenle" ile gelinen klibin adı

async function resimAdresi(ad) {
  if (galeriUrl.has(ad)) return galeriUrl.get(ad);
  const veri = await api.ekranGoruntusuOku(ad);
  const url = URL.createObjectURL(new Blob([veri], { type: 'image/png' }));
  galeriUrl.set(ad, url);
  return url;
}
function galeriTemizle() {
  galeriUrl.forEach((u) => URL.revokeObjectURL(u));
  galeriUrl.clear();
  klipResimUrl.forEach((u) => URL.revokeObjectURL(u));
  klipResimUrl.clear();
}
async function galeriYukle() {
  if (galeriSekme === 'klip') { klipYukle(); return; }
  galeriListe = await api.ekranGoruntuleri();
  galeriGosterilen = 0;
  $('galeri').textContent = '';
  if (!galeriListe.length) {
    $('galeri').append(el('div', 'bos', 'Henüz ekran görüntüsü yok. Oyunda F2\'ye bas.'));
    $('galeriDaha').hidden = true;
    return;
  }
  if (galeriGozcu) galeriGozcu.disconnect();
  // Resimler ekrana gelince okunur
  galeriGozcu = new IntersectionObserver((girdiler) => {
    girdiler.forEach(async (g) => {
      if (!g.isIntersecting) return;
      galeriGozcu.unobserve(g.target);
      const img = g.target.querySelector('img');
      try { img.src = await resimAdresi(g.target.dataset.ad); } catch {}
    });
  }, { root: $('sayfa-galeri'), rootMargin: '200px' });
  galeriDahaGoster();
}
function galeriDahaGoster() {
  const son = Math.min(galeriListe.length, galeriGosterilen + 40);
  for (let i = galeriGosterilen; i < son; i++) {
    const g = galeriListe[i];
    const b = el('button', 'galeri-oge');
    b.dataset.ad = g.ad;
    const img = el('img'); img.alt = g.ad; img.decoding = 'async';
    img.addEventListener('load', () => img.classList.add('yuklendi'));
    const t = new Date(g.zaman);
    b.append(img, el('span', '', `${t.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' })} ${t.toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })}`));
    b.addEventListener('click', () => galeriAc(g.ad));
    $('galeri').append(b);
    galeriGozcu.observe(b);
  }
  galeriGosterilen = son;
  $('galeriDaha').hidden = galeriGosterilen >= galeriListe.length;
}
async function galeriAc(ad) {
  galeriSecili = ad;
  yaz('galeriAd', ad);
  $('galeriSil').classList.remove('emin'); $('galeriSil').textContent = 'Sil';
  $('galeriResim').src = await resimAdresi(ad);
  $('galeriPerde').hidden = false;
}
$('galeriDaha').addEventListener('click', galeriDahaGoster);
// Galeriden arkadaşa gönder
$('galeriGonder').addEventListener('click', (e) => {
  e.stopPropagation();
  const m = $('galeriGonderMenu');
  if (!m.hidden) { m.hidden = true; return; }
  m.textContent = '';
  const ark = (arkSon || []).filter((x) => x.tur === 'arkadas');
  if (!ark.length) m.append(el('div', 'bos', 'Henüz arkadaşın yok.'));
  for (const a of ark) {
    const b = el('button', '', a.ad);
    b.addEventListener('click', async () => {
      m.hidden = true;
      const dosya = galeriSecili;
      if (await fotoGonderBasla(a.mc_uuid, dosya, null)) bildirim(`Fotoğraf ${a.ad} adlı arkadaşına gönderildi.`);
    });
    m.append(b);
  }
  m.hidden = false;
});
document.addEventListener('click', (e) => { if (!e.target.closest('#galeriGonderMenu, #galeriGonder')) $('galeriGonderMenu').hidden = true; });
$('galeriKlasor').addEventListener('click', () => (galeriSekme === 'klip' ? api.klipKlasor() : api.ekranGoruntusuKlasor()));
$('galeriKapat').addEventListener('click', () => { $('galeriPerde').hidden = true; });
$('galeriPerde').addEventListener('click', (e) => { if (e.target === $('galeriPerde')) $('galeriPerde').hidden = true; });
// Discord'a gönder: resim panoya kopyalanır, Discord uygulaması açılır, kullanıcı Ctrl+V ile yapıştırır
$('galeriDiscord').addEventListener('click', async () => {
  const r = await api.ekranGoruntusuKopyala(galeriSecili);
  if (!r.ok) { bildirim(r.hata, true); return; }
  api.disAc('discord://-/channels/@me');
  bildirim('Resim kopyalandı. Discord açılınca istediğin sohbete Ctrl+V ile yapıştır.');
});
$('galeriKopyala').addEventListener('click', async () => {
  const r = await api.ekranGoruntusuKopyala(galeriSecili);
  if (r.ok) bildirim('Panoya kopyalandı. Discord\'a Ctrl+V ile yapıştırabilirsin.'); else bildirim(r.hata, true);
});
$('galeriSil').addEventListener('click', async () => {
  const b = $('galeriSil');
  if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; return; }
  const r = await api.ekranGoruntusuSil(galeriSecili);
  if (!r.ok) { bildirim(r.hata, true); return; }
  const u = galeriUrl.get(galeriSecili); if (u) { URL.revokeObjectURL(u); galeriUrl.delete(galeriSecili); }
  $('galeriPerde').hidden = true;
  galeriYukle();
});

/* =========================================================
   KLİPLER: oyun açıkken launcher son 15/30/60 sn'yi hep tutar, oyunda F8 kaydeder (klip.rs).
   Klipler Videolar\KCZ Klipler'de; tek tıkla KCZ Editör'de açılır.
   ========================================================= */
function galeriSekmeAc(ad) {
  galeriSekme = ad;
  document.querySelectorAll('#galeriSekmeler .s2').forEach((b) => b.classList.toggle('aktif', b.dataset.galeriSekme === ad));
  const klip = ad === 'klip';
  yaz('galeriBaslik', klip ? 'Klipler' : 'Ekran görüntüleri');
  $('galeriAciklama').hidden = klip;
  $('galeri').hidden = klip;
  $('galeriDaha').hidden = true;
  $('klipBolum').hidden = !klip;
  galeriYukle();
}
document.querySelectorAll('#galeriSekmeler .s2').forEach((b) => b.addEventListener('click', () => galeriSekmeAc(b.dataset.galeriSekme)));

function klipSureYazi(sn) {
  const s = Math.max(0, Math.round(Number(sn) || 0));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}
async function klipResimAdresi(ad) {
  if (klipResimUrl.has(ad)) return klipResimUrl.get(ad);
  const veri = await api.klipResim(ad);
  const url = URL.createObjectURL(new Blob([veri], { type: 'image/jpeg' }));
  klipResimUrl.set(ad, url);
  return url;
}
async function klipYukle() {
  klipDurumCiz();
  let liste = [];
  try { liste = await api.klipler(); } catch { /* boş */ }
  const kap = $('klipListe');
  kap.textContent = '';
  if (klipGozcu) klipGozcu.disconnect();
  if (!liste.length) {
    kap.append(el('div', 'bos', ayarlar.klip
      ? 'Henüz klip yok. Oyunda F8\'e bas.'
      : 'Henüz klip yok. Önce Ayarlar > Oyun > Klip kaydı\'nı aç, sonra oyunda F8\'e bas.'));
    return;
  }
  // Küçük resimler ekrana gelince okunur (yoksa launcher üretir)
  klipGozcu = new IntersectionObserver((girdiler) => {
    girdiler.forEach(async (g) => {
      if (!g.isIntersecting) return;
      klipGozcu.unobserve(g.target);
      const img = g.target.querySelector('img');
      try { img.src = await klipResimAdresi(g.target.dataset.ad); } catch { /* resimsiz kalsın */ }
    });
  }, { root: $('sayfa-galeri'), rootMargin: '200px' });
  for (const k of liste) {
    const kart = klipKart(k);
    kap.append(kart);
    klipGozcu.observe(kart);
    // Oyundaki Kayıt menüsünden "Düzenle" ile gelinen klip: kartı göster, düzenleyiciyi aç
    if (klipVurgula && k.ad === klipVurgula) {
      kart.classList.add('vurgulu');
      setTimeout(() => kart.scrollIntoView({ block: 'center', behavior: 'smooth' }), 120);
      if ($('klipDuzenPerde').hidden) klipDuzenAc(k);
    }
  }
  klipVurgula = null;
}
api.klipGosterDinle((v) => {
  klipVurgula = (v && v.ad) || null;
  sayfaAc('galeri');
  galeriSekmeAc('klip');
});
function klipKart(k) {
  const kart = el('div', 'klip-oge');
  kart.dataset.ad = k.ad;
  const resim = el('button', 'klip-resim');
  resim.title = 'İzle';
  const img = el('img'); img.alt = ''; img.decoding = 'async';
  img.addEventListener('load', () => img.classList.add('yuklendi'));
  const oynat = el('span', 'klip-oynat'); oynat.innerHTML = OYNA_SVG;
  resim.append(img, oynat, el('span', 'klip-sure', klipSureYazi(k.sure)));
  resim.addEventListener('click', async () => { const r = await api.klipOynat(k.ad); if (!r.ok) bildirim(r.hata, true); });
  const t = new Date(k.zaman);
  const bilgi = el('div', 'klip-bilgi');
  bilgi.append(
    el('b', '', `${t.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' })} ${t.toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })}`),
    el('small', '', `${(k.boyut / 1048576).toFixed(1)} MB`),
  );
  const dug = el('div', 'klip-dugmeler');
  const duz = el('button', 'birincil kucuk', 'Düzenle');
  duz.title = 'Kes, dikey yap, Discord\'a sığdır';
  duz.addEventListener('click', () => klipDuzenAc(k));
  const ed = el('button', 'ikincil kucuk', 'Editör');
  ed.title = 'KCZ Editör\'de aç';
  ed.addEventListener('click', () => klipEditordeAc(k.ad, ed));
  const dc = el('button', 'mini-ikon');
  dc.title = 'Discord\'a gönder';
  dc.innerHTML = '<svg viewBox="0 0 24 24"><path d="M22 2 11 13M22 2l-7 20-4-9-9-4z"/></svg>';
  dc.addEventListener('click', () => klipDiscordaGonder(k));
  const kl = el('button', 'mini-ikon');
  kl.title = 'Klasörde göster';
  kl.innerHTML = '<svg viewBox="0 0 24 24"><path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/></svg>';
  kl.addEventListener('click', () => api.klipKlasor(k.ad));
  const sil = el('button', 'mini-ikon klip-sil');
  sil.title = 'Sil';
  sil.innerHTML = '<svg viewBox="0 0 24 24"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3"/></svg>';
  let silZaman = null;
  sil.addEventListener('click', async () => {
    if (!sil.classList.contains('emin')) {
      sil.classList.add('emin'); sil.title = 'Silmek için tekrar bas';
      silZaman = setTimeout(() => { sil.classList.remove('emin'); sil.title = 'Sil'; }, 3000);
      return;
    }
    clearTimeout(silZaman);
    const r = await api.klipSil(k.ad);
    if (!r.ok) { bildirim(r.hata, true); return; }
    const u = klipResimUrl.get(k.ad); if (u) { URL.revokeObjectURL(u); klipResimUrl.delete(k.ad); }
    kart.remove();
    if (!$('klipListe').children.length) klipYukle();
  });
  dug.append(duz, ed, dc, kl, sil);
  kart.append(resim, bilgi, dug);
  return kart;
}

/* ---------- Klip düzenle (klip_duzen.rs): kes, Yatay / Dikey 9:16 / Kare, Orijinal / Discord 10 MB / TikTok ---------- */
const DISCORD_SINIR = 10 * 1024 * 1024;
const DURAKLAT_SVG = '<svg viewBox="0 0 24 24"><path d="M7 5h4v14H7zM13 5h4v14h-4z"/></svg>';
const kd = { ad: null, sure: 0, bas: 0, bit: 0, bicim: 'yatay', hedef: 'orijinal', konum: 0.5, calisiyor: false, sonuc: null };

function klipZaman(sn) {
  const s = Math.max(0, Number(sn) || 0);
  return `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}.${Math.floor((s % 1) * 10)}`;
}

/** Discord'da süreye göre görüntü bit hızı ve boyutu (klip_duzen.rs ile aynı hesap) */
function klipDiscordTahmin(sure) {
  const kbps = ((9.3 * 1024 * 1024 * 8 / 1000 / Math.max(0.5, sure)) - ($('klipDuzenSes').checked ? 96 : 0)) * 0.96;
  if (kbps >= 2500) return '720p';
  if (kbps >= 1400) return '720p · 30 FPS';
  if (kbps >= 800) return '540p · 30 FPS';
  return '360p · 30 FPS';
}

async function klipDuzenAc(k, sec = {}) {
  const r = await api.klipYol(k.ad);
  if (!r.ok) { bildirim(r.hata, true); return; }
  const sure = Number(k.sure) || 0;
  Object.assign(kd, { ad: k.ad, sure, bas: 0, bit: sure, bicim: 'yatay', hedef: 'orijinal', konum: 0.5, sonuc: null }, sec);
  $('klipDuzenAd').textContent = k.ad;
  $('klipDuzenKonum').value = 50;
  $('klipDuzenSes').checked = true;
  $('klipDuzenSonuc').hidden = true;
  $('klipDuzenIlerleme').hidden = true;
  $('klipDuzenIptal').hidden = true;
  $('klipDuzenKaydet').disabled = false;
  const v = $('klipDuzenVideo');
  v.src = api.dosyaAdresi(r.veri);
  v.currentTime = 0;
  $('klipDuzenPerde').hidden = false;
  klipDuzenCiz();
}

function klipDuzenKapat() {
  if (kd.calisiyor) api.klipDuzenIptal();
  const v = $('klipDuzenVideo');
  v.pause();
  // Dosya bırakılsın (silinebilsin)
  v.removeAttribute('src');
  v.load();
  $('klipDuzenPerde').hidden = true;
  kd.ad = null;
}

/** Biçim/hedef düğmeleri, kırpma çerçevesi, şerit, not */
function klipDuzenCiz() {
  // TikTok her zaman dikey: yatay/kare seçilemez, bulanık kenarlı dikey olur
  if (kd.hedef === 'tiktok' && (kd.bicim === 'yatay' || kd.bicim === 'kare')) kd.bicim = 'dikey_bulanik';
  document.querySelectorAll('#klipDuzenBicim .filtre').forEach((b) => {
    b.classList.toggle('aktif', b.dataset.bicim === kd.bicim);
    b.disabled = kd.calisiyor || (kd.hedef === 'tiktok' && (b.dataset.bicim === 'yatay' || b.dataset.bicim === 'kare'));
  });
  document.querySelectorAll('#klipDuzenHedef .filtre').forEach((b) => {
    b.classList.toggle('aktif', b.dataset.hedef === kd.hedef);
    b.disabled = kd.calisiyor;
  });
  const kirp = kd.bicim === 'dikey' || kd.bicim === 'kare';
  $('klipDuzenKonumKap').hidden = !kirp;
  klipDuzenCerceve();
  klipDuzenSerit();
  const sure = Math.max(0, kd.bit - kd.bas);
  let not = '';
  if (kd.hedef === 'discord') {
    not = sure > 240
      ? 'Çok uzun: 10 MB\'a sığması için kalite çok düşer. Daha kısa bir bölüm seç.'
      : `10 MB'a sığacak şekilde küçültülür (${klipDiscordTahmin(sure)}).`;
  } else if (kd.hedef === 'tiktok') {
    not = kd.bicim === 'dikey' ? '1080×1920 dikey, ortası kırpılır.' : '1080×1920 dikey; görüntünün tamamı ortada, kenarlar bulanık.';
  } else if (kd.bicim === 'dikey_bulanik') {
    not = 'Görüntünün tamamı ortada, üstü ve altı bulanık arka plan.';
  } else {
    not = 'Asıl klip olduğu gibi kalır; yeni dosya olarak kaydedilir.';
  }
  $('klipDuzenNot').textContent = not;
}

/** Dikey/kare kırpmada videonun üstünde hangi bölümün kalacağı */
function klipDuzenCerceve() {
  const c = $('klipDuzenCerceve');
  const v = $('klipDuzenVideo');
  const kirp = kd.bicim === 'dikey' || kd.bicim === 'kare';
  if (!kirp || !v.videoWidth) { c.hidden = true; return; }
  const sahne = $('klipDuzenSahne').getBoundingClientRect();
  // object-fit: contain → görüntünün sahnedeki yeri
  const olcek = Math.min(sahne.width / v.videoWidth, sahne.height / v.videoHeight);
  const gw = v.videoWidth * olcek, gh = v.videoHeight * olcek;
  const gx = (sahne.width - gw) / 2, gy = (sahne.height - gh) / 2;
  const cw = kd.bicim === 'dikey' ? gh * 9 / 16 : gh;
  c.style.left = `${gx + (gw - cw) * kd.konum}px`;
  c.style.width = `${cw}px`;
  c.style.top = `${gy}px`;
  c.style.bottom = `${gy}px`;
  c.querySelector('span').textContent = kd.bicim === 'dikey' ? '9:16' : '1:1';
  c.hidden = false;
}

function klipDuzenSerit() {
  const t = kd.sure || 1;
  const yuzde = (x) => `${(Math.max(0, Math.min(t, x)) / t) * 100}%`;
  $('klipDuzenSecim').style.left = yuzde(kd.bas);
  $('klipDuzenSecim').style.width = `${((kd.bit - kd.bas) / t) * 100}%`;
  $('klipDuzenBas').style.left = yuzde(kd.bas);
  $('klipDuzenBit').style.left = yuzde(kd.bit);
  $('klipDuzenImlec').style.left = yuzde($('klipDuzenVideo').currentTime || 0);
  const s = Math.max(0, kd.bit - kd.bas);
  $('klipDuzenSure').textContent = `${klipZaman(kd.bas)} – ${klipZaman(kd.bit)} · ${s.toFixed(1)} sn`;
}

function klipDuzenOynatCiz() {
  const v = $('klipDuzenVideo');
  $('klipDuzenOynat').innerHTML = v.paused ? OYNA_SVG : DURAKLAT_SVG;
}
function klipDuzenOynatDegis() {
  const v = $('klipDuzenVideo');
  if (v.paused) {
    if (v.currentTime < kd.bas || v.currentTime >= kd.bit - 0.05) v.currentTime = kd.bas;
    v.play().catch(() => {});
  } else v.pause();
}

(() => {
  const v = $('klipDuzenVideo');
  v.addEventListener('loadedmetadata', () => {
    // Süre okunamadıysa (0) videodan al
    if (!kd.sure && Number.isFinite(v.duration)) { kd.sure = v.duration; kd.bit = v.duration; }
    klipDuzenCiz();
  });
  v.addEventListener('error', () => { if (kd.ad) bildirim('Önizleme açılamadı; yine de kaydedebilirsin.', true); });
  v.addEventListener('play', klipDuzenOynatCiz);
  v.addEventListener('pause', klipDuzenOynatCiz);
  // Seçilen bölüm döngüde oynar
  const izle = () => {
    if (!$('klipDuzenPerde').hidden) {
      if (!v.paused && v.currentTime >= kd.bit) v.currentTime = kd.bas;
      $('klipDuzenImlec').style.left = `${(v.currentTime / (kd.sure || 1)) * 100}%`;
    }
    requestAnimationFrame(izle);
  };
  requestAnimationFrame(izle);
  $('klipDuzenOynat').addEventListener('click', klipDuzenOynatDegis);
  klipDuzenOynatCiz();

  // Şerit: tutamakları sürükle, boş yere tıkla = oraya git
  const serit = $('klipDuzenSerit');
  let tutulan = null;
  const zamanAl = (e) => {
    const r = serit.getBoundingClientRect();
    return Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)) * (kd.sure || 0);
  };
  serit.addEventListener('pointerdown', (e) => {
    if (kd.calisiyor || !kd.sure) return;
    const t = zamanAl(e);
    if (e.target.id === 'klipDuzenBas') tutulan = 'bas';
    else if (e.target.id === 'klipDuzenBit') tutulan = 'bit';
    else {
      // Tutamağa yakınsa onu tut, değilse oraya git
      const px = (kd.sure / serit.getBoundingClientRect().width) * 10;
      if (Math.abs(t - kd.bas) < px) tutulan = 'bas';
      else if (Math.abs(t - kd.bit) < px) tutulan = 'bit';
      else { v.currentTime = Math.max(kd.bas, Math.min(kd.bit, t)); tutulan = 'imlec'; }
    }
    serit.setPointerCapture(e.pointerId);
    v.pause();
  });
  serit.addEventListener('pointermove', (e) => {
    if (!tutulan) return;
    const t = zamanAl(e);
    if (tutulan === 'bas') { kd.bas = Math.min(t, kd.bit - 0.5); v.currentTime = kd.bas; }
    else if (tutulan === 'bit') { kd.bit = Math.max(t, kd.bas + 0.5); v.currentTime = kd.bit; }
    else v.currentTime = Math.max(kd.bas, Math.min(kd.bit, t));
    klipDuzenCiz();
  });
  const birak = () => { if (tutulan) { tutulan = null; klipDuzenCiz(); } };
  serit.addEventListener('pointerup', birak);
  serit.addEventListener('pointercancel', birak);

  // Video: tıkla = oynat/durdur; dikey/kare'de sürükle = kırpma yeri
  const sahne = $('klipDuzenSahne');
  let surukle = null;
  sahne.addEventListener('pointerdown', (e) => {
    surukle = { x: e.clientX, konum: kd.konum, oynadi: false };
    sahne.setPointerCapture(e.pointerId);
  });
  sahne.addEventListener('pointermove', (e) => {
    if (!surukle || kd.calisiyor || !(kd.bicim === 'dikey' || kd.bicim === 'kare') || !v.videoWidth) return;
    const dx = e.clientX - surukle.x;
    if (Math.abs(dx) < 3 && !surukle.oynadi) return;
    surukle.oynadi = true;
    const r = sahne.getBoundingClientRect();
    const olcek = Math.min(r.width / v.videoWidth, r.height / v.videoHeight);
    const gw = v.videoWidth * olcek, gh = v.videoHeight * olcek;
    const bos = gw - (kd.bicim === 'dikey' ? gh * 9 / 16 : gh);
    if (bos > 0) kd.konum = Math.max(0, Math.min(1, surukle.konum + dx / bos));
    $('klipDuzenKonum').value = Math.round(kd.konum * 100);
    klipDuzenCerceve();
  });
  sahne.addEventListener('pointerup', () => {
    if (surukle && !surukle.oynadi) klipDuzenOynatDegis();
    surukle = null;
  });
  $('klipDuzenKonum').addEventListener('input', (e) => { kd.konum = Number(e.target.value) / 100; klipDuzenCerceve(); });
  window.addEventListener('resize', () => { if (!$('klipDuzenPerde').hidden) klipDuzenCerceve(); });

  document.querySelectorAll('#klipDuzenBicim .filtre').forEach((b) => b.addEventListener('click', () => { kd.bicim = b.dataset.bicim; klipDuzenCiz(); }));
  document.querySelectorAll('#klipDuzenHedef .filtre').forEach((b) => b.addEventListener('click', () => { kd.hedef = b.dataset.hedef; klipDuzenCiz(); }));
  $('klipDuzenSes').addEventListener('change', klipDuzenCiz);
  $('klipDuzenKapat').addEventListener('click', klipDuzenKapat);
  $('klipDuzenPerde').addEventListener('click', (e) => { if (e.target === $('klipDuzenPerde') && !kd.calisiyor) klipDuzenKapat(); });
  document.addEventListener('keydown', (e) => {
    if ($('klipDuzenPerde').hidden) return;
    if (e.key === 'Escape') { e.preventDefault(); if (!kd.calisiyor) klipDuzenKapat(); }
    else if (e.key === ' ' && !/INPUT|TEXTAREA|BUTTON/.test(document.activeElement?.tagName || '')) { e.preventDefault(); klipDuzenOynatDegis(); }
  });

  api.klipDuzenIlerlemeDinle((d) => {
    if (!kd.calisiyor) return;
    const y = Math.round(Number(d.yuzde) || 0);
    $('klipDuzenIlerleme').querySelector('div').style.width = `${y}%`;
    $('klipDuzenIlerleme').querySelector('span').textContent = `${d.asama === 'Discord\'a sığdırılıyor' ? 'Discord\'a sığdırılıyor' : 'Kaydediliyor'}… %${y}`;
  });

  $('klipDuzenKaydet').addEventListener('click', async () => {
    if (kd.calisiyor || !kd.ad) return;
    kd.calisiyor = true;
    $('klipDuzenVideo').pause();
    $('klipDuzenSonuc').hidden = true;
    $('klipDuzenIlerleme').hidden = false;
    $('klipDuzenIlerleme').querySelector('div').style.width = '0%';
    $('klipDuzenIlerleme').querySelector('span').textContent = 'Hazırlanıyor…';
    $('klipDuzenKaydet').disabled = true;
    $('klipDuzenIptal').hidden = false;
    klipDuzenCiz();
    const r = await api.klipDuzenle({
      ad: kd.ad, bas: kd.bas, bit: kd.bit, bicim: kd.bicim, konum: kd.konum, hedef: kd.hedef, ses: $('klipDuzenSes').checked,
    });
    kd.calisiyor = false;
    $('klipDuzenKaydet').disabled = false;
    $('klipDuzenIptal').hidden = true;
    $('klipDuzenIlerleme').hidden = true;
    klipDuzenCiz();
    if (!r.ok) {
      if (r.hata !== 'İptal edildi.') bildirim(r.hata, true);
      return;
    }
    kd.sonuc = r.veri;
    const mb = (r.veri.boyut / 1048576).toFixed(1);
    $('klipDuzenSonucYazi').textContent = `Kaydedildi ✓ ${r.veri.ad} · ${mb} MB`;
    $('klipDuzenSonuc').hidden = false;
    if (!r.veri.sigdi) bildirim('Dosya 10 MB\'tan büyük kaldı; Discord Nitro olmadan yüklenmeyebilir.', true);
    if (document.body.dataset.sayfa === 'galeri' && galeriSekme === 'klip') klipYukle();
  });
  $('klipDuzenIptal').addEventListener('click', () => api.klipDuzenIptal());
  $('klipDuzenDiscord').addEventListener('click', () => { if (kd.sonuc) klipPanoyaVeDiscord(kd.sonuc.ad, kd.sonuc.boyut); });
  $('klipDuzenIzle').addEventListener('click', async () => {
    if (!kd.sonuc) return;
    const r = await api.klipOynat(kd.sonuc.ad);
    if (!r.ok) bildirim(r.hata, true);
  });
  $('klipDuzenKlasor').addEventListener('click', () => { if (kd.sonuc) api.klipKlasor(kd.sonuc.ad); });
})();

/** Klibi panoya koy (Explorer'da kopyalamış gibi), Discord'u aç: sohbete Ctrl+V */
async function klipPanoyaVeDiscord(ad, boyut) {
  const r = await api.klipPanoya(ad);
  if (!r.ok) { bildirim(r.hata, true); return; }
  api.disAc('discord://-/channels/@me');
  bildirim(boyut > DISCORD_SINIR
    ? 'Klip kopyalandı. 10 MB\'tan büyük: Discord Nitro yoksa yüklenmez.'
    : 'Klip kopyalandı. Discord açılınca istediğin sohbete Ctrl+V ile yapıştır.', boyut > DISCORD_SINIR);
}

/** Karttaki Discord düğmesi: 10 MB'tan büyükse önce küçültmek için düzenleyici açılır */
function klipDiscordaGonder(k) {
  if (k.boyut > DISCORD_SINIR) {
    klipDuzenAc(k, { hedef: 'discord' });
    bildirim('Bu klip 10 MB\'tan büyük. Discord\'a sığdır seçili; istersen kes, sonra kaydet ve gönder.');
    return;
  }
  klipPanoyaVeDiscord(k.ad, k.boyut);
}
async function klipEditordeAc(ad, dugme) {
  if (dugme) dugme.disabled = true;
  const r = await api.klipEditordeAc(ad);
  if (dugme) setTimeout(() => { dugme.disabled = false; }, 1500);
  if (r.ok) { bildirim('Klip KCZ Editör\'de açılıyor…'); return; }
  if (/bulunamadı/.test(r.hata || '') && /Editör/.test(r.hata || '')) {
    bildirim('KCZ Editör bu bilgisayarda yok. İndirme sayfası açılıyor.', true);
    api.disAc('https://trkcz01.github.io/kcz-editor/');
    return;
  }
  bildirim(r.hata, true);
}

/* ---------- Proje kodu: arkadaşın KCZ Editör'den "Gönder" ile verdiği kod ---------- */
// Kodu KCZ Editör'e iletir; editör projeyi indirip açar (indirme ve giriş editörde).
function projeKoduDuzelt(s) {
  let k = String(s || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (k.length === 11 && k.startsWith('KCZ')) k = k.slice(3);
  return k.length === 8 ? `KCZ-${k.slice(0, 4)}-${k.slice(4)}` : '';
}
async function projeKoduAc() {
  const girdi = $('projeKodGirdi');
  const kod = projeKoduDuzelt(girdi.value);
  if (!kod) { bildirim('Kod KCZ-XXXX-XXXX biçiminde olmalı.', true); girdi.focus(); return; }
  const b = $('projeKodBtn');
  b.disabled = true;
  const r = await api.editorKodAc(kod);
  setTimeout(() => { b.disabled = false; }, 1500);
  if (r.ok) { girdi.value = ''; bildirim('Proje KCZ Editör\'de açılıyor…'); return; }
  if (/bulunamadı/.test(r.hata || '') && /Editör/.test(r.hata || '')) {
    bildirim('KCZ Editör bu bilgisayarda yok. İndirme sayfası açılıyor.', true);
    api.disAc('https://trkcz01.github.io/kcz-editor/');
    return;
  }
  bildirim(r.hata, true);
}
$('projeKodBtn').addEventListener('click', projeKoduAc);
$('projeKodGirdi').addEventListener('keydown', (e) => { if (e.key === 'Enter') projeKoduAc(); });

/* ---------- Klip kaydı ayarları ve durumu ---------- */
function klipDurumMetni(d) {
  if (!d) return '';
  if (!d.destek) return 'Klip kaydı şimdilik sadece Windows\'ta var.';
  const sure = ayarlar.klipSure || 30;
  if (d.seviye === 'dusuk') return 'Bu bilgisayar Düşük seviyede: geçmiş kaydı oyunu yavaşlatmasın diye kapalı.';
  if (d.indiriliyor) return `Kayıt aracı (FFmpeg) indiriliyor… %${d.yuzde || 0}`;
  if (!ayarlar.klip) return 'Kapalı. Açınca oyun açıkken son anlar hep tutulur.';
  if (d.calisiyor) {
    const sesler = [];
    if (d.ses === 'oyun') sesler.push(ayarlar.klipArkadas !== false ? 'oyun + arkadaşlar' : 'oyunun sesi');
    else if (d.ses === 'sistem') sesler.push('bilgisayarın sesi');
    if (d.mik === 'mikrofon') sesler.push('mikrofon');
    const ses = sesler.length ? sesler.join(', ') : 'sessiz';
    return `Kayıtta: F8'e basınca son ${sure} sn kaydedilir (${d.kodlayici}${d.boyut ? ', ' + d.boyut : ''}, ${ses}).`;
  }
  if (d.hata) return d.hata;
  if (!d.ffmpeg) return 'Kayıt aracı (FFmpeg) ilk oyunda kendiliğinden indirilir.';
  return `Hazır. Oyun açılınca kayda başlar; F8 ile son ${sure} sn kaydedilir.`;
}
function klipDurumCiz() {
  const d = klipDurumSon;
  const m = klipDurumMetni(d);
  yaz('klipDurumYazi', m);
  yaz('klipUstYazi', m);
  const calisiyor = !!(d && d.calisiyor);
  $('klipNokta').classList.toggle('acik', calisiyor);
  $('klipSimdiBtn').hidden = !calisiyor;
  $('klipSimdiBtn').textContent = `Son ${ayarlar.klipSure || 30} sn'yi kaydet`;
  $('klipAyarBtn').hidden = calisiyor;
  const kilitli = !!(d && (!d.destek || d.seviye === 'dusuk'));
  $('klipSec').disabled = kilitli;
  // Yüksek seviye dışında 120 sn yok
  const opt120 = $('klipSureSec').querySelector('option[value="120"]');
  if (opt120) opt120.hidden = opt120.disabled = !(d && d.seviye === 'yuksek');
  // Geçmiş kaydı kilitliyse diğer ayarlar da soluk
  ['klipSureSec', 'klipKaliteSec', 'klipFpsSec', 'klipBoyutSec', 'klipSesSec', 'klipArkadasSec', 'klipMikSec', 'klipMikCihazSec'].forEach((id) => {
    const k = $(id).closest('.ayar-kart');
    if (k) k.classList.toggle('kilitli', kilitli);
  });
}
function klipSeviyeYaz() {
  const oyun = Math.round((ayarlar.klipOyunSes ?? 1) * 100);
  const mik = Math.round((ayarlar.klipMikSes ?? 1) * 100);
  $('klipOyunSeviye').value = String(oyun); yaz('klipOyunSeviyeYazi', `%${oyun}`);
  $('klipMikSeviye').value = String(mik); yaz('klipMikSeviyeYazi', `%${mik}`);
  $('klipOyunSeviye').closest('.klip-seviye').classList.toggle('kapali', ayarlar.klipSes === false);
  $('klipMikSeviye').closest('.klip-seviye').classList.toggle('kapali', !ayarlar.klipMik);
  $('klipMikCihazKart').hidden = !ayarlar.klipMik;
}
let klipMiklerYuklendi = false;
async function klipMikleriDoldur() {
  const sec = $('klipMikCihazSec');
  let liste = [];
  try { liste = await api.klipMikrofonlar(); } catch { /* boş */ }
  sec.replaceChildren(new Option('Varsayılan mikrofon', ''));
  for (const m of liste || []) sec.append(new Option(m.ad, m.id));
  const secili = ayarlar.klipMikCihaz || '';
  if (secili && !(liste || []).some((m) => m.id === secili)) sec.append(new Option('Seçili mikrofon (takılı değil)', secili));
  sec.value = secili;
  klipMiklerYuklendi = true;
}
async function klipAyarDoldur() {
  $('klipSec').checked = !!ayarlar.klip;
  $('klipSureSec').value = String(ayarlar.klipSure || 30);
  $('klipKaliteSec').value = ayarlar.klipKalite || 'normal';
  $('klipFpsSec').value = String(ayarlar.klipFps || 60);
  $('klipBoyutSec').value = ayarlar.klipBoyut || 'ekran';
  $('klipSesSec').checked = ayarlar.klipSes !== false;
  $('klipArkadasSec').checked = ayarlar.klipArkadas !== false;
  $('klipMikSec').checked = !!ayarlar.klipMik;
  klipSeviyeYaz();
  if (ayarlar.klipMik && !klipMiklerYuklendi) klipMikleriDoldur();
  else $('klipMikCihazSec').value = ayarlar.klipMikCihaz || '';
  try { klipDurumSon = await api.klipDurum(); } catch { klipDurumSon = null; }
  klipDurumCiz();
}
async function klipKaydet(degisen, mesaj = 'Ayarlar kaydedildi ✓') {
  ayarlar = await api.ayarlariKaydet(degisen);
  if (mesaj) bildirim(mesaj);
  klipAyarDoldur();
}
$('klipSec').addEventListener('change', async (e) => {
  const ac = e.target.checked;
  if (ac) {
    const d = await api.klipDurum();
    if (!d.destek) { e.target.checked = false; bildirim('Klip kaydı şimdilik sadece Windows\'ta var.', true); return; }
    if (d.seviye === 'dusuk') { e.target.checked = false; bildirim('Bu bilgisayar Düşük seviyede: geçmiş kaydı kapalı.', true); return; }
    if (!d.ffmpeg) {
      // İlk açılışta kayıt aracı (FFmpeg) bir kere indirilir
      e.target.disabled = true;
      const r = await api.klipHazirla();
      e.target.disabled = false;
      if (!r.ok) { e.target.checked = false; bildirim(r.hata, true); klipAyarDoldur(); return; }
    }
  }
  await klipKaydet({ klip: ac, klipSecim: true },
    ac ? `Geçmiş kaydı açık ✓ Oyunda F8'e basınca son ${ayarlar.klipSure || 30} sn kaydedilir.` : 'Geçmiş kaydı kapatıldı.');
});
$('klipSureSec').addEventListener('change', (e) => klipKaydet({ klipSure: Number(e.target.value) }));
$('klipKaliteSec').addEventListener('change', (e) => klipKaydet({ klipKalite: e.target.value }));
$('klipFpsSec').addEventListener('change', (e) => klipKaydet({ klipFps: Number(e.target.value) }));
$('klipBoyutSec').addEventListener('change', (e) => klipKaydet({ klipBoyut: e.target.value }));
$('klipSesSec').addEventListener('change', (e) => klipKaydet({ klipSes: e.target.checked }));
$('klipArkadasSec').addEventListener('change', (e) => klipKaydet({ klipArkadas: e.target.checked }));
$('klipMikSec').addEventListener('change', async (e) => {
  if (e.target.checked && !klipMiklerYuklendi) await klipMikleriDoldur();
  klipKaydet({ klipMik: e.target.checked });
});
$('klipMikCihazSec').addEventListener('change', (e) => klipKaydet({ klipMikCihaz: e.target.value }));
for (const [id, anahtar, yazi] of [['klipOyunSeviye', 'klipOyunSes', 'klipOyunSeviyeYazi'], ['klipMikSeviye', 'klipMikSes', 'klipMikSeviyeYazi']]) {
  $(id).addEventListener('input', (e) => yaz(yazi, `%${e.target.value}`));
  $(id).addEventListener('change', (e) => klipKaydet({ [anahtar]: Number(e.target.value) / 100 }, ''));
}
$('klipKlasorBtn').addEventListener('click', () => api.klipKlasor());
$('klipAyarBtn').addEventListener('click', () => {
  sayfaAc('ayarlar');
  ayarBolumAc('oyun');
  setTimeout(() => $('klipSec').closest('.ayar-grup').scrollIntoView({ block: 'center', behavior: 'smooth' }), 80);
});
$('klipSimdiBtn').addEventListener('click', async () => {
  const b = $('klipSimdiBtn');
  b.disabled = true; b.textContent = 'Kaydediliyor…';
  const r = await api.klipKaydet();
  b.disabled = false; klipDurumCiz();
  if (!r.ok) { bildirim(r.hata, true); return; }
  bildirim(`Klip kaydedildi (${Math.round(r.veri.sure)} sn) ✓`);
  klipYukle();
});
api.klipDurumDinle((d) => { klipDurumSon = d; klipDurumCiz(); });
api.klipIlerlemeDinle((v) => { yaz('klipDurumYazi', v.yuzde > 0 && v.yuzde < 100 ? `${v.metin} %${v.yuzde}` : v.metin); });
// Oyunda F8 ile kaydedildi
api.klipYeniDinle((v) => {
  bildirim(`Klip kaydedildi (${Math.round(v.sure)} sn) ✓`);
  if (document.body.dataset.sayfa === 'galeri' && galeriSekme === 'klip') klipYukle();
});

/* ---------- Pencereyi sürükleme ---------- */
(function surukleme() {
  let aktif = false;
  let bekliyor = false;
  document.addEventListener('pointerdown', (e) => {
    if (e.button !== 0) return;
    const t = e.target;
    if (t.closest('button, input, select, textarea, a, label, .sk, .skin-yer, .kafa, .skin-ekle, .surum-acilir')) return;
    // Sadece en üstten tutulur (üst şerit, logo, başlık satırı); ortadan sürüklenmez
    if (e.clientY > 56) return;
    // Sürüklemeyi Windows/Linux kendisi yapar; bırakınca "pointerup" arayüze hiç gelmeyebilir.
    // Bu yüzden fareyi yakalamıyoruz ve sürükleme durumunu ilk fırsatta kendimiz bitiriyoruz.
    aktif = true;
    document.body.classList.add('surukleniyor');
    api.surukleBasla();
    e.preventDefault();
  });
  document.addEventListener('pointermove', (e) => {
    if (aktif && e.buttons === 0) { bitir(); return; } // tuş bırakılmış: sürükleme bitti
    if (!aktif || bekliyor) return;
    bekliyor = true;
    requestAnimationFrame(() => { bekliyor = false; if (aktif) api.surukle(); });
  });
  const bitir = () => {
    if (!aktif) return;
    aktif = false;
    document.body.classList.remove('surukleniyor');
    api.surukleBitir();
  };
  document.addEventListener('pointerup', bitir);
  document.addEventListener('pointercancel', bitir);
  document.addEventListener('pointerdown', (e) => { if (aktif && e.isTrusted) bitir(); }, true);
  document.addEventListener('mouseenter', bitir);
  window.addEventListener('blur', bitir);
  window.addEventListener('focus', bitir);
  // Pencere taşındıktan sonra da bitir (bazı sistemlerde hiçbir fare olayı gelmiyor)
  api.pencereTasindi?.(() => setTimeout(bitir, 150));
})();

/* ---------- Kenardan büyütme / küçültme ---------- */
document.querySelectorAll('.kenar').forEach((k) => {
  let aktif = false, bekliyor = false;
  k.addEventListener('pointerdown', (e) => {
    if (e.button !== 0) return;
    aktif = true;
    document.body.classList.add('boyutlaniyor');
    k.setPointerCapture(e.pointerId);
    api.boyutBasla(k.dataset.kenar);
    e.preventDefault();
    e.stopPropagation();
  });
  k.addEventListener('pointermove', () => {
    if (!aktif || bekliyor) return;
    bekliyor = true;
    requestAnimationFrame(() => { bekliyor = false; if (aktif) api.boyut(); });
  });
  const bitir = () => {
    if (!aktif) return;
    aktif = false;
    document.body.classList.remove('boyutlaniyor');
    api.boyutBitir();
  };
  k.addEventListener('pointerup', bitir);
  k.addEventListener('pointercancel', bitir);
});

/* ---------- Pencere butonları ---------- */
$('kucultBtn').addEventListener('click', () => api.pencereyiKucult());
$('kapatBtn').addEventListener('click', () => api.pencereyiKapat());
/* ---------- Klavye kısayolları ---------- */
const SAYFA_SIRASI = ['ana', 'modlar', 'surumler', 'ayarlar'];
function yaziAlaniMi(x) {
  return !!x && (x.tagName === 'INPUT' || x.tagName === 'TEXTAREA' || x.tagName === 'SELECT' || x.isContentEditable);
}
function acikPencereVar() {
  return ['izinPerde', 'configPerde', 'skinEkle', 'sunucuForm', 'profilForm'].some((id) => $(id) && !$(id).hidden);
}
document.addEventListener('keydown', (e) => {
  if (e.ctrlKey && !e.altKey && /^[1-4]$/.test(e.key)) { e.preventDefault(); sayfaAc(SAYFA_SIRASI[Number(e.key) - 1]); return; }
  if (e.ctrlKey && e.key === ',') { e.preventDefault(); sayfaAc('ayarlar'); return; }
  if (e.key === 'F5') { e.preventDefault(); $('yenileBtn').click(); return; }
  if (e.key === 'Enter' && !e.repeat && !yaziAlaniMi(document.activeElement) && !acikPencereVar()
      && (document.activeElement === document.body || document.activeElement === $('oynaBtn'))) {
    e.preventDefault();
    if (!$('oynaBtn').disabled) $('oynaBtn').click();
    return;
  }
});
api.tepsiOynaDinle(() => { if (!$('oynaBtn').disabled) $('oynaBtn').click(); });

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') { $('configPerde').hidden = true; dolapKapat(); $('sunucuForm').hidden = true; $('profilForm').hidden = true; acilirKapat(); }
  if ($('sayfa-ana').classList.contains('aktif') && document.activeElement === document.body) {
    if (e.key === 'ArrowLeft') skinSec(skinSecili - 1);
    if (e.key === 'ArrowRight') skinSec(skinSecili + 1);
  }
});

/* =========================================================
   BAŞLANGIÇ
   ========================================================= */
const bekle = (ms) => new Promise((r) => setTimeout(r, ms));

(async function basla() {
  const enAz = bekle(1200);
  yaz('acilisDurum', 'Ayarlar yükleniyor…');
  ayarlar = await api.ayarlariGetir();
  dilEsitle();
  gecmisCiz();
  temaUygula();
  solSekmeAc(ayarlar.solSekme || 'sunucu', false);
  oyunAyarlariniDoldur();
  modProfiliYaz();
  oneriCiz();
  haftayiCiz();
  api.uygulamaSurumu().then((v) => yaz('uygSurum', v));
  api.guncellemeDurumu().then(guncellemeGoster);

  yaz('acilisDurum', 'Sürümler yükleniyor…');
  const surum = surumleriYukle();
  yaz('acilisDurum', 'Sunucular yükleniyor…');
  const liste = sunuculariYukle();
  setInterval(() => { if (oyunDurumu !== 'acik') sunuculariYukle(); }, 30000);

  yaz('acilisDurum', 'Hesap kontrol ediliyor…');
  const d = await api.hesapDurumu();
  girisli = !d.girisli; // ilk çağrıda skinlerin yüklenmesi için
  hesabiGoster(d);

  await Promise.race([Promise.all([liste, surum]), bekle(3500)]);
  await enAz;
  yaz('acilisDurum', 'Hazır!');
  $('acilis').classList.add('bitti');
  setTimeout(() => { $('acilis').hidden = true; }, 600);
  if (!d.girisli) {
    perdeyiAc();
    if (d.hata) yaz('girisHata', d.hata);
  }
  izinSor();
})();
