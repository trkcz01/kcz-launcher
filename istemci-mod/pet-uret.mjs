// ui/kozmetik.js'teki petleri ve kıyafetleri oyunun içindeki mod için veriye çevirir: modeller, piksel dokuları ve hareketler.
// Pet ya da kıyafet tasarımı değişince: node istemci-mod/pet-uret.mjs   (modu derlemeden önce)
// Koordinatlar launcher'daki gibi: 1 birim = 1 skin pikseli, y yukarı, ön yüz +z.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const kok = path.dirname(fileURLToPath(import.meta.url)), w = {};
new Function('window', fs.readFileSync(path.join(kok, '..', 'ui', 'kozmetik.js'), 'utf8'))(w);
const K = w.KCZ3D;
const SURE = 8, KARE = 128, GECIS = 1.5, BAS = 100; // saniye, kare sayısı, döngü sonundaki yumuşak geçiş, başlangıç anı
const yuv = (v, n = 1000) => Math.round(v * n) / n;

function kemikler(k, ust, liste, pal) { const i = liste.length, p = k.pal || pal; liste.push({ k, u: ust, pal: p }); k.k.forEach((c) => kemikler(c, i, liste, p)); return liste; }

/** Yüzleri tek dokuya yerleştirir (raf raf) */
function yerlestir(yuzler) {
  const en = 128; let x = 0, y = 0, satir = 0;
  for (const f of [...yuzler].sort((a, b) => b.h - a.h || b.w - a.w)) {
    if (x + f.w > en) { x = 0; y += satir; satir = 0; }
    f.x = x; f.y = y; x += f.w; satir = Math.max(satir, f.h);
  }
  let boy = 1; while (boy < y + satir) boy *= 2; return [en, boy];
}

function hareket(m, liste, kur) {
  const ornek = (t) => { kur(t); return liste.map(({ k }) => [...k.p, ...k.r]); };
  const kareler = [], on = ornek(BAS), son = ornek(BAS + SURE);
  for (let i = 0; i < KARE; i++) {
    const t = i * SURE / KARE, a = ornek(BAS + t), q = Math.max(0, (t - (SURE - GECIS)) / GECIS), y = q * q * (3 - 2 * q), b = q ? ornek(BAS + t - SURE) : a;
    kareler.push(a.map((s, j) => s.map((v, n) => v + (b[j][n] - v) * y)));
  }
  const kanal = [];
  liste.forEach((_, j) => { for (let n = 0; n < 6; n++) {
    const fark = son[j][n] - on[j][n];
    if (n > 2 && Math.abs(fark) > 350) { kanal.push([j, n, 'tur', Math.round(fark / 360) * 360, yuv(on[j][n] % 360)]); continue; } // pervane: hep aynı yöne döner
    const v = kareler.map((k) => k[j][n]), enk = Math.min(...v), enb = Math.max(...v);
    if (enb - enk < 0.004) { kanal.push([j, n, 'sabit', yuv(v[0])]); continue; }
    const b = Buffer.alloc(KARE * 2); v.forEach((x, i) => b.writeUInt16LE(Math.round((x - enk) / (enb - enk) * 65535), i * 2));
    kanal.push([j, n, 'egri', yuv(enk, 1e4), yuv(enb - enk, 1e4), b.toString('base64')]);
  } });
  return kanal;
}

/** Bir adım döngüsü (0..2π): başı sonuna kendiliğinden uyar */
function adim(m, liste, kur) {
  const N = 32, kanal = [], kareler = []; for (let i = 0; i < N; i++) { kur(i / N * 2 * Math.PI); kareler.push(liste.map(({ k }) => [...k.p, ...k.r])); }
  liste.forEach((_, j) => { for (let n = 0; n < 6; n++) {
    const v = kareler.map((k) => k[j][n]), enk = Math.min(...v), enb = Math.max(...v);
    if (enb - enk < 0.004) { kanal.push([j, n, 'sabit', yuv(v[0])]); continue; }
    const b = Buffer.alloc(N * 2); v.forEach((x, i) => b.writeUInt16LE(Math.round((x - enk) / (enb - enk) * 65535), i * 2));
    kanal.push([j, n, 'egri', yuv(enk, 1e4), yuv(enb - enk, 1e4), b.toString('base64')]);
  } });
  return kanal;
}

