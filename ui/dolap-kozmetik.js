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
    kapibara: [['#7a5436', 'Koyu kahve'], ['#c79a66', 'Açık kahve']],
    aksolot: [['#f7f1f2', 'Beyaz'], ['#f2d264', 'Sarı'], ['#8a8f98', 'Gri'], ['#3a3540', 'Siyah']],
    ordek: [['#f4f2ea', 'Beyaz'], ['#9a7a50', 'Kahverengi'], ['#4a4238', 'Siyah']],
    kurbaga: [['#9a7a4a', 'Kahverengi'], ['#2f7fd8', 'Mavi'], ['#d8402f', 'Kırmızı'], ['#f0c830', 'Sarı']],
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
    // Her petin kendi adı; pet_adi takılı olanınki (oyunda petin üstünde yazar)
    s.adlar = Object.fromEntries(Object.entries(v.adlar || {}).map(([p, a]) => [p, adTemiz(a)]).filter(([p, a]) => PET[p] && a));
    s.pet_adi = s.adlar[s.pet] || '';
    return s;
  }
  // KCZ Core ile aynı: harf, rakam, boşluk ve ._- (16 karakter). Küfürü sunucu ayıklar.
  function adTemiz(a) { return [...String(a || '').replace(/[^\p{L}\p{N} ._-]/gu, '').replace(/\s+/g, ' ').trimStart()].slice(0, 16).join(''); }
  let secim = oku(), tur = 'takim', grup = 'hayvan';
  const takili = () => !!secim.pet || PARCALAR.some((p) => secim[p]);
  function degis(yeni) {
    secim = { ...secim, ...yeni }; secim.petRenk = secim.renkler[secim.pet] || ''; secim.pet_adi = secim.adlar[secim.pet] || '';
    try { localStorage.setItem(ANAHTAR, JSON.stringify(secim)); } catch { /* yok */ }
    ciz('kiyafet'); ciz('pet'); gonder();
  }
  function boya(r) { const y = { ...secim.renkler }; if (r) y[secim.pet] = r; else delete y[secim.pet]; degis({ renkler: y }); }
  function adCiz() {
    const kutu = $('petAdKutu'); kutu.hidden = !secim.pet; if (!secim.pet) return;
    if (document.activeElement !== $('petAd')) $('petAd').value = secim.pet_adi;
  }
  $('petAd').addEventListener('input', (e) => { const a = adTemiz(e.target.value); if (a !== e.target.value) e.target.value = a; });
  $('petAd').addEventListener('change', (e) => {
    const a = adTemiz(e.target.value).trim(), y = { ...secim.adlar }; e.target.value = a;
    if (a) y[secim.pet] = a; else delete y[secim.pet];
    degis({ adlar: y });
  });
  $('petAd').addEventListener('keydown', (e) => { if (e.key === 'Enter') e.target.blur(); });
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
      if (r && r.ok) {
        try { localStorage.setItem(GIDEN, im); } catch { /* yok */ }
        // Sunucu ismi kabul etmediyse (uygunsuz) silinir
        if (secim.pet_adi && r.veri && r.veri.pet_adi === '') {
          const y = { ...secim.adlar }; delete y[secim.pet]; bildirim('Bu isim kullanılamaz, başka bir isim yaz.', true); degis({ adlar: y }); adCiz();
        }
      }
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
    yenile: () => { gonder(); seviyeAl(); kasaAl(); }, gunDenetle, pikselAl: (a) => pikselAl(a, 64, 64), poz: (ad) => POZLAR[ad],
  };

  /* ---------- Kasa (beta, 12-16): kendi sayfası. Eşyalar kasadan çıkar, tekrar çıkınca parça; neyin çıkacağına KCZ Core karar verir ----------
     kasa yüklenemediyse (giriş yok, sunucu yok) hiçbir şey kilitlenmez. */
  const NADIR = [['Herkese açık', '#a1a1aa'], ['Sıradan', '#b4b4bc'], ['Nadir', '#3b82f6'], ['Destansı', '#a855f7'], ['Efsanevi', '#f59e0b']];
  const BEDEL = [0, 30, 60, 150, 400];
  let kasa = null, aciliyor = false, emin = '', kasaSuz = 'hepsi', kasaTur = 0;
  // Kasa türleri: 1 sıradan .. 4 efsanevi; şansları KCZ Core'daki ile aynı (190-kasa-turleri.sql)
  const KASA_SANS = { 1: [[4, 2], [3, 10], [2, 28], [1, 60]], 2: [[4, 6], [3, 24], [2, 70]], 3: [[4, 20], [3, 80]], 4: [[4, 100]] };
  const KASA_AD = ['', 'Sıradan kasa', 'Nadir kasa', 'Destansı kasa', 'Efsanevi kasa'];
  const KASA_NASIL = ['', 'Oynayarak: 2 saatte 1', '7 gün üst üste gir · bazen oyundan', '28 gün üst üste gir', 'Özel günlerde'];
  const kasaSayi = (t) => (kasa && kasa.kasalar ? kasa.kasalar[t - 1] : t === 1 && kasa ? kasa.adet : 0) || 0;
  // Yönetici girişi açıkken sunucu sınırsız açtırır (kasa sayısı düşmez)
  const sinirsiz = () => !!(kasa && kasa.sinirsiz);
  const acilabilir = (t) => sinirsiz() || kasaSayi(t) > 0;
  let kolAcik = false;
  // Kasa çizimi (SVG): 3B CSS her Linux'ta çalışmıyor (WebKitGTK hızlandırmasızken yassılaşır), çizim her yerde aynı görünür.
  // Metal köşeler ve kayışlar, tahta yüzler, türün renginde kilit taşı; kapakla gövde arasındaki aralık (dikiş) açılırken parlar.
  let kasaNo = 0;
  const yuz = (m, ic) => `<g transform="matrix(${m})">${ic}</g>`;
  const kose4 = '<path class="kose" fill="url(#gM@)" d="M0 0H15V5H5V15H0ZM100 0H85V5H95V15H100ZM0 100H15V95H5V85H0ZM100 100H85V95H95V85H100Z"/>';
  const percin = (l) => l.map(([x, y]) => `<circle class="percin" cx="${x}" cy="${y}" r="2.3"/>`).join('');
  const KASA_SVG = '<svg viewBox="0 0 240 240" aria-hidden="true"><defs>'
    + '<linearGradient id="gF@" x1="0" y1="0" x2="0" y2="1"><stop offset="0" class="g1"/><stop offset="1" class="g2"/></linearGradient>'
    + '<linearGradient id="gR@" x1="0" y1="0" x2="1" y2="1"><stop offset="0" class="g3"/><stop offset="1" class="g4"/></linearGradient>'
    + '<linearGradient id="gT@" x1="0" y1="1" x2="1" y2="0"><stop offset="0" class="g5"/><stop offset="1" class="g6"/></linearGradient>'
    + '<linearGradient id="gM@" x1="0" y1="0" x2="1" y2="1"><stop offset="0" class="m1"/><stop offset=".45" class="m2"/><stop offset="1" class="m3"/></linearGradient></defs>'
    + '<g class="kk-govde">'
    + '<polygon class="ic" points="40,110 130,135 200,100 110,75"/><polygon class="ic-isik" points="40,110 130,135 200,100 110,75"/>'
    + yuz('.9 .25 0 .75 40 110', '<rect width="100" height="100" fill="url(#gF@)"/><path class="tahta" d="M0 25H100M0 50H100M0 75H100"/><path class="tahta-isik" d="M0 26.5H100M0 51.5H100M0 76.5H100"/>'
      + '<rect class="bant" fill="url(#gM@)" x="17" width="9" height="100"/><rect class="bant" fill="url(#gM@)" x="74" width="9" height="100"/>' + kose4
      + percin([[21.5, 10], [21.5, 50], [21.5, 90], [78.5, 10], [78.5, 50], [78.5, 90]])
      + '<rect class="rozet" x="33" y="30" width="34" height="46" rx="6"/><image href="logo.svg" x="36" y="35" width="28" height="36"/>'
      + '<rect class="kose" fill="url(#gM@)" x="43" y="-1" width="14" height="18" rx="2.5"/><circle class="tas" cx="50" cy="8.5" r="4.6"/><circle class="tas-isik" cx="48.4" cy="6.8" r="1.3"/>')
    + yuz('.7 -.35 0 .75 130 135', '<rect width="100" height="100" fill="url(#gR@)"/><path class="tahta" d="M25 0V100M50 0V100M75 0V100"/>'
      + '<rect class="bant" fill="url(#gM@)" x="0" y="40" width="100" height="9"/>' + kose4 + percin([[8, 44.5], [50, 44.5], [92, 44.5]]))
    + '<path class="kenar" d="M40 110L130 135L200 100V175L130 210L40 185ZM130 135V210"/>'
    + '<path class="dikis" d="M40 110L130 135L200 100"/></g>'
    + '<g class="kk-kapak">'
    + yuz('.9 .25 .7 -.35 40 84', '<rect width="100" height="100" fill="url(#gT@)"/><rect x="9" y="9" width="82" height="82" fill="none" stroke="rgba(0,0,0,.35)" stroke-width="1.6"/>'
      + '<rect class="bant" fill="url(#gM@)" x="17" width="9" height="100"/><rect class="bant" fill="url(#gM@)" x="74" width="9" height="100"/>' + kose4)
    + yuz('.9 .25 0 .26 40 84', '<rect width="100" height="100" fill="url(#gF@)"/><rect class="bant" fill="url(#gM@)" x="17" width="9" height="100"/><rect class="bant" fill="url(#gM@)" x="74" width="9" height="100"/>'
      + '<rect class="kose" fill="url(#gM@)" x="43" y="40" width="14" height="60" rx="2.5"/>')
    + yuz('.7 -.35 0 .26 130 109', '<rect width="100" height="100" fill="url(#gR@)"/><rect class="bant" fill="url(#gM@)" x="0" y="35" width="100" height="30"/>')
    + '<path class="kenar" d="M40 84L130 109L200 74L110 49ZM130 109V135M40 84V110M200 74V100M40 110L130 135L200 100"/>'
    + '<path class="parilti" d="M42 84L110 50L198 74M42 85L130 109"/></g></svg>';
  const kutu = (sinif) => { const k = el('div', 'kasa-3b ' + (sinif || '')); k.innerHTML = KASA_SVG.replaceAll('@', 'k' + (++kasaNo)); return k; };
  const nadirlik = (k) => (kasa && kasa.esyalar && kasa.esyalar[k]) || 0;
  const sahip = (k) => !kasa || !nadirlik(k) || kasa.envanter.includes(k);
  const kasaSayfada = () => document.body.dataset.sayfa === 'kasa';
  // Kasa sistemi şimdilik kapalı (12-17): sekme gizli, kasa yüklenmez; kasa yoksa hiçbir eşya kilitlenmez, hepsi herkese açık.
  // Geri açmak için false yap ve index.html'deki Kasalar sekmesinden hidden'ı kaldır.
  const KASA_KAPALI = true;
  async function kasaAl() {
    if (KASA_KAPALI || !girisli) return;
    const r = await api.sosyal('kasa_durum').catch(() => null);
    if (!r || !r.ok || !r.veri || !r.veri.esyalar) return;
    const ilk = !kasa;
    kasa = r.veri;
    if (r.veri.seri_odulu) bildirim(`${dilT('Giriş serin')} ${r.veri.seri} ${dilT('gün')}: ${dilT(KASA_AD[r.veri.seri_kasa] || 'Nadir kasa')} ${dilT('kazandın!')}`);
    else if (ilk && kasa.adet > 0 && !kasaSayfada()) bildirim(dilT('Açılmamış kasan var: Kasalar sayfasına bak.'));
    kasaRozet(); ciz('kiyafet'); ciz('pet'); if (kasaSayfada()) kasaCiz(true);
  }
  function kasaRozet() { const r = $('kasaRozet'); r.hidden = !kasa || !kasa.adet; r.textContent = kasa && kasa.adet > 9 ? '9+' : String((kasa && kasa.adet) || ''); }
  const esyaAdi = (k) => { const [t, id] = k.split(':'); return dilT(t === 'pet' ? (PET[id] || {}).ad || id : (TAKI[id] || {}).ad || id); };
  const esyaModeli = (k) => { const [t, id] = k.split(':'); return { id: t === 'pet' ? petKimligi(id, secim.renkler[id], skinKimligi()) : id }; };
  const esyaTakili = (k) => { const [t, id] = k.split(':'); return t === 'pet' ? secim.pet === id : TAKI[id] && secim[TAKI[id].tur] === id; };
  const tak = (k) => { const [t, id] = k.split(':'); degis(t === 'pet' ? { pet: id } : { [TAKI[id].tur]: id }); };
  async function parcaylaAl(k) {
    const r = await api.sosyal('parca_ile_al', { p_esya: k });
    if (!r.ok) { bildirim(r.hata, true); return; }
    kasa = { ...kasa, ...r.veri }; bildirim(`${esyaAdi(k)} ${dilT('artık senin!')}`); kasaRozet(); ciz('kiyafet'); ciz('pet'); if (kasaSayfada()) kasaCiz(true);
  }
  // Kilitli kart: nadirliği renkli; ilk tık bedeli söyler, parça yetiyorsa ikinci tık alır
  function kilitle(b, k, kisa) {
    const n = nadirlik(k);
    b.classList.add('kasa-kilit'); b.style.setProperty('--nr', NADIR[n][1]);
    const alt = b.querySelector('small') || b.appendChild(el('small', ''));
    const bedel = () => kisa ? `${BEDEL[n]} ${dilT('parça')}` : `${dilT(NADIR[n][0])} · ${BEDEL[n]} ${dilT('parça')}`;
    alt.textContent = bedel();
    b.addEventListener('click', () => {
      if (emin !== k) {
        emin = k;
        if (kasa.parca >= BEDEL[n]) { alt.textContent = dilT('Almak için tekrar tıkla'); b.classList.add('emin'); }
        else bildirim(`${esyaAdi(k)}: ${dilT('kasadan çıkar ya da parçayla alınır')} (${BEDEL[n]}; ${dilT('sende')} ${kasa.parca}).`);
        return;
      }
      emin = ''; parcaylaAl(k);
    });
    return b;
  }
  function kasaCiz(raf) {
    const v = kasa || { adet: 0, parca: 0, dk: 0, gunde: 0, seri: 0, envanter: [] };
    yaz('kasaAdet', sinirsiz() ? '∞' : String(v.adet)); yaz('kasaParca', String(v.parca));
    yaz('kasaDk', `${v.gunde >= 3 ? 120 : v.dk}/120 dk`); $('kasaDkCubuk').style.width = (v.gunde >= 3 ? 100 : Math.min(100, v.dk / 1.2)) + '%';
    yaz('kasaGunde', v.gunde >= 3 ? dilT('Bugünkü 3 kasayı aldın, yarın devam') : `${dilT('Bugün')} ${v.gunde}/3`);
    const sr = v.seri % 7 || (v.seri ? 7 : 0); yaz('kasaSeri', `${sr}/7 ${dilT('gün')}`); $('kasaSeriCubuk').style.width = (sr / 7 * 100) + '%';
    const hepsi = kasa ? Object.keys(kasa.esyalar).filter((k) => kasa.esyalar[k] > 0) : [], var_ = hepsi.filter((k) => v.envanter.includes(k)).length;
    yaz('kasaKoleksiyonSayi', `${var_}/${hepsi.length}`); $('kasaKoleksiyonCubuk').style.width = (hepsi.length ? var_ / hepsi.length * 100 : 0) + '%';
    yaz('kasaKolYazi', dilT(kolAcik ? 'Gizle ▴' : 'Göster ▾')); $('kasaKolAc').classList.toggle('acik', kolAcik); $('kasaKoleksiyon').hidden = !kolAcik;
    const sahne = $('kasaSahne');
    // Seçili tür: elinde olan ilk kasa (yoksa sıradan)
    if (!kasaTur || (!aciliyor && !acilabilir(kasaTur) && !sahne.classList.contains('acik'))) kasaTur = [1, 2, 3, 4].find((t) => kasaSayi(t) > 0) || kasaTur || 1;
    const turler = $('kasaRaflar'); turler.textContent = '';
    for (const t of [1, 2, 3, 4]) {
      const n = kasaSayi(t), b = el('button', 'kasa-tur' + (t === kasaTur ? ' secili' : '') + (n || sinirsiz() ? '' : ' yok'));
      b.type = 'button'; b.style.setProperty('--kr', NADIR[t][1]); b.title = dilT(KASA_NASIL[t]);
      b.append(kutu('mini'), el('b', '', dilT(KASA_AD[t])), el('em', '', sinirsiz() ? '∞' : String(n)));
      b.addEventListener('click', () => { if (aciliyor) return; kasaTur = t; kasaSifirla(); kasaCiz(); });
      turler.append(b);
    }
    sahne.style.setProperty('--kr', NADIR[kasaTur][1]);
    if (!$('kasaYer').childElementCount) $('kasaYer').append(kutu());
    const ac = $('kasaAc'), n = kasaSayi(kasaTur), sayi = sinirsiz() ? '∞' : n;
    ac.disabled = aciliyor || !kasa || !acilabilir(kasaTur);
    ac.textContent = !kasa ? dilT(girisli ? 'Yükleniyor…' : 'Kasalar için giriş yap') : !acilabilir(kasaTur) ? `${dilT(KASA_AD[kasaTur])}: ${dilT(KASA_NASIL[kasaTur])}`
      : sahne.classList.contains('acik') ? `${dilT('Bir tane daha aç')} (${sayi})` : `${dilT('Aç')} (${sayi})`;
    sahne.classList.toggle('bos', !!kasa && !acilabilir(kasaTur) && !sahne.classList.contains('acik'));
    const sans = $('kasaSans'); sans.textContent = '';
    for (const [r, y] of KASA_SANS[kasaTur]) { const c = el('span', ''); c.style.setProperty('--nr', NADIR[r][1]); c.append(el('b', '', dilT(NADIR[r][0])), ` %${y}`); sans.append(c); }
    if (raf && kolAcik) kasaRafCiz();
  }
  $('kasaKolAc').addEventListener('click', () => { kolAcik = !kolAcik; kasaCiz(true); if (kolAcik) setTimeout(() => $('kasaKoleksiyon').scrollIntoView({ behavior: 'smooth', block: 'start' }), 50); });
  function kasaRafCiz() {
    suzgec($('kasaSuzgec'), [['hepsi', dilT('Hepsi')], ['pet', dilT('Petler')], ['taki', dilT('Kıyafetler')], ['yok', dilT('Bende olmayanlar')]], kasaSuz, (x) => { kasaSuz = x; kasaRafCiz(); });
    const raf = $('kasaRaf'); raf.textContent = '';
    if (!kasa) { raf.append(el('small', 'bos-yazi', dilT(girisli ? 'Yükleniyor…' : 'Kasalar için giriş yap'))); return; }
    const l = Object.keys(kasa.esyalar).filter((k) => kasa.esyalar[k] > 0 && (k.startsWith('pet:') ? PET[k.slice(4)] : TAKI[k.slice(5)]))
      .filter((k) => kasaSuz === 'hepsi' || (kasaSuz === 'yok' ? !kasa.envanter.includes(k) : k.startsWith(kasaSuz + ':')));
    // Nadirliğe göre gruplar (efsaneviden sıradana); her grupta önce sende olanlar
    for (const n of [4, 3, 2, 1]) {
      const g = l.filter((k) => nadirlik(k) === n).sort((a, b) => Number(kasa.envanter.includes(b)) - Number(kasa.envanter.includes(a)) || esyaAdi(a).localeCompare(esyaAdi(b), 'tr'));
      if (!g.length) continue;
      const grup = el('div', 'kasa-grup'); grup.style.setProperty('--nr', NADIR[n][1]);
      const bas = el('b', '', dilT(NADIR[n][0])); bas.append(el('small', '', `${g.filter((k) => kasa.envanter.includes(k)).length}/${g.length}`));
      const ic = el('div', 'koz-raf');
      for (const k of g) {
        const var_ = kasa.envanter.includes(k);
        const b = kart(esyaAdi(k), '', var_ && esyaTakili(k), esyaModeli(k), () => { if (esyaTakili(k)) { bildirim(`${esyaAdi(k)} ${dilT('zaten takılı')}`); return; } tak(k); bildirim(`${esyaAdi(k)} ${dilT('takıldı.')}`); kasaRafCiz(); });
        b.style.setProperty('--nr', NADIR[n][1]); b.classList.add('kasa-esya');
        if (var_) { b.classList.add('sende'); b.append(el('small', '', dilT(esyaTakili(k) ? 'Takılı' : 'Sende'))); ic.append(b); }
        else ic.append(kilitle(b, k, true));
      }
      grup.append(bas, ic); raf.append(grup);
    }
    if (!l.length) raf.append(el('small', 'bos-yazi', dilT('Hepsini topladın!')));
  }
  // Bekleme: sahneye tıklanınca (atla) hepsi hemen biter
  let atla = false; const bekleyen = new Set();
  const kasaBekle = (ms) => new Promise((t) => { if (atla || !ms) { t(); return; } const z = setTimeout(() => { bekleyen.delete(f); t(); }, ms), f = () => { clearTimeout(z); t(); }; bekleyen.add(f); });
  $('kasaSahne').addEventListener('click', (e) => { if (!aciliyor || e.target.closest('button')) return; atla = true; bekleyen.forEach((f) => f()); bekleyen.clear(); });
  function kasaSifirla() {
    const sahne = $('kasaSahne'); sahne.className = 'kasa-sahne'; sahne.style.removeProperty('--nr');
    $('kasaOdul').hidden = true; $('kasaSonuc').hidden = true; $('kasaTak').hidden = true; $('kasaKivilcim').textContent = '';
  }
  function kivilcim(n) {
    const k = $('kasaKivilcim'); k.textContent = '';
    const sayi = [0, 14, 22, 32, 48][n] >> (document.body.classList.contains('hafif') ? 1 : 0);
    for (let i = 0; i < sayi; i++) {
      const a = Math.random() * Math.PI * 2, d = 120 + Math.random() * (n >= 4 ? 260 : 180), p = el('i', '');
      p.style.setProperty('--dx', `${Math.cos(a) * d}px`); p.style.setProperty('--dy', `${Math.sin(a) * d * .75 - 30}px`);
      p.style.setProperty('--r', `${Math.random() * 540 - 270}deg`); p.style.setProperty('--t', `${.7 + Math.random() * .7}s`);
      if (Math.random() < .3) p.style.background = '#fff';
      k.append(p);
    }
  }
  async function kasaAc() {
    const tur = kasaTur;
    if (aciliyor || !kasa || !acilabilir(tur)) return;
    aciliyor = true; atla = false;
    // Hafif modda da açılış oynar (sadece pahalı efektler kapalı); sadece "hareketi azalt" seçenlerde anında
    const sahne = $('kasaSahne'), hizli = !!(window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches);
    kasaSifirla(); kasaCiz(); sahne.classList.add('aciliyor');
    await new Promise((t) => requestAnimationFrame(() => requestAnimationFrame(t)));
    // 1) Hazırlık: kasa hafifçe yükselir
    sahne.classList.add('hazir');
    const istek = api.sosyal('kasa_ac', { p_tur: tur });
    await kasaBekle(hizli ? 0 : 350);
    // 2) Titrer; kapak aralığından renkler rulet gibi döner, yavaşlar ve çıkanın renginde durur
    sahne.classList.add('sallan');
    const renkler = [1, 2, 3, 4].filter((r) => KASA_SANS[tur].some(([x]) => x === r));
    let ri = 0, aralik = 70, gecen = 0; const sure = hizli ? 500 : 2100;
    const r = await (async () => {
      let sonuc = null; istek.then((x) => { sonuc = x; });
      while ((gecen < sure && !atla) || !sonuc) {
        sahne.style.setProperty('--nr', NADIR[renkler[ri++ % renkler.length]][1]);
        await kasaBekle(aralik); gecen += atla ? sure : aralik; aralik = Math.min(aralik * 1.13, 260);
        if (atla && !sonuc) await istek;
      }
      return sonuc;
    })();
    if (!r.ok) { kasaSifirla(); aciliyor = false; bildirim(r.hata, true); kasaCiz(); return; }
    const v = r.veri;
    sahne.style.setProperty('--nr', NADIR[v.nadirlik][1]); sahne.classList.add('sert');
    await kasaBekle(hizli ? 0 : v.nadirlik >= 4 ? 900 : v.nadirlik >= 3 ? 650 : 400);
    // 3) Patlama: flaş, kıvılcımlar, kapak fırlar, ışık sütunu; eşya döne döne yükselir
    const odul = $('kasaOdul'); odul.textContent = ''; odul.append(resim(esyaModeli(v.cikan), 220, 220)); odul.hidden = false;
    sahne.classList.remove('hazir', 'sallan', 'sert'); sahne.classList.add('acik', 'n' + v.nadirlik);
    kivilcim(v.nadirlik);
    await kasaBekle(hizli ? 0 : 950);
    kasa = { ...kasa, ...v }; aciliyor = false; kasaRozet(); sahne.classList.remove('aciliyor');
    const s = $('kasaSonuc'); s.textContent = '';
    s.append(el('small', '', dilT(NADIR[v.nadirlik][0])), el('b', '', esyaAdi(v.cikan)), el('span', '', v.yeni ? dilT('Yeni! Artık senin.') : `${dilT('Sende vardı')}: +${v.parca_kazanc} ${dilT('parça')}`));
    s.hidden = false; sahne.classList.add('bitti');
    const tk = $('kasaTak'); tk.hidden = !v.yeni; tk.disabled = false; tk.textContent = dilT('Hemen tak');
    tk.onclick = () => { tak(v.cikan); tk.disabled = true; tk.textContent = dilT('Takıldı ✓'); if (kolAcik) kasaRafCiz(); };
    kasaCiz(true); ciz('kiyafet'); ciz('pet');
  }
  $('kasaAc').addEventListener('click', () => {
    // Bir önceki ödül ekrandaysa kasa kapanıp yerine gelir, sonra açılır
    if ($('kasaSahne').classList.contains('acik')) { kasaSifirla(); kasaCiz(); setTimeout(kasaAc, 380); }
    else kasaAc();
  });
  window.KczKasa = { ac: () => { kasaCiz(true); kasaAl(); } };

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
    // Kilitli kart takılmaz (kasa-kilit kendi tıklamasını kullanır)
    b.addEventListener('click', (e) => { if (!b.classList.contains('kasa-kilit')) tikla(e); });
    return b;
  }
  function suzgec(kutu, liste, aktif, sec) {
    kutu.textContent = '';
    for (const [id, ad] of liste) { const b = el('button', id === aktif ? 'aktif' : '', ad); b.type = 'button'; b.addEventListener('click', () => sec(id)); kutu.append(b); }
  }
  // Arkadaşını getirince açılan eşya (KczSosyal.getir): kilitliyken tıklayınca nasıl alınacağını gösterir
  const ozelSahip = () => !!(window.KczSosyal && KczSosyal.getirSahip());
  function ozelKilit(b) {
    b.classList.add('kasa-kilit'); b.style.setProperty('--nr', '#ffc94a'); b.append(el('small', '', 'Arkadaşını getir'));
    b.addEventListener('click', () => { bildirim('Yeni bir arkadaşın KCZ ile 30 dakika oynayınca ikinizin olur.'); KczSosyal.getirAc(); });
  }
  window.dolapOzelTazele = () => ciz('kiyafet');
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
          const b = kart(isim, '', secili, { takim: tam }, () => degis(secili ? bos : tam));
          const eksik = PARCALAR.filter((p) => tam[p] && !sahip('taki:' + tam[p]));
          if (eksik.length && !secili) { b.classList.add('kasa-kilit', 'takim-eksik'); b.append(el('small', '', `${eksik.length} ${dilT('eşya kilitli')}`)); b.addEventListener('click', () => bildirim(`${dilT('Bu takımda sende olmayanlar')}: ${eksik.map((p) => esyaAdi('taki:' + tam[p])).join(', ')}`)); }
          raf.append(b);
        }
      } else {
        raf.append(kart('Boş', '', !secim[tur], null, () => degis({ [tur]: '' })));
        for (const id of Object.keys(TAKI)) if (TAKI[id].tur === tur && (!TAKI[id].gun || KczGunler.acik(TAKI[id].gun))) {
          const b = kart(TAKI[id].ad, '', secim[tur] === id, { id }, () => degis({ [tur]: secim[tur] === id ? '' : id }));
          if (TAKI[id].ozel && secim[tur] !== id && !ozelSahip(id)) { ozelKilit(b); raf.append(b); continue; }
          raf.append(sahip('taki:' + id) || secim[tur] === id ? b : kilitle(b, 'taki:' + id));
        }
      }
    } else {
      suzgec($('petTurler'), GRUPLAR, grup, (g) => { grup = g; ciz('pet'); });
      const raf = $('petRaf'); raf.textContent = '';
      raf.append(kart('Petsiz', '', !secim.pet, null, () => degis({ pet: '' })));
      for (const id of Object.keys(PET)) if (petGrubu(id) === grup) {
        const b = kart(PET[id].ad, seviyeler[id] ? `${dilT(PET[id].tur)} · ${dilT('Sv.')} ${seviyeler[id].seviye}` : PET[id].tur, secim.pet === id, { id: petKimligi(id, secim.renkler[id], skinKimligi()) }, () => degis({ pet: secim.pet === id ? '' : id }));
        raf.append(sahip('pet:' + id) || secim.pet === id ? b : kilitle(b, 'pet:' + id));
      }
      suzgec($('petYer'), [['yan', 'Yanında'], ['omuz', 'Omzunda']], secim.yer, (y) => degis({ yer: y }));
      renkCiz(); adCiz();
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
