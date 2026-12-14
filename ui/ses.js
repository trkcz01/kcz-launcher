/* =========================================================
   KCZ yakınlık sesli sohbeti (launcher tarafı)
   - Oyun (KCZ Client) 5 kez/sn "ses-durum" yollar: sunucu, ben, bas-konuş, yakındakiler (mesafe)
     ve ses ayarları (bas-konuş / sesle aç, eşik, mikrofon ve genel ses, kişi başı ses, cihazlar).
   - Aynı sunucudaki KCZ oyuncuları KCZ Core'daki "odada" buluşur; ses WebRTC ile gider.
   - Grup sesi: launcher'dan açılır, mesafe yoktur. Açıkken oyunun yakınlık sesi susar (aynı anda tek oda).
   - Ses mesafeye göre kısılır: 0 blokta tam, MESAFE'de sıfır. Sadece yakındakilere bağlanılır.
   - Ses işleme Web Audio'da: mikrofon → kcz-mik (kazanç, kapı, seviye) → gönderilen iz;
     gelen ses → kcz-olcer (kim konuşuyor) → kişi kazancı → genel ses → hoparlör.
   - Zamanlayıcı yok: her şey Rust'ın gönderdiği olaylarla ve ses iş parçacığının mesajlarıyla döner
     (pencere gizliyken de çalışsın).
   ========================================================= */