/** Kutular, yüzlerin dokudaki yeri ve dokunun kendisi. skinli: doku oyuncunun skini */
function govde(liste, skinli) {
  const renkler = [], yuzler = [], kutular = [];
  const renkNo = (h) => { let i = renkler.indexOf(h); if (i < 0) i = renkler.push(h) - 1; return i; };
  liste.forEach(({ k, pal }, no) => {
    for (const b of k.b) {
      const kt = { k: no, a: b.a.map((v) => yuv(v)), s: b.s.map((v) => yuv(v)), y: {} }; if (b.e) kt.e = 1; kutular.push(kt);
      const o = b.uv ? b.olcu : b.os || b.s;
      for (const ad of Object.keys(K.YUZ)) {
        const [, uy, vy] = K.YUZ[ad], boyu = (y) => Math.abs(y[0] * o[0] + y[1] * o[1] + y[2] * o[2]);
        if (b.uv) { // oyuncunun skininden: 64x64 dokudaki yeri
          const [w0, h0, d0] = o, [u0, v0] = b.uv, yer = { on: [u0 + d0, v0 + d0], arka: [u0 + 2 * d0 + w0, v0 + d0], sag: [u0, v0 + d0], sol: [u0 + d0 + w0, v0 + d0], ust: [u0 + d0, v0], alt: [u0 + d0 + w0, v0] }[ad];
          kt.y[ad] = [...yer, Math.round(boyu(uy)), Math.round(boyu(vy))]; continue;
        }
        const harita = b[ad], W = harita ? harita[0].length : Math.max(1, Math.round(boyu(uy))), H = harita ? harita.length : Math.max(1, Math.round(boyu(vy)));
        const p = []; for (let v = 0; v < H; v++) for (let u = 0; u < W; u++) p.push(K.piksel(b, pal, ad, harita, W, u, v));
        if (!p.some(Boolean)) continue; // tamamen delik yüz
        yuzler.push({ w: W, h: H, p, kt, ad, kk: ad === 'ust' || ad === 'alt' ? 1 : b.kk || 1 });
      }
    }
  });
  const c = { renkler, sure: SURE, kemik: liste.map(({ u }) => u), kutu: kutular, doku: null };
  if (skinli) return c;
  const [en, boy] = yerlestir(yuzler), i = Buffer.alloc(en * boy, 255), l = Buffer.alloc(en * boy);
  for (const f of yuzler) {
    f.kt.y[f.ad] = [f.x, yuv(f.y + (1 - f.kk) * f.h), f.w, yuv(f.kk * f.h)]; // üstü kesilmiş kutuda dokunun altı kalır
    f.p.forEach((q, n) => { if (!q) return; const yer = (f.y + (n / f.w | 0)) * en + f.x + n % f.w; i[yer] = renkNo(q[0]); l[yer] = Math.min(255, Math.round(q[1] * 128)); });
  }
  if (renkler.length > 250) throw new Error('çok renk');
  c.doku = { en, boy, renk: i.toString('base64'), isik: l.toString('base64') };
  return c;
}

const petler = {};
for (const id of Object.keys(K.PET)) {
  const mini = id === 'mini', m = K.model(mini ? 'mini:kcz' : id); K.dinlen(m);
  const liste = kemikler(m.k, -1, [], m.t.pal), c = { yer: K.PET[id].yer, boya: K.BOYA[id] || [], ...govde(liste, mini) };
  c.yan = hareket(m, liste, (t) => { K.dinlen(m); if (m.t.can) m.t.can(t, m.b); });
  c.omuz = hareket(m, liste, (t) => K.omuzDurusu(m, id, t));
  if (c.yer !== 'ucar') { c.tur = K.kosuTuru(id); c.yuru = adim(m, liste, (f) => K.kosuDurusu(m, id, f, false)); c.kos = adim(m, liste, (f) => K.kosuDurusu(m, id, f, true)); }
  petler[id] = c;
}
/* Kıyafetler. Kök kemiğin üstü: -1 kafa, -2 gövde, -3 sağ kol, -4 sol kol, -5 sağ bacak, -6 sol bacak, -7 sırt (PetModel.kemikler) */
const YER = { bas: -1, zgovde: -2, zkolS: -3, zkolD: -4, zbacS: -5, zbacD: -6, sirt: -7 };
const kiyafet = {};
function ekle(id, tur, m) {
  K.dinlen(m); let liste;
  if (tur === 'zirh') {
    liste = []; for (const k of m.k.k) kemikler(k, YER[k.n], liste, m.k.pal || m.t.pal);
    for (const x of liste) if (x.u < 0) m.ilk.find((y) => y[0] === x.k)[1] = x.k.n === 'zbacD' ? [0.01, 0.01, 0.03] : [0, 0, 0]; // yeri oyuncunun kemiğinden gelir
  } else liste = kemikler(m.k, YER[m.t.yer], [], m.t.pal);
  const c = { tur, ...govde(liste, false) };
  // Pelerinin sallanmasını oyun hesaplar (koşunca havalanır)
  c.yan = hareket(m, liste, (t) => { K.dinlen(m); if (m.t.can && tur !== 'pelerin') m.t.can(t, m.b); });
  if (tur === 'zirh') c.omuz = yuv(K.omuzUstu(id));
  kiyafet[id] = c;
}
for (const id of Object.keys(K.TAKI)) ekle(id, K.TAKI[id].tur, K.model(id));
for (const sapka of Object.keys(K.SINIR)) kiyafet[sapka].kes = K.SINIR[sapka];
// Şapkayla takılan maske: şapkanın altında kalan kısmı kesik ("vizor@5.6")
for (const id of Object.keys(K.TAKI)) if (K.TAKI[id].tur === 'maske') for (const sapka of Object.keys(K.SINIR)) {
  const ad = id + '@' + K.SINIR[sapka]; if (!kiyafet[ad]) ekle(ad, 'maske', K.maskeModel(id, sapka));
}

function yaz(ad, o) {
  const cikti = path.join(kok, 'src/main/resources/assets/kcz-client/pet', ad); fs.mkdirSync(path.dirname(cikti), { recursive: true });
  const m = JSON.stringify(o); fs.writeFileSync(cikti, m); console.log(ad, Object.keys(o).length, 'parça', m.length, 'bayt');
}
yaz('petler.json', petler); yaz('kiyafetler.json', kiyafet);
