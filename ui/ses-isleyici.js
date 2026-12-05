/* =========================================================
   KCZ sesli sohbet: ses iş parçacığında çalışan işleyiciler (AudioWorklet).
   Pencere gizliyken de zamanlayıcıya takılmadan çalışır.
   - kcz-mik: mikrofon sesi (kazanç), sesle açılma / bas-konuş kapısı, seviye ölçümü
   - kcz-olcer: gelen sesi olduğu gibi geçirir, seviyesini ölçer (kim konuşuyor)
   Seviye: 0..1 = -60 dB .. 0 dB
   ========================================================= */
const dB = (rms) => Math.max(0, Math.min(1, (20 * Math.log10(rms + 1e-9) + 60) / 60));

class KczMik extends AudioWorkletProcessor {
  constructor() {
    super();
    this.k = { kazanc: 1, mod: 'bas', esik: 0.45, konus: false, kapali: false };
    this.kapi = 0; // 0 kapalı .. 1 açık (yumuşak geçiş, tık sesi olmasın)
    this.tut = 0; // sesle açılmada: eşiğin altına düşünce bu ana kadar açık kalır
    this.tepe = 0;
    this.say = 0;
    this.port.onmessage = (e) => { Object.assign(this.k, e.data || {}); };
  }

  process(girdi, cikti) {
    const g = girdi[0];
    const c = cikti[0];
    if (!c || !c.length) return true;
    const n = c[0].length;
    const k = this.k;
    let top = 0;
    if (g && g.length) {
      for (let i = 0; i < n; i++) {
        let s = 0;
        for (let ch = 0; ch < g.length; ch++) s += g[ch][i] || 0;
        s = (s / g.length) * k.kazanc;
        c[0][i] = s;
        top += s * s;
      }
    } else {
      c[0].fill(0);
    }
    const seviye = dB(Math.sqrt(top / n));
    // Göstergede tepe yavaş düşsün
    this.tepe = Math.max(seviye, this.tepe - (n / sampleRate) * 1.5);
    let acik;
    if (k.kapali) acik = false;
    else if (k.mod === 'ses') {
      if (seviye >= k.esik) this.tut = currentTime + 0.35;
      acik = currentTime < this.tut;
    } else acik = !!k.konus;
    const hedef = acik ? 1 : 0;
    const adim = 1 / (0.012 * sampleRate);
    for (let i = 0; i < n; i++) {
      if (this.kapi < hedef) this.kapi = Math.min(hedef, this.kapi + adim);
      else if (this.kapi > hedef) this.kapi = Math.max(hedef, this.kapi - adim);
      c[0][i] *= this.kapi;
    }
    for (let ch = 1; ch < c.length; ch++) c[ch].set(c[0]);
    // ~20 ms'de bir ana iş parçacığına seviye
    if (++this.say >= 8) {
      this.say = 0;
      this.port.postMessage({ s: this.tepe, a: acik });
    }
    return true;
  }
}
registerProcessor('kcz-mik', KczMik);

class KczOlcer extends AudioWorkletProcessor {
  constructor() {
    super();
    this.tepe = 0;
    this.say = 0;
  }

  process(girdi, cikti) {
    const g = girdi[0];
    const c = cikti[0];
    let top = 0;
    let n = 128;
    if (g && g.length && g[0].length) {
      n = g[0].length;
      for (let ch = 0; ch < c.length; ch++) c[ch].set(g[Math.min(ch, g.length - 1)]);
      const ilk = g[0];
      for (let i = 0; i < n; i++) top += ilk[i] * ilk[i];
    } else if (c) {
      for (let ch = 0; ch < c.length; ch++) c[ch].fill(0);
    }
    const rms = Math.sqrt(top / n);
    this.tepe = Math.max(rms, this.tepe * 0.96);
    if (++this.say >= 16) {
      this.say = 0;
      this.port.postMessage(this.tepe);
    }
    return true;
  }
}
registerProcessor('kcz-olcer', KczOlcer);