(() => {
  const MESAFE = 48; // bu kadar blok uzaktaki duyulmaz
  const BAGLAN = 40; // bu mesafeye girince bağlan
  const KOP = 64; // bundan uzaklaşınca bağlantıyı kapat
  const EN_FAZLA = 8; // aynı anda en fazla bu kadar kişi
  const STUN = [{ urls: ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'] }];

  let mikrofon = null; // MediaStream
  let mikCihaz = null; // açık mikrofonun istenen cihazı ("" = varsayılan)
  let mikIzinYok = false;
  let oda = null;
  let odaTamam = false; // odaya girildi ve liste alındı
  let ben = null; // kendi Minecraft UUID'm (tiresiz küçük harf)
  let sadeceArkadas = true; // IP adresi yabancılara gitmesin
  // Aktarma sunucusu (TURN): varsa ses hep onun üzerinden gider, kimse kimsenin IP'sini görmez.
  // Yoksa (kurulmadıysa) sadece arkadaşlarla doğrudan bağlanılır.
  let aktarma = null; // RTCIceServer[] ya da null
  let aktarmaZaman = 0;
  async function aktarmaAl() {
    if (aktarma && Date.now() - aktarmaZaman < 5 * 3600 * 1000) return aktarma;
    if (Date.now() - aktarmaZaman < 60 * 1000) return aktarma; // dakikada bir dene
    aktarmaZaman = Date.now();
    try {
      const r = await api.sesIce();
      aktarma = r.ok && Array.isArray(r.veri) ? r.veri : null;
    } catch { aktarma = null; }
    return aktarma;
  }
  let odadakiler = new Map(); // uuid -> {ad, arkadas}
  const esler = new Map(); // uuid -> {pc, ses, ad, mesafe, adaylar, kaynak, olcer, kazanc, seviye}
  let sonKatil = 0;
  let sonSinyal = 0;
  let sinyalBekliyor = false;
  let katilBekliyor = false;
  let hata = '';
  let actx = null;

  const temiz = (u) => String(u || '').replace(/-/g, '').toLowerCase();

  /* ---------- Oyundaki ses ayarları ---------- */
  const ayar = {
    mod: 'bas', esik: 0.45, mikKazanc: 1, genelSes: 1, mikKapali: false, sagir: false,
    kisiSes: {}, kisiSustur: new Set(), girisCihaz: '', cikisCihaz: '', deneme: false, ekran: false,
  };
  const sinir = (v, en, cok, yedek) => (Number.isFinite(Number(v)) ? Math.max(en, Math.min(cok, Number(v))) : yedek);
  function ayarAl(d) {
    if (!d) return;
    ayar.mod = d.mod === 'ses' ? 'ses' : 'bas';
    ayar.esik = sinir(d.esik, 0.05, 0.95, 0.45);
    ayar.mikKazanc = sinir(d.mikKazanc, 0, 2, 1);
    ayar.genelSes = sinir(d.genelSes, 0, 2, 1);
    ayar.mikKapali = !!d.mikKapali;
    ayar.sagir = !!d.sagir;
    ayar.kisiSes = d.kisiSes && typeof d.kisiSes === 'object' ? d.kisiSes : {};
    ayar.kisiSustur = new Set((Array.isArray(d.kisiSustur) ? d.kisiSustur : []).map(temiz));
    ayar.girisCihaz = typeof d.girisCihaz === 'string' ? d.girisCihaz : '';
    ayar.cikisCihaz = typeof d.cikisCihaz === 'string' ? d.cikisCihaz : '';
    ayar.deneme = !!d.deneme;
    ayar.ekran = !!d.ekran;
  }
  const kisiKazanc = (u) => (ayar.kisiSustur.has(u) ? 0 : sinir(ayar.kisiSes[u], 0, 2, 1));

  /* ---------- Ses grafiği (Web Audio) ---------- */
  let grafik = null; // {ctx, mikDugum, gonder, gonderim, deneme, ana, kaynak}
  let grafikIstek = null;
  let mikSeviye = 0; // 0..1 (-60 dB .. 0 dB)
  let mikAcik = false; // kapı açık mı (ses gidiyor mu)
  let cikisId = null;

  function sesBaglami() {
    if (!actx) {
      try { actx = new (window.AudioContext || window.webkitAudioContext)(); } catch { actx = null; }
    }
    if (actx && actx.state === 'suspended') actx.resume().catch(() => {});
    return actx;
  }

  async function grafikKur() {
    if (grafikYok) return null;
    if (grafik) {
      if (grafik.ctx.state === 'suspended') grafik.ctx.resume().catch(() => {});
      return grafik;
    }
    if (!grafikIstek) {
      grafikIstek = (async () => {
        const ctx = sesBaglami();
        if (!ctx || !ctx.audioWorklet) throw new Error('Web Audio işleyicisi yok');
        await ctx.audioWorklet.addModule('ses-isleyici.js');
        const mikDugum = new AudioWorkletNode(ctx, 'kcz-mik', { numberOfInputs: 1, numberOfOutputs: 1, outputChannelCount: [1] });
        // Gönderilen: mikDugum → gonder (deneme ve oda dışında kısık) → gonderim (WebRTC izi)
        const gonder = ctx.createGain();
        gonder.gain.value = 0;
        const gonderim = ctx.createMediaStreamDestination();
        mikDugum.connect(gonder);
        gonder.connect(gonderim);
        // Kendini dinle
        const deneme = ctx.createGain();
        deneme.gain.value = 0;
        mikDugum.connect(deneme);
        deneme.connect(ctx.destination);
        // Gelen seslerin toplandığı genel ses
        const ana = ctx.createGain();
        ana.connect(ctx.destination);
        mikDugum.port.onmessage = (e) => {
          mikSeviye = Number(e.data && e.data.s) || 0;
          mikAcik = !!(e.data && e.data.a);
          if (ayar.ekran) durumYaz();
          grupTik();
        };
        grafik = { ctx, mikDugum, gonder, gonderim, deneme, ana, kaynak: null };
        return grafik;
      })().catch((x) => {
        console.warn('KCZ ses: ses grafiği kurulamadı, basit yönteme dönülüyor', x);
        grafikIstek = null;
        grafikYok = true;
        return null;
      });
    }
    return grafikIstek;
  }
  let grafikYok = false; // Web Audio işleyicisi kurulamadı: eski yöntem (iz aç/kapa, ses öğesi)

  function grafikAyarla(odadaMi, konus) {
    if (!grafik) {
      if (mikrofon) mikrofon.getAudioTracks().forEach((t) => { t.enabled = odadaMi && !!konus && !ayar.mikKapali && !ayar.sagir; });
      return;
    }
    const t = grafik.ctx.currentTime;
    // Kendini dinlerken bas-konuşta kapı açık kalsın (tuşa basmadan duy); o sırada kimseye gitmez
    grafik.mikDugum.port.postMessage({
      kazanc: ayar.mikKazanc, mod: ayar.mod, esik: ayar.esik,
      konus: (odadaMi && !!konus) || ayar.deneme, kapali: ayar.mikKapali || ayar.sagir,
    });
    grafik.gonder.gain.setTargetAtTime(odadaMi && !ayar.deneme ? 1 : 0, t, 0.015);
    grafik.deneme.gain.setTargetAtTime(ayar.deneme ? 1 : 0, t, 0.03);
    grafik.ana.gain.setTargetAtTime(ayar.sagir ? 0 : ayar.genelSes, t, 0.03);
    cikisUygula();
  }

  function cikisUygula() {
    if (!grafik) return;
    const id = ayar.cikisCihaz || '';
    if (cikisId === id) return;
    cikisId = id;
    if (typeof grafik.ctx.setSinkId === 'function') {
      grafik.ctx.setSinkId(id).catch(() => { grafik.ctx.setSinkId('').catch(() => {}); });
    }
  }

  /** Gönderilecek ses izi: Web Audio'dan çıkan (yoksa mikrofonun kendisi) */
  function gonderilecekIz() {
    if (grafik) {
      const s = grafik.gonderim.stream;
      return { iz: s.getAudioTracks()[0], akis: s };
    }
    if (mikrofon) return { iz: mikrofon.getAudioTracks()[0], akis: mikrofon };
    return null;
  }

  /* ---------- Mikrofon ---------- */
  // Mikrofon isteği: cevap gelmezse (izin sorusu görünmüyorsa) ses döngüsü takılmasın diye 4 sn'de bırak
  let mikIstek = null;
  const KISIT = { echoCancellation: true, noiseSuppression: true, autoGainControl: true };

  async function mikrofonAl() {
    const istenen = ayar.girisCihaz || '';
    if (mikrofon && mikCihaz === istenen) return mikrofon;
    if (mikIzinYok && mikCihaz === istenen) return null; // aynı cihaz için tekrar tekrar sorma
    if (!mikIstek) {
      if (mikrofon) mikrofonBirak();
      mikIzinYok = false;
      mikIstek = (async () => {
        let m = null;
        try {
          m = await navigator.mediaDevices.getUserMedia({ audio: istenen ? { ...KISIT, deviceId: { exact: istenen } } : KISIT, video: false });
        } catch (e) {
          // Seçili mikrofon takılı değil: varsayılanla devam
          if (!istenen) throw e;
          m = await navigator.mediaDevices.getUserMedia({ audio: KISIT, video: false });
        }
        mikrofon = m;
        mikCihaz = istenen;
        if (/Mikrofon/.test(hata)) hata = '';
        const g = await grafikKur();
        if (g) {
          g.kaynak = g.ctx.createMediaStreamSource(m);
          g.kaynak.connect(g.mikDugum);
        } else {
          m.getAudioTracks().forEach((t) => { t.enabled = false; });
          // Basit yöntem: açık bağlantılara izi ekle
          for (const [, e] of esler) { try { e.pc.addTrack(m.getAudioTracks()[0], m); } catch { /* yok */ } }
        }
        cihazlariTazele(true);
        return m;
      })().catch((e) => {
        mikIzinYok = true;
        mikCihaz = istenen;
        hata = 'Mikrofon açılamadı';
        console.warn('KCZ ses: mikrofon', e);
        return null;
      }).finally(() => { mikIstek = null; });
    }
    await Promise.race([mikIstek, new Promise((r) => setTimeout(r, 4000))]);
    if (!mikrofon && !mikIzinYok) hata = 'Mikrofon izni bekleniyor (launcher penceresine bak)';
    return mikrofon;
  }

  function mikrofonBirak() {
    if (grafik && grafik.kaynak) {
      try { grafik.kaynak.disconnect(); } catch { /* yok */ }
      grafik.kaynak = null;
    }
    if (mikrofon) mikrofon.getTracks().forEach((t) => { try { t.stop(); } catch { /* yok */ } });
    mikrofon = null;
    mikCihaz = null;
    mikIzinYok = false;
    mikSeviye = 0;
    mikAcik = false;
  }

  /* ---------- Cihaz listesi (ses ayarları ekranı açıkken oyuna gider) ---------- */
  const cihazlar = { girisler: [], cikislar: [], zaman: 0 };
  async function cihazlariTazele(zorla) {
    if (!zorla && Date.now() - cihazlar.zaman < 4000) return;
    cihazlar.zaman = Date.now();
    try {
      const l = await navigator.mediaDevices.enumerateDevices();
      // "default" ve "communications" Windows'un sahte girdileri: bizde "Varsayılan" zaten var
      const sec = (tur, ad) => l
        .filter((d) => d.kind === tur && d.deviceId && d.deviceId !== 'default' && d.deviceId !== 'communications')
        .map((d, i) => ({ id: d.deviceId, ad: d.label || `${ad} ${i + 1}` }));
      cihazlar.girisler = sec('audioinput', 'Mikrofon');
      cihazlar.cikislar = sec('audiooutput', 'Hoparlör');
    } catch { /* yok */ }
  }

  /* ---------- Bağlantılar ---------- */
  function esKapat(uuid, bildir) {
    const e = esler.get(uuid);
    if (!e) return;
    esler.delete(uuid);
    try { e.pc.close(); } catch { /* yok */ }
    try { e.ses.srcObject = null; e.ses.remove(); } catch { /* yok */ }
    for (const d of [e.kaynak, e.olcer, e.kazanc]) {
      try { if (d) d.disconnect(); } catch { /* yok */ }
    }
    if (bildir) api.sesSinyalGonder(uuid, 'bitir', '-').catch(() => {});
  }

  function hepsiniKapat() {
    for (const u of [...esler.keys()]) esKapat(u, true);
  }

  function esOlustur(uuid) {
    // Aktarma varsa sadece onun üzerinden (IP gizli); yoksa doğrudan (sadece arkadaşlarla)
    const pc = new RTCPeerConnection(aktarma ? { iceServers: aktarma, iceTransportPolicy: 'relay' } : { iceServers: STUN });
    // Chromium uzak sesi Web Audio'ya ancak bir ses öğesine bağlıyken verir: öğe sessiz, ses grafikten çalar
    const ses = new Audio();
    ses.autoplay = true;
    ses.muted = !!grafik;
    ses.volume = 0;
    document.body.appendChild(ses);
    const e = { pc, ses, ad: (odadakiler.get(uuid) || {}).ad || 'Oyuncu', mesafe: MESAFE, adaylar: [], kaynak: null, olcer: null, kazanc: null, seviye: 0 };
    const g = gonderilecekIz();
    if (g && g.iz) pc.addTrack(g.iz, g.akis);
    else pc.addTransceiver('audio', { direction: 'recvonly' });
    pc.onicecandidate = (ev) => {
      if (ev.candidate) api.sesSinyalGonder(uuid, 'aday', JSON.stringify(ev.candidate)).catch(() => {});
    };
    pc.ontrack = (ev) => {
      const akis = ev.streams[0] || new MediaStream([ev.track]);
      ses.srcObject = akis;
      ses.play().catch(() => {});
      if (!grafik) return;
      try {
        if (e.kaynak) e.kaynak.disconnect();
        e.kaynak = grafik.ctx.createMediaStreamSource(akis);
        if (!e.olcer) {
          e.olcer = new AudioWorkletNode(grafik.ctx, 'kcz-olcer', { outputChannelCount: [1] });
          e.kazanc = grafik.ctx.createGain();
          e.kazanc.gain.value = 0;
          e.olcer.connect(e.kazanc);
          e.kazanc.connect(grafik.ana);
          e.olcer.port.onmessage = (m) => { e.seviye = Number(m.data) || 0; };
        }
        e.kaynak.connect(e.olcer);
      } catch (x) {
        console.warn('KCZ ses: gelen ses grafiğe bağlanamadı', x);
        ses.muted = false;
      }
    };
    pc.onconnectionstatechange = () => {
      if (['failed', 'closed'].includes(pc.connectionState)) esKapat(uuid, false);
    };
    esler.set(uuid, e);
    return e;
  }

  async function teklifVer(uuid) {
    const e = esOlustur(uuid);
    try {
      const t = await e.pc.createOffer({ offerToReceiveAudio: true });
      await e.pc.setLocalDescription(t);
      await api.sesSinyalGonder(uuid, 'teklif', JSON.stringify(e.pc.localDescription));
    } catch (x) {
      console.warn('KCZ ses: teklif', x);
      esKapat(uuid, false);
    }
  }

  async function sinyalIsle(s) {
    const uuid = temiz(s.gonderen);
    let veri = null;
    try { veri = s.veri && s.veri !== '-' ? JSON.parse(s.veri) : null; } catch { veri = null; }
    if (s.tur === 'bitir') { esKapat(uuid, false); return; }
    if (s.tur === 'teklif' && veri) {
      // Sadece arkadaşlar açıksa yabancıdan gelen bağlantı isteği yok sayılır (IP'imiz ona gitmez)
      if (sadeceArkadas && !(odadakiler.get(uuid) || {}).arkadas) return;
      if (esler.has(uuid)) esKapat(uuid, false);
      const e = esOlustur(uuid);
      try {
        await e.pc.setRemoteDescription(veri);
        for (const a of e.adaylar) await e.pc.addIceCandidate(a).catch(() => {});
        e.adaylar = [];
        const c = await e.pc.createAnswer();
        await e.pc.setLocalDescription(c);
        await api.sesSinyalGonder(uuid, 'cevap', JSON.stringify(e.pc.localDescription));
      } catch (x) {
        console.warn('KCZ ses: cevap', x);
        esKapat(uuid, false);
      }
      return;
    }
    const e = esler.get(uuid);
    if (!e || !veri) return;
    if (s.tur === 'cevap') {
      try {
        await e.pc.setRemoteDescription(veri);
        for (const a of e.adaylar) await e.pc.addIceCandidate(a).catch(() => {});
        e.adaylar = [];
      } catch (x) { console.warn('KCZ ses: uzak cevap', x); }
    } else if (s.tur === 'aday') {
      if (e.pc.remoteDescription) await e.pc.addIceCandidate(veri).catch(() => {});
      else e.adaylar.push(veri);
    }
  }

  function odadanCik() {
    hepsiniKapat();
    if (oda) api.sesAyril().catch(() => {});
    oda = null;
    odaTamam = false;
    odadakiler = new Map();
  }

  /* ---------- Oyuna durum: kimler odada, kim konuşuyor, mikrofon seviyesi ---------- */
  let sonDurumYaz = 0;
  let yaziliyor = false;
  async function durumYaz(zorla) {
    const simdi = Date.now();
    if (yaziliyor || (!zorla && simdi - sonDurumYaz < (ayar.ekran ? 90 : 450))) return;
    sonDurumYaz = simdi;
    yaziliyor = true;
    try {
      const konusanlar = [];
      const liste = [];
      for (const [u, o] of odadakiler) {
        if (u === ben) continue;
        const e = esler.get(u);
        const bagli = !!e && e.pc.connectionState === 'connected';
        let seviye = e ? e.seviye : 0;
        if (bagli && !e.olcer) {
          // Basit yöntem: seviye bağlantının istatistiğinden
          try {
            const st = await e.pc.getStats();
            st.forEach((r) => { if (r.type === 'inbound-rtp' && r.kind === 'audio' && typeof r.audioLevel === 'number') seviye = Math.max(seviye, r.audioLevel); });
          } catch { /* yok */ }
        }
        const duyulur = bagli && e.mesafe < MESAFE && kisiKazanc(u) > 0 && !ayar.sagir;
        const konus = duyulur && seviye > 0.015;
        if (konus) konusanlar.push(e.ad);
        liste.push({ u, ad: o.ad, arkadas: !!o.arkadas, bagli, konus });
      }
      const ek = {
        oda: !!oda && odaTamam,
        odada: liste,
        mik: Math.round(mikSeviye * 1000) / 1000,
        acik: mikAcik && !ayar.deneme && !!oda,
        mikVar: !!mikrofon,
        aktarma: !!aktarma,
      };
      if (ayar.ekran) {
        await cihazlariTazele(false);
        ek.girisler = cihazlar.girisler;
        ek.cikislar = cihazlar.cikislar;
      }
      const bagliSay = [...esler.values()].filter((e) => e.pc.connectionState === 'connected').length;
      await api.sesDurumYaz(bagliSay, konusanlar, hata, ek).catch(() => {});
    } finally {
      yaziliyor = false;
    }
  }

  /* ---------- Grup sesi ---------- */
  let grup = null; // {oda, ben, sustur}
  let sonOyun = null; // oyundan gelen son ses ayarları (cihaz, ses düzeyi, kişi sesleri)
  let grupSon = 0;
  const grupDurumu = () => ({
    ...(sonOyun || {}), aktif: true, grup: true, sunucu: grup.oda, ben: grup.ben, konus: true, mod: 'ses', esik: sonOyun ? sonOyun.esik : 0.4,
    mikKapali: grup.sustur, sagir: false, deneme: false, ekran: false, sadeceArkadas: false, yakinlar: [],
  });
  function grupTik(zorla) {
    if (!grup || (!zorla && Date.now() - grupSon < 450)) return;
    grupSon = Date.now();
    // Linux'ta ses Rust tarafında işlenir; burası sadece durumu verir
    api.grupSes(true, grupDurumu()).catch(() => {});
    if (!LINUX) isle(grupDurumu());
  }
  setInterval(() => grupTik(), 500); // pencere gizliyken mikrofon işleyicisinin mesajları da tetikler
  api.grupSes(false).catch(() => {}); // arayüz yeniden yüklendiyse eski kalmasın
  window.KczGrupSes = {
    oda: () => (grup ? grup.oda : null),
    sustur: (v) => { if (grup) { grup.sustur = v === undefined ? !grup.sustur : !!v; grupTik(true); } return !!grup && grup.sustur; },
    async katil(id, ben) {
      const b = temiz(ben);
      if (!b) return 'Önce Microsoft hesabınla giriş yap.';
      if (!LINUX && !window.RTCPeerConnection) return 'Bu bilgisayarda sesli oda açılamıyor.';
      const r = await api.sesKatil('grup:' + id); // üye değilsen ya da susturulduysan burada söylenir
      if (!r || !r.ok) return (r && r.hata) || 'Sesli sohbete bağlanılamadı';
      grup = { oda: 'grup:' + id, ben: b, sustur: false };
      mikIzinYok = false; hata = '';
      grupTik(true);
      return '';
    },
    ayril() {
      if (!grup) return;
      grup = null;
      api.grupSes(false).catch(() => {});
      if (!LINUX) isle(sonOyun && sonOyun.aktif && Date.now() - sonOyunZaman < 3000 ? sonOyun : { aktif: false });
      else api.sesAyril().catch(() => {});
    },
  };

  async function guncelle(d) {
    ayarAl(d);
    if (!d || !d.aktif || !d.sunucu || !d.ben) {
      if (oda) odadanCik();
      if (d && d.ekran) {
        // Sunucuda değil ama ses ayarları açık: mikrofon seviyesi ve "kendini dinle" için mikrofonu aç
        await grafikKur();
        await mikrofonAl();
        grafikAyarla(false, false);
      } else {
        if (mikrofon) mikrofonBirak();
        grafikAyarla(false, false);
      }
      // Oyun açık: yine de yaz ki oyun "launcher bağlı değil" demesin
      if (d && (d.aktif || d.ekran)) durumYaz();
      return;
    }
    const simdi = Date.now();
    if (oda && oda !== d.sunucu) odadanCik();
    oda = d.sunucu;
    ben = temiz(d.ben);
    sadeceArkadas = d.sadeceArkadas !== false;
    await grafikKur();
    await mikrofonAl();
    await aktarmaAl();
    // Aktarma yoksa yabancılarla hiç bağlanma (IP gitmesin)
    if (!aktarma) sadeceArkadas = true;
    grafikAyarla(true, !!d.konus);

    // Odaya katıl / odadakileri tazele (5 sn'de bir)
    if (simdi - sonKatil > 5000 && !katilBekliyor) {
      katilBekliyor = true;
      sonKatil = simdi;
      const istenen = oda;
      api.sesKatil(istenen).then((r) => {
        if (oda !== istenen) return;
        if (r.ok && Array.isArray(r.veri.liste)) {
          odadakiler = new Map(r.veri.liste.map((x) => [temiz(x.mc_uuid), { ad: x.ad, arkadas: !!x.arkadas }]));
          odaTamam = true;
          if (!mikIzinYok && !/Mikrofon/.test(hata)) hata = '';
        } else if (!r.ok) {
          hata = /henüz güncellenmedi|Could not find/i.test(r.hata || '') ? 'Sunucu güncellenmedi' : 'Sesli sohbete bağlanılamadı';
        }
      }).catch(() => { hata = 'Sesli sohbete bağlanılamadı'; }).finally(() => { katilBekliyor = false; });
    }

    // Gelen bağlantı mesajları (saniyede bir)
    if (simdi - sonSinyal > 900 && !sinyalBekliyor) {
      sinyalBekliyor = true;
      sonSinyal = simdi;
      api.sesSinyalleriAl().then(async (r) => {
        if (r.ok && Array.isArray(r.veri)) for (const s of r.veri) await sinyalIsle(s);
      }).catch(() => {}).finally(() => { sinyalBekliyor = false; });
    }

    // Yakındakiler: mesafe, kime bağlanılacak
    const yakin = d.grup ? new Map([...odadakiler.keys()].filter((u) => u !== ben).map((u) => [u, 0])) : new Map((d.yakinlar || []).map((y) => [temiz(y.uuid), Number(y.mesafe) || 0]));
    const adaylar = [...yakin.entries()]
      .filter(([u, m]) => m <= BAGLAN && odadakiler.has(u) && (!sadeceArkadas || odadakiler.get(u).arkadas))
      .sort((a, b) => a[1] - b[1])
      .slice(0, EN_FAZLA)
      .map(([u]) => u);
    for (const u of adaylar) {
      // Kim teklif verecek: UUID'si küçük olan (ikisi aynı anda vermesin)
      if (!esler.has(u) && ben < u) teklifVer(u);
    }
    for (const [u, e] of esler) {
      const m = yakin.has(u) ? yakin.get(u) : Infinity;
      const yabanci = sadeceArkadas && odadakiler.has(u) && !odadakiler.get(u).arkadas;
      if (m > KOP || yabanci || (!odadakiler.has(u) && simdi - sonKatil < 1000)) { esKapat(u, true); continue; }
      e.mesafe = m;
      // Mesafeye göre ses: yakında tam, MESAFE'de sıfır (kulağa doğal gelsin diye eğri) × kişi sesi
      const k = Math.max(0, 1 - m / MESAFE);
      const v = k * k * 1.15 * kisiKazanc(u);
      if (e.kazanc && grafik) {
        e.kazanc.gain.setTargetAtTime(Math.min(2.4, v), grafik.ctx.currentTime, 0.05);
      } else {
        e.ses.volume = ayar.sagir ? 0 : Math.min(1, v * Math.min(1, ayar.genelSes));
      }
    }

    durumYaz();
  }

  let isleniyor = false;
  let isBasladi = 0;
  let bekleyen = null;
  let sonOyunZaman = 0;
  api.sesDurumDinle((d) => {
    if (d && d.sunucu) { sonOyun = d; sonOyunZaman = Date.now(); }
    if (!grup) isle(d); // grup sesindeyken yakınlık sesi beklemede
  });
  async function isle(d) {
    if (isleniyor) {
      // Ayarlar beklemeden uygulansın (sürgü, bas-konuş); tur bitince son durum işlenir
      ayarAl(d);
      grafikAyarla(!!oda, !!(d && d.konus));
      bekleyen = d;
      // Bir adım uzun sürüyorsa (ağ, izin) oyuna yine de haber ver
      if (d && d.aktif && Date.now() - sonDurumYaz > 1500) {
        sonDurumYaz = Date.now();
        const bagli = [...esler.values()].filter((e) => e.pc.connectionState === 'connected').length;
        api.sesDurumYaz(bagli, [], hata || (Date.now() - isBasladi > 6000 ? 'Bağlanıyor…' : ''), {
          oda: !!oda && odaTamam, mik: mikSeviye, mikVar: !!mikrofon, aktarma: !!aktarma,
        }).catch(() => {});
      }
      return;
    }
    isBasladi = Date.now();
    isleniyor = true;
    try {
      await guncelle(d);
      // Tur sürerken gelen son durumu da işle (ekran kapandı, sunucudan çıkıldı gibi)
      while (bekleyen) {
        const b = bekleyen;
        bekleyen = null;
        await guncelle(b);
      }
    } catch (x) { console.warn('KCZ ses', x); } finally { isleniyor = false; }
  }
  window.addEventListener('beforeunload', () => {
    try { odadanCik(); } catch { /* yok */ }
    try { mikrofonBirak(); } catch { /* yok */ }
  });
})();
