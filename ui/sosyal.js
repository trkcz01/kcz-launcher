/* =========================================================
   Sosyal: lobi (arkadaşlar ana ekranda), profilde karakter ve pet, profil kartı resmi,
   gruplar (sohbet + sesli oda), şikayet ve engelleme.
   Sunucu tarafı: KCZ Core sema/070-sosyal.sql, 080-dogum.sql. Çizim: kozmetik.js (KCZ3D).
   ========================================================= */
(function () {
  const { PET, Tuval, sahneCiz, skinEkle } = window.KCZ3D;
  const sosyal = (ad, v) => api.sosyal(ad, v).catch(() => ({ ok: false, hata: 'Bağlanılamadı.' }));
  const temiz = (u) => String(u || '').replace(/-/g, '').toLowerCase();
  const azHareket = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)');
  const durgun = () => hafifMi() || (azHareket && azHareket.matches);
  const isim = (ad) => { const b = el('span', '', ad || 'Oyuncu'); b.translate = false; return b; };

  /* ---------- Skinler ---------- */
  const skinAdres = new Map(); // uuid -> adres | null (bekliyor ya da yok)
  function skin(uuid) {
    const u = temiz(oyunHesabi(uuid));
    if (!skinAdres.has(u)) { skinAdres.set(u, null); api.kafaDokusu(u).then((d) => { if (d) skinAdres.set(u, d); else setTimeout(() => skinAdres.delete(u), 60000); }).catch(() => skinAdres.delete(u)); }
    const a = skinAdres.get(u), p = a && KczDolap.pikselAl(a);
    if (!p) return 'kcz';
    // İnce kol: kolun dördüncü sütunu boş
    let ince = true; for (let y = 20; y < 32 && ince; y++) if (p[(y * 64 + 54) * 4 + 3] > 0) ince = false;
    skinEkle('ark:' + u, p, ince);
    return 'ark:' + u;
  }

  /* ---------- Arkadaşların kıyafeti ---------- */
  let dolaplar = new Map(), dolapZaman = 0;
  async function dolaplariAl(zorla) {
    if (!girisli || (!zorla && Date.now() - dolapZaman < 30000)) return;
    dolapZaman = Date.now();
    const r = await sosyal('arkadas_dolap');
    if (r.ok && Array.isArray(r.veri)) dolaplar = new Map(r.veri.map((x) => [temiz(x.mc_uuid), x]));
    oncuAl([...dolaplar.keys()]); oncuBak();
  }

  /* ---------- Öncü rozeti: 30 dakika oynayan ilk 500 kişi (KCZ Core 220-rozet.sql) ---------- */
  const oncu = new Map(); // uuid -> sıra
  const YILDIZ = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2.2l2.9 6.2 6.8.8-5 4.6 1.3 6.7-6-3.3-6 3.3 1.3-6.7-5-4.6 6.8-.8z"/></svg>';
  async function oncuAl(uuidler) {
    if (!uuidler.length) return;
    const r = await sosyal('rozet_al', { p_uuidler: uuidler.slice(0, 100) });
    if (!r.ok || !Array.isArray(r.veri)) return; // sunucu rozeti henüz bilmiyorsa sessizce geç
    for (const u of uuidler) oncu.delete(temiz(u));
    for (const x of r.veri) if (x.rozet === 'oncu') oncu.set(temiz(x.uuid), x.sira);
    document.querySelectorAll('.oncu-mini').forEach(isaretDoldur);
  }
  function isaretDoldur(i) {
    const s = oncu.get(i.dataset.oncu); i.hidden = !s; if (!s) return;
    i.title = `Öncü #${s}`; if (!i.firstChild) i.innerHTML = YILDIZ;
  }
  /** Arkadaş listesinde adın yanındaki küçük yıldız */
  function oncuIsaret(uuid) { const i = el('span', 'oncu-mini'); i.dataset.oncu = temiz(uuid); isaretDoldur(i); return i; }
  // Kendi rozeti: kazanınca bir kere haber ver
  const ONCU_HABER = 'kcz-oncu-haber';
  async function oncuBak() {
    if (localStorage.getItem(ONCU_HABER)) return null;
    const r = await sosyal('oncu_durum'); if (!r.ok || !r.veri) return null;
    if (r.veri.sira) { localStorage.setItem(ONCU_HABER, '1'); bildirim(`Öncü rozetini kazandın! Sıran: #${r.veri.sira}`); }
    return r.veri;
  }
  function rozetYaz(s) { const k = $('profilOncu'); k.hidden = !s; if (!s) return; k.innerHTML = YILDIZ; k.append(el('span', '', `Öncü #${s}`)); }
  async function profilOncu(d, ben) {
    const yol = $('oncuYol'), ayni = () => profilVeri && profilVeri.d === d;
    rozetYaz(oncu.get(temiz(d.mc_uuid)));
    if (!ben) { await oncuAl([d.mc_uuid]); if (ayni()) rozetYaz(oncu.get(temiz(d.mc_uuid))); return; }
    const r = await sosyal('oncu_durum'); if (!ayni() || !r.ok || !r.veri) return;
    const v = r.veri; if (v.sira) { oncu.set(temiz(d.mc_uuid), v.sira); rozetYaz(v.sira); return; }
    if (!v.kalan) return;
    yol.textContent = ''; yol.hidden = false;
    const c = el('span', 'pet-cubuk'), i = el('i'); i.style.width = Math.round((v.dk / v.gereken) * 100) + '%'; c.append(i);
    yol.append(el('b', '', 'Öncü rozeti'), el('b', '', `${v.dk}/${v.gereken} dk`), c,
      el('small', '', ayarlar.durumPaylas ? `KCZ ile ${v.gereken} dakika oyna, senin olsun. ${v.kalan} rozet kaldı.` : 'Süren sayılsın diye Ayarlar\'dan durum paylaşımını aç.'));
  }
  /* ---------- Arkadaşını getir (KCZ Core 240-arkadasini-getir.sql): yeni gelen 30 dakika oynayınca ikisine de Dostluk pelerini ---------- */
  let getir = null, getirSon = 0;
  const getirHaber = () => 'kcz-getir-haber-' + temiz(benimKisi || hesapUuid);
  async function getirAl(zorla) {
    if (!girisli) { getir = null; getirCiz(); return; }
    if (!zorla && Date.now() - getirSon < 60000) return;
    getirSon = Date.now();
    const kim = hesapUuid, r = await sosyal('getir_durum');
    if (kim !== hesapUuid || !r.ok || !r.veri) return; // sunucu daveti henüz bilmiyorsa kutu gizli kalır
    getirYaz(r.veri);
  }
  function getirYaz(v) {
    const once = getir; getir = v;
    if (v.sahip && !localStorage.getItem(getirHaber())) { localStorage.setItem(getirHaber(), '1'); bildirim('Dostluk pelerinini kazandın! Dolap > Kıyafet > Pelerin\'den takabilirsin.'); }
    if (!once || once.sahip !== v.sahip) window.dolapOzelTazele();
    getirCiz();
  }
  function getirCiz() {
    const v = getir; $('getirKutu').hidden = !v || !benimKod; if (!v) return;
    yaz('getirYazi', v.sahip ? (v.gelen ? `Dostluk pelerini senin ✓ ${v.gelen} arkadaş getirdin.` : 'Dostluk pelerini senin ✓') : `KCZ'ye yeni gelen arkadaşın ${v.gereken} dakika oynayınca ikinize de Dostluk pelerini.`);
    $('getirGir').hidden = !v.girebilir;
    const l = $('getirListe'); l.textContent = '';
    const satir = (ad, dk) => { const s = el('div', 'getir-satir'), c = el('span', 'pet-cubuk'), i = el('i'); i.style.width = Math.round(dk / v.gereken * 100) + '%'; c.append(i); s.append(isim(ad), el('b', '', `${dk}/${v.gereken} dk`), c); return s; };
    if (v.eden && !v.eden.tamam) {
      l.append(satir(v.eden.ad, v.dk), el('small', '', ayarlar.durumPaylas ? 'Seni getiren. Süren dolunca pelerin ikinizin.' : 'Süren sayılsın diye Ayarlar\'dan durum paylaşımını aç.'));
    }
    for (const x of v.bekleyen) l.append(satir(x.ad, x.dk));
  }
  $('getirKod').addEventListener('input', (e) => { e.target.value = e.target.value.replace(/\D/g, '').slice(0, 6); });
  $('getirKod').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('getirKaydet').click(); });
  $('getirKaydet').addEventListener('click', async () => {
    const kod = $('getirKod').value, b = $('getirKaydet');
    if (kod.length !== 6) { bildirim('Seni getiren arkadaşının 6 haneli ID\'sini yaz.', true); return; }
    b.disabled = true; const r = await sosyal('getir_kod', { p_kod: kod }); b.disabled = false;
    if (!r.ok) { bildirim(r.hata, true); return; }
    $('getirKod').value = ''; bildirim('Kaydedildi. Arkadaşlık isteği de gönderildi.'); getirYaz(r.veri);
  });
  $('getirKopyala').addEventListener('click', async () => {
    const y = dilT('KCZ Launcher ile Minecraft oynuyorum, sen de gel: https://kcz.com.tr\nAçınca Arkadaşlar bölümünde "Seni kim getirdi?" yerine benim ID\'mi yaz: {id}').replace('{id}', benimKod);
    try { await navigator.clipboard.writeText(y); bildirim('Davet yazısı kopyalandı. Arkadaşına gönder.'); } catch { bildirim(benimKod); }
  });
  setInterval(() => { if (!document.hidden && oyunDurumu !== 'acik') getirAl(); }, 15000);
  /** Dolap'taki kilitli pelerinden: arkadaş panelini aç, kutuyu göster */
  function getirAc() { const b = document.querySelector('[data-sol="arkadas"]'); if (b) b.click(); getirAl(true); $('getirKutu').scrollIntoView({ block: 'nearest' }); }
  // Tanımadığımız (daha yeni sürümdeki) parçalar atlanır
  function kiyafet(uuid) {
    const d = dolaplar.get(temiz(uuid)), s = (d && d.secim) || {}, o = { sv: d ? d.pet_seviye : 1, yer: s.yer };
    if (PET[s.pet]) { o.pet = s.pet; o.petRenk = s.petRenk; }
    for (const p of ['sapka', 'maske', 'zirh', 'sirt', 'pelerin']) if (KCZ3D.TAKI[s[p]]) o[p] = s[p];
    return o;
  }
  // Bütün arkadaşlar tek ekran kartı yüzeyinde çizilir, oradan kendi tuvallerine geçer
  let G = KczGL(document.createElement('canvas'));
  function tuvaleCiz(c, kisi, t, aci, poz) {
    if (G && (G.olu || KczGL.yavas)) G = null;
    if (G) {
      try { sahneCiz(G.yuzey(c.width, c.height), { ...kisi, poz }, t, aci); } catch (x) { console.error('lobi', x); return; }
      const g = c.getContext('2d'); g.globalCompositeOperation = 'copy'; g.drawImage(G.tuval, 0, 0, c.width, c.height, 0, 0, c.width, c.height); g.globalCompositeOperation = 'source-over'; return;
    }
    const T = c.__T && c.__T.w === c.width && c.__T.h === c.height ? c.__T : (c.__T = Tuval(c.width, c.height));
    try { sahneCiz(T, { ...kisi, poz }, t, aci); } catch (x) { console.error('lobi', x); return; }
    c.getContext('2d').putImageData(new ImageData(T.px, c.width, c.height), 0, 0);
  }

  /* ---------- Lobi ---------- */
  const lobi = $('lobi'), LOBI_AC = 'kcz-lobi';
  const lobiAcik = () => localStorage.getItem(LOBI_AC) !== '0';
  let kisiler = [], lobiImza = '', lobiSira = 0, lobiSon = 0, sure = 6, kalite = 1;
  function yer() {
    const s = $('sahne'), v = $('vitrin').getBoundingClientRect(), r = s.getBoundingClientRect();
    if (!r.width) return null;
    let sag = v.left + v.width / 2 - r.left - 128 * vitrinOlcegi(), ust = 0;
    const kontrol = s.querySelector('.skin-kontrol').getBoundingClientRect();
    let alt = 16;
    if (kontrol.width) sag = Math.min(sag, kontrol.left - r.left - 8);
    // Yazıların ve (manzara temalarında ana alandaki) OYNA düğmesinin altında durur
    for (const e of [s.querySelector('.sahne-bilgi'), document.querySelector('.oyna-blok')]) {
      if (!e) continue;
      const b = e.getBoundingClientRect();
      if (!b.width || b.left >= r.left + sag || b.right <= r.left + 10) continue;
      // OYNA alttaysa (Sinema, Gece) onun üstünde dururlar
      if (b.top - r.top > r.height * 0.55) alt = Math.max(alt, r.bottom - b.top + 12); else ust = Math.max(ust, b.bottom - r.top);
    }
    const bosluk = r.height - ust - alt - 40, kac = Math.min(4, arkSon.length);
    // Dört arkadaş yan yana sığsın diye gerekirse biraz küçülür
    const boy = Math.round(Math.min(bosluk, r.height * 0.56, 380, Math.max(185, (sag - 70) / kac / 0.64)));
    return boy < 130 || sag < 150 ? null : { sag, alt: Math.round(alt), boy, en: r.width, aralik: Math.round(boy * 0.64) };
  }
  function lobiCiz() {
    if (dolapAcik()) return; // dolap kapanınca yeniden yerleşir
    const kapat = () => { lobi.hidden = true; lobi.textContent = ''; $('sahne').classList.remove('lobi-var'); kisiler = []; lobiImza = ''; menuKapat(); };
    if (!lobiAcik() || !girisli || !arkSon.length || ayarlar.tema === 'sade') { kapat(); return; }
    const y = yer(); if (!y) { if (!$('sayfa-ana').classList.contains('aktif')) return; kapat(); return; }
    const sirali = [...arkSon].sort((a, b) => (b.oyunda - a.oyunda) || (b.cevrimici - a.cevrimici) || (new Date(b.son || 0) - new Date(a.son || 0)) || String(a.ad).localeCompare(String(b.ad)));
    const sigan = Math.max(1, Math.min(6, Math.floor((y.sag - (arkSon.length > 4 ? 60 : 8)) / y.aralik)));
    const liste = sirali.slice(0, sigan), fazla = sirali.length - liste.length;
    const dpr = Math.min(G ? 2 : 1.25, window.devicePixelRatio || 1) * (G ? 1 : kalite), w = Math.round(y.boy * 0.9 * dpr), h = Math.round(y.boy * dpr);
    const im = JSON.stringify([liste.map((a) => [a.mc_uuid, a.ad, a.oyunda, a.cevrimici, a.sunucu, (dolaplar.get(temiz(a.mc_uuid)) || {}).dogum_bugun]), fazla, y, w]);
    if (im === lobiImza) return;
    const ayni = kisiler.length === liste.length && kisiler.every((k, i) => k.uuid === liste[i].mc_uuid);
    lobiImza = im;
    lobi.hidden = false; $('sahne').classList.add('lobi-var');
    lobi.style.right = Math.round(y.en - y.sag) + 'px'; lobi.style.bottom = y.alt + 'px';
    lobi.textContent = '';
    kisiler = liste.map((a, i) => {
      const b = el('button', 'lobi-kisi ' + (a.oyunda ? 'oyunda' : a.cevrimici ? 'cevrimici' : 'kapali')); b.type = 'button'; b.style.width = y.aralik + 'px';
      if (ayni) b.style.animation = 'none'; else b.style.animationDelay = i * 70 + 'ms';
      const c = document.createElement('canvas'); c.className = 'lobi-tuval'; c.width = w; c.height = h; c.style.width = Math.round(y.boy * 0.9) + 'px'; c.style.height = y.boy + 'px'; c.style.margin = `0 ${-Math.round((y.boy * 0.9 - y.aralik) / 2)}px ${-Math.round(y.boy * 0.075)}px`;
      const golge = el('span', 'lobi-golge'); golge.style.top = Math.round(y.boy * 0.875) + 'px';
      const ad = el('span', 'lobi-ad'), bb = el('b'), dogum = (dolaplar.get(temiz(a.mc_uuid)) || {}).dogum_bugun;
      bb.append(el('i'), isim(a.ad)); ad.append(bb, el('small', '', dogum ? 'Doğum günü!' : a.oyunda && a.sunucu ? (dunyaMi(a.sunucu) ? 'Kendi dünyasında' : sunucuAdi(a.sunucu)) : a.oyunda ? 'Oyunda' : a.cevrimici ? 'Launcher açık' : 'Çevrimdışı'));
      b.append(golge, c, ad); b.setAttribute('aria-label', `${a.ad}: ${arkDurum(a)}`);
      b.addEventListener('click', (e) => { e.stopPropagation(); menuAc(a, b); });
      const k = { uuid: a.mc_uuid, a, c, b, faz: i * 1.9, imza: '', ustunde: false };
      b.addEventListener('pointerenter', () => { k.ustunde = true; }); b.addEventListener('pointerleave', () => { k.ustunde = false; });
      lobi.append(b); return k;
    });
    if (fazla > 0) { const f = el('button', 'lobi-fazla', `+${fazla}`); f.type = 'button'; f.title = 'Bütün arkadaşların'; f.addEventListener('click', () => solSekmeAc('arkadas')); lobi.append(f); }
  }
  let menu = null;
  function menuKapat() { if (menu) { menu.remove(); menu = null; } }
  function menuAc(a, b) {
    const ayni = menu && menu.dataset.uuid === a.mc_uuid; menuKapat(); if (ayni) return;
    menu = el('div', 'lobi-menu'); menu.dataset.uuid = a.mc_uuid;
    const ekle = (ad, f, c) => { const d = el('button', c || '', ad); d.type = 'button'; d.addEventListener('click', () => { menuKapat(); f(); }); menu.append(d); };
    if (a.oyunda && a.sunucu) ekle('Yanına git', () => sunucuyaKatil(a.sunucu), 'git');
    ekle('Mesaj gönder', () => { solSekmeAc('arkadas'); sohbetAc(a); });
    ekle('Profilini gör', () => profilAc(a.mc_uuid));
    if (a.cevrimici && !a.oyunda) ekle('Sunucuma çağır', () => davetEt(a.mc_uuid));
    $('sahne').append(menu);
    const s = $('sahne').getBoundingClientRect(), r = b.getBoundingClientRect();
    menu.style.left = Math.max(8, Math.min(s.width - menu.offsetWidth - 8, r.left - s.left + r.width / 2 - menu.offsetWidth / 2)) + 'px';
    menu.style.top = Math.max(8, r.top - s.top + r.height * 0.3) + 'px';
    menu.firstChild.focus();
  }
  document.addEventListener('click', (e) => { if (menu && !menu.contains(e.target)) menuKapat(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && menu) { e.stopImmediatePropagation(); menuKapat(); } }, true);

  function kare(ms) {
    requestAnimationFrame(kare);
    if (document.hidden || oyunDurumu === 'acik') return;
    profilKare(ms);
    if (!kisiler.length || lobi.hidden || ms - lobiSon < (G ? 30 : Math.max(34, sure * 5))) return;
    if (!$('sayfa-ana').classList.contains('aktif') || dolapAcik()) return;
    lobiSon = ms;
    // İşlemciyle çizerken her karede bir arkadaş, ekran kartıyla hepsi; çevrimdışı olanlar ve hafif modda herkes sadece değişince
    for (let i = 0; i < kisiler.length; i++) {
      const k = kisiler[lobiSira++ % kisiler.length], d = kiyafet(k.uuid); d.skin = skin(k.uuid);
      const sabit = durgun() || (!k.a.cevrimici && !k.a.oyunda);
      const imza = sabit ? JSON.stringify(d) + (d.skin !== 'kcz') : '';
      if (sabit && imza === k.imza) continue;
      k.imza = imza;
      const t = sabit ? 1.2 : ms / 1000 + k.faz;
      const selam = !sabit && (k.ustunde || (k.a.oyunda && t % 7 < 2.6)), bas = performance.now();
      tuvaleCiz(k.c, d, t, 22, selam || (sabit && k.a.oyunda) ? (b, a) => KczDolap.poz('salla')(b, a, t) : null);
      if (G) continue;
      sure += (performance.now() - bas - sure) * 0.15;
      if (sure > 12 && kalite > 0.6) { kalite = Math.max(0.6, kalite * 0.8); sure = 7; lobiCiz(); }
      break;
    }
  }
  requestAnimationFrame(kare);
  window.addEventListener('resize', () => lobiCiz());
  const ls = $('lobiSec'); ls.checked = lobiAcik();
  ls.addEventListener('change', () => { localStorage.setItem(LOBI_AC, ls.checked ? '1' : '0'); lobiCiz(); });

  /* ---------- Pet seviyesi çubuğu ---------- */
  window.petCubugu = (kutu, pet, liste, dk, sv) => {
    kutu.hidden = !pet || !liste[pet]; if (kutu.hidden) return;
    const s = sv || (dk === undefined ? 1 : Math.min(50, 1 + Math.floor(Math.sqrt(dk / 20)))), bas = 20 * (s - 1) ** 2, son = 20 * s * s;
    kutu.textContent = '';
    const b = el('b', '', liste[pet].ad), not = el('span', '', s >= 50 ? 'En yüksek seviye' : dk === undefined ? '' : `Sonraki seviyeye ${sureYazi(son - dk)}`);
    kutu.append(b, el('b', '', `Seviye ${s}`));
    if (dk !== undefined) { const c = el('span', 'pet-cubuk'), i = el('i'); i.style.width = (s >= 50 ? 100 : Math.round(((dk - bas) / (son - bas)) * 100)) + '%'; c.append(i); kutu.append(c, not); }
  };

  /* ---------- Profilde karakter ---------- */
  let profilVeri = null, profilSon = 0;
  const benimKiyafet = () => { const s = KczDolap.secim(); return { ...s, sv: KczDolap.seviye(s.pet) }; };
  const profilKisi = () => ({ ...(profilVeri.ben ? benimKiyafet() : kiyafet(profilVeri.uuid)), skin: skin(profilVeri.uuid) });
  function profilKare(ms) {
    if (!profilVeri || ms - profilSon < (G ? 14 : 48)) return; profilSon = ms;
    const t = durgun() ? 1.2 : ms / 1000;
    tuvaleCiz($('profilKarakter'), profilKisi(), t, durgun() ? -20 : -14 + Math.sin(t * 0.6) * 20, t % 8 < 2.4 && !durgun() ? (b, a) => KczDolap.poz('salla')(b, a, t) : null);
  }
  function profil(d, ben) {
    profilVeri = d && d.mc_uuid ? { uuid: d.mc_uuid, ben, d } : null;
    $('profilKarakter').hidden = !profilVeri; $('profilPaylas').hidden = !(profilVeri && ben); $('profilSikayet').hidden = !(profilVeri && !ben); $('profilPet').hidden = true;
    $('profilOncu').hidden = true; $('oncuYol').hidden = true;
    if (!profilVeri) return;
    profilOncu(d, ben);
    const k = profilKisi(); petCubugu($('profilPet'), k.pet, PET, ben ? KczDolap.dk(k.pet) : undefined, ben ? 0 : k.sv);
  }

  /* ---------- Profil kartı: resim ---------- */
  function yuvarlak(g, x, y, w, h, r) { g.beginPath(); g.roundRect(x, y, w, h, r); }
  function sigdir(g, metin, en, boy, kalin) { let b = boy; do { g.font = `${kalin} ${b}px system-ui, "Segoe UI", sans-serif`; b -= 2; } while (g.measureText(metin).width > en && b > 14); }
  function kartCiz() {
    const d = profilVeri.d, c = document.createElement('canvas'); c.width = 1200; c.height = 630;
    const g = c.getContext('2d'), st = getComputedStyle(document.body), v = st.getPropertyValue('--v').trim() || '#fafafa', yaziR = '#f7f7f8', soluk = 'rgba(255,255,255,.62)';
    const z = g.createLinearGradient(0, 0, 1200, 630); z.addColorStop(0, '#17181d'); z.addColorStop(1, '#0b0c0f'); g.fillStyle = z; g.fillRect(0, 0, 1200, 630);
    const isik = g.createRadialGradient(300, 330, 20, 300, 330, 420); isik.addColorStop(0, v); isik.addColorStop(1, 'transparent'); g.globalAlpha = 0.3; g.fillStyle = isik; g.fillRect(0, 0, 760, 630); g.globalAlpha = 1;
    g.fillStyle = 'rgba(0,0,0,.5)'; g.beginPath(); g.ellipse(300, 566, 130, 18, 0, 0, Math.PI * 2); g.fill();
    const k = document.createElement('canvas'); k.width = 590; k.height = 600; tuvaleCiz(k, profilKisi(), 1.2, -20, null); g.drawImage(k, 25, 16);
    const X = 620, t = (s) => dilT(s);
    g.fillStyle = v; g.font = '800 30px system-ui, "Segoe UI", sans-serif'; g.fillText('KCZ', X, 82);
    g.fillStyle = yaziR; sigdir(g, d.ad, 520, 66, 800); g.fillText(d.ad, X, 168);
    g.fillStyle = soluk; g.font = '600 26px system-ui, "Segoe UI", sans-serif'; g.fillText(`ID ${d.kod || ''}`, X, 210);
    const os = oncu.get(temiz(d.mc_uuid));
    if (os) {
      const ox = X + g.measureText(`ID ${d.kod || ''}`).width + 24, oy = `★ ${t(`Öncü #${os}`)}`; g.font = '750 22px system-ui, "Segoe UI", sans-serif';
      g.fillStyle = 'rgba(251,191,36,.16)'; yuvarlak(g, ox, 182, g.measureText(oy).width + 28, 38, 19); g.fill(); g.fillStyle = '#fbbf24'; g.fillText(oy, ox + 14, 209);
    }
    const kutu = (x, y, w, b, a) => { g.fillStyle = 'rgba(255,255,255,.07)'; yuvarlak(g, x, y, w, 106, 18); g.fill(); g.fillStyle = yaziR; sigdir(g, b, w - 40, 34, 750); g.fillText(b, x + 20, y + 49); g.fillStyle = soluk; sigdir(g, a, w - 40, 20, 500); g.fillText(a, x + 20, y + 82); };
    kutu(X, 248, 252, t(sureYazi(d.toplam_dk)), t('Toplam oynama')); kutu(X + 268, 248, 252, t(sureYazi(d.hafta_dk)), t('Son 7 gün'));
    const ki = profilKisi();
    if (ki.pet) kutu(X, 370, 520, t(PET[ki.pet].ad), `${t('Petim')} · ${t(`Seviye ${ki.sv || 1}`)}`);
    if (d.hakkinda) { g.fillStyle = soluk; sigdir(g, d.hakkinda, 520, 24, 500); g.fillText(d.hakkinda, X, ki.pet ? 522 : 400); }
    g.fillStyle = soluk; g.font = '600 24px system-ui, "Segoe UI", sans-serif'; g.fillText('kcz.com.tr', X, 578);
    return c;
  }
  $('profilPaylas').addEventListener('click', async () => {
    if (!profilVeri) return;
    const b = $('profilPaylas'); b.disabled = true;
    try {
      const r = await api.profilKartiKaydet(kartCiz().toDataURL('image/png'));
      if (!r || !r.ok) bildirim((r && r.hata) || 'Resim hazırlanamadı.', true);
      else bildirim(r.veri.kopyalandi ? 'Kartın kopyalandı. Discord\'da Ctrl+V ile yapıştır.' : 'Kartın Galeri\'ye kaydedildi.');
    } catch (x) { console.error('profil kartı', x); bildirim('Resim hazırlanamadı.', true); }
    b.disabled = false;
  });

  /* ---------- Şikayet et / engelle ---------- */
  const NEDENLER = [['hakaret', 'Hakaret, küfür'], ['taciz', 'Rahatsız ediyor'], ['uygunsuz', 'Uygunsuz içerik'], ['dolandirici', 'Dolandırıcılık'], ['diger', 'Diğer']];
  let sikayetKim = null, neden = '';
  function nedenCiz() {
    const k = $('sikayetNedenler'); k.textContent = '';
    for (const [id, ad] of NEDENLER) { const b = el('button', id === neden ? 'aktif' : '', ad); b.type = 'button'; b.setAttribute('role', 'radio'); b.setAttribute('aria-checked', String(id === neden)); b.addEventListener('click', () => { neden = id; nedenCiz(); }); k.append(b); }
    $('sikayetGonder').disabled = !neden;
  }
  function sikayetAc(uuid, ad) {
    sikayetKim = { uuid: temiz(uuid), ad }; neden = ''; nedenCiz();
    $('sikayetBaslik').translate = false; yaz('sikayetBaslik', ad || 'Oyuncu'); $('sikayetAciklama').value = ''; $('sikayetMesajlar').checked = true;
    const e = $('engelleBtn'); e.classList.remove('emin'); e.textContent = 'Engelle'; e.disabled = false;
    $('sikayetPerde').hidden = false;
  }
  const sikayetKapat = () => { $('sikayetPerde').hidden = true; };
  $('sikayetKapat').addEventListener('click', sikayetKapat);
  $('sikayetPerde').addEventListener('click', (e) => { if (e.target === $('sikayetPerde')) sikayetKapat(); });
  $('sikayetGonder').addEventListener('click', async () => {
    const b = $('sikayetGonder'); b.disabled = true;
    const r = await sosyal('sikayet_et', { p_kim: sikayetKim.uuid, p_neden: neden, p_aciklama: $('sikayetAciklama').value.trim(), p_mesajlar: $('sikayetMesajlar').checked });
    b.disabled = false;
    if (!r.ok) { bildirim(r.hata, true); return; }
    bildirim('Şikayetin gönderildi. Teşekkürler.'); sikayetKapat();
  });
  $('engelleBtn').addEventListener('click', async () => {
    const b = $('engelleBtn');
    if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin? Tekrar bas'; return; }
    b.disabled = true;
    const r = await sosyal('engelle', { p_kim: sikayetKim.uuid }); b.disabled = false;
    if (!r.ok) { bildirim(r.hata, true); return; }
    bildirim(`${sikayetKim.ad} engellendi.`); sikayetKapat(); profilKapat(); sohbetKapat(); engelleriAl(); arkadaslariYukle();
  });
  $('profilSikayet').addEventListener('click', () => { if (profilVeri) { const p = profilVeri; sikayetAc(p.uuid, p.d.ad); } });
  $('sohbetSikayet').addEventListener('click', () => { $('sohbetMenu').hidden = true; if (sohbetKim) sikayetAc(sohbetKim.mc_uuid, sohbetKim.ad); });
  async function engelleriAl() {
    const r = girisli ? await sosyal('engel_listesi') : { ok: true, veri: [] };
    if (!r.ok || !Array.isArray(r.veri)) return;
    const k = $('engelListe'); k.textContent = ''; $('engelBos').hidden = r.veri.length > 0;
    for (const x of r.veri) {
      const s = el('div', 'sifre-satir'), ad = isim(x.ad), b = el('button', 'ikincil kucuk', 'Engeli kaldır'); ad.style.flex = '1';
      b.addEventListener('click', async () => { b.disabled = true; const y = await sosyal('engel_kaldir', { p_kim: x.mc_uuid }); if (!y.ok) { b.disabled = false; bildirim(y.hata, true); return; } engelleriAl(); });
      s.append(ad, b); k.append(s);
    }
  }
  const bs = $('bilgiSil'); let bsZaman = null;
  bs.addEventListener('click', async () => {
    if (!girisli) { bildirim('Önce Microsoft hesabınla giriş yap.', true); return; }
    if (!bs.classList.contains('emin')) { bs.classList.add('emin'); bs.textContent = 'Emin misin? Tekrar bas'; bsZaman = setTimeout(() => { bs.classList.remove('emin'); bs.textContent = 'Sil'; }, 6000); return; }
    clearTimeout(bsZaman); bs.disabled = true;
    const r = await sosyal('bilgilerimi_sil'); bs.disabled = false; bs.classList.remove('emin'); bs.textContent = 'Sil';
    if (!r.ok) { bildirim(r.hata, true); return; }
    localStorage.removeItem('kcz-kozmetik-giden'); KczGunler.dogumKaydet(0); bildirim('Bilgilerin silindi. Devam edersen yeni bir ID alırsın.'); arkadaslariYukle();
  });
  document.querySelectorAll('.ayar-kategori[data-bolum="gizlilik"]').forEach((b) => b.addEventListener('click', engelleriAl));

  /* ---------- Gruplar ---------- */
  let gruplar = [], grupIlk = true, acik = null, sonId = 0, sonGun = '', grupZaman = null, yukleniyor = false, sesGrubu = null;
  const okunmamis = () => gruplar.reduce((t, g) => t + (Number(g.okunmamis) || 0), 0);
  const digerleri = (g) => (g.uyeler || []).filter((u) => temiz(u.mc_uuid) !== (benimKisi || hesapUuid));
  const sestekiler = (g) => digerleri(g).filter((u) => u.seste);
  function kafalar(kutu, g) { kutu.textContent = ''; for (const u of digerleri(g).slice(0, 3)) { const i = el('img'); i.alt = ''; kafaKoy(i, oyunHesabi(u.mc_uuid)); kutu.append(i); } }
  const grupDurum = (g) => { const s = sestekiler(g).length; return s ? `${g.uyeler.length} üye · ${s} kişi sesli odada` : `${g.uyeler.length} üye`; };
  async function gruplariAl() {
    const r = girisli ? await sosyal('grup_listesi') : { ok: true, veri: [] };
    if (!r.ok) return;
    const yeni = Array.isArray(r.veri) ? r.veri.map((g) => ({ ...g, id: Number(g.id), uyeler: g.uyeler || [] })) : [];
    for (const g of yeni) for (const u of g.uyeler) if (u.oyun_uuid) oyunUuid.set(u.mc_uuid, u.oyun_uuid);
    for (const g of yeni) {
      const e = gruplar.find((x) => x.id === g.id), gorunur = acik && acik.id === g.id;
      if (!grupIlk && !e) bildirim(`${g.ad} grubuna eklendin.`);
      else if (e && Number(g.okunmamis) > Number(e.okunmamis) && !gorunur) bildirim(`${g.ad} grubunda yeni mesaj var.`);
    }
    grupIlk = false; gruplar = yeni; grupListeCiz();
    if (acik) { const g = gruplar.find((x) => x.id === acik.id); if (g) { acik = g; grupUst(); } else grupKapat(); }
    if (sesGrubu && !gruplar.some((g) => g.id === sesGrubu.id)) sesAyril();
  }
  let listeImza = '';
  function grupListeCiz() {
    const k = $('grupListe'), im = JSON.stringify([gruplar, girisli, acik && acik.id, arkSon.length > 0]); if (im === listeImza) return; listeImza = im;
    k.textContent = ''; if (!girisli || (!gruplar.length && !arkSon.length)) return;
    const bas = el('div', 'ark-baslik grup-baslik'), kur = el('button', '', '+ Grup kur'); kur.type = 'button'; kur.addEventListener('click', () => grupPerdeAc(null)); bas.append(el('span', '', 'Gruplar'), kur); k.append(bas);
    for (const g of gruplar) {
      const s = el('div', 'ark' + (sestekiler(g).length ? ' sesli' : '') + (acik && acik.id === g.id ? ' secili' : '')), kf = el('span', 'grup-kafalar'), bi = el('span', 'ark-bilgi'), ad = el('b'); ad.append(isim(g.ad)); kafalar(kf, g); s.style.animation = 'none';
      bi.append(ad, el('small', '', grupDurum(g))); s.append(kf, bi); const n = Number(g.okunmamis); if (n) s.append(el('span', 'ark-rozet', n > 9 ? '9+' : String(n)));
      s.addEventListener('click', () => grupAc(g)); k.append(s);
    }
  }
  function grupUst() {
    yaz('grupAd', acik.ad); yaz('grupDurum', grupDurum(acik)); kafalar($('grupKafalar'), acik);
    const k = $('grupSes'), ben = sesGrubu && sesGrubu.id === acik.id, s = sestekiler(acik); k.textContent = '';
    const yazi = el('span', '', ben ? 'Sesli odadasın.' : s.length ? `Sesli odada: ${s.map((x) => x.ad).join(', ')}` : 'Sesli oda boş.');
    const b = el('button', ben ? 'ikincil kucuk tehlike' : 'birincil kucuk', ben ? 'Ayrıl' : 'Sesli odaya gir'); b.type = 'button';
    b.addEventListener('click', () => { if (ben) sesAyril(); else { b.disabled = true; sesGir(acik); } }); k.append(yazi, b);
  }
  function grupAc(g) {
    sohbetKapat(); acik = g; g.okunmamis = 0; sonId = 0; sonGun = ''; $('grupMenu').hidden = true;
    $('grupAkis').textContent = ''; $('grupAkis').append(el('div', 'sohbet-bos', 'Yükleniyor…')); grupUst(); $('grupSohbet').hidden = false; grupListeCiz();
    setTimeout(() => $('grupGirdi').focus(), 50); mesajlar(); clearInterval(grupZaman);
    grupZaman = setInterval(() => { if (!document.hidden && oyunDurumu !== 'acik') mesajlar(); }, 2500);
  }
  function grupKapat() { if (!acik) return; $('grupSohbet').hidden = true; clearInterval(grupZaman); acik = null; grupListeCiz(); }
  function balon(m) {
    const gun = gunAdi(m.zaman); if (gun !== sonGun) { $('grupAkis').append(el('div', 'sohbet-gun', gun)); sonGun = gun; }
    const b = el('div', 'balon ' + (m.benden ? 'ben' : 'o')); b.translate = false;
    if (!m.benden) b.append(el('span', 'balon-ad', m.ad || 'Oyuncu'));
    b.append(document.createTextNode(m.metin), el('small', '', new Date(m.zaman).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })));
    $('grupAkis').append(b); return b;
  }
  async function mesajlar() {
    if (!acik || yukleniyor) return; yukleniyor = true; const g = acik.id, akis = $('grupAkis');
    try {
      const r = await sosyal('grup_mesajlari_al', { p_grup: g, p_sonra: sonId }); if (!acik || acik.id !== g) return;
      if (!r.ok) { if (!sonId) { akis.textContent = ''; akis.append(el('div', 'sohbet-bos', r.hata)); } return; }
      const yeni = (r.veri || []).map((m) => ({ ...m, id: Number(m.id) })).filter((m) => m.id > sonId);
      if (!yeni.length) { if (!sonId && !akis.querySelector('.balon')) { akis.textContent = ''; akis.append(el('div', 'sohbet-bos', 'Henüz mesaj yok. İlk mesajı sen at!')); } return; }
      const asagida = akis.scrollHeight - akis.scrollTop - akis.clientHeight < 60;
      akis.querySelectorAll('.sohbet-bos, .balon.gidiyor').forEach((x) => x.remove()); yeni.forEach(balon); sonId = yeni[yeni.length - 1].id; acik.okunmamis = 0;
      if (asagida || yeni.some((m) => m.benden)) akis.scrollTop = akis.scrollHeight;
    } finally { yukleniyor = false; if (acik && acik.id !== g) mesajlar(); }
  }
  $('grupForm').addEventListener('submit', async (e) => {
    e.preventDefault(); const gi = $('grupGirdi'), metin = gi.value.trim(); if (!metin || !acik) return;
    const g = acik.id; gi.value = ''; $('grupAkis').querySelectorAll('.sohbet-bos').forEach((x) => x.remove());
    const b = balon({ benden: true, metin, zaman: new Date().toISOString() }); b.classList.add('gidiyor'); $('grupAkis').scrollTop = $('grupAkis').scrollHeight;
    const r = await sosyal('grup_mesaj_gonder', { p_grup: g, p_metin: metin });
    if (!r.ok) { b.remove(); gi.value = metin; bildirim(r.hata, true); return; }
    mesajlar();
  });
  $('grupKapat').addEventListener('click', grupKapat);
  document.addEventListener('keydown', (e) => { if (e.key !== 'Escape') return; if (!$('sikayetPerde').hidden) { e.stopImmediatePropagation(); sikayetKapat(); } else if (!$('grupPerde').hidden) { e.stopImmediatePropagation(); $('grupPerde').hidden = true; } else if (acik) grupKapat(); }, true);
  // İki basışta onay isteyen küçük düğme
  function emin(b, f) { const ad = b.textContent; b.type = 'button'; b.addEventListener('click', async (e) => { e.stopPropagation(); if (!b.classList.contains('emin')) { b.classList.add('emin'); b.textContent = 'Emin misin?'; setTimeout(() => { b.classList.remove('emin'); b.textContent = ad; }, 4000); return; } b.disabled = true; await f(); }); return b; }
  $('grupMenuBtn').addEventListener('click', (e) => {
    e.stopPropagation(); const m = $('grupMenu'); if (!m.hidden) { m.hidden = true; return; }
    m.textContent = ''; const g = acik;
    for (const u of g.uyeler) {
      const s = el('div', 'grup-uye'), i = el('img'); i.alt = ''; kafaKoy(i, oyunHesabi(u.mc_uuid)); s.append(i, isim(u.ad));
      if (temiz(u.mc_uuid) !== (benimKisi || hesapUuid)) {
        if (g.kurucu) s.append(emin(el('button', '', 'Çıkar'), async () => { const r = await sosyal('grup_cik', { p_grup: g.id, p_kim: u.mc_uuid }); if (!r.ok) bildirim(r.hata, true); m.hidden = true; gruplariAl(); }));
        const b = el('button', '', '⚑'); b.type = 'button'; b.title = 'Şikayet et ya da engelle'; b.setAttribute('aria-label', 'Şikayet et ya da engelle'); b.addEventListener('click', () => { m.hidden = true; sikayetAc(u.mc_uuid, u.ad); }); s.append(b);
      } else s.append(el('small', 'soluk', 'Sen'));
      m.append(s);
    }
    const ek = el('button', '', 'Arkadaş ekle'); ek.type = 'button'; ek.addEventListener('click', () => { m.hidden = true; grupPerdeAc(g); });
    const ck = emin(el('button', 'tehlike', 'Gruptan çık'), async () => { const r = await sosyal('grup_cik', { p_grup: g.id }); if (!r.ok) { bildirim(r.hata, true); return; } if (sesGrubu && sesGrubu.id === g.id) sesAyril(); grupKapat(); gruplariAl(); });
    m.append(ek, ck); m.hidden = false;
  });
  $('grupSohbet').addEventListener('click', (e) => { if (!e.target.closest('#grupMenu, #grupMenuBtn')) $('grupMenu').hidden = true; });

  let perdeGrup = null;
  function grupPerdeAc(g) {
    const icinde = new Set(g ? g.uyeler.map((u) => temiz(u.mc_uuid)) : []), l = arkSon.filter((a) => !icinde.has(temiz(a.mc_uuid)));
    if (!l.length) { bildirim(g ? 'Bütün arkadaşların zaten bu grupta.' : 'Grup kurmak için önce arkadaş ekle.', true); return; }
    perdeGrup = g; yaz('grupPerdeBaslik', g ? 'Gruba arkadaş ekle' : 'Grup kur'); yaz('grupTamam', g ? 'Ekle' : 'Grubu kur'); $('grupAdSatir').hidden = !!g; $('grupAdGirdi').value = '';
    const k = $('grupSec'); k.textContent = '';
    for (const a of l) { const s = el('label'), i = el('img'), c = document.createElement('input'); c.type = 'checkbox'; c.value = a.mc_uuid; i.alt = ''; kafaKoy(i, oyunHesabi(a.mc_uuid)); s.append(i, isim(a.ad), c); k.append(s); }
    $('grupPerde').hidden = false; if (!g) $('grupAdGirdi').focus();
  }
  $('grupPerdeKapat').addEventListener('click', () => { $('grupPerde').hidden = true; });
  $('grupPerde').addEventListener('click', (e) => { if (e.target === $('grupPerde')) $('grupPerde').hidden = true; });
  $('grupTamam').addEventListener('click', async () => {
    const kim = [...$('grupSec').querySelectorAll('input:checked')].map((x) => x.value), b = $('grupTamam'), g = perdeGrup;
    if (!kim.length) { bildirim('En az bir arkadaşını seç.', true); return; }
    b.disabled = true; let r = null;
    if (g) { for (const u of kim) { r = await sosyal('grup_ekle', { p_grup: g.id, p_kim: u }); if (!r.ok) break; } } else r = await sosyal('grup_kur', { p_ad: $('grupAdGirdi').value.trim(), p_kimler: kim });
    b.disabled = false; if (!r.ok) { bildirim(r.hata, true); if (g) gruplariAl(); return; }
    $('grupPerde').hidden = true; grupIlk = true; await gruplariAl(); if (!g) { const y = gruplar.find((x) => x.id === Number(r.veri)); if (y) grupAc(y); }
  });

  /* ---------- Sesli oda ---------- */
  async function sesGir(g) {
    if (sesGrubu) KczGrupSes.ayril();
    const h = await KczGrupSes.katil(g.id, benimKisi || hesapUuid);
    if (h) { sesGrubu = null; bildirim(h, true); } else { sesGrubu = { id: g.id, ad: g.ad }; $('sesCubugu').classList.remove('acik'); yaz('sesCubukKim', 'Bağlanılıyor…'); }
    sesCiz(); gruplariAl();
  }
  function sesAyril() { KczGrupSes.ayril(); sesGrubu = null; sesCiz(); setTimeout(gruplariAl, 600); }
  function sesCiz() { $('sesCubugu').hidden = !sesGrubu; if (sesGrubu) yaz('sesCubukAd', sesGrubu.ad); yaz('sesSustur', 'Mikrofonu kapat'); if (acik) grupUst(); }
  $('sesAyril').addEventListener('click', sesAyril);
  $('sesSustur').addEventListener('click', () => yaz('sesSustur', KczGrupSes.sustur() ? 'Mikrofonu aç' : 'Mikrofonu kapat'));
  api.grupSesDinle((d) => {
    if (!sesGrubu || !d) return;
    const k = d.konusanlar || [], n = (d.odada || []).length;
    $('sesCubugu').classList.toggle('acik', !!d.oda && !d.hata);
    yaz('sesCubukKim', d.hata ? d.hata : k.length ? `Konuşan: ${k.join(', ')}` : !d.oda ? 'Bağlanılıyor…' : n ? `${n + 1} kişi odada` : 'Odada tek sensin');
  });

  /* ---------- Yenileme: arkadaş listesiyle birlikte ---------- */
  let hesapOnce = null, grupSon = 0;
  function yenile(bagli) {
    if (hesapOnce !== hesapUuid) {
      if (hesapOnce !== null) { if (sesGrubu) sesAyril(); grupKapat(); arkSon = []; dolaplar = new Map(); dolapZaman = 0; getir = null; getirSon = 0; getirCiz(); gruplar = []; grupIlk = true; KczGunler.dogumKaydet(0); }
      hesapOnce = hesapUuid;
      if (girisli) { KczDolap.yenile(); sosyal('dogum_gunu').then((r) => { if (r.ok) KczGunler.dogumKaydet(r.veri); }); }
    }
    lobiCiz(); grupListeCiz();
    if (bagli) { getirAl(); dolaplariAl().then(lobiCiz); if (Date.now() - grupSon > 3000) { grupSon = Date.now(); gruplariAl(); } }
  }
  window.KczSosyal = { yenile, okunmamis, profil, grupKapat, oncuIsaret, getirSahip: () => !!(getir && getir.sahip), getirAc };
})();
