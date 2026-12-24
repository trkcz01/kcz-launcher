// KCZ AFK arayüzü: sol kenardaki kibrit (Launcher / AFK geçişi), OYNA altındaki "AFK bırak" ve AFK sayfası.
// Aynı anda en fazla 3 AFK: her birinin kendi hesabı, sunucusu, ayarı ve şifresi var (sayfadaki sekmeler).
// Rust tarafı (src-tauri/src/afk.rs) "afk" olayıyla durum gönderir (no = hangi AFK); komutlar afk_* adlarıyla çağrılır.
(function () {
  const T = window.__TAURI__;
  const cagir = (komut, arg) => T.core.invoke(komut, arg || {});
  const el = (id) => document.getElementById(id);

  let bilgi = null;            // afk_bilgi sonucu: { kurulu, hazirlaniyor, afklar: [...], enCok, hesaplar }
  const durumlar = {};         // no → oyunun durum.json'u
  const acik = {};             // no → çalışıyor mu
  let sec = 1;                 // sayfada seçili AFK
  let hazirlanan = 0;          // şu an hazırlanan AFK (0 = yok)
  let ilerleme = null;         // { yuzde, metin }
  let sonHata = '';
  let discord = null;          // { discord, ad }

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
  const afkBul = (no) => (bilgi && bilgi.afklar || []).find((a) => a.no === no) || null;
  const acikSayisi = () => Object.values(acik).filter(Boolean).length;
  const afkAdi = (a) => ((a && a.ayar && a.ayar.ad) || '').trim() || `AFK ${a ? a.no : 1}`;
  const sunucuAdi = (adres) => { const s = (typeof sunucular !== 'undefined' ? sunucular : []).find((x) => x.adres === adres); return (s && s.ad) || adres || ''; };

  // Bir AFK'nın durumu: yok (eklenmemiş) | iniyor | hazir | acik
  function durumu(no) {
    if (hazirlanan === no) return 'iniyor';
    if (acik[no]) return 'acik';
    if (bilgi && bilgi.kurulu) return 'hazir';
    return 'yok';
  }

  async function yenile() {
    try {
      bilgi = await cagir('afk_bilgi');
      if (bilgi.hazirlaniyor && !hazirlanan) hazirlanan = -1;
      if (!bilgi.hazirlaniyor && hazirlanan === -1) hazirlanan = 0;
      for (const a of bilgi.afklar || []) { acik[a.no] = !!a.calisiyor; if (a.durum) durumlar[a.no] = a.durum; }
      for (const k of Object.keys(acik)) if (!afkBul(Number(k))) { delete acik[k]; delete durumlar[k]; }
      if (!afkBul(sec)) sec = 1;
      ciz();
    } catch (e) { console.warn('afk_bilgi', e); }
  }

  async function baslat(no, sunucu) {
    if (!sunucu) { uyar("Önce AFK kalacağın sunucuyu seç.", true); return; }
    if (hazirlanan) { uyar('KCZ AFK hazırlanıyor, biraz bekle.', true); return; }
    sonHata = '';
    hazirlanan = no; ilerleme = { yuzde: 2, metin: 'Hazırlanıyor…' }; ciz();
    const r = await cagir('afk_baslat', { no, sunucu }).catch((e) => ({ ok: false, hata: String(e) }));
    hazirlanan = 0; ilerleme = null;
    if (!r.ok) { sonHata = r.hata; uyar(r.hata, true); }
    else { acik[no] = true; delete durumlar[no]; uyar(`${afkAdi(afkBul(no) || { no })} açılıyor, birazdan sunucuya girer.`); }
    await yenile();
  }

  async function durdur(no) {
    el('afkBirakBtn').disabled = el('afkAnaBtn').disabled = true;
    await cagir('afk_durdur', { no }).catch(() => {});
    acik[no] = false;
    el('afkBirakBtn').disabled = el('afkAnaBtn').disabled = false;
    await yenile();
  }

  // OYNA altındaki düğme: AFK 1, soldaki seçili sunucuda
  function birakIs() {
    const g = durumu(1);
    if (g === 'acik') return durdur(1);
    if (g === 'iniyor' || hazirlanan) return;
    return baslat(1, seciliAdres());
  }

  // Sayfadaki ana düğme: seçili AFK, kendi sunucusunda
  function anaIs() {
    const g = durumu(sec);
    if (g === 'acik') return durdur(sec);
    if (g === 'iniyor' || hazirlanan) return;
    const a = afkBul(sec);
    return baslat(sec, (a && a.sunucu) || seciliAdres());
  }

  async function afkEkle() {
    const r = await cagir('afk_ekle', { sunucu: seciliAdres() || null }).catch((e) => ({ ok: false, hata: String(e) }));
    if (!r.ok) { uyar(r.hata, true); return; }
    sec = r.no;
    uyar(`AFK ${r.no} eklendi. Adını, hesabını ve sunucusunu seç. Her AFK yaklaşık 1 GB bellek kullanır.`);
    await yenile();
    el('afkAdGirdi').focus();
  }

  async function afkKaldir() {
    const no = sec;
    if (no < 2 || acik[no]) return;
    const r = await cagir('afk_kaldir', { no }).catch((e) => ({ ok: false, hata: String(e) }));
    if (!r.ok) { uyar(r.hata, true); return; }
    sec = 1;
    await yenile();
  }

  /* ---------- Çizim ---------- */
  function ciz() {
    const a = afkBul(sec) || { no: sec, ayar: {}, hesap: null };
    const g = durumu(sec);
    const d = durumlar[sec] || {};
    const calisiyor = !!acik[sec];
    const sunucu = d.sunucu || a.sunucu || seciliAdres();
    const baglanti = calisiyor ? (d.baglanti || 'baglaniyor') : 'kapandi';
    const sure = calisiyor && d.giris ? Date.now() - d.giris : 0;

    // Hızlı işlemler: sadece sunucudayken
    const bagli = calisiyor && baglanti === 'bagli';
    document.querySelectorAll('[data-afk-eylem], .afk-yuvalar button').forEach((x) => { x.disabled = !bagli; });
    el('afkEl').textContent = bagli ? `Elinde: ${d.el || 'boş'}` : 'AFK sunucudayken kullanılır';
    el('afkEgilBtn').classList.toggle('acik', bagli && !!d.egik);
    el('afkEgilBtn').textContent = bagli && d.egik ? 'Kalk' : 'Eğil';

    // Kibrit ve OYNA altı
    const say = acikSayisi();
    el('kibritAfkYazi').textContent = say > 1 ? `AFK · ${say}` : 'AFK';
    el('afkNokta').hidden = say === 0;
    el('kibritAfk').title = say ? `KCZ AFK · ${say} AFK sürüyor` : 'KCZ AFK';
    const g1 = durumu(1), d1 = durumlar[1] || {}, a1 = afkBul(1) || {};
    const s1 = d1.sunucu || (g1 === 'acik' ? a1.sunucu : '') || seciliAdres();
    const b = el('afkBirakBtn');
    b.dataset.durum = g1;
    b.disabled = g1 === 'iniyor' || (!!hazirlanan && g1 !== 'acik');
    el('afkBirakYazi').textContent = g1 === 'acik' ? 'AFK sürüyor · durdur' : g1 === 'iniyor' ? 'KCZ AFK hazırlanıyor…' : s1 ? `AFK bırak · ${kisa(sunucuAdi(s1), 20)}` : 'AFK bırak';
    const alt = el('afkBirakAlt');
    alt.hidden = g1 === 'hazir';
    alt.textContent = g1 === 'yok' ? 'İlk basışta KCZ AFK eklentisi iner' : g1 === 'iniyor' ? 'Bir kere iner, sonra hep hazır' : g1 === 'acik' ? 'Başka sunucuda oynarken de sürer' : '';

    // Sekmeler
    sekmeleriCiz();

    // Ad, hesap ve sunucu seçimi
    const adG = el('afkAdGirdi');
    adG.placeholder = `AFK ${sec}`;
    if (document.activeElement !== adG) adG.value = (a.ayar && a.ayar.ad) || '';
    hesapSeciminiCiz(a, calisiyor);
    sunucuSeciminiCiz(a, calisiyor);
    el('afkKaldir').hidden = sec < 2 || calisiyor;

    // Başlık
    const hap = el('afkHap');
    hap.dataset.durum = g === 'acik' ? (baglanti === 'bagli' ? 'acik' : baglanti) : g;
    el('afkHapYazi').textContent = g === 'acik' ? (TR[baglanti] || 'AFK sürüyor') : g === 'iniyor' ? 'Hazırlanıyor' : g === 'hazir' ? 'Hazır' : 'Eklenmedi';
    el('afkSunucuYazi').textContent = sunucu
      ? `${sunucuAdi(sunucu)}${d.oyuncu && calisiyor ? ` · ${d.oyuncu} oyuncu` : ''}${a.surum ? ` · ${a.surum}` : ''} · Sadece AFK'ya izin veren sunucularda kullan.`
      : "Önce AFK kalacağın sunucuyu seç. Sadece AFK'ya izin veren sunucularda kullan.";
    const ana = el('afkAnaBtn');
    ana.textContent = g === 'acik' ? 'Durdur' : g === 'iniyor' ? 'Hazırlanıyor…' : g === 'yok' ? "Ekle ve AFK'yı başlat" : "AFK'yı başlat";
    ana.classList.toggle('durdur', g === 'acik');
    ana.disabled = g === 'iniyor' || (!!hazirlanan && g !== 'acik');
    const cubukGoster = hazirlanan === sec;
    el('afkSayfaCubuk').hidden = !cubukGoster;
    el('afkSayfaDolgu').style.width = (cubukGoster && ilerleme ? ilerleme.yuzde : 0) + '%';
    el('afkSayfaIlerleme').textContent = cubukGoster && ilerleme ? `${ilerleme.metin} %${ilerleme.yuzde}` : '';
    const hata = sonHata || a.surumHatasi || '';
    el('afkHata').hidden = !hata;
    el('afkHata').textContent = hata;

    // Karakter ve bilgiler
    const izgara = document.querySelector('.afk-izgara');
    izgara.dataset.durum = g === 'acik' && baglanti === 'bagli' ? 'acik' : 'kapali';
    const ad = d.ad || (a.hesap && a.hesap.ad) || (typeof hesapAdi !== 'undefined' && hesapAdi) || '—';
    el('afkAd').textContent = ad;
    kafaGuncelle(a);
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
    olaylariCiz(d.olaylar || [], a);
    sohbetiCiz(d.sohbet || [], d.ad);
    ayarlariCiz(a, ad, sunucu);
  }

  function sekmeleriCiz() {
    const k = el('afkSekmeler');
    const afklar = (bilgi && bilgi.afklar) || [{ no: 1 }];
    const enCok = (bilgi && bilgi.enCok) || 3;
    const ekle = !!(bilgi && bilgi.kurulu) && afklar.length < enCok;
    const anahtar = afklar.map((a) => `${a.no}:${afkAdi(a)}:${a.no === sec}:${durumu(a.no)}:${(a.hesap && a.hesap.ad) || ''}:${a.sunucu || ''}:${(durumlar[a.no] || {}).baglanti || ''}`).join('|') + `|${ekle}`;
    if (k.dataset.son === anahtar) return;
    k.dataset.son = anahtar;
    k.innerHTML = '';
    for (const a of afklar) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'afk-sekme' + (a.no === sec ? ' secili' : '');
      b.setAttribute('role', 'tab');
      b.setAttribute('aria-selected', String(a.no === sec));
      const g = durumu(a.no), bag = (durumlar[a.no] || {}).baglanti;
      const nokta = document.createElement('i');
      nokta.className = g === 'acik' ? (bag === 'bagli' ? 'acik' : 'bekliyor') : g === 'iniyor' ? 'bekliyor' : '';
      const yazi = document.createElement('span');
      const ust = document.createElement('b');
      ust.textContent = afkAdi(a);
      b.title = `${afkAdi(a)}${a.hesap && a.hesap.ad ? ' · ' + a.hesap.ad : ''}${a.sunucu ? ' · ' + a.sunucu : ''}`;
      const altY = document.createElement('small');
      altY.textContent = `${a.hesap && a.hesap.ad ? a.hesap.ad + ' · ' : ''}${a.sunucu ? kisa(sunucuAdi(a.sunucu), 20) : 'Sunucu seçilmedi'}`;
      yazi.append(ust, altY);
      b.append(nokta, yazi);
      b.addEventListener('click', () => { sec = a.no; sonHata = ''; ciz(); });
      k.appendChild(b);
    }
    if (ekle) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'afk-sekme ekle';
      b.textContent = '+ AFK ekle';
      b.title = 'Aynı anda en fazla 3 AFK. Her biri yaklaşık 1 GB bellek kullanır.';
      b.addEventListener('click', afkEkle);
      k.appendChild(b);
    }
  }

  function hesapSeciminiCiz(a, calisiyor) {
    const s = el('afkHesapSec');
    const liste = (bilgi && bilgi.hesaplar) || [];
    const secili = (a.ayar && a.ayar.hesap) || '';
    const anahtar = liste.map((h) => h.uuid + h.ad).join(',') + '|' + secili + '|' + sec;
    if (s.dataset.son !== anahtar) {
      s.dataset.son = anahtar;
      s.innerHTML = '';
      const ilk = document.createElement('option');
      ilk.value = '';
      ilk.textContent = `Launcher'daki hesap${typeof hesapAdi !== 'undefined' && hesapAdi ? ` (${hesapAdi})` : ''}`;
      s.appendChild(ilk);
      for (const h of liste) {
        const o = document.createElement('option');
        o.value = h.uuid;
        o.textContent = h.ad + (h.cevrimdisi ? ' (çevrimdışı)' : '');
        s.appendChild(o);
      }
      s.value = liste.some((h) => h.uuid === secili) ? secili : '';
    }
    s.disabled = calisiyor || !!hazirlanan;
  }

  function sunucuSeciminiCiz(a, calisiyor) {
    const s = el('afkSunucuSec');
    const liste = (typeof sunucular !== 'undefined' ? sunucular : []).filter((x) => x && x.adres);
    const secili = a.sunucu || '';
    const anahtar = liste.map((x) => x.adres).join(',') + '|' + secili + '|' + sec;
    if (s.dataset.son !== anahtar) {
      s.dataset.son = anahtar;
      s.innerHTML = '';
      const adresler = liste.map((x) => x.adres);
      if (!secili) { const o = document.createElement('option'); o.value = ''; o.textContent = 'Sunucu seç'; s.appendChild(o); }
      if (secili && !adresler.includes(secili)) { const o = document.createElement('option'); o.value = secili; o.textContent = secili; s.appendChild(o); }
      for (const x of liste) {
        const o = document.createElement('option');
        o.value = x.adres;
        o.textContent = x.ad && x.ad !== x.adres ? `${x.ad} · ${x.adres}` : x.adres;
        s.appendChild(o);
      }
      s.value = secili;
    }
    s.disabled = calisiyor || !!hazirlanan;
  }

  let kafaSon = '';
  function kafaGuncelle(a) {
    const uuid = String((a.hesap && a.hesap.uuid) || (typeof hesapUuid !== 'undefined' && hesapUuid) || '').replace(/-/g, '').toLowerCase();
    if (!uuid || uuid === kafaSon || typeof kafaKoy !== 'function') return;
    kafaSon = uuid;
    kafaKoy(el('afkKafa'), uuid, 96);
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

  function olaylariCiz(olaylar, a) {
    const k = el('afkOlaylar');
    const anahtar = sec + ':' + (olaylar.length ? olaylar[olaylar.length - 1].no + ':' + olaylar.length : '0');
    if (k.dataset.son === anahtar) return;
    k.dataset.son = anahtar;
    if (!olaylar.length) { k.innerHTML = '<small class="soluk">AFK başlayınca burada görünür.</small>'; return; }
    k.innerHTML = '';
    const discordAcik = !a.ayar || a.ayar.discord !== false;
    olaylar.slice(-12).reverse().forEach((o) => {
      const s = document.createElement('div');
      s.className = 'afk-olay';
      const i = document.createElement('i');
      i.style.background = OLAY_RENK[o.tur] || '#9aa3b5';
      const y = document.createElement('span');
      y.textContent = o.yazi + (o.bildir && discordAcik ? ' · Discord\'a bildirildi' : '');
      const t = document.createElement('time');
      t.textContent = saat(o.z);
      s.append(i, y, t);
      k.appendChild(s);
    });
  }

  function sohbetiCiz(sohbet, ad) {
    const k = el('afkSohbet');
    const anahtar = sec + ':' + (sohbet.length ? sohbet[sohbet.length - 1].z + ':' + sohbet.length : '0');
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

  function ayarlariCiz(a, ad, sunucu) {
    const ayar = a.ayar || {};
    const kapaliBaslar = ['kacis', 'otoVur', 'acilistaBaslat'];
    document.querySelectorAll('[data-afk-ayar]').forEach((x) => { const k = x.dataset.afkAyar; x.checked = k in ayar ? ayar[k] !== false : !kapaliBaslar.includes(k); });
    // Girince komutlar (yazarken üzerine yazma)
    const kt = el('afkKomutlar');
    if (document.activeElement !== kt && kt.dataset.no !== String(a.no) + ':' + JSON.stringify(ayar.komutlar || [])) {
      kt.value = (ayar.komutlar || []).join('\n');
      kt.dataset.no = String(a.no) + ':' + JSON.stringify(ayar.komutlar || []);
      el('afkKomutKaydet').disabled = true;
    }
    // Zamanlayıcı
    const z = ayar.zaman || {};
    el('afkZamanAcik').checked = !!z.acik;
    if (document.activeElement !== el('afkZamanBas')) el('afkZamanBas').value = z.bas || '01:00';
    if (document.activeElement !== el('afkZamanBit')) el('afkZamanBit').value = z.bit || '09:00';
    el('afkSinir').checked = (ayar.sinirSaat || 0) > 0;
    const dy = el('afkDiscordYazi');
    if (discord && !discord.discord) dy.textContent = "Discord'un bağlı değil: kcz.com.tr'de profilinden Discord'u bağlarsan KCZ Bot DM atar";
    else if (discord && discord.ad) dy.textContent = `Atılınca, ölünce, adın geçince KCZ Bot ${discord.ad} hesabına DM atar`;
    const sy = el('afkSifreYazi');
    sy.textContent = !sunucu ? 'Önce sunucu seç' : a.sifreKayitli ? `✓ Kayıtlı · ${ad} · ${kisa(sunucuAdi(sunucu), 24)} · değiştirmek için yeni şifreyi yaz` : `Sunucu /login isterse AFK kendisi yazar (${ad} · ${kisa(sunucuAdi(sunucu), 24)})`;
    sy.classList.toggle('kayitli', !!a.sifreKayitli);
    el('afkSifreGirdi').placeholder = a.sifreKayitli ? '•••••••• (kayıtlı)' : '/login şifren';
  }

  async function ayarKaydet(ayar) {
    const no = sec;
    const r = await cagir('afk_ayar', { no, ayar }).catch(() => null);
    const a = afkBul(no);
    if (r && r.ok && a) a.ayar = r.ayar;
    if (r && r.ok && (ayar.sunucu !== undefined || ayar.hesap !== undefined)) await yenile();
  }

  /* ---------- Kibrit: Launcher / KCZ AFK ---------- */
  function kibritGuncelle() {
    const afkta = document.body.dataset.sayfa === 'afk';
    el('kibritLauncher').classList.toggle('secili', !afkta);
    el('kibritAfk').classList.toggle('secili', afkta);
    el('kibritLauncher').setAttribute('aria-pressed', String(!afkta));
    el('kibritAfk').setAttribute('aria-pressed', String(afkta));
  }
  el('kibritLauncher').addEventListener('click', (e) => { if (typeof sayfaAc === 'function') sayfaAc('ana'); e.currentTarget.blur(); });
  el('kibritAfk').addEventListener('click', (e) => { if (typeof sayfaAc === 'function') sayfaAc('afk'); e.currentTarget.blur(); });
  new MutationObserver(kibritGuncelle).observe(document.body, { attributes: true, attributeFilter: ['data-sayfa'] });
  kibritGuncelle();

  /* ---------- Olaylar ---------- */
  T.event.listen('afk', (e) => {
    const v = e.payload || {};
    const no = v.no || 1;
    if (v.tur === 'ilerleme') { if (hazirlanan !== no) return; ilerleme = { yuzde: v.yuzde, metin: v.metin }; ciz(); return; }
    if (v.tur === 'durum') { durumlar[no] = v.durum; acik[no] = !!v.calisiyor; ciz(); return; }
    if (v.tur === 'acildi') { acik[no] = true; if (hazirlanan === no) { hazirlanan = 0; ilerleme = null; } ciz(); return; }
    if (v.tur === 'kapandi' || v.tur === 'bitti') {
      if (v.durum) durumlar[no] = v.durum;
      const b = durumlar[no] && durumlar[no].baglanti;
      const ad = afkAdi(afkBul(no) || { no });
      if (acik[no] && b === 'baskaYerden') uyar(`${ad} durdu: aynı hesapla başka yerden girildi.`);
      else if (acik[no] && v.tur === 'kapandi' && v.kod !== 0 && b !== 'durdu') uyar(`${ad} beklenmedik şekilde kapandı.`, true);
      acik[no] = false; yenile(); return;
    }
    if (v.tur === 'hata') { if (no === sec) sonHata = v.hata; if (hazirlanan === no) { hazirlanan = 0; ilerleme = null; } ciz(); }
  });

  el('afkBirakBtn').addEventListener('click', birakIs);
  el('afkAnaBtn').addEventListener('click', anaIs);
  el('afkKaldir').addEventListener('click', afkKaldir);
  const adKaydet = () => {
    const a = afkBul(sec), yeni = el('afkAdGirdi').value.trim().slice(0, 24);
    if (a && ((a.ayar && a.ayar.ad) || '') !== yeni) { a.ayar = { ...(a.ayar || {}), ad: yeni }; ciz(); ayarKaydet({ ad: yeni }); }
  };
  el('afkAdGirdi').addEventListener('change', adKaydet);
  el('afkAdGirdi').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); e.target.blur(); adKaydet(); } });
  el('afkHesapSec').addEventListener('change', (e) => ayarKaydet({ hesap: e.target.value }));
  el('afkSunucuSec').addEventListener('change', (e) => { if (e.target.value) ayarKaydet({ sunucu: e.target.value }); });
  document.querySelectorAll('[data-afk-ayar]').forEach((x) => x.addEventListener('change', () => ayarKaydet({ [x.dataset.afkAyar]: x.checked })));
  el('afkSinir').addEventListener('change', (e) => ayarKaydet({ sinirSaat: e.target.checked ? 8 : 0 }));
  el('afkSohbetForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const g = el('afkSohbetGirdi');
    const metin = g.value.trim();
    if (!metin) return;
    const r = await cagir('afk_sohbet', { no: sec, metin }).catch((x) => ({ ok: false, hata: String(x) }));
    if (r.ok) g.value = ''; else uyar(r.hata || 'Gönderilemedi.', true);
  });
  // Hızlı işlemler
  const yuvalar = document.querySelector('.afk-yuvalar');
  for (let n = 1; n <= 9; n++) {
    const y = document.createElement('button');
    y.type = 'button'; y.textContent = n; y.title = `Hotbar ${n}. yuvayı seç`;
    y.addEventListener('click', () => eylem('yuva', String(n)));
    yuvalar.appendChild(y);
  }
  async function eylem(ad, arg) {
    const r = await cagir('afk_eylem', { no: sec, eylem: ad, arg: arg || null }).catch((x) => ({ ok: false, hata: String(x) }));
    if (!r.ok) uyar(r.hata || 'Yapılamadı.', true);
  }
  document.querySelectorAll('[data-afk-eylem]').forEach((x) => x.addEventListener('click', () => eylem(x.dataset.afkEylem)));

  // Girince komutlar
  el('afkKomutlar').addEventListener('input', () => { el('afkKomutKaydet').disabled = false; });
  el('afkKomutKaydet').addEventListener('click', async () => {
    const satirlar = el('afkKomutlar').value.split('\n').map((x) => x.trim()).filter(Boolean);
    if (satirlar.length > 5) uyar('En fazla 5 komut olur, ilk 5 kaydedildi.', true);
    const komutlar = satirlar.slice(0, 5).map((x) => x.slice(0, 120));
    await ayarKaydet({ komutlar });
    el('afkKomutlar').blur();
    el('afkKomutKaydet').disabled = true;
    uyar(komutlar.length ? `${komutlar.length} komut kaydedildi. AFK sunucuya her girişte çalıştırır.` : 'Girince komutları kapatıldı.');
    ciz();
  });

  // Zamanlayıcı
  const zamanKaydet = () => {
    const acikMi = el('afkZamanAcik').checked, bas = el('afkZamanBas').value, bit = el('afkZamanBit').value;
    if (acikMi && bas === bit) { uyar('Başlama ve durma saati aynı olamaz.', true); el('afkZamanAcik').checked = false; return; }
    ayarKaydet({ zaman: { acik: acikMi, bas, bit } });
    if (acikMi) uyar(`Zamanlayıcı açık: her gün ${bas}'de başlar, ${bit}'de durur. Launcher açık kalmalı.`);
  };
  ['afkZamanAcik', 'afkZamanBas', 'afkZamanBit'].forEach((i) => el(i).addEventListener('change', zamanKaydet));

  el('afkSifreGirdi').addEventListener('input', (e) => { el('afkSifreKaydet').disabled = !e.target.value.trim(); });
  el('afkSifreGoz').addEventListener('click', () => {
    const g = el('afkSifreGirdi'), goster = g.type === 'password';
    g.type = goster ? 'text' : 'password';
    el('afkSifreGoz').title = goster ? 'Gizle' : 'Göster';
    el('afkSifreGoz').setAttribute('aria-label', goster ? 'Şifreyi gizle' : 'Şifreyi göster');
  });
  el('afkSifreForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const g = el('afkSifreGirdi');
    const sifre = g.value;
    if (!sifre.trim()) return;
    const r = await cagir('afk_sifre', { no: sec, sifre }).catch((x) => ({ ok: false, hata: String(x) }));
    g.value = ''; g.type = 'password'; el('afkSifreKaydet').disabled = true;
    if (!r.ok) { uyar(r.hata || 'Şifre kaydedilemedi.', true); return; }
    uyar(acik[sec] ? 'Şifre kaydedildi, AFK sunucu isteyince kullanır.' : 'Şifre kaydedildi. AFK sunucuya girince kendisi yazar.');
    await yenile();
  });

  // Süre ve "son hareket" saniyede bir ilerlesin (durum 2 sn'de bir geliyor)
  setInterval(ciz, 1000);

  window.KczAfk = {
    ac() {
      yenile();
      if (!discord) cagir('afk_discord').then((r) => { if (r && r.ok) { discord = r.veri; ciz(); } }).catch(() => {});
    },
    yenile,
  };
  yenile();
})();
