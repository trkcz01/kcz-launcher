/* Özel günler: doğum günü, yılbaşı, bayramlar, milli bayramlar, cadılar bayramı.
   Bu günlere ait kıyafetler (kozmetik.js'te gun alanı olanlar) sadece o günlerde takılır.
   Dini bayramlar hicri takvimden bulunur: arife ile bayram sonrası gün de sayılır, çünkü ülkelere göre bir gün oynar. */
(function () {
  const ANAHTAR = 'kcz-dogum';
  let hicri = null;
  try { hicri = new Intl.DateTimeFormat('en-u-ca-islamic-umalqura-nu-latn', { day: 'numeric', month: 'numeric' }); } catch { /* takvim yoksa bayram açılmaz */ }
  const hicriGun = (d) => {
    if (!hicri) return 0;
    const p = Object.fromEntries(hicri.formatToParts(d).map((x) => [x.type, Number(x.value)]));
    return p.month * 100 + p.day;
  };
  const ag = (d) => (d.getMonth() + 1) * 100 + d.getDate();
  const dogum = () => Number(localStorage.getItem(ANAHTAR)) || 0;
  const artik = (y) => new Date(y, 1, 29).getDate() === 29;
  const GUNLER = [
    { id: 'dogum', ad: 'Doğum günün', ne: 'Doğum gününde', ac: (d) => { const g = dogum(); return !!g && (ag(d) === g || (g === 229 && ag(d) === 228 && !artik(d.getFullYear()))); } },
    { id: 'yilbasi', ad: 'Yılbaşı', ne: '20 Aralık – 2 Ocak', ac: (d) => ag(d) >= 1220 || ag(d) <= 102 },
    { id: 'bayram', ad: 'Ramazan ve Kurban Bayramı', ne: 'Bayram günlerinde', ac: (d) => { const once = hicriGun(new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1, 12)), g = hicriGun(d); return once === 1001 || (g >= 1001 && g <= 1004) || (g >= 1209 && g <= 1214); } },
    { id: 'milli', ad: 'Milli bayramlar', ne: '23 Nisan, 19 Mayıs, 30 Ağustos, 29 Ekim', ac: (d) => [423, 519, 830, 1029].includes(ag(d)) },
    { id: 'cadi', ad: 'Cadılar Bayramı', ne: '25–31 Ekim', ac: (d) => ag(d) >= 1025 && ag(d) <= 1031 },
  ];
  const bugun = () => { const d = new Date(); d.setHours(12, 0, 0, 0); return d; };
  const acik = (id, d) => { const g = GUNLER.find((x) => x.id === id); return !!g && g.ac(d || bugun()); };
  function kacGun(id) {
    if (id === 'dogum' && !dogum()) return -1;
    const d = bugun();
    for (let i = 0; i < 400; i++) { if (acik(id, d)) return i; d.setDate(d.getDate() + 1); }
    return -1;
  }
  const AYLAR = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];

  function dogumFormu() {
    const k = el('div', 'dogum-form');
    if (dogum()) { k.append(el('small', '', `${dogum() % 100} ${dilT(AYLAR[Math.floor(dogum() / 100) - 1])}`)); return k; }
    const gun = el('select', 'secim kucuk-secim'), ay = el('select', 'secim kucuk-secim'), b = el('button', 'birincil kucuk', 'Kaydet');
    gun.setAttribute('aria-label', 'Gün'); ay.setAttribute('aria-label', 'Ay');
    for (let i = 1; i <= 31; i++) gun.append(new Option(String(i), String(i)));
    AYLAR.forEach((a, i) => ay.append(new Option(dilT(a), String(i + 1))));
    b.addEventListener('click', async () => {
      b.disabled = true;
      const r = await api.sosyal('dogum_gunu_kaydet', { p_ay: Number(ay.value), p_gun: Number(gun.value) });
      b.disabled = false;
      if (!r.ok) { bildirim(r.hata, true); return; }
      localStorage.setItem(ANAHTAR, String(r.veri)); bildirim('Doğum günün kaydedildi.'); KczDolap.gunDenetle();
    });
    k.append(gun, ay, b, el('small', 'soluk', 'Yıl sorulmaz. Arkadaşların sadece o gün görür. Yılda bir kez değişir.'));
    return k;
  }
  window.KczGunler = {
    acik, kacGun, dogum,
    dogumKaydet(v) { const y = v ? String(v) : ''; if ((localStorage.getItem(ANAHTAR) || '') !== y) { if (y) localStorage.setItem(ANAHTAR, y); else localStorage.removeItem(ANAHTAR); if (window.KczDolap) KczDolap.gunDenetle(); } },
    /** Dolaptaki "Özel gün" rafı. kart(id, not, acik) bir parça kartı döndürür. */
    ciz(raf, kart, TAKI) {
      for (const g of GUNLER) {
        const a = acik(g.id), n = a ? 0 : kacGun(g.id), bas = el('div', 'ozel-bas' + (a ? ' acik' : ''));
        bas.append(el('b', '', g.ad), el('small', '', a ? 'Bugün açık!' : n > 0 ? `${n} gün kaldı` : g.ne));
        if (g.id === 'dogum') bas.append(dogumFormu());
        raf.append(bas);
        for (const id of Object.keys(TAKI)) if (TAKI[id].gun === g.id) raf.append(kart(id, a ? '' : g.ne, a));
      }
    },
  };
})();
