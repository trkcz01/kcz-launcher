/* =========================================================
   Dolap: kıyafet (şapka, maske, zırh, sırt, pelerin) ve petler.
   Modeller kozmetik.js'te (KCZ3D). Bir şey takılıysa ana ekrandaki karakter tuvalde, oyuncunun kendi
   skiniyle çizilir; hiçbir şey takılı değilse eski karakter aynen kalır.
   Seçim bu bilgisayarda saklanır (localStorage: kcz-kozmetik) ve KCZ Core'a gönderilir: arkadaşların
   seni kıyafetinle görür. Özel gün parçaları (ozel-gunler.js) sadece o günlerde takılır.
   ========================================================= */
(function () {
  const ANAHTAR = 'kcz-kozmetik';
  const TURLER = [['takim', 'Takımlar'], ['sapka', 'Şapka'], ['maske', 'Maske'], ['zirh', 'Zırh'], ['sirt', 'Sırt'], ['pelerin', 'Pelerin'], ['ozel', 'Özel gün']];
  const GRUPLAR = [['hayvan', 'Hayvanlar'], ['kahraman', 'Kahramanlar'], ['fantastik', 'Fantastik']];
  const FANTASTIK = ['komur', 'boncuk', 'tik'];
  const PARCALAR = ['sapka', 'maske', 'zirh', 'sirt', 'pelerin'];
  const { PET, TAKI, TAKIM, BOYA, petKimligi, Tuval, parcaCiz, sahneCiz, skinEkle } = window.KCZ3D;
  const RENKLER = [['#d62f2f', 'Kırmızı'], ['#f0862e', 'Turuncu'], ['#f5c93a', 'Sarı'], ['#3fae4f', 'Yeşil'], ['#2fb8c4', 'Turkuaz'], ['#2f6fe0', 'Mavi'], ['#8a4fd8', 'Mor'], ['#f07ab4', 'Pembe'], ['#f4f4f6', 'Beyaz'], ['#2b2b33', 'Siyah']];
  const HEX = /^#[0-9a-f]{6}$/;
  // Hayvanlar her renge boyanmaz: sadece o hayvanda gerçekten olan renkler (ilk: kendi rengi). Fantastik petler ve
  // kahramanlar her rengi alır.
  const GERCEK = {
    pamuk: [['#ead8b8', 'Krem'], ['#e09a4f', 'Sarman'], ['#9a9ba0', 'Gri'], ['#8a6a4a', 'Tekir'], ['#2e2b2e', 'Siyah']],
    karabas: [['#efe8dc', 'Beyaz'], ['#ecdcb8', 'Açık krem'], ['#b8a78a', 'Boz'], ['#a8743e', 'Kahverengi']],
    marti: [['#c8ccd2', 'Gri'], ['#b9a58e', 'Yavru (kahverengi)']],
    tavsan: [['#f4f2ee', 'Beyaz'], ['#ead9bf', 'Krem'], ['#a7a5a3', 'Gri'], ['#8a6446', 'Kahverengi'], ['#33302f', 'Siyah']],
    muhabbet: [['#5aa8e6', 'Mavi'], ['#f2d64b', 'Sarı'], ['#4cc4b4', 'Turkuaz'], ['#eef2f4', 'Beyaz'], ['#a9b3b8', 'Gri']],
    papagan: [['#2f7fd8', 'Mavi'], ['#3fae4f', 'Yeşil'], ['#f2c23a', 'Sarı'], ['#9aa1a8', 'Gri']],
    baykus: [['#eeeae2', 'Kar beyazı'], ['#8f8a84', 'Gri'], ['#6a4a32', 'Koyu kahve'], ['#b07a4a', 'Kızıl']],
    penguen: [['#22252c', 'Siyah'], ['#5a6270', 'Gri'], ['#6d5a4a', 'Yavru (kahverengi)']],
    panda: [['#6b4a36', 'Kahverengi panda']],
    tilkicik: [['#b5501f', 'Koyu kızıl'], ['#d9b78a', 'Çöl tilkisi'], ['#f0ece6', 'Kutup tilkisi'], ['#4a4a52', 'Gümüş tilki']],
    sincap: [['#8d8a88', 'Gri'], ['#b88a5c', 'Açık kahve'], ['#2f2b29', 'Siyah']],
    kaplumbaga: [['#7a6038', 'Kahverengi'], ['#6f7a3c', 'Zeytin'], ['#3d4a2c', 'Koyu yeşil']]
  };
  const renkleri = (pet) => GERCEK[pet] ? GERCEK[pet].map(([r, ad]) => [r, ad]) : RENKLER;
  const renkUyar = (pet, r) => !GERCEK[pet] || GERCEK[pet].some((x) => x[0] === r);
  const petGrubu = (id) => PET[id].grup || (FANTASTIK.includes(id) ? 'fantastik' : 'hayvan');

  /* ---------- Seçim ---------- */
  function oku() {
    let v = {};
    try { v = JSON.parse(localStorage.getItem(ANAHTAR) || '{}') || {}; } catch { /* bozuksa boş */ }
    const giyilir = (id) => TAKI[id] && (!TAKI[id].gun || KczGunler.acik(TAKI[id].gun));
    const s = { pet: PET[v.pet] ? v.pet : '', yer: v.yer === 'omuz' ? 'omuz' : 'yan' };
    for (const p of PARCALAR) s[p] = giyilir(v[p]) && TAKI[v[p]].tur === p ? v[p] : '';
    // Her petin kendi rengi hatırlanır; petRenk takılı olanınki
    s.renkler = Object.fromEntries(Object.entries(v.renkler || {}).filter(([p, r]) => BOYA[p] && HEX.test(r) && renkUyar(p, r)));
    s.petRenk = s.renkler[s.pet] || '';
    return s;
  }
  let secim = oku(), tur = 'takim', grup = 'hayvan';
  const takili = () => !!secim.pet || PARCALAR.some((p) => secim[p]);
  function degis(yeni) {
    secim = { ...secim, ...yeni }; secim.petRenk = secim.renkler[secim.pet] || '';
    try { localStorage.setItem(ANAHTAR, JSON.stringify(secim)); } catch { /* yok */ }
    ciz('kiyafet'); ciz('pet'); gonder();
  }
  function boya(r) { const y = { ...secim.renkler }; if (r) y[secim.pet] = r; else delete y[secim.pet]; degis({ renkler: y }); }
  function renkCiz() {
    const kutu = $('petRenk'), l = BOYA[secim.pet]; kutu.hidden = !l; if (!l) return;
    const raf = $('petRenkler'), r = secim.petRenk; raf.textContent = '';
    for (const [k, ad] of [['', 'Kendi rengi'], ...renkleri(secim.pet)]) {
      const b = el('button', 'pet-renk' + (k === r ? ' aktif' : '')); b.type = 'button'; b.style.setProperty('--r', k || l[0]);
      b.title = dilT(ad); b.setAttribute('aria-label', dilT(ad)); b.setAttribute('aria-pressed', k === r ? 'true' : 'false');
      if (!k) b.classList.add('kendi');
      b.addEventListener('click', () => boya(k)); raf.append(b);
    }
    // Hayvanlarda istenen renk yok, sadece gerçek renkleri
    $('petRenkOzel').hidden = !!GERCEK[secim.pet];
    $('petRenkSec').value = r || l[0]; $('petRenkOzel').classList.toggle('aktif', !!r && !RENKLER.some((x) => x[0] === r));
  }
  // Renk seçicide gezerken ana ekrandaki pet anında boyanır; kayıt seçim bitince
  $('petRenkSec').addEventListener('input', (e) => { if (HEX.test(e.target.value)) secim = { ...secim, petRenk: e.target.value }; });
  $('petRenkSec').addEventListener('change', (e) => { if (HEX.test(e.target.value)) boya(e.target.value); });

  /* ---------- KCZ Core: kıyafetini arkadaşların görsün, pet seviyeleri ---------- */
  const GIDEN = 'kcz-kozmetik-giden';
  let gonderZaman = null, seviyeler = {};
  function gonder() {
    clearTimeout(gonderZaman);
    gonderZaman = setTimeout(async () => {
      if (!girisli) return;
      const v = JSON.stringify(secim), im = hesapUuid + v;
      if (localStorage.getItem(GIDEN) === im) return;
      const r = await api.sosyal('dolap_kaydet', { p_secim: secim }).catch(() => null);
      if (r && r.ok) { try { localStorage.setItem(GIDEN, im); } catch { /* yok */ } }
    }, 2500);
  }
  async function seviyeAl() {
    if (!girisli) return;
    const r = await api.sosyal('petlerim').catch(() => null);
    if (!r || !r.ok || !Array.isArray(r.veri)) return;
    seviyeler = Object.fromEntries(r.veri.map((x) => [x.pet, x])); ciz('pet');
  }
  // Özel gün bitince parça kendiliğinden çıkar
  function gunDenetle() { const y = oku(); if (JSON.stringify(y) !== JSON.stringify(secim)) degis(y); else ciz('kiyafet'); }
  window.KczDolap = {
    secim: () => ({ ...secim }), takili, seviye: (id) => (seviyeler[id] || {}).seviye || 1, dk: (id) => (seviyeler[id] || {}).dk || 0,
    // Seviye = 1 + √(dakika / 20), en çok 50 (KCZ Core ile aynı)
    sonraki: (id) => { const s = window.KczDolap.seviye(id); return s >= 50 ? null : { bas: 20 * (s - 1) ** 2, son: 20 * s * s }; },
    yenile: () => { gonder(); seviyeAl(); }, gunDenetle, pikselAl: (a) => pikselAl(a, 64, 64), poz: (ad) => POZLAR[ad],
  };

  /* ---------- Kartlar ---------- */
  function resim(model, w, h) {
    const c = document.createElement('canvas'); c.width = w; c.height = h; c.className = 'koz-resim';
    const an = JSON.stringify(model) + (model.takim || /^mini:/.test(model.id) ? skinNo : ''), hazir = resimler.get(an);
    if (hazir) { c.getContext('2d').putImageData(hazir, 0, 0); return c; }
    // Kartlar sırayla çizilir: dolap açılırken ekran takılmasın
    sira.push(() => { const T = Tuval(w, h); if (model.takim) sahneCiz(T, { ...model.takim, skin: skinKimligi() }, 1.2, -24); else parcaCiz(T, model.id, 1.2, -32); const r = new ImageData(T.px, w, h); resimler.set(an, r); c.getContext('2d').putImageData(r, 0, 0); });
    if (sira.length === 1) requestAnimationFrame(siradaki);
    return c;
  }
  const sira = [], resimler = new Map(); let skinNo = 0, skinSon = null; // çizilmiş kart resimleri; skin değişince numara artar

  function siradaki() {
    const bas = performance.now();
    while (sira.length && performance.now() - bas < 8) { const is = sira[0]; try { is(); } catch (e) { console.error('kozmetik kartı', e); } sira.shift(); }
    if (sira.length) requestAnimationFrame(siradaki);
  }
  function kart(ad, alt, secili, model, tikla) {
    const b = el('button', 'koz' + (secili ? ' secili' : '') + (model && model.takim ? ' uzun' : ''));
    b.type = 'button'; b.setAttribute('aria-pressed', secili ? 'true' : 'false');
    b.append(model ? resim(model, model.takim ? 150 : 160, model.takim ? 190 : 160) : el('span', 'koz-yok', '∅'), el('b', '', ad));
    if (alt) b.append(el('small', '', alt));
    b.addEventListener('click', tikla);
    return b;
  }
  function suzgec(kutu, liste, aktif, sec) {
    kutu.textContent = '';
    for (const [id, ad] of liste) { const b = el('button', id === aktif ? 'aktif' : '', ad); b.type = 'button'; b.addEventListener('click', () => sec(id)); kutu.append(b); }
  }
  function ciz(ad) {
    const bolum = document.querySelector(`#dolap [data-dbolum="${ad}"]`);
    if (!bolum || !bolum.classList.contains('aktif')) return;
    sira.length = 0;
    skinKimligi(); // skin değiştiyse kart resimleri yenilensin
    if (ad === 'kiyafet') {
      suzgec($('kozTurler'), TURLER, tur, (t) => { tur = t; ciz('kiyafet'); });
      const raf = $('kozRaf'); raf.textContent = '';
      if (tur === 'ozel') KczGunler.ciz(raf, (id, not, acik) => { const t = TAKI[id].tur, b = kart(TAKI[id].ad, not, secim[t] === id, { id }, () => degis({ [t]: secim[t] === id ? '' : id })); if (!acik) { b.disabled = true; b.classList.add('kilitli'); } return b; }, TAKI);
      else if (tur === 'takim') {
        const bos = Object.fromEntries(PARCALAR.map((p) => [p, '']));
        raf.append(kart('Boş', '', !PARCALAR.some((p) => secim[p]), null, () => degis(bos)));
        for (const id of Object.keys(TAKIM)) {
          const { ad: isim, ...parca } = TAKIM[id], tam = { ...bos, ...parca }, secili = PARCALAR.every((p) => secim[p] === tam[p]);
          raf.append(kart(isim, '', secili, { takim: tam }, () => degis(secili ? bos : tam)));
        }
      } else {
        raf.append(kart('Boş', '', !secim[tur], null, () => degis({ [tur]: '' })));
        for (const id of Object.keys(TAKI)) if (TAKI[id].tur === tur && (!TAKI[id].gun || KczGunler.acik(TAKI[id].gun))) raf.append(kart(TAKI[id].ad, '', secim[tur] === id, { id }, () => degis({ [tur]: secim[tur] === id ? '' : id })));
      }
    } else {
      suzgec($('petTurler'), GRUPLAR, grup, (g) => { grup = g; ciz('pet'); });
      const raf = $('petRaf'); raf.textContent = '';
      raf.append(kart('Petsiz', '', !secim.pet, null, () => degis({ pet: '' })));
      for (const id of Object.keys(PET)) if (petGrubu(id) === grup) raf.append(kart(PET[id].ad, seviyeler[id] ? `${dilT(PET[id].tur)} · ${dilT('Sv.')} ${seviyeler[id].seviye}` : PET[id].tur, secim.pet === id, { id: petKimligi(id, secim.renkler[id], skinKimligi()) }, () => degis({ pet: secim.pet === id ? '' : id })));
      suzgec($('petYer'), [['yan', 'Yanında'], ['omuz', 'Omzunda']], secim.yer, (y) => degis({ yer: y }));
      renkCiz();
      petCubugu($('petSeviye'), secim.pet, PET, window.KczDolap.dk(secim.pet));
    }
  }
  window.dolapKozmetikAc = ciz;

  /* ---------- Oyuncunun skini: resimden piksele ---------- */
  const pikseller = new Map(); // adres -> Uint8ClampedArray | 'bekliyor' | null (okunamadı)
  function pikselAl(adres, w, h) {
    const v = pikseller.get(adres);
    if (v !== undefined) return v === 'bekliyor' ? undefined : v;
    pikseller.set(adres, 'bekliyor');
    const r = new Image();
    if (!/^data:/.test(adres)) r.crossOrigin = 'anonymous';
    r.onload = () => {
      try {
        const c = document.createElement('canvas'); c.width = w; c.height = h;
        const g = c.getContext('2d', { willReadFrequently: true }); g.imageSmoothingEnabled = false;
        g.drawImage(r, 0, 0);
        if (h === 64 && r.naturalHeight === 32) eskiSkin(g);
        pikseller.set(adres, g.getImageData(0, 0, w, h).data); if (dolapAcik()) { ciz('kiyafet'); ciz('pet'); }
      } catch { pikseller.set(adres, null); }
    };
    r.onerror = () => pikseller.set(adres, null);
    r.src = adres;
    return undefined;
  }
  // 64x32 eski skin: sol kol ve bacak sağdakinin aynası
  function eskiSkin(g) {
    const ayna = (sx, sy, w, h, dx, dy) => { const p = g.getImageData(sx, sy, w, h), y = g.createImageData(w, h); for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) for (let k = 0; k < 4; k++) y.data[(j * w + i) * 4 + k] = p.data[(j * w + w - 1 - i) * 4 + k]; g.putImageData(y, dx, dy); };
    for (const [u, hu, hv] of [[0, 16, 48], [40, 32, 48]]) {
      ayna(u + 4, 16, 4, 4, hu + 4, hv); ayna(u + 8, 16, 4, 4, hu + 8, hv); // üst, alt
      ayna(u + 8, 20, 4, 12, hu, hv + 4); ayna(u + 4, 20, 4, 12, hu + 4, hv + 4); ayna(u, 20, 4, 12, hu + 8, hv + 4); ayna(u + 12, 20, 4, 12, hu + 12, hv + 4);
    }
  }
  function skinKimligi() {
    const s = skinler[skinSecili];
    if (!s || !s.doku) return 'kcz';
    const p = pikselAl(s.doku, 64, 64);
    if (!p) return 'kcz';
    const kol = !!s.ince; if (!skinSon || skinSon.p !== p || skinSon.kol !== kol) { for (const k of [...resimler.keys()]) if (/"takim"|"mini:/.test(k)) resimler.delete(k); skinSon = { p, kol }; skinNo++; }
    skinEkle('ben', p, s.ince); return 'ben';
  }

  /* ---------- Ana ekrandaki karakter ---------- */
  const sn = Math.sin, PI = Math.PI;
  const POZLAR = {
    salla: (b, a, t) => { b.kolD.r = [0, 0, 150 + sn(t * 8) * 18]; b.bas.r = [0, 0, -6]; },
    yuru: (b, a, t) => { const q = sn(t * 2 * PI / 0.9) * 34; b.kolS.r = [q, 0, -3]; b.kolD.r = [-q, 0, 3]; b.bacS.r = [-q, 0, 0]; b.bacD.r = [q, 0, 0]; a.p = [0, Math.abs(sn(t * 2 * PI / 0.9)) * 0.5, 0]; },
    dans: (b, a, t) => { const q = sn(t * 2 * PI / 0.8); b.kolS.r = [-70 - q * 50, 0, -18]; b.kolD.r = [-70 + q * 50, 0, 18]; b.bacS.r = [q * 16, 0, 0]; b.bacD.r = [-q * 16, 0, 0]; b.bas.r = [0, 0, q * 9]; a.r = [0, q * 14, 0]; },
    zipla: (b, a, t) => { const q = Math.abs(sn(t * PI)); a.p = [0, q * 6, 0]; b.kolS.r = [0, 0, -20 - q * 110]; b.kolD.r = [0, 0, 20 + q * 110]; },
    egil: (b, a, t) => { const q = (1 - Math.cos(t * 2 * PI / 1.2)) / 2; b.bas.r = [q * 32, 0, 0]; b.kolS.r = [q * 22, 0, -4]; b.kolD.r = [q * 22, 0, 4]; },
    don: (b, a, t) => { const q = Math.min(1, t / 1.6); a.r = [0, 360 * (q * q * (3 - 2 * q)), 0]; b.kolS.r = [0, 0, -100]; b.kolD.r = [0, 0, 100]; }
  };
  const tuvalYap = () => { const c = document.createElement('canvas'); c.className = 'koz-karakter'; c.setAttribute('aria-hidden', 'true'); return c; };
  let tuval = tuvalYap(), G = KczGL(tuval); if (!G) tuval = tuvalYap(); // G: ekran kartıyla çizim; yoksa işlemciyle
  const EN = 520, BOY = 460; // css pikseli; karakter tam 320 (Skin3D ile aynı)
  let T = null, g = null, aci = null, son = 0, emote = '', emoteBas = 0;
  const azHareket = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)');
  let durgunImza = '', sure = 8, kalite = 1, denemeZaman = 0, denemeAra = 8000, olcum = [], bakis = [0, 0, 0]; // sure: bir karenin ortalama süresi (ms)
  function kapat() { if (tuval.parentNode) { tuval.parentNode.classList.remove('kozmetikli'); tuval.remove(); } aci = null; }
  function kare(ms) {
    requestAnimationFrame(kare);
    const hafif = hafifMi();
    if (G && (G.olu || KczGL.yavas)) { kapat(); tuval = tuvalYap(); G = null; T = null; sure = 8; kalite = 1; } // ekran kartı bağlantısı koptu
    const gecen = ms - son;
    if (gecen < (G ? (hafif || !document.hasFocus() ? 30 : 14) : Math.max(hafif ? 48 : 31, sure * 2))) return;
    if (document.hidden || (typeof oyunDurumu !== 'undefined' && oyunDurumu === 'acik')) return;
    const s = skinler[skinSecili];
    // Ekran kartı varsa kıyafetsiz karakter de burada çizilir (skini okunabildiyse)
    const var_ = s && s.el && (takili() || (G && !hafif && skinKimligi() !== 'kcz'));
    if (!var_ || !$('sayfa-ana').classList.contains('aktif')) { if (!var_) kapat(); return; }
    son = ms;
    const anne = s.el.donus.parentNode;
    if (tuval.parentNode !== anne) { kapat(); anne.append(tuval); anne.classList.add('kozmetikli'); durgunImza = ''; }
    // Çözünürlük ekrandaki boya göre. Bilgisayar yetişemezse biraz düşer, rahatlayınca geri yükselir.
    const agir = G ? 30 : 16, rahat = G ? 19 : 8;
    if (sure > agir && kalite > 0.7) { kalite = Math.max(0.7, kalite * 0.85); sure = rahat + 2; if (ms - denemeZaman < 4000) denemeAra = Math.min(300000, denemeAra * 3); denemeZaman = ms; }
    else if (kalite < 1 && sure < rahat && ms - denemeZaman > denemeAra) { kalite = Math.min(1, kalite * 1.18); denemeZaman = ms; }
    const oran = Math.max(0.9, kalite * Math.min(G ? 2.5 : hafif ? 1.2 : 1.6, Math.max(1, vitrinOlcegi() * 1.05 * (window.devicePixelRatio || 1)))), w = Math.round(EN * oran), h = Math.round(BOY * oran);
    if (!T || T.w !== w || T.h !== h) { T = G ? G.yuzey(w, h) : Tuval(w, h); tuval.width = w; tuval.height = h; g = G ? null : tuval.getContext('2d', { willReadFrequently: true }); durgunImza = ''; }
    const hareketsiz = azHareket && azHareket.matches, t = hareketsiz ? 1.2 : ms / 1000;
    const cevriliyor = s.el.yer.classList.contains('ceviriliyor');
    aci = aci === null || cevriliyor || hareketsiz ? onAci : aci + (onAci - aci) * (1 - Math.exp(-Math.min(gecen, 100) / 90));
    // Kafa fareyi izler (yumuşak); 3. sayı: ne kadar izliyor
    const st = s.el.model.style, izle = s.el.model.classList.contains('takip') ? [-parseFloat(st.getPropertyValue('--by')) || 0, parseFloat(st.getPropertyValue('--bx')) || 0, 1] : [0, 0, 0];
    bakis = bakis.map((v, i) => v + (izle[i] - v) * (1 - Math.exp(-Math.min(gecen, 100) / 80)));
    const e = s.el.model.dataset.emote || ''; if (e !== emote) { emote = e; emoteBas = ms; }
    const sk = skinKimligi(), poz = !hareketsiz && POZLAR[e], resmi = !secim.pelerin && aktifPelerin ? pikselAl(aktifPelerin, 64, 32) : null;
    if (hareketsiz) { const im = JSON.stringify([secim, sk, s.doku, s.ince, aci, !!resmi]); if (im === durgunImza) return; durgunImza = im; }
    const bas = performance.now();
    try { sahneCiz(T, { ...secim, sv: (seviyeler[secim.pet] || {}).seviye, skin: sk, resmi, bak: hareketsiz ? null : bakis, poz: poz ? (b, a) => poz(b, a, (ms - emoteBas) / 1000) : null }, t, aci); } catch (x) { console.error('kozmetik', x); secim = { ...secim, pet: '', sapka: '', maske: '', zirh: '', sirt: '', pelerin: '' }; return; }
    // İlk karelerde ekran kartının gerçek hızı ölçülür; yavaşsa işlemciyle çizime dönülür (bazı Linux sürücüleri)
    if (G && olcum.length < 8) { G.bekle(); olcum.push(performance.now() - bas); const sirali = olcum.slice(2).sort((a, b) => a - b); if ((olcum.length === 8 && sirali[3] > 16) || (olcum.length > 2 && sirali[0] > 60)) { KczGL.yavas = true; console.info('Ekran kartı çizimi yavaş, işlemciye dönüldü'); } }
    if (!G) g.putImageData(new ImageData(T.px, w, h), 0, 0);
    // Ekran kartında çizim süresi ölçülemez: kareler arası süreye bakılır
    if (!G) sure += (performance.now() - bas - sure) * 0.08; else if (gecen < 200 && !hafif && document.hasFocus()) sure += (gecen - sure) * 0.04;
  }
  requestAnimationFrame(kare);
  setInterval(() => { if (!document.hidden && oyunDurumu !== 'acik') { gunDenetle(); window.KczDolap.yenile(); } }, 10 * 60000);
})();
