// KCZ AFK arayüzü: sol menüdeki kart, OYNA altındaki "AFK bırak" ve AFK sayfası.
// Rust tarafı (src-tauri/src/afk.rs) "afk" olayıyla durum gönderir; komutlar afk_* adlarıyla çağrılır.
(function () {
  const T = window.__TAURI__;
  const cagir = (komut, arg) => T.core.invoke(komut, arg || {});
  const el = (id) => document.getElementById(id);

  let bilgi = null;       // afk_bilgi sonucu
  let durum = null;       // oyunun durum.json'u
  let calisiyor = false;
  let hazirlaniyor = false;
  let ilerleme = null;    // { yuzde, metin }
  let sonHata = '';
  let discord = null;     // { discord, ad }
  let islemde = false;    // bu pencereden başlatılan ekleme/başlatma sürüyor (geç gelen ilerleme olayları kartı takılı bırakmasın)

  const TR = { bagli: 'AFK sürüyor', baglaniyor: 'Bağlanıyor…', koptu: 'Bağlantı koptu, yeniden denenecek', kapandi: 'Kapalı', durdu: 'Durduruldu', baskaYerden: 'Başka yerden girildi' };
  const OLAY_RENK = { giris: '#4ade80', yeniden: '#38bdf8', koptu: '#f87171', deneme: '#9aa3b5', olum: '#f87171', dogus: '#9aa3b5', ye: '#f59e0b', ad: '#a78bfa', bitti: '#9aa3b5', basla: '#9aa3b5' };

  const seciliAdres = () => {
    try { const s = typeof seciliSunucu === 'function' ? seciliSunucu() : null; return (s && s.adres) || (typeof ayarlar !== 'undefined' && ayarlar.seciliSunucu) || ''; }
    catch { return ''; }
  };
  const uyar = (m, hata) => { if (typeof bildirim === 'function') bildirim(m, hata); };
  const sureYaz = (ms) => {
    if (!ms || ms < 0) return '—';
    const s = Math.floor(ms / 1000), sa = Math.floor(s / 3600), dk = Math.floor((s % 3600) / 60), sn = s % 60;
    return sa > 0 ? `${sa}:${String(dk).padStart(2, '0')}:${String(sn).padStart(2, '0')}` : `${dk}:${String(sn).padStart(2, '0')}`;
  };
  const saat = (z) => { const d = new Date(z); return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`; };
  const kisa = (s, n = 40) => (s && s.length > n ? s.slice(0, n - 1) + '…' : s || '');

  // durum: yok (eklenmemiş) | iniyor | hazir | acik
  function genelDurum() {
    if (hazirlaniyor) return 'iniyor';
    if (calisiyor) return 'acik';
    if (bilgi && bilgi.kurulu) return 'hazir';
    return 'yok';
  }

  async function yenile() {
    try {
      bilgi = await cagir('afk_bilgi');
      calisiyor = !!bilgi.calisiyor;
      hazirlaniyor = !!bilgi.hazirlaniyor;
      if (bilgi.durum) durum = bilgi.durum;
      ciz();
    } catch (e) { console.warn('afk_bilgi', e); }
  }

  async function ekle() {
    sonHata = '';
    islemde = hazirlaniyor = true; ilerleme = { yuzde: 2, metin: 'İniyor…' }; ciz();
    const r = await cagir('afk_kur', { sunucu: seciliAdres() || null }).catch((e) => ({ ok: false, hata: String(e) }));
    islemde = hazirlaniyor = false; ilerleme = null;
    if (!r.ok) { sonHata = r.hata; uyar(r.hata, true); }
    await yenile();
  }

  async function baslat() {
    const sunucu = seciliAdres();
    if (!sunucu) { uyar('Önce soldan AFK kalacağın sunucuyu seç.', true); return; }
    sonHata = '';
    islemde = hazirlaniyor = true; ilerleme = { yuzde: 2, metin: 'Hazırlanıyor…' }; ciz();
    const r = await cagir('afk_baslat', { sunucu }).catch((e) => ({ ok: false, hata: String(e) }));
    islemde = hazirlaniyor = false; ilerleme = null;
    if (!r.ok) { sonHata = r.hata; uyar(r.hata, true); }
    else { calisiyor = true; durum = null; uyar('KCZ AFK açılıyor, birazdan sunucuya girer.'); }
    await yenile();
  }

  async function durdur() {
    el('afkKartBtn').disabled = el('afkBirakBtn').disabled = el('afkAnaBtn').disabled = true;
    await cagir('afk_durdur').catch(() => {});
    calisiyor = false;
    el('afkKartBtn').disabled = el('afkBirakBtn').disabled = el('afkAnaBtn').disabled = false;
    await yenile();
  }

  function anaIs() {
    const g = genelDurum();
    if (g === 'acik') return durdur();
    if (g === 'iniyor') return;
    return baslat(); // eklenmemişse başlatma zaten önce indirir
  }

  /* ---------- Çizim ---------- */
  function ciz() {
    const g = genelDurum();
    const d = durum || {};
    const sunucu = d.sunucu || (bilgi && bilgi.sunucu) || seciliAdres();
    const baglanti = calisiyor ? (d.baglanti || 'baglaniyor') : 'kapandi';
    const sure = calisiyor && d.giris ? Date.now() - d.giris : 0;

    // Kart
    const kart = el('afkKart');
    kart.dataset.durum = g;
    const kBtn = el('afkKartBtn');
    el('afkKartCubuk').hidden = g !== 'iniyor';
    el('afkKartDolgu').style.width = (ilerleme ? ilerleme.yuzde : 0) + '%';
    kBtn.disabled = g === 'iniyor';
    if (g === 'yok') { el('afkKartAlt').textContent = 'Sen yokken sunucuda kal'; kBtn.textContent = 'Ekle · tek tık'; }
    else if (g === 'iniyor') { el('afkKartAlt').textContent = ilerleme ? `${ilerleme.metin} %${ilerleme.yuzde}` : 'İniyor…'; kBtn.textContent = 'Hazırlanıyor'; }
    else if (g === 'hazir') { el('afkKartAlt').textContent = sunucu ? `✓ Eklendi · ${kisa(sunucu, 22)}` : '✓ Eklendi'; kBtn.textContent = "AFK'yı başlat"; }
    else { el('afkKartAlt').textContent = `● ${TR[baglanti] || 'AFK sürüyor'}${sure ? ' · ' + sureYaz(sure) : ''}`; kBtn.textContent = 'Durdur'; }

    // OYNA altı
    const b = el('afkBirakBtn');
    b.dataset.durum = g;
    b.disabled = g === 'iniyor';
    el('afkBirakYazi').textContent = g === 'acik' ? 'AFK sürüyor · durdur' : g === 'iniyor' ? 'KCZ AFK hazırlanıyor…' : sunucu ? `AFK bırak · ${kisa(sunucu, 20)}` : 'AFK bırak';
    const alt = el('afkBirakAlt');
    alt.hidden = g === 'hazir';
    alt.textContent = g === 'yok' ? 'İlk basışta KCZ AFK eklentisi iner' : g === 'iniyor' ? 'Bir kere iner, sonra hep hazır' : g === 'acik' ? 'Başka sunucuda oynarken de sürer' : '';
    el('afkNokta').hidden = g !== 'acik';

    // Sayfa
    const hap = el('afkHap');
    hap.dataset.durum = g === 'acik' ? (baglanti === 'bagli' ? 'acik' : baglanti) : g;
    el('afkHapYazi').textContent = g === 'acik' ? (TR[baglanti] || 'AFK sürüyor') : g === 'iniyor' ? 'Hazırlanıyor' : g === 'hazir' ? 'Hazır' : 'Eklenmedi';
    el('afkSunucuYazi').textContent = sunucu
      ? `${sunucu}${d.oyuncu ? ` · ${d.oyuncu} oyuncu` : ''}${bilgi && bilgi.surum ? ` · ${bilgi.surum}` : ''} · Sadece AFK'ya izin veren sunucularda kullan.`
      : "Önce soldan AFK kalacağın sunucuyu seç. Sadece AFK'ya izin veren sunucularda kullan.";
    const ana = el('afkAnaBtn');
    ana.textContent = g === 'acik' ? 'Durdur' : g === 'iniyor' ? 'Hazırlanıyor…' : g === 'yok' ? "Ekle ve AFK'yı başlat" : "AFK'yı başlat";
    ana.classList.toggle('durdur', g === 'acik');
    ana.disabled = g === 'iniyor';
    el('afkSayfaCubuk').hidden = g !== 'iniyor';
    el('afkSayfaDolgu').style.width = (ilerleme ? ilerleme.yuzde : 0) + '%';
    el('afkSayfaIlerleme').textContent = ilerleme ? `${ilerleme.metin} %${ilerleme.yuzde}` : '';
    const hata = sonHata || (bilgi && bilgi.surumHatasi) || '';
    el('afkHata').hidden = !hata;
    el('afkHata').textContent = hata;

    const izgara = document.querySelector('.afk-izgara');
    izgara.dataset.durum = g === 'acik' && baglanti === 'bagli' ? 'acik' : 'kapali';
    el('afkAd').textContent = d.ad || (typeof hesapAdi !== 'undefined' && hesapAdi) || '—';
    el('afkKarakterYazi').textContent = !calisiyor ? 'Sunucuda değil'
      : baglanti === 'bagli' ? `Bekliyor · son hareket ${d.sonHareket ? Math.max(0, Math.round((Date.now() - d.sonHareket) / 1000)) + ' sn önce' : '—'}`
      : baglanti === 'koptu' && d.sonrakiDeneme ? `Koptu · ${Math.max(0, Math.round((d.sonrakiDeneme - Date.now()) / 1000))} sn sonra tekrar denenecek`
      : TR[baglanti] || '';
    const ac = calisiyor && baglanti === 'bagli';
    el('afkSure').textContent = sure ? sureYaz(sure) : '—';
    el('afkSureAlt').textContent = calisiyor && d.baslangic ? `Açık: ${sureYaz(Date.now() - d.baslangic)}` : '\u00a0';
    ikonlar('afkKalpler', ac ? (d.can || 0) / ((d.canEnCok || 20) / 20) : 0, '#ef4444', '#7f1d1d', KALP);
    ikonlar('afkButlar', ac ? d.aclik || 0 : 0, '#d97706', '#4a3410', BUT);
    el('afkCanYazi').textContent = ac && d.can != null ? `${d.can}/${d.canEnCok}` : '—';
    el('afkPing').textContent = ac && d.ping != null ? `${d.ping} ms` : '—';
    el('afkOyuncu').textContent = ac && d.oyuncu ? `${d.oyuncu} oyuncu çevrimiçi` : '\u00a0';
    el('afkKonum').textContent = ac && d.x != null ? `X ${d.x} · Y ${d.y} · Z ${d.zk}` : '—';
    el('afkBoyut').textContent = ac && d.boyut ? String(d.boyut).replace('minecraft:', '').replace('overworld', 'Dünya').replace('the_nether', 'Nether').replace('the_end', 'End') : '\u00a0';
    el('afkYeniden').textContent = String(d.yenidenBaglanma || 0);
    el('afkSonKopma').textContent = d.sonKopma ? kisa(d.sonKopma, 60) : '\u00a0';
    olaylariCiz(d.olaylar || []);
    sohbetiCiz(d.sohbet || [], d.ad);
    ayarlariCiz();
  }

  const KALP = 'M1 0h2v1h2V0h2v1h1v3H7v1H6v1H5v1H3V6H2V5H1V4H0V1h1z';
  const BUT = 'M4 0h3v1h1v3H7v1H5v1H4v1H1V6H0V5h1V4h1V2h1V1h1z';
  function ikonlar(id, deger, dolu, bos, yol) {
    const k = el(id);
    const tam = Math.round(deger);
    const anahtar = `${tam}`;
    if (k.dataset.son === anahtar) return;
    k.dataset.son = anahtar;
    k.innerHTML = '';
    for (let i = 0; i < 10; i++) {
      const renk = tam >= (i + 1) * 2 ? dolu : tam === i * 2 + 1 ? dolu + '99' : bos;
      const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      s.setAttribute('viewBox', '0 0 8 7');
      s.setAttribute('aria-hidden', 'true');
      const p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
      p.setAttribute('d', yol);
      p.setAttribute('fill', renk);
      s.appendChild(p);
      k.appendChild(s);
    }
  }

  function olaylariCiz(olaylar) {
    const k = el('afkOlaylar');
    const anahtar = olaylar.length ? olaylar[olaylar.length - 1].no + ':' + olaylar.length : '0';
    if (k.dataset.son === anahtar) return;
    k.dataset.son = anahtar;
    if (!olaylar.length) { k.innerHTML = '<small class="soluk">AFK başlayınca burada görünür.</small>'; return; }
    k.innerHTML = '';
    olaylar.slice(-12).reverse().forEach((o) => {
      const s = document.createElement('div');
      s.className = 'afk-olay';
      const i = document.createElement('i');
      i.style.background = OLAY_RENK[o.tur] || '#9aa3b5';
      const y = document.createElement('span');
      y.textContent = o.yazi + (o.bildir && (!bilgi || bilgi.ayar.discord) ? ' · Discord\'a bildirildi' : '');
      const t = document.createElement('time');
      t.textContent = saat(o.z);
      s.append(i, y, t);
      k.appendChild(s);
    });
  }

  function sohbetiCiz(sohbet, ad) {
    const k = el('afkSohbet');
    const anahtar = sohbet.length ? sohbet[sohbet.length - 1].z + ':' + sohbet.length : '0';
    if (k.dataset.son === anahtar) return;
    const enAltta = k.scrollTop + k.clientHeight >= k.scrollHeight - 20;
    k.dataset.son = anahtar;
    if (!sohbet.length) { k.innerHTML = '<small class="soluk">Sunucudaki sohbet burada akar.</small>'; return; }
    k.innerHTML = '';
    const kucukAd = (ad || '').toLowerCase();
    sohbet.slice(-60).forEach((m) => {
      const s = document.createElement('div');
      if (kucukAd.length >= 3 && m.kim && m.kim.toLowerCase() !== kucukAd && m.yazi.toLowerCase().includes(kucukAd)) s.className = 'ad-gecti';
      s.textContent = m.yazi;
      k.appendChild(s);
    });
    if (enAltta) k.scrollTop = k.scrollHeight;
  }

  function ayarlariCiz() {
    if (!bilgi) return;
    document.querySelectorAll('[data-afk-ayar]').forEach((x) => { x.checked = bilgi.ayar[x.dataset.afkAyar] !== false; });
    el('afkSinir').checked = (bilgi.ayar.sinirSaat || 0) > 0;
    const dy = el('afkDiscordYazi');
    if (discord && !discord.discord) dy.textContent = "Discord'un bağlı değil: kcz.com.tr'de profilinden Discord'u bağlarsan KCZ Bot DM atar";
    else if (discord && discord.ad) dy.textContent = `Atılınca, ölünce, adın geçince KCZ Bot ${discord.ad} hesabına DM atar`;
  }

  async function ayarKaydet(ayar) {
    const r = await cagir('afk_ayar', { ayar }).catch(() => null);
    if (r && r.ok && bilgi) bilgi.ayar = r.ayar;
  }

  /* ---------- Olaylar ---------- */
  T.event.listen('afk', (e) => {
    const v = e.payload || {};
    if (v.tur === 'ilerleme') { if (!islemde) return; hazirlaniyor = true; ilerleme = { yuzde: v.yuzde, metin: v.metin }; ciz(); return; }
    if (v.tur === 'durum') { durum = v.durum; calisiyor = !!v.calisiyor; ciz(); return; }
    if (v.tur === 'acildi') { calisiyor = true; hazirlaniyor = false; ilerleme = null; ciz(); return; }
    if (v.tur === 'kapandi' || v.tur === 'bitti') {
      if (v.durum) durum = v.durum;
      const b = durum && durum.baglanti;
      if (calisiyor && b === 'baskaYerden') uyar('KCZ AFK durdu: aynı hesapla başka yerden girildi.');
      else if (calisiyor && v.tur === 'kapandi' && v.kod !== 0 && b !== 'durdu') uyar('KCZ AFK beklenmedik şekilde kapandı.', true);
      calisiyor = false; yenile(); return;
    }
    if (v.tur === 'hata') { sonHata = v.hata; hazirlaniyor = false; ilerleme = null; ciz(); }
  });

  el('afkKartBtn').addEventListener('click', () => { const g = genelDurum(); if (g === 'yok') ekle(); else anaIs(); });
  el('afkKartAc').addEventListener('click', () => { if (typeof sayfaAc === 'function') sayfaAc('afk'); });
  el('afkBirakBtn').addEventListener('click', anaIs);
  el('afkAnaBtn').addEventListener('click', anaIs);
  document.querySelectorAll('[data-afk-ayar]').forEach((x) => x.addEventListener('change', () => ayarKaydet({ [x.dataset.afkAyar]: x.checked })));
  el('afkSinir').addEventListener('change', (e) => ayarKaydet({ sinirSaat: e.target.checked ? 8 : 0 }));
  el('afkSohbetForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const g = el('afkSohbetGirdi');
    const metin = g.value.trim();
    if (!metin) return;
    const r = await cagir('afk_sohbet', { metin }).catch((x) => ({ ok: false, hata: String(x) }));
    if (r.ok) g.value = ''; else uyar(r.hata || 'Gönderilemedi.', true);
  });

  // Süre ve "son hareket" saniyede bir ilerlesin (durum 2 sn'de bir geliyor)
  setInterval(ciz, 1000);

  window.KczAfk = {
    ac() {
      yenile();
      const img = el('afkKafa');
      if (typeof kafaKoy === 'function' && typeof hesapUuid !== 'undefined' && hesapUuid) kafaKoy(img, hesapUuid, 96);
      if (!discord) cagir('afk_discord').then((r) => { if (r && r.ok) { discord = r.veri; ayarlariCiz(); } }).catch(() => {});
    },
    yenile,
  };
  yenile();
})();
