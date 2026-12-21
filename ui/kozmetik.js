/* KCZ kozmetik modelleri + küçük 3D çizici.
   Ölçü birimi Minecraft'ınkiyle aynı (1 = 1 skin pikseli, karakter 32 boyunda), y yukarı, ön yüz +z.
   Kemik: { n: ad, p: [dönme merkezi], r: [x,y,z derece], b: [kutular], k: [alt kemikler] }
   Kutu:  { a: [köşe], s: [en, boy, derinlik], c: renk, g: doku pürüzü, e: ışır, on/arka/sag/sol/ust/alt: piksel satırları }
   Satırlarda '.' kutunun rengi, '_' boş (saydam), diğer harfler modelin paletinden. */
(function (kok) {
  const SKIN = {"kcz":{"ince":false,"d":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA7JBb/OyQW/zskFv87JBb/OyQW/zskFv87JBb/OyQW/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAByMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAOyQW/zskFv87JBb/OyQW/zskFv87JBb/OyQW/zskFv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAfl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAADskFv87JBb/OyQW/zskFv87JBb/OyQW/zskFv87JBb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAH5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA7JBb/OyQW/zskFv87JBb/OyQW/zskFv87JBb/OyQW/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAByMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAOyQW/zskFv87JBb/OyQW/zskFv87JBb/OyQW/zskFv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAfl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAADskFv87JBb/OyQW/zskFv87JBb/OyQW/zskFv87JBb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAH5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA7JBb/OyQW/zskFv87JBb/OyQW/zskFv87JBb/OyQW/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAByMTf8fl1P/H5dT/xyMTf8fl1P/H5dT/xyMTf8fl1P/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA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2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAArP2v/Kz9r/ys/a/8rP2v/Kiou/yoqLv8qKi7/Kiou/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIqVb/yKlW/8ipVv/IqVb/9mgZv/ZoGb/2aBm/9mgZv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAKz9r/ys/a/8rP2v/Kz9r/yoqLv8qKi7/Kiou/yoqLv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACKlW/8ipVv/IqVb/yKlW//ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACs/a/8rP2v/Kz9r/ys/a/8qKi7/Kiou/yoqLv8qKi7/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAipVv/IqVb/yKlW/8ipVv/2aBm/9mgZv/ZoGb/2aBm/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAArP2v/Kz9r/ys/a/8rP2v/Kiou/yoqLv8qKi7/Kiou/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIqVb/yKlW/8ipVv/IqVb/9mgZv/ZoGb/2aBm/9mgZv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAmOGD/Kz9r/ys/a/8rP2v/Jjhg/ys/a/8rP2v/Kz9r/yY4YP8rP2v/Kz9r/ys/a/8mOGD/Kz9r/ys/a/8rP2v/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAKz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACs/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAArP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAKz9r/ys/a/8rP2v/Jjhg/ys/a/8rP2v/Kz9r/yY4YP8rP2v/Kz9r/ys/a/8mOGD/Kz9r/ys/a/8rP2v/Jjhg/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACs/a/8rP2v/Jjhg/ys/a/8rP2v/Kz9r/yY4YP8rP2v/Kz9r/ys/a/8mOGD/Kz9r/ys/a/8rP2v/Jjhg/ys/a/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAArP2v/Jjhg/ys/a/8rP2v/Kz9r/yY4YP8rP2v/Kz9r/ys/a/8mOGD/Kz9r/ys/a/8rP2v/Jjhg/ys/a/8rP2v/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAJjhg/ys/a/8rP2v/Kz9r/yY4YP8rP2v/Kz9r/ys/a/8mOGD/Kz9r/ys/a/8rP2v/Jjhg/ys/a/8rP2v/Kz9r/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8ipVv/IqVb/yKlW/8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACs/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8UcDv/FHA7/xRwO/8UcDv/FHA7/xRwO/8UcDv/FHA7/xRwO/8UcDv/FHA7/xRwO/8UcDv/FHA7/xRwO/8UcDv/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAArP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/Kz9r/ys/a/8rP2v/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAKiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv8qKi7/Kiou/yoqLv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/2aBm/9mgZv/ZoGb/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="}};
  const R = Math.PI / 180, sin = Math.sin, cos = Math.cos;
  const renk = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const K = (a, s, c, o) => Object.assign({ a, s, c, g: 0.07 }, o);
  const kemik = (n, p, b, k, r) => ({ n, p, b: b || [], k: k || [], r: r || [0, 0, 0] });
  const INCE = { sag: ['_'], sol: ['_'], alt: ['_'] }; // delikli ince yüzeylerin yan kenarı çizilmez
  const ayna = (s) => s.map((x) => [...x].reverse().join(''));

  /* ---------- Petler ---------- */
  const PET = {};

  PET.komur = {
    ad: 'Kömür', tur: 'Yavru ejderha', yer: 'ucar', boy: 15,
    pal: { o: '#ff9a3c', y: '#ffe08a', k: '#1a0f0c', d: '#1f1e24', r: '#c8431b' },
    kur() {
      const C = '#3a3842', kor = '#ff8a2b', kem = '#e9d9b8';
      const zar = ['rrrrrrrr', 'r..r..r.', 'r..r..r.', 'r..r..r.', 'r._r._r_', 'r__r____'];
      const kanat = (t) => kemik('kanat' + t, [t === 'S' ? -2.4 : 2.4, 3, -0.5], [
        K(t === 'S' ? [-8, 0, -0.6] : [0, 0, -0.6], [8, 1.1, 1.1], '#2c2a33'),
        K(t === 'S' ? [-8, -6, -0.2] : [0, -6, -0.2], [8, 6, 0.4], '#e0601f', { on: t === 'S' ? ayna(zar) : zar, arka: t === 'S' ? zar : ayna(zar), ...INCE })
      ]);
      const bacak = (n, x, z) => kemik(n, [x, -1.5, z], [K([-1, -2.2, -1], [2, 2.4, 2], '#2f2d36'), K([-1, -2.2, 0.6], [2, 0.8, 1], kem)]);
      return kemik('kok', [0, 5, 0], [
        K([-2.7, -2, -3.6], [5.4, 5, 7.2], C),
        K([-1.8, -2.3, -3.2], [3.6, 1, 7], kor, { e: 1, g: 0.14 }),
        K([-1.6, -1.6, 3.3], [3.2, 3.4, 0.7], kor, { e: 1, g: 0.14 }),
        K([-0.5, 3, 0.6], [1, 1.6, 1.6], kor, { e: 1 }), K([-0.5, 3, -2.4], [1, 1.3, 1.5], kor, { e: 1 })
      ], [
        kemik('kafa', [0, 2.6, 3.2], [
          K([-3.5, -0.4, -1.4], [7, 5.6, 5.4], C, { on: ['.......', 'oo...oo', 'yk...ky', 'kk...kk', '.......', '.......'] }),
          K([-2.2, -0.6, 4], [4.4, 2.5, 1.9], '#46444f', { on: ['k..k', '....', 'oooo'] }),
          K([-3, 5, -0.8], [1.3, 2.8, 1.3], kem), K([1.7, 5, -0.8], [1.3, 2.8, 1.3], kem),
          K([-3, 7.4, -1.5], [1.1, 1.1, 1.2], '#fff3d6'), K([1.9, 7.4, -1.5], [1.1, 1.1, 1.2], '#fff3d6'),
          K([-4.6, 1.6, -0.4], [1.2, 2.2, 2.2], '#2c2a33'), K([3.4, 1.6, -0.4], [1.2, 2.2, 2.2], '#2c2a33'),
          K([-0.5, 5, 0.6], [1, 1.3, 1.6], kor, { e: 1 })
        ]),
        kanat('S'), kanat('D'),
        bacak('b1', -1.7, 2.3), bacak('b2', 1.7, 2.3), bacak('b3', -1.7, -2.3), bacak('b4', 1.7, -2.3),
        kemik('kuy1', [0, 0.6, -3.4], [K([-1.4, -1.3, -3.4], [2.8, 2.6, 3.6], C)], [
          kemik('kuy2', [0, 0, -3.2], [K([-1, -0.9, -3.4], [2, 1.9, 3.6], '#33313a')], [
            kemik('kuy3', [0, 0, -3.2], [K([-0.6, -0.5, -2.4], [1.2, 1.2, 2.6], '#2c2a33'), K([-1.5, -0.5, -4.6], [3, 1.4, 2.4], kor, { e: 1 }), K([-0.7, -0.4, -6], [1.4, 1.2, 1.5], '#ffe08a', { e: 1 })])
          ])
        ])
      ]);
    },
    can(t, b) {
      const c = sin(t * 7);
      b.kok.p[1] = 6.5 + sin(t * 2.2) * 0.8;
      b.kanatS.r = [0, 12, -18 - c * 30]; b.kanatD.r = [0, -12, 18 + c * 30];
      b.kafa.r = [-4 + sin(t * 2.2) * 3, sin(t * 0.9) * 16, 0];
      b.kuy1.r = [-14, sin(t * 2) * 14, 0]; b.kuy2.r = [-8, sin(t * 2 - 0.7) * 18, 0]; b.kuy3.r = [22, sin(t * 2 - 1.4) * 20, 0];
      for (const n of ['b1', 'b2', 'b3', 'b4']) b[n].r = [24 + sin(t * 2.2) * 6, 0, 0];
    }
  };

  PET.pamuk = {
    ad: 'Pamuk', tur: 'Van kedisi', yer: 'yurur', boy: 15,
    pal: { m: '#3aa0e8', a: '#eaa02c', k: '#1c1c22', p: '#f2a0a8', t: '#c9713a', T: '#b25f2c', w: '#ffffff' },
    kur() {
      const B = '#f4f1ea';
      const bacak = (n, x, z) => kemik(n, [x, -1.8, z], [K([-1, -3.2, -1], [2, 3.6, 2], '#ece7dc'), K([-1, -3.2, 0.7], [2, 1, 0.7], '#ffffff')]);
      return kemik('kok', [0, 5, 0], [
        K([-2.6, -2, -4.6], [5.2, 4.8, 9], B, { g: 0.04 }),
        K([-2.2, -1.2, 3.9], [4.4, 3.8, 1.1], '#ffffff', { g: 0.03 })
      ], [
        kemik('kafa', [0, 3.4, 4], [
          K([-3.6, -0.8, -1.8], [7.2, 6, 5.4], B, { g: 0.04,
            on: ['tT...tt', 't.....t', 'mm...aa', 'mk...ka', '.......', 'p.....p'],
            ust: ['ttTtttT', 'TttT.tt', 'tt...tt', 't.....t', 't.....t'], arka: ['tttTttt', 'tTtttTt', '.ttttt.', '.......', '.......', '.......'] }),
          K([-1.6, -0.8, 3.5], [3.2, 2.1, 1], '#ffffff', { g: 0.03, on: ['.p.', '...'] }),
          K([-3.5, 5, -0.4], [2.4, 1.4, 1.2], '#c9713a'), K([-3.4, 6.3, -0.35], [1.4, 1.1, 1.1], '#c9713a'),
          K([1.1, 5, -0.4], [2.4, 1.4, 1.2], '#c9713a'), K([2, 6.3, -0.35], [1.4, 1.1, 1.1], '#c9713a'),
          K([-3, 5.2, 0.6], [1.4, 1, 0.4], '#f2a0a8'), K([1.6, 5.2, 0.6], [1.4, 1, 0.4], '#f2a0a8')
        ]),
        bacak('b1', -1.5, 3), bacak('b2', 1.5, 3), bacak('b3', -1.5, -3), bacak('b4', 1.5, -3),
        kemik('kuy1', [0, 1.6, -4.2], [K([-1, -1, -3], [2, 2, 3.4], '#e8c9ab')], [
          kemik('kuy2', [0, 0, -2.6], [K([-1.1, -1, -3.2], [2.2, 2.2, 3.6], '#c9713a', { g: 0.1 })], [
            kemik('kuy3', [0, 0, -2.9], [K([-1.2, -1, -3.4], [2.4, 2.4, 3.8], '#c9713a', { g: 0.12 })])
          ])
        ])
      ]);
    },
    can(t, b) {
      const y = sin(t * 5.4) * 20;
      b.kok.p[1] = 5 + Math.abs(sin(t * 5.4)) * 0.35;
      b.b1.r[0] = y; b.b4.r[0] = y; b.b2.r[0] = -y; b.b3.r[0] = -y;
      b.kafa.r = [sin(t * 1.3) * 4, sin(t * 0.8) * 20, sin(t * 0.8) * 4];
      b.kuy1.r = [38, sin(t * 2) * 8, 0]; b.kuy2.r = [26, sin(t * 2 - 0.6) * 12, 0]; b.kuy3.r = [-24, sin(t * 2 - 1.2) * 20, 0];
    }
  };

  PET.karabas = {
    ad: 'Karabaş', tur: 'Kangal yavrusu', yer: 'yurur', boy: 16,
    pal: { k: '#17151a', s: '#3b2f2a', w: '#ffffff', d: '#4a2f1c', p: '#f08a94', b: '#ead3a6' },
    kur() {
      const S = '#d9b67c', kara = '#2c2523';
      const bacak = (n, x, z) => kemik(n, [x, -2, z], [K([-1.3, -3, -1.3], [2.6, 3.4, 2.6], S), K([-1.4, -3, -1.2], [2.8, 1.2, 3.2], '#f2e2c0')]);
      return kemik('kok', [0, 5, 0], [
        K([-3.2, -2.4, -5], [6.4, 6, 9.6], S, { ust: ['..b.b.', '......', '.b..b.', '......', '......', '.b....', '....b.', '......', '......'] }),
        K([-2.6, -2.7, -4.4], [5.2, 1, 8.6], '#f2e2c0'),
        K([-2.9, -1.6, 4.2], [5.8, 4.4, 1.2], '#ecd7ae')
      ], [
        kemik('kafa', [0, 3.6, 4.4], [
          K([-4, -1.2, -2], [8, 6.6, 5.6], S, { on: ['........', '........', '.k....k.', '.k....k.', '..ssss..', '..ssss..', '..ssss..'] }),
          K([-2, -1.2, 3.4], [4, 3.1, 3.8], kara, { on: ['....', '....', '.pp.'] }),
          K([-1.1, 1, 6.9], [2.2, 1.3, 0.7], '#0d0c0f'), K([-2.6, 3.4, 3.5], [1.2, 0.7, 0.3], '#f2e2c0'), K([1.4, 3.4, 3.5], [1.2, 0.7, 0.3], '#f2e2c0'),
          K([-4.9, 1.8, -0.8], [1.3, 3.4, 2.8], kara), K([3.6, 1.8, -0.8], [1.3, 3.4, 2.8], kara),
          K([-4.6, 4.6, -1], [2.4, 1, 3], kara), K([2.2, 4.6, -1], [2.4, 1, 3], kara)
        ]),
        kemik('tasma', [0, 2.6, 3.9], [K([-3.5, -1.2, -0.9], [7, 1.5, 2], '#c8322e'), K([-0.9, -2.5, 1], [1.8, 1.8, 0.8], '#f2c14a')], [], [18, 0, 0]),
        bacak('b1', -1.9, 3), bacak('b2', 1.9, 3), bacak('b3', -1.9, -3.2), bacak('b4', 1.9, -3.2),
        kemik('kuy', [0, 3, -4.4], [
          K([-1.2, -0.6, -2.6], [2.4, 2.4, 3], S), K([-1.2, 1.2, -3.6], [2.4, 3.4, 2.2], S),
          K([-1.2, 3.8, -2.4], [2.4, 2, 3], '#e6c78f'), K([-1.1, 2.4, -0.4], [2.2, 2.2, 1.6], kara)
        ])
      ]);
    },
    can(t, b) {
      const y = sin(t * 6) * 22;
      b.kok.p[1] = 5 + Math.abs(sin(t * 6)) * 0.5;
      b.b1.r[0] = y; b.b4.r[0] = y; b.b2.r[0] = -y; b.b3.r[0] = -y;
      b.kafa.r = [sin(t * 1.6) * 4, sin(t * 0.7) * 14, sin(t * 0.7) * 9];
      b.kuy.r = [0, sin(t * 11) * 22, 0];
    }
  };

  PET.marti = {
    ad: 'Simitçi', tur: 'Martı', yer: 'ucar', boy: 15,
    pal: { k: '#1b1b20', g: '#9aa3ad', G: '#808a95', w: '#ffffff', s: '#f7e3b0', y: '#f4b63a' },
    kur() {
      const B = '#f6f7f8';
      const tuy = ['gggggggggk', 'gGgggGggkk', 'ggGggggGkk', 'wwgggggkkk', 'wwwwwwwkkk'];
      const kanat = (t) => {
        const s = t === 'S', u = s ? ayna(tuy) : tuy;
        return kemik('kanat' + t, [s ? -2.2 : 2.2, 2, 0.4], [K(s ? [-10, -0.4, -3] : [0, -0.4, -3], [10, 0.8, 5], '#c6ccd3', { ust: u, alt: u.map((x) => x.replace(/[gG]/g, 'w')) })]);
      };
      const simit = [];
      for (let i = 0; i < 10; i++) { const a = i / 10 * 2 * Math.PI; simit.push(K([cos(a) * 2.5 - 0.9, sin(a) * 2.5 - 0.9, -0.7], [1.8, 1.8, 1.5], i % 2 ? '#b8702c' : '#a96224', { g: 0.05, on: i % 2 ? ['s.', '.s'] : ['.s', 's.'], arka: ['s.', '.s'] })); }
      return kemik('kok', [0, 6, 0], [
        K([-2.5, -1.8, -3.6], [5, 4.6, 7], B, { g: 0.03 }), K([-2, -1.2, 3.2], [4, 3.4, 1], B, { g: 0.03 }),
        K([-1.8, 0, -6], [3.6, 1.2, 2.8], '#e7eaed'), K([-1.4, 0.2, -7], [2.8, 0.8, 1.4], '#2a2a30')
      ], [
        kemik('kafa', [0, 2.4, 3.2], [
          K([-2.5, -0.4, -1.6], [5, 4.8, 4.6], B, { g: 0.03, on: ['.....', 'k...k', 'k...k', '.....', '.....'], sag: ['.....', '....k', '....k', '.....', '.....'], sol: ['.....', 'k....', 'k....', '.....', '.....'] }),
          K([-1, 0.9, 2.9], [2, 1.2, 2.8], '#f4b63a'), K([-1, 0.3, 5], [2, 1.2, 1], '#e8802e')
        ], [kemik('simit', [0, -1.7, 5.3], simit)]),
        kanat('S'), kanat('D'),
        kemik('ayak', [0, -1.6, -1.4], [K([-1.5, -0.9, -2.4], [1, 0.8, 3], '#f08a2c'), K([0.5, -0.9, -2.4], [1, 0.8, 3], '#f08a2c')], [], [10, 0, 0])
      ]);
    },
    can(t, b) {
      const c = sin(t * 4.5);
      b.kok.p[1] = 7.5 + cos(t * 4.5) * 0.5;
      b.kanatS.r = [0, 8, -10 - c * 24]; b.kanatD.r = [0, -8, 10 + c * 24];
      b.kafa.r = [4 + sin(t * 1.4) * 5, sin(t * 0.8) * 18, 0];
      b.simit.r = [0, sin(t * 2) * 8, sin(t * 2.6) * 12];
    }
  };

  PET.boncuk = {
    ad: 'Boncuk', tur: 'Nazar ruhu', yer: 'ucar', boy: 15,
    pal: { l: '#3f6fe0', w: '#ffffff' },
    kur() {
      const L = '#1d3fae', disk = (r, z, d, c, o) => [[r, r * 0.42], [r * 0.82, r * 0.72], [r * 0.6, r * 0.88], [r * 0.42, r]].map(([x, y]) => K([-x, -y, z], [2 * x, 2 * y, d], c, o));
      const kanat = (t) => kemik('kanat' + t, [t === 'S' ? -5 : 5, 0.8, -0.8], [
        K(t === 'S' ? [-3.4, 0.6, -0.4] : [0, 0.6, -0.4], [3.4, 1.5, 0.9], '#f7d774'), K(t === 'S' ? [-4.6, 2, -0.4] : [1.4, 2, -0.4], [3.2, 1.4, 0.9], '#ffe9a3'), K(t === 'S' ? [-2.4, -0.8, -0.4] : [0, -0.8, -0.4], [2.4, 1.4, 0.9], '#e9bd4c')]);
      return kemik('kok', [0, 7, 0], [
        ...disk(5.6, -2, 4, L, { g: 0.06 }),
        K([-0.9, 5.4, -0.9], [1.8, 1.2, 1.8], '#e9bd4c'), K([-1.3, 6.6, -0.5], [0.7, 1.8, 1], '#f7d774'), K([0.6, 6.6, -0.5], [0.7, 1.8, 1], '#f7d774'), K([-1.3, 8.2, -0.5], [2.6, 0.7, 1], '#f7d774'),
        K([-4.2, 2.6, 1.7], [1.6, 0.9, 0.6], '#6f97ff'), K([-4.6, 1.4, 1.7], [0.8, 1.2, 0.6], '#6f97ff')
      ], [
        kemik('ak', [0, -0.2, 2], [...disk(3.9, 0, 0.6, '#fbfdff', { g: 0.02 })], [
          kemik('iris', [0, 0, 0.6], [...disk(2.5, 0, 0.5, '#4fb4f2', { g: 0.04 }), ...disk(1.35, 0.5, 0.4, '#0d1638', { g: 0 }), K([0.3, 0.5, 0.9], [0.8, 0.8, 0.3], '#ffffff', { g: 0, e: 1 })])
        ]),
        kemik('kapak', [0, 3.8, 2.4], [K([-4.1, -0.4, 0], [8.2, 1.4, 1.2], '#16318c')]),
        kanat('S'), kanat('D'),
        kemik('puskul', [0, -5.4, 0], [K([-0.5, -1.6, -0.5], [1, 1.8, 1], '#e9bd4c'), K([-1, -4.4, -1], [2, 3, 2], '#c8322e', { on: ['..', '.k', 'k.'] })])
      ]);
    },
    can(t, b) {
      b.kok.p[1] = 8.4 + sin(t * 1.8) * 0.9; b.kok.r = [0, sin(t * 0.6) * 10, sin(t * 1.2) * 5];
      b.iris.p[0] = sin(t * 1.1) * 0.9; b.iris.p[1] = cos(t * 0.8) * 0.5;
      const g = (t % 3.6) < 0.22 ? 1 : 0; b.kapak.b[0].s[1] = g ? 7.8 : 1.4; b.kapak.b[0].a[1] = g ? -7.4 : -0.4;
      const c = sin(t * 9) * 16; b.kanatS.r = [0, 20, -c]; b.kanatD.r = [0, -20, c];
      b.puskul.r = [sin(t * 1.8) * 10, 0, sin(t * 1.5) * 12];
    }
  };

  PET.tik = {
    ad: 'Tık', tur: 'Mini robot', yer: 'ucar', boy: 14,
    pal: { c: '#63f0d0', C: '#2fb99c', k: '#0f1a1c', o: '#f0862e' },
    kur() {
      const B = '#ece8df', kol = (t) => kemik('kol' + t, [t === 'S' ? -4.6 : 4.6, -0.6, 0.4], [K([-0.8, -3, -0.9], [1.6, 3.4, 1.8], '#55606a'), K([-1.1, -4.2, -1.2], [2.2, 1.5, 2.4], '#f0862e')]);
      const per = (t) => kemik('per' + t, [t === 'S' ? -3 : 3, 5, -0.6], [K([-0.4, -1, -0.4], [0.8, 1.8, 0.8], '#55606a')], [kemik('pal' + t, [0, 0.9, 0], [K([-3, 0, -0.5], [6, 0.35, 1], '#9fb0ba'), K([-0.5, 0, -3], [1, 0.35, 6], '#9fb0ba')])]);
      return kemik('kok', [0, 6, 0], [
        K([-4.2, -3, -3.2], [8.4, 7, 6.4], B, { g: 0.03 }), K([-3.6, -3.6, -2.6], [7.2, 8.2, 5.2], '#e2ddd2', { g: 0.03 }),
        K([-4.4, -2, -3.4], [8.8, 1, 6.8], '#f0862e', { g: 0.05 }),
        K([-2, -4.8, -1.6], [4, 1.4, 3.2], '#55606a'), K([-1.2, -5.8, -0.9], [2.4, 1.1, 1.8], '#63f0d0', { e: 1 })
      ], [
        kemik('ekran', [0, 1.2, 3.2], [K([-3.5, -1.9, 0], [7, 4.4, 0.5], '#101b1e', { g: 0, e: 1, on: ['.........', '.cc...cc.', '.cc...cc.', '.cC...cC.', '....c....', '...ccc...'].slice(0, 6) })]),
        kol('S'), kol('D'), per('S'), per('D'),
        kemik('anten', [0, 4.6, -0.6], [K([-0.3, 0, -0.3], [0.6, 2.4, 0.6], '#55606a'), K([-0.9, 2.2, -0.9], [1.8, 1.8, 1.8], '#f0862e', { e: 1 })])
      ]);
    },
    can(t, b) {
      b.kok.p[1] = 8 + sin(t * 2.4) * 0.6; b.kok.r = [4, sin(t * 0.7) * 12, sin(t * 1.4) * 4];
      b.palS.r[1] = t * 900; b.palD.r[1] = -t * 900;
      b.kolS.r = [0, 0, -14 + sin(t * 2) * 8]; b.kolD.r = [0, 0, (t % 5) < 1.4 ? 140 + sin(t * 14) * 18 : 14 - sin(t * 2) * 8];
      b.anten.r = [0, 0, sin(t * 3) * 9];
      const goz = (t % 3.1) < 0.14; b.ekran.b[0].on = goz ? ['.........', '.........', '.cc...cc.', '.........', '....c....', '...ccc...'] : ['.........', '.cc...cc.', '.cc...cc.', '.cC...cC.', '....c....', '...ccc...'];
    }
  };

  /* ---------- Takılanlar (kemik: bas / sirt) ---------- */
  const TAKI = {
    tac: { ad: 'Altın taç', tur: 'sapka', yer: 'bas', boy: 12, kur: () => {
      const A = '#f2bd3c', k = []; const u = (x, z) => k.push(K([x - 0.8, 2, z - 0.8], [1.6, 2, 1.6], '#ffd768'));
      k.push(K([-4.6, 0, 3.6], [9.2, 2.2, 1], A), K([-4.6, 0, -4.6], [9.2, 2.2, 1], A), K([-4.6, 0, -4.6], [1, 2.2, 9.2], A), K([3.6, 0, -4.6], [1, 2.2, 9.2], A));
      for (const i of [-3.8, 0, 3.8]) { u(i, 3.8); u(i, -3.8); } u(-3.8, 0); u(3.8, 0);
      k.push(K([-0.8, 0.3, 4.5], [1.6, 1.6, 0.5], '#d63b3b', { e: 1, g: 0 }), K([-3.6, 0.5, 4.5], [1, 1.1, 0.4], '#3aa0e8', { e: 1, g: 0 }), K([2.6, 0.5, 4.5], [1, 1.1, 0.4], '#3aa0e8', { e: 1, g: 0 }));
      return kemik('tac', [0, 7.2, 0], k); } },
    kulaklik: { ad: 'Kulaklık', tur: 'sapka', yer: 'bas', boy: 14, kur: () => kemik('kul', [0, 0, 0], [
      K([-5.2, 8.6, -1.2], [10.4, 1.4, 2.4], '#ece8df'), K([-5.6, 4.5, -1], [1, 5, 2], '#ece8df'), K([4.6, 4.5, -1], [1, 5, 2], '#ece8df'),
      K([-6.6, 1.6, -2.3], [2, 4.8, 4.6], '#f6f3ec'), K([4.6, 1.6, -2.3], [2, 4.8, 4.6], '#f6f3ec'), K([-4.9, 1.9, -2], [0.5, 4.2, 4], '#3a3842'), K([4.4, 1.9, -2], [0.5, 4.2, 4], '#3a3842'),
      K([-7.1, 2.6, -1.3], [0.6, 2.8, 2.6], '#ff8a2b', { e: 1, g: 0 }), K([6.5, 2.6, -1.3], [0.6, 2.8, 2.6], '#ff8a2b', { e: 1, g: 0 }),
      K([-6, 1.2, 1.8], [0.8, 0.8, 4], '#3a3842'), K([-5.8, 0.9, 5.2], [2.8, 1.3, 1.1], '#ff8a2b')]) },
    bere: { ad: 'Örgü bere', tur: 'sapka', yer: 'bas', boy: 13, kur: () => { const r = ['.k.k.k.k.', '.k.k.k.k.']; const y = { on: r, arka: r, sag: r, sol: r, g: 0.05 };
      return kemik('bere', [0, 5.6, 0], [K([-5, 0, -5], [10, 2.1, 10], '#f3ede0', y), K([-4.7, 2, -4.7], [9.4, 2.3, 9.4], '#b8362f', y), K([-3.8, 4.2, -3.8], [7.6, 1.2, 7.6], '#a82f2a', y), K([-1.5, 5.2, -1.5], [3, 2.6, 3], '#f8f4ea', { g: 0.1 })]); }, pal: { k: '#00000022' } },
    kanat: { ad: 'Ejder kanadı', tur: 'sirt', yer: 'sirt', boy: 22, pal: { r: '#8f2a14', o: '#c8431b', k: '#2c2a33' }, kur: () => {
      const z = ['rrrrrrrrrrrr', 'r...r...r..r', 'r...r...r..r', 'r...r...r..r', 'r...r...r._r', 'r..._r.._r_r', 'r._._r.__r__', 'r____r______'];
      const kan = (t) => { const s = t === 'S', m = s ? ayna(z) : z; return kemik('tk' + t, [s ? -1.4 : 1.4, -2, -0.6], [K(s ? [-13, 0, -0.7] : [0, 0, -0.7], [13, 1.4, 1.4], '#3a3842'), K(s ? [-13.6, 0.8, -0.8] : [12, 0.8, -0.8], [1.6, 2.6, 1.6], '#e9d9b8'), K(s ? [-13, -10, -0.2] : [0, -10, -0.2], [13, 10.4, 0.5], '#d9531f', { on: m, arka: ayna(m), ...INCE })]); };
      return kemik('kk', [0, 0, 0], [], [kan('S'), kan('D')]); },
      can(t, b) { const c = sin(t * 2) * 9; b.tkS.r = [0, 26 + c, -16]; b.tkD.r = [0, -26 - c, 16]; } },
    canta: { ad: 'Gezgin çantası', tur: 'sirt', yer: 'sirt', boy: 15, pal: { k: '#4e3220' }, kur: () => kemik('canta', [0, 0, 0], [
      K([-3.6, -10.5, -4.4], [7.2, 9, 4.2], '#7d5233'), K([-3.8, -4.4, -4.7], [7.6, 3.2, 4.6], '#94633e'), K([-0.7, -5.4, -5.1], [1.4, 2, 0.6], '#f2c14a'),
      K([-2.4, -9.8, -5.4], [4.8, 3.8, 1.2], '#8a5a38'), K([-4.8, -9.6, -3.6], [1.4, 4, 2.8], '#6b452b'), K([3.4, -9.6, -3.6], [1.4, 4, 2.8], '#6b452b'),
      K([-5, -1.3, -4], [10, 2.8, 2.9], '#3f7d58', { g: 0.1 }), K([-3.2, -1.5, -4.2], [0.9, 3.2, 3.3], '#4e3220'), K([2.3, -1.5, -4.2], [0.9, 3.2, 3.3], '#4e3220')]) },
    gece: { ad: 'Gece pelerini', tur: 'pelerin', yer: 'sirt', boy: 20, pal: { y: '#f6e7a8', w: '#dfe7ff', m: '#24356e', k: '#2e4487' }, kur: () => pelerin('#16224d', ['..........', '.w......w.', '....yyy...', '...yy.....', '..yy....w.', '..yy......', '..yy......', '...yy.....', '.w..yyy...', '..........', '......w...', '..........', 'm...mm...m', 'mm.mmmm.mm', 'kmmkmmkmmk', 'kkkkkkkkkk']), can: salla },
    kor: { ad: 'Kor pelerini', tur: 'pelerin', yer: 'sirt', boy: 20, pal: { r: '#8f2a14', o: '#e0601f', y: '#ffb347', k: '#2a2024' }, kur: () => pelerin('#231c20', ['..........', '..........', '.k......k.', '..........', '....kk....', '..........', '.....r....', '..r.......', '.......r..', '.r..r.....', '.r..rr..r.', 'rr.rrr.rr.', 'rorrorrror', 'ooroorooro', 'oyooyoooyo', 'yyoyyyoyyy']), can: salla }
  };
  function pelerin(c, m) { return kemik('pel', [0, 0, 0], [K([-5, -16, -1], [10, 16, 1], c, { arka: m, on: ayna(m), g: 0.04 })]); }
  function salla(t, b) { b.pel.r = [9 + sin(t * 1.7) * 3, 0, 0]; }


  /* ---------- Büyük koleksiyon ---------- */
  const aynala = (l) => l.map((b) => ({ ...b, a: [-b.a[0] - b.s[0], b.a[1], b.a[2]], on: b.on && ayna(b.on), arka: b.arka && ayna(b.arka), sag: b.sol && ayna(b.sol), sol: b.sag && ayna(b.sag) }));
  const cift = (...l) => [...l, ...aynala(l)];
  const dort = (m, o) => ({ on: m, arka: m, sag: m, sol: m, ...o });
  const desen = (w, h, t) => { for (let i = 0; ; i++) { const m = desen1(w, h, t + i * 1.7), n = m.join('').replace(/\./g, '').length / (w * h); if ((n > 0.3 && n < 0.65) || i > 30) return m; } };
  const desen1 = (w, h, t) => Array.from({ length: h }, (_, y) => Array.from({ length: w }, (_, x) => { const v = sin(x * 0.95 + t) + sin(y * 1.25 + t * 2.1) + sin((x + y) * 0.75 + t * 3.3) + sin((x - y) * 0.6 + t); return v > 0.85 ? 'a' : v < -1 ? 'b' : v > 0.15 && v < 0.6 ? 'c' : '.'; }).join(''));
  const KAMU = { a: '#3c4a2c', b: '#8a7d55', c: '#2b3022' }, HAKI = '#5d6b41';
  const kamu = (w, h, d, t) => ({ on: desen(w, h, t), arka: desen(w, h, t + 2), sag: desen(d, h, t + 4), sol: desen(d, h, t + 6), ust: desen(w, d, t + 8), g: 0.04 });
  const KOYU = '#23262b', CELIK = '#aeb7c2', CELIK2 = '#7c8794', ALTIN = '#e8b13a', isik = { e: 1, g: 0 };
  const bas = (n, kutular, k) => kemik(n, [0, 0, 0], kutular, k);
  const sapka = (ad, kur, ek) => ({ ad, tur: 'sapka', yer: 'bas', kur, ...ek });
  const maske = (ad, kur, ek) => ({ ad, tur: 'maske', yer: 'bas', kur, ...ek });
  const sirt = (ad, kur, ek) => ({ ad, tur: 'sirt', yer: 'sirt', kur, ...ek });
  const zirh = (ad, kur, ek) => ({ ad, tur: 'zirh', yer: 'beden', kur, ...ek });
  // Zırh parçaları gövdeye, kollara, bacaklara ayrı ayrı bağlanır; sol için yazılır, sağı aynalanır
  const giysi = (g, kol, bac) => kemik('zirh', [0, 0, 0], [], [kemik('zgovde', [0, 24, 0], g), kemik('zkolS', [-5, 22, 0], kol), kemik('zkolD', [5, 22, 0], aynala(kol)), kemik('zbacS', [-2, 12, 0], bac), kemik('zbacD', [2, 12, 0], aynala(bac))]);
  const gov = (y, h, c, o, e = 0.45) => K([-4 - e, y, -2 - e], [8 + 2 * e, h, 4 + 2 * e], c, o);
  const kol = (y, h, c, o, e = 0.4) => K([-3 - e, y, -2 - e], [4 + 2 * e, h, 4 + 2 * e], c, o);
  const bac = (y, h, c, o, e = 0.36) => K([-2 - e, y, -2 - e], [4 + 2 * e, h, 4 + 2 * e], c, o);

  Object.assign(TAKI, {
    /* Şapkalar */
    kovboy: sapka('Kovboy şapkası', () => bas('kov', [
      K([-6.2, 6.3, -6.6], [12.4, 0.8, 13.2], '#8a5a34'), ...cift(K([-7.6, 6.8, -5.8], [1.6, 0.8, 11.6], '#94623a'), K([-8.4, 7.5, -4.8], [1.1, 1, 9.6], '#a06c42')),
      K([-4.8, 7, -4.8], [9.6, 1.4, 9.6], '#33221a'), K([-4.65, 8.3, -4.65], [9.3, 2.2, 9.3], '#94623a'), ...cift(K([-4.2, 10.4, -4.3], [3.3, 1.4, 8.4], '#9c6940')), K([-1, 10.3, -4], [2, 0.5, 7.4], '#7c5030'),
      K([-0.5, 7, 4.7], [1, 1.5, 0.5], ALTIN, isik), K([-1, 7.4, 4.7], [2, 0.6, 0.6], '#ffd768', isik)])),
    migfer: sapka('Asker miğferi', () => bas('mig', [
      K([-5, 5.4, -5], [10, 3.2, 10], HAKI, kamu(10, 4, 10, 1)), K([-4.4, 8.5, -4.4], [8.8, 1.3, 8.8], HAKI, kamu(9, 2, 9, 3)), K([-4.9, 1.8, -5], [9.8, 3.7, 1.4], HAKI, kamu(10, 4, 2, 5)), K([-4.8, 5, 4.6], [9.6, 0.8, 1], '#4b5735'),
      ...cift(K([-5.1, 2.4, -3.8], [1, 3.2, 5.2], HAKI, kamu(1, 3, 5, 7)), K([-5.6, 5.8, -3], [0.7, 1, 6], KOYU), K([-5.9, 1.6, -1.6], [1.3, 3.2, 3.4], KOYU), K([-4.8, -0.5, 1.2], [0.5, 3, 0.8], '#2f3226')),
      K([-4.6, -0.8, 1.2], [9.2, 0.5, 0.8], '#2f3226'), K([-1.4, 6.6, 4.9], [2.8, 2, 0.7], KOYU), K([-0.7, 7, 5.5], [1.4, 1.1, 0.5], '#4a4f57')]), { pal: KAMU }),
    komando: sapka('Komando beresi', () => bas('kom', [
      K([-4.7, 5.8, -4.7], [9.4, 1.2, 9.4], '#1c2a22'), K([-5, 6.9, -5], [10.6, 1.8, 10], '#1f5a3c'), K([-3.4, 8.6, -4.2], [8.6, 0.9, 8.4], '#226442'), K([4.6, 5.4, -3.6], [1.6, 2.6, 7.2], '#1d5438'),
      K([-3.2, 6.7, 4.9], [2.2, 2.2, 0.4], ALTIN), K([-2.5, 7.3, 5.1], [0.8, 1, 0.4], '#c63333', isik)])),
    viking: sapka('Viking miğferi', () => bas('vik', [
      K([-4.9, 5.2, -4.9], [9.8, 1.6, 9.8], '#8a6a3a', dort(['.k..k..k..'])), K([-4.7, 6.7, -4.7], [9.4, 2.4, 9.4], CELIK), K([-3.8, 9, -3.8], [7.6, 1.2, 7.6], '#bcc5cf'), K([-0.7, 6.6, -4.95], [1.4, 3.7, 9.9], '#8a6a3a'), K([-0.7, 2.6, 4.6], [1.4, 3, 1.4], CELIK2)],
      [0, 1].map((i) => { const s = i ? 1 : -1; return kemik('boy' + i, [s * 4.6, 7.2, 0], [K([s < 0 ? -2.6 : 0, -1.1, -1.2], [2.6, 2.4, 2.4], '#d9c49a')], [kemik('b2' + i, [s * 2.4, 0.2, 0], [K([s < 0 ? -2.2 : 0, -0.9, -0.95], [2.2, 1.9, 1.9], '#ead9b4')], [kemik('b3' + i, [s * 1.9, 0.2, 0], [K([s < 0 ? -2.6 : 0, -0.6, -0.6], [2.6, 1.3, 1.3], '#fbf3dc')], [], [0, 0, s * 34])], [0, 0, s * 34])], [0, 0, s * 8]); })), { pal: { k: '#e0b45a' } }),
    sovalye: sapka('Şövalye miğferi', () => bas('sov', [
      K([-4.8, -0.4, -4.8], [9.6, 9.05, 9.6], CELIK, { on: ['..........', '....kk....', '....kk....', '.ssssssss.', '....kk....', '.s..kk..s.', '....kk....', '.s..kk..s.', '....kk....'], sag: ['..........', '..........', '..........', '.......sss', '.k........', '..........', '..........', '..........', 'kkkkkkkkkk'], sol: ['..........', '..........', '..........', 'sss.......', '........k.', '..........', '..........', '..........', 'kkkkkkkkkk'] }),
      K([-4, 8.5, -4], [8, 0.9, 8], '#c3ccd6'), K([-0.5, 8.4, -4.6], [1, 1.8, 9.4], ALTIN), K([-0.6, -0.2, 4.6], [1.2, 8.4, 0.6], ALTIN), K([-5, -0.6, -5], [10, 1, 10], CELIK2)],
      [kemik('tuy', [0, 9.8, -2], [K([-0.8, 0, -1.6], [1.6, 3, 4], '#c22f2f', { g: 0.12 }), K([-0.7, -0.6, -4.6], [1.4, 3, 3.2], '#a82626', { g: 0.12 }), K([-0.6, -3.6, -5.6], [1.2, 4, 2], '#8e1f1f', { g: 0.12 })])]), { tam: 1, pal: { s: '#12151a', k: '#8792a0' }, can(t, b) { b.tuy.r = [sin(t * 1.8) * 3, 0, 0]; } }),
    buyucu: sapka('Büyücü şapkası', () => bas('buy', [
      K([-7, 6.2, -7], [14, 0.8, 14], '#3b2a78', { ust: undefined }), K([-4.8, 6.9, -4.8], [9.6, 1.75, 9.6], ALTIN), K([-4.5, 8.3, -4.5], [9, 2.4, 9], '#46338c', dort(['.y.......', '......y..', '..y......'])), K([-1.1, 6.8, 4.6], [2.2, 1.8, 0.6], '#ffe08a')],
      [kemik('u1', [0, 10.4, 0], [K([-3.4, 0, -3.4], [6.8, 2.6, 6.8], '#46338c', dort(['....y..', '.y.....']))], [kemik('u2', [0, 2.4, 0], [K([-2.3, 0, -2.3], [4.6, 2.6, 4.6], '#503b9c', dort(['.....', '..y..']))], [kemik('u3', [0, 2.4, 0], [K([-1.3, 0, -1.3], [2.6, 2.8, 2.6], '#5c46ad'), K([-0.9, 2.5, -0.9], [1.8, 1.8, 1.8], '#ffe08a', isik)], [], [-24, 0, 16])], [-16, 0, 10])], [-6, 0, 4])]), { pal: { y: '#ffe08a' }, can(t, b) { b.u3.r = [-24 + sin(t * 1.6) * 5, 0, 16]; } }),
    korsan: sapka('Korsan şapkası', () => bas('kor', [
      K([-6, 6.2, -4.9], [12, 1.2, 10], '#1d1b22'), K([-4.6, 7.2, -4.4], [9.2, 2.8, 8.8], '#25222b'), K([-6.8, 6.4, 4.4], [13.6, 3, 1], '#25222b'), K([-4.8, 9.2, 4.3], [9.6, 1.6, 1], '#25222b'), K([-2.6, 10.7, 4.2], [5.2, 1, 1], '#25222b'),
      K([-6.8, 6.4, -5.4], [13.6, 2.6, 1], '#1d1b22'), K([-4.6, 8.9, -5.3], [9.2, 1.4, 1], '#1d1b22'), ...cift(K([-7, 9.3, 4.5], [2.3, 0.5, 1], ALTIN), K([-4.9, 10.7, 4.4], [2.4, 0.5, 1], ALTIN)), K([-2.7, 11.6, 4.3], [5.4, 0.5, 1], ALTIN),
      K([-2.5, 6.7, 5.3], [5, 4.2, 0.4], '#25222b', { on: ['.ooo.', 'o.o.o', 'ooooo', '.ooo.'], g: 0 })]), { pal: { o: '#f4efe2' } }),
    samuray: sapka('Samuray miğferi', () => bas('sam', [
      K([-4.8, 5.6, -4.8], [9.6, 3.05, 9.6], '#25262d', dort(['.k..k..k..'])), K([-4, 8.3, -4], [8, 1.5, 8], '#2c2d35'), K([-0.9, 9.7, -0.9], [1.8, 0.8, 1.8], ALTIN), K([-4.9, 5, 4.4], [9.8, 1, 1.4], '#b02a2a'),
      ...cift(K([-5.8, 3.6, -4.8], [1.2, 2.2, 8], '#b02a2a'), K([-6.5, 2, -4.8], [1.2, 2, 7.2], '#8e2020'), K([-5.6, 5, 2.6], [0.7, 3, 2], ALTIN)), K([-5.6, 3.4, -5.8], [11.2, 2.4, 1.2], '#b02a2a'), K([-6, 1.4, -6.5], [12, 2.2, 1.2], '#8e2020'), K([-1.1, 6.4, 4.8], [2.2, 2.2, 0.7], ALTIN)],
      [-1, 1].map((s) => kemik('hil' + s, [s * 0.8, 8, 5], [K([s < 0 ? -2.6 : 0, 0, -0.3], [2.6, 1.3, 0.6], '#ffd768')], [kemik('h2' + s, [s * 2.2, 0.4, 0], [K([-0.6, 0, -0.3], [1.2, 4.2, 0.6], '#ffd768')], [], [0, 0, s * -8])], [0, 0, s * 24]))), { pal: { k: '#4a4c58' } }),
    silindir: sapka('Silindir şapka', () => bas('sil', [K([-6.2, 6.4, -6.2], [12.4, 0.8, 12.4], '#1e1f26'), K([-4.6, 7.1, -4.6], [9.2, 1.7, 9.2], '#a42c3a'), K([-4.5, 8.7, -4.5], [9, 5, 9], '#24252d'), K([-4.8, 13.3, -4.8], [9.6, 0.8, 9.6], '#2c2d36'), K([2.2, 7, 4.5], [1.6, 1.8, 0.5], ALTIN)])),
    fes: sapka('Fes', () => bas('fes', [K([-4.6, 6.6, -4.6], [9.2, 2.2, 9.2], '#a91f2b'), K([-4.2, 8.7, -4.2], [8.4, 3, 8.4], '#b52531'), K([-0.5, 11.6, -0.5], [1, 0.6, 1], '#17181d')], [kemik('pus', [0, 11.9, 0], [K([-0.3, -0.1, -0.3], [4.9, 0.4, 0.6], '#17181d')], [kemik('puskul', [4.5, 0, 0], [K([-0.3, -3, -0.3], [0.6, 3, 0.6], '#17181d'), K([-0.6, -5.2, -0.6], [1.2, 2.4, 1.2], '#24262e')])], [0, 28, 0])]), { can(t, b) { b.puskul.r = [sin(t * 1.9) * 9, 0, 4 + sin(t * 1.4) * 6]; } }),
    kep: sapka('KCZ kepi', () => bas('kep', [K([-4.8, 6, -4.8], [9.6, 2.65, 9.6], '#23252e'), K([-4.3, 8.5, -4.3], [8.6, 1.1, 8.6], '#2a2d38'), K([-0.5, 9.4, -0.5], [1, 0.5, 1], '#ff8a2b'), K([-4.2, 5.8, 4.6], [8.4, 0.8, 4.2], '#ff8a2b'), K([-3.6, 5.8, 8.6], [7.2, 0.7, 0.8], '#f07a1c'), K([-1.9, 6.7, 4.75], [3.8, 2.6, 0.4], '#23252e', { on: ['o..o', 'o.o.', 'oo..', 'o.o.', 'o..o'], g: 0 })]), { pal: { o: '#fff4e6' } }),
    boynuz: sapka('Şeytan boynuzu', () => bas('boz', cift(K([-4.2, 7.6, 0.8], [2.6, 1, 2.6], '#3b1014')), [-1, 1].map((s) => kemik('sb' + s, [s * 2.9, 8.2, 2.1], [K([-1.1, 0, -1.1], [2.2, 2.2, 2.2], '#8e1a1f')], [kemik('sc' + s, [0, 2, 0], [K([-0.85, 0, -0.85], [1.7, 2.2, 1.7], '#c02a2a')], [kemik('sd' + s, [0, 2, 0], [K([-0.5, 0, -0.5], [1, 2.2, 1], '#ff6a3c', isik)], [], [0, 0, s * 34])], [0, 0, s * 20])], [8, 0, s * -34])))),
    hale: sapka('Melek halesi', () => bas('hl', [], [kemik('halka', [0, 11.5, 0], [K([-3.2, 0, 3.4], [6.4, 1, 1.2], '#ffe58f', isik), K([-3.2, 0, -4.6], [6.4, 1, 1.2], '#ffe58f', isik), ...cift(K([-4.6, 0, -3.2], [1.2, 1, 6.4], '#ffe58f', isik), K([-4.1, 0, 2.6], [1.2, 1, 1.4], '#ffd25e', isik), K([-4.1, 0, -4], [1.2, 1, 1.4], '#ffd25e', isik))])]), { can(t, b) { b.halka.p[1] = 11.5 + sin(t * 1.6) * 0.5; b.halka.r = [6, t * 20, 0]; } }),
    astronot: sapka('Astronot kaskı', () => bas('ast', [
      K([-5.4, -0.6, -5.4], [10.8, 9.6, 10.8], '#eef1f5'), K([-4.4, 8.9, -4.4], [8.8, 0.9, 8.8], '#f8fafc'), K([-4.5, 0.8, 5.1], [9, 7, 0.8], '#c8d0da'), K([-4, 1.3, 5.6], [8, 6, 0.6], '#1c2c54', { on: ['mmm.....', 'mwm.....', 'mm......', 'm.....o.', '.....oo.', '....ooo.'], e: 1, g: 0 }),
      ...cift(K([-6.4, 2.4, -1.8], [1.2, 3.6, 3.6], '#9aa5b3'), K([-6.8, 3.4, -0.8], [0.6, 1.6, 1.6], '#ff8a2b', isik)), K([-5.8, -1, -5.8], [11.6, 1, 11.6], '#9aa5b3'), K([-5, 6.8, -0.4], [0.1, 0.1, 0.1], '#ffffff'), K([4.6, 8.6, -2], [0.6, 4, 0.6], '#9aa5b3'), K([4.3, 12.4, -2.3], [1.2, 1.2, 1.2], '#ff4c3c', isik)]), { tam: 1, pal: { m: '#4d74c8', w: '#dcebff', o: '#ff9a4a' } }),

    /* Maskeler ve gözlükler */
    gaz: maske('Gaz maskesi', () => bas('gz', [
      K([-4.6, 0, 4.3], [9.2, 6.4, 0.9], '#33383a'), K([-3.2, -0.6, 5], [6.4, 3.4, 1.4], '#2a2e30'), ...cift(K([-4, 3, 5], [3.2, 2.8, 0.7], '#1b1e20'), K([-3.6, 3.3, 5.5], [2.4, 2.2, 0.4], '#e0a63a', { on: ['yy.', 'y..', '...'], ...isik }), K([-4.4, -1.3, 5.2], [2.6, 2.8, 2.6], '#5f6d46', { on: ['.k.', 'kkk', '.k.'] }), K([-4.9, 3.6, -4.6], [0.5, 1.2, 9.4], '#1b1e20')),
      K([-1.1, 0.1, 6.2], [2.2, 2, 1], '#4b5154'), K([-4.8, 3.6, -4.9], [9.6, 1.2, 0.5], '#1b1e20')]), { pal: { y: '#ffe19a', k: '#2f3722' } }),
    karmaske: maske('Kar maskesi', () => bas('km', [K([-4.65, -0.2, -4.65], [9.3, 8.9, 9.3], '#202329', { on: ['.........', '.k..k..k.', '.........', '.........', '__.___.__', '.........', '..k...k..', '..._____.'.replace('_____.', '___...'), '.........'], g: 0.1 })]), { pal: { k: '#2c3038' } }),
    ninjam: maske('Ninja maskesi', () => bas('nm', [K([-4.65, -0.1, -4.65], [9.3, 3, 9.3], '#7f1d24', { g: 0.1 }), K([-4.7, 5.5, -4.7], [9.4, 1.5, 9.4], '#1f2128'), K([-2.4, 5.4, 4.6], [4.8, 1.7, 0.5], CELIK, { on: ['k.....k', '..k.k..', 'k.....k'], g: 0 })], [kemik('bag', [0, 6.2, -4.7], [K([-1.1, -0.9, -0.7], [2.2, 1.8, 0.8], '#1f2128')], [kemik('b1', [-0.6, 0, -0.3], [K([-0.8, -6.4, -0.2], [1.5, 6.4, 0.4], '#1f2128')]), kemik('b2', [0.8, 0, -0.3], [K([-0.8, -5.2, -0.2], [1.5, 5.2, 0.4], '#2a2d36')])])]), { pal: { k: '#5b6571' }, can(t, b) { b.b1.r = [24 + sin(t * 2.2) * 8, 0, -8]; b.b2.r = [32 + sin(t * 2.2 + 1) * 8, 0, 10]; } }),
    kurukafa: maske('Kurukafa maskesi', () => bas('kk', [K([-4.6, 1.4, 4.2], [9.2, 7, 1.1], '#ece4d2', { on: ['.........', '.........', '.kkk.kkk.', '.krk.krk.', '.kkk.kkk.', '....k....', '...kkk...'] }), K([-3.4, -0.7, 4.3], [6.8, 2.4, 1.1], '#dcd2bb', { on: ['k.k.k.k', '.......', 'k.k.k.k'] }), ...cift(K([-4.9, 2.6, 2.4], [0.7, 4.6, 2.4], '#d5cab2'), K([-4.8, 4, -4.7], [0.4, 0.9, 7.4], '#2a2320')), K([-4.8, 4, -4.9], [9.6, 0.9, 0.4], '#2a2320')]), { pal: { k: '#1a1614', r: '#ff4a32' } }),
    tilki: maske('Tilki maskesi', () => bas('tl', [K([-4.6, 1, 4.3], [9.2, 6.8, 0.9], '#f7f2e8', { on: ['r..rrr..r', '.r..r..r.', '.kk...kk.', 'r.kk.kk.r', 'rr.....rr', '.r.....r.', '.........'] }), K([-1.9, 0.6, 5], [3.8, 2.6, 1.6], '#fffaf0'), K([-0.8, 2.3, 6.4], [1.6, 1, 0.6], '#1d1a1c'), K([-2.6, -0.2, 4.4], [5.2, 1.3, 0.9], '#f7f2e8'), ...cift(K([-4.8, 7.6, 3.8], [3, 1.5, 1.2], '#f7f2e8'), K([-4.5, 9, 3.8], [2, 1.5, 1.1], '#f7f2e8'), K([-4.3, 10.4, 3.8], [1, 1.1, 1], '#c8322c'), K([-4, 8, 4.8], [1.4, 1.6, 0.4], '#c8322c'), K([-4.9, 4, -4.7], [0.4, 0.8, 9.2], '#c8322c'))]), { pal: { r: '#c8322c', k: '#1d1a1c' } }),
    oni: maske('Oni maskesi', () => bas('on', [K([-4.7, 0.8, 4.2], [9.4, 7, 1.1], '#b3222a', { on: ['.k.....k.', '..kk.kk..', '.yyk.kyy.', '.kkk.kkk.', '....d....', '.d.ddd.d.', '.kkkkkkk.'] }), K([-3.9, -0.8, 4.3], [7.8, 1.8, 1.3], '#8f1920'), ...cift(K([-3, 0.4, 5.3], [1, 2.2, 0.8], '#fff3d6'), K([-3.6, 6, 5], [2.4, 0.9, 0.7], '#1d1416'), K([-4.9, 6.9, 4.2], [1.4, 1.5, 1.5], '#ead9b4'), K([-5.2, 8.3, 4.3], [1, 1.6, 1.1], '#fbf3dc'), K([-4.9, 3.6, -4.7], [0.4, 0.9, 9.2], '#1d1416')), K([-1, 2.6, 5.1], [2, 1.5, 0.9], '#c72c34')]), { pal: { k: '#1d1416', y: '#ffd24a', d: '#7d151b' } }),
    hokey: maske('Kaleci maskesi', () => bas('hk', [K([-4.5, 0, 4.3], [9, 8, 0.9], '#eef0ee', { on: ['....r....', '...rrr...', '.kkk.kkk.', '.kkk.kkk.', '.........', '.k.k.k.k.', '..k.k.k..', '...k.k...'] }), K([-3.5, -0.7, 4.3], [7, 0.9, 0.8], '#e0e3e0'), ...cift(K([-4.8, 1, 3], [0.6, 6, 1.8], '#d5d9d5'), K([-4.8, 5.6, -4.7], [0.4, 0.9, 8], '#2b2e33'), K([-4.8, 2, -4.7], [0.4, 0.9, 8], '#2b2e33'))]), { pal: { r: '#2f6fd0', k: '#24272c' } }),
    gecegorus: maske('Gece görüşü', () => bas('gg', [K([-4.8, 4.4, -4.8], [9.6, 1.4, 9.6], '#2b3026'), K([-3.8, 2.6, 4.5], [7.6, 2.9, 1.6], '#30352c'), K([-0.7, 5.4, 4.6], [1.4, 3, 1], KOYU), ...cift(K([-3.5, 2.5, 6], [2.9, 2.9, 2.6], '#3a4035'), K([-3.2, 2.8, 8.4], [2.3, 2.3, 0.5], '#54ff8a', { on: ['ww.', 'w..', '...'], ...isik }), K([-5.2, 4.2, 0], [0.6, 1.8, 2.4], KOYU))]), { pal: { w: '#d6ffe2' } }),
    pilot: maske('Pilot gözlüğü', () => bas('pg', [K([-4.75, 5.4, -4.75], [9.5, 1.5, 9.5], '#5a3a26'), K([-1, 5.7, 4.7], [2, 1, 0.8], '#b98433'), ...cift(K([-4.5, 4.7, 4.5], [3.8, 3, 1], '#c8913a'), K([-4, 5.1, 5.1], [2.8, 2.2, 0.7], '#6fc6d8', { on: ['ww.', 'w..', '..d'], ...isik }))]), { pal: { w: '#e2fbff', d: '#3f93a8' } }),
    gunes: maske('Güneş gözlüğü', () => bas('gn', [K([-4.6, 4.5, 4.5], [9.2, 0.7, 0.7], '#15161a'), ...cift(K([-4.3, 2.6, 4.5], [3.7, 2.1, 0.8], '#1b1d24', { on: ['.m..', '....'], g: 0 }), K([-4.9, 4.3, -2.4], [0.4, 0.8, 7.2], '#15161a'))]), { pal: { m: '#5b6a8e' } }),
    vizor: maske('Siber vizör', () => bas('vz', [K([-4.8, 2.7, 4.4], [9.6, 2.9, 1], '#171a26'), K([-4.5, 3.2, 5.1], [9, 1.9, 0.6], '#13b8d6', isik), ...cift(K([-5.4, 2.4, -1], [0.9, 3.5, 5.8], '#232839'), K([-5.7, 3.4, 0.2], [0.4, 1.2, 3], '#ff3fa4', isik)), K([-4.8, 3.4, -4.9], [9.6, 1.2, 0.6], '#232839')], [kemik('tarama', [0, 0, 0], [K([-1, 3.2, 5.5], [2, 1.9, 0.4], '#d8fbff', isik)])]), { can(t, b) { b.tarama.p[0] = sin(t * 2.2) * 3.4; } }),

    /* Zırhlar ve kıyafetler */
    asker: zirh('Askeri zırh', () => giysi([
      gov(-12.1, 12.2, HAKI, kamu(9, 12, 5, 1)), K([-3.9, -8.6, 2.2], [7.8, 7.8, 1.3], '#4a5336', { on: ['........', '.kkkkkk.', '........', 'kkkkkkkk', '........', 'kkkkkkkk', '........', '........'] }), K([-3.9, -9.4, -3.6], [7.8, 8.8, 1.3], '#4a5336'),
      ...[-3.7, -1.1, 1.5].map((x) => K([x, -8.4, 3.3], [2.2, 3.2, 1], '#59633f', { on: ['kkk', '...', '...', '...'] })), ...cift(K([-3.6, -0.9, -2.9], [1.9, 1.3, 5.8], '#3d452d'), K([-4.9, -8, -2], [0.8, 3, 4], '#4a5336')),
      K([1.4, -4, 3.4], [1.5, 3.2, 1], KOYU), K([1.6, -1, 3.6], [0.5, 2.6, 0.5], KOYU), K([-3.6, -3.2, 3.4], [3.5, 2.3, 0.3], '#d32f2f', { on: ['.......', '.ww....', '.w..w..', '.ww....', '.......'], g: 0 }), gov(-12, 1.5, '#2c2f27', {}, 0.75), K([-1, -12, 2.6], [2, 1.5, 0.6], '#7d8578')],
    [kol(-8.4, 10.8, HAKI, kamu(5, 9, 5, 3)), K([-4, -0.6, -2.7], [1.6, 3.2, 5.4], '#4a5336'), K([-3.8, -5.4, -2.7], [5.2, 1.7, 5.4], '#33382c'), kol(-10.2, 2.4, '#2a2c28', {}, 0.45)],
    [bac(-9, 9.1, HAKI, kamu(5, 9, 5, 5)), K([-2.5, -6.6, 1.9], [4.6, 2.8, 1.1], '#33382c'), K([-3.2, -4.4, -1.6], [1.1, 3.6, 3.4], '#4a5336'), bac(-12.1, 3.3, '#26241f', {}, 0.5), K([-2.5, -12.1, 1.8], [5, 1.8, 1.3], '#26241f')]), { pal: { ...KAMU, k: '#353c26', w: '#ffffff' } }),
    plaka: zirh('Şövalye zırhı', () => giysi([
      gov(-12.1, 12.2, '#69737f', dort(['k.k.k.k.k', '.k.k.k.k.'])), K([-4.7, -7, -2.9], [9.4, 7.2, 5.8], CELIK), K([-3.4, -6, 2.6], [6.8, 5, 0.9], '#c3ccd6'), K([-0.5, -7, 3.2], [1, 6.6, 0.6], ALTIN), K([-2.4, -3.8, 3.2], [4.8, 1, 0.6], ALTIN), K([-4.9, -0.8, -3.1], [9.8, 1.1, 6.2], ALTIN),
      K([-4.6, -9.4, -2.8], [9.2, 2.5, 5.6], CELIK2), gov(-11.2, 1.8, '#5a3a24', {}, 0.8), K([-1.1, -11.4, 2.7], [2.2, 2.2, 0.7], ALTIN)],
    [kol(-10.2, 10.6, '#69737f', dort(['k.k.k', '.k.k.'])), K([-4.4, -0.6, -3], [5.9, 3.4, 6], CELIK), K([-4.7, 1.4, -2.6], [5.4, 1.7, 5.2], '#c3ccd6'), K([-4.5, -0.9, -3.1], [6, 0.6, 6.2], ALTIN), kol(-9, 4.6, CELIK, {}, 0.7), kol(-4.6, 0.6, ALTIN, {}, 0.8), kol(-10.3, 1.7, CELIK2, {}, 0.6)],
    [bac(-12, 12, '#69737f', dort(['k.k.k', '.k.k.'])), K([-2.8, -4.4, -2.6], [4.9, 4.6, 5.2], CELIK), K([-2.6, -7, 1.6], [4.8, 2.6, 1.6], '#c3ccd6'), K([-1, -6.4, 2.8], [1.6, 1.4, 0.7], ALTIN), bac(-12.1, 5, CELIK, {}, 0.62), K([-2.5, -12.1, 1.9], [5, 1.9, 1.7], CELIK2)]), { pal: { k: '#4d5661' } }),
    samurayz: zirh('Samuray zırhı', () => giysi([
      gov(-12.1, 12.2, '#24252c'), K([-4.6, -8.6, -2.8], [9.2, 8.2, 5.6], '#a32828', dort(['.........', 'kkkkkkkkk', 'y.y.y.y.y', '.........', 'kkkkkkkkk', 'y.y.y.y.y', '.........', 'kkkkkkkkk'])), K([-3.4, -3.8, 2.7], [6.8, 3.4, 0.6], '#24252c'), K([-1.1, -3.3, 3.1], [2.2, 2.2, 0.5], ALTIN),
      gov(-9.8, 1.7, '#e9dfc9', {}, 0.9), K([-1.6, -10.2, 3], [3.2, 2.2, 0.9], '#e9dfc9'), ...cift(K([-4.8, -15, 1.9], [3, 5.2, 1], '#a32828', { on: ['...', 'kkk', 'yyy', '...', 'kkk'] }), K([-4.8, -15, -2.9], [3, 5.2, 1], '#8e2020'))],
    [kol(-10, 12, '#2b2c35'), K([-5, -3.6, -2.8], [1.4, 6, 5.6], '#a32828', { sag: ['......', 'kkkkkk', 'y.y.y.', '......', 'kkkkkk', 'y.y.y.'], on: ['..', 'kk', 'yy', '..', 'kk', 'yy'] }), K([-4.8, 2, -2.9], [6, 0.9, 5.8], ALTIN), kol(-9, 4, '#a32828', dort(['.....', 'kkkkk', 'y.y.y', '.....']), 0.6)],
    [bac(-12, 12, '#2b2c35'), bac(-11.4, 5, '#a32828', { on: ['.k.k.', '.k.k.', '.k.k.', '.k.k.', '.k.k.'] }, 0.6), bac(-6.6, 0.7, ALTIN, {}, 0.7), K([-2.5, -12.1, 1.8], [5, 1.4, 1.2], '#d9cba8')]), { pal: { k: '#6c1717', y: '#e8b13a' } }),
    ejder: zirh('Ejder zırhı', () => giysi([
      gov(-12.1, 12.2, '#2b2832', dort(['k..k..k..', '.kk.kk.kk', '..k..k..k', 'kk.kk.kk.'])), K([-4.1, -8, 2.2], [8.2, 7.6, 1.1], '#3d3947'), K([-1.5, -5.4, 3], [3, 3, 0.8], '#ff8a2b', { on: ['o.o', '.w.', 'o.o'], ...isik }), ...cift(K([-3.6, -2.4, 3], [2, 0.8, 0.5], '#ff6a1f', isik), K([-3, -7.2, 3], [1.5, 0.8, 0.5], '#ff6a1f', isik), K([-4.9, -1, -2.8], [2, 1.3, 5.6], '#4a4556')),
      gov(-11.4, 1.6, '#17151b', {}, 0.8), K([-0.9, -11.6, 2.7], [1.8, 2, 0.7], '#e9d9b8')],
    [kol(-10.2, 12.4, '#2b2832', dort(['k..k.', '.kk.k', '..k..', 'kk.kk'])), K([-4.6, 0.2, -2.9], [5.8, 2.6, 5.8], '#3d3947'), K([-4.4, 2.7, -0.7], [1.5, 2.6, 1.5], '#e9d9b8'), K([-2.4, 2.7, -0.6], [1.2, 1.5, 1.2], '#e9d9b8'), K([-4.7, 0.1, -3], [6, 0.6, 6], '#ff6a1f', isik), kol(-9.4, 4, '#3d3947', {}, 0.65), K([-4.4, -8, -0.5], [0.9, 2.2, 1], '#e9d9b8'), ...[-2.4, -0.4].map((z) => K([-3.4, -11.2, z], [1, 1.3, 0.9], '#e9d9b8'))],
    [bac(-12, 12, '#2b2832', dort(['k..k.', '.kk.k', '..k..', 'kk.kk'])), K([-2.6, -7, 1.7], [4.7, 3, 1.3], '#3d3947'), K([-0.8, -6.2, 2.7], [1.4, 2.4, 1], '#e9d9b8'), bac(-12.1, 4, '#3d3947', {}, 0.6), ...[-2.2, -0.5, 1.2].map((x) => K([x, -12.1, 2.2], [0.9, 1, 1.4], '#e9d9b8'))]), { pal: { k: '#3a3644', o: '#ff6a1f', w: '#fff1c9' } }),
    siber: zirh('Siber zırh', () => giysi([
      gov(-12.1, 12.2, '#171b28'), K([-4.3, -6.6, 2.1], [8.6, 6.2, 1.2], '#262d42', { on: ['........', '.c....c.', '..c..c..', '...cc...', '........', '........'] }), K([-0.9, -4, 3], [1.8, 1.8, 0.6], '#35e6ff', isik), ...cift(K([-4.7, -11, -2.7], [0.7, 10, 0.8], '#ff3fa4', isik), K([-3.4, -10.6, 2.3], [2.2, 3, 0.6], '#262d42')), gov(-11.9, 0.8, '#35e6ff', isik, 0.6), K([-3, -8, -3.6], [6, 6.4, 1.2], '#262d42'), K([-0.4, -8, -3.9], [0.8, 6.4, 0.5], '#35e6ff', isik)],
    [kol(-10.2, 12.4, '#171b28'), K([-4.3, -0.8, -2.8], [5.4, 3.5, 5.6], '#262d42'), K([-4.6, 0.6, -2], [0.5, 0.8, 4], '#35e6ff', isik), kol(-9.4, 4.4, '#262d42', {}, 0.6), kol(-7.4, 0.7, '#ff3fa4', isik, 0.72)],
    [bac(-12, 12, '#171b28'), K([-2.5, -6.8, 1.8], [4.6, 2.8, 0.9], '#262d42'), bac(-12.1, 4.4, '#262d42', {}, 0.55), bac(-9, 0.6, '#35e6ff', isik, 0.66), K([-2.6, -5, -1], [0.4, 5, 1], '#ff3fa4', isik)]), { pal: { c: '#35e6ff' } }),
    uzay: zirh('Uzay giysisi', () => giysi([
      gov(-12.1, 12.2, '#e9edf2', {}, 0.7), K([-2.9, -6.6, 2.5], [5.8, 4, 1.4], '#aeb8c5'), K([-2.3, -5, 3.7], [1.1, 1.1, 0.5], '#ff4c3c', isik), K([-0.6, -5, 3.7], [1.1, 1.1, 0.5], '#4ad06e', isik), K([1.1, -5, 3.7], [1.1, 1.1, 0.5], '#3aa0e8', isik), K([-2.3, -6.2, 3.7], [4.5, 0.6, 0.4], '#343a44'), ...cift(K([-4.1, -2.2, 2.5], [1.2, 1.2, 0.8], '#ff8a2b')), gov(-11.6, 1.4, '#8d98a7', {}, 0.95), K([0.2, -2.6, 2.6], [3.2, 2.1, 0.4], '#d32f2f', { on: ['.......', '.ww....', '.w..w..', '.ww....', '.......'], g: 0 })],
    [kol(-10.2, 12.4, '#e9edf2', {}, 0.65), kol(-4.8, 1, '#ff8a2b', {}, 0.8), kol(-8.6, 0.9, '#8d98a7', {}, 0.85), kol(-10.4, 2, '#5a6472', {}, 0.7)],
    [bac(-12, 12.1, '#e9edf2', {}, 0.5), bac(-5.6, 1, '#ff8a2b', {}, 0.62), bac(-12.1, 2.8, '#8d98a7', {}, 0.7), K([-2.7, -12.1, 1.9], [5.4, 1.9, 1.5], '#8d98a7')]), { pal: { w: '#ffffff' } }),
    kurk: zirh('Viking kürkü', () => giysi([
      gov(-12.1, 12.2, '#6a4a30', { g: 0.1 }), K([-5, -2.6, -3.3], [10, 3.2, 6.6], '#b9a78c', { g: 0.22 }), K([-4.6, -4, -3], [9.2, 1.6, 6], '#a3906f', { g: 0.22 }), K([-0.6, -10.4, 2.2], [1.2, 7, 0.7], '#3f2a1a'), K([-1.2, -3, 3.2], [2.4, 2.2, 0.6], CELIK), gov(-10.8, 1.8, '#33221a', {}, 0.8), K([-1.2, -11, 2.7], [2.4, 2.2, 0.7], ALTIN), K([-4.7, -14.6, -2.7], [9.4, 3, 5.4], '#5a3d27', { g: 0.12 })],
    [K([-4.6, -0.6, -2.9], [5.8, 3.3, 5.8], '#b9a78c', { g: 0.22 }), K([-4.2, -1.8, -2.6], [5.2, 1.4, 5.2], '#a3906f', { g: 0.22 }), kol(-9, 4, '#4e3422', dort(['.k.k.', 'k.k.k'])), kol(-9.2, 0.8, CELIK, {}, 0.55), kol(-5.4, 0.8, CELIK, {}, 0.55)],
    [bac(-8, 8, '#4a4238'), bac(-12.1, 5, '#b9a78c', { g: 0.2 }, 0.55), bac(-10.4, 0.8, '#33221a', {}, 0.65), K([-2.4, -12.1, 1.8], [4.8, 1.6, 1.1], '#5a3d27')]), { pal: { k: '#7c5a3c' } }),
    serif: zirh('Şerif kıyafeti', () => giysi([
      gov(-12.1, 12.2, '#d8c7a2'), ...cift(K([-4.7, -10.6, -2.7], [3, 10.9, 5.4], '#6b4329', { on: ['...', '...', '...', '..k', '...', '...', '..k', '...', '...', '...', '..k'] })), K([-4.7, -10.6, -2.8], [9.4, 10.9, 1], '#6b4329'), K([-3.6, -4.4, 2.6], [1, 2.4, 0.6], '#ffd768', isik), K([-4.2, -3.7, 2.6], [2.2, 1, 0.7], ALTIN, isik), gov(-12, 1.6, '#33221a', {}, 0.8), K([-1.2, -12.3, 2.7], [2.4, 2.1, 0.6], ALTIN),
      K([-3.6, -1.6, 1.9], [7.2, 1.8, 1.2], '#b3262e', { on: ['.w.w.w.', 'w.w.w.w'] }), K([-1.8, -3.4, 2.2], [3.6, 2, 0.9], '#b3262e', { on: ['w.w.', '.w..'] })],
    [kol(-8.4, 10.6, '#d8c7a2'), kol(-9, 1.4, '#6b4329', {}, 0.5)],
    [bac(-8, 8.1, '#3d5a80'), K([-3.1, -5.4, -1.6], [1, 5, 3.2], '#4e3220'), K([-3.3, -1.6, -0.8], [1, 2, 1.4], '#d9c49a'), bac(-12.1, 4.6, '#5a3a24', {}, 0.5), K([-2.4, -12.1, 1.8], [4.8, 1.5, 1.3], '#4e3220'), K([-0.8, -11.4, -3.6], [1.2, 1.2, 1.2], ALTIN)]), { pal: { k: '#e8b13a', w: '#ffffff' } }),

    /* Sırt */
    melek: sirt('Melek kanadı', () => { const z = ['.............', '.k..k..k..k..', '.............', '.k..k..k..k._', '...........__', 'k..k..k..k.__', '..........___', '.k..k..k.____', '........_____', 'k..k..._.____'.slice(0, 13), '.k.._._______', '.._._________'];
      const kan = (s) => { const m = s < 0 ? ayna(z) : z; return kemik('mk' + s, [s * 1.2, -2, -0.6], [K(s < 0 ? [-12, -0.4, -0.7] : [0, -0.4, -0.7], [12, 2, 1.3], '#ffffff'), K(s < 0 ? [-13, -11.4, -0.2] : [0, -11.4, -0.2], [13, 11.8, 0.5], '#f4f6fb', { on: m, arka: ayna(m), ...INCE }), K(s < 0 ? [-9, -5.4, -0.8] : [0, -5.4, -0.8], [9, 5.6, 0.5], '#ffffff', { g: 0.04 })]); };
      return kemik('mm', [0, 0, 0], [], [kan(-1), kan(1)]); }, { pal: { k: '#cfd8ea' }, can(t, b) { const c = sin(t * 1.7) * 8; b['mk-1'].r = [0, 24 + c, -20]; b.mk1.r = [0, -24 - c, 20]; } }),
    mekanik: sirt('Mekanik kanat', () => { const tuy = (s, i) => kemik('mt' + s + i, [s * (3 + i * 2.5), 0, 0], [K([-0.9, -11 + i * 1.5, -0.3], [1.8, 11.2 - i * 1.5, 0.6], i % 2 ? '#8e99a7' : '#a9b4c1'), K([-0.4, -11.2 + i * 1.5, -0.5], [0.8, 4.4, 1], '#35e6ff', isik)], [], [0, 0, s * (6 + i * 9)]);
      return kemik('mh', [0, 0, 0], [K([-2.2, -6, -1.8], [4.4, 5.6, 1.8], '#3a4350'), K([-0.9, -4.2, -2.2], [1.8, 1.8, 0.6], '#35e6ff', isik)], [-1, 1].map((s) => kemik('mw' + s, [s * 1.4, -1.8, -1], [K(s < 0 ? [-11.6, -0.7, -0.8] : [0, -0.7, -0.8], [11.6, 1.6, 1.6], '#55606e')], [0, 1, 2, 3].map((i) => tuy(s, i))))); }, { can(t, b) { const c = sin(t * 1.5) * 6; b['mw-1'].r = [0, 20 + c, -22]; b.mw1.r = [0, -20 - c, 22]; } }),
    jet: sirt('Roket çantası', () => kemik('jt', [0, 0, 0], [K([-1.6, -8, -2.6], [3.2, 6.4, 2.4], '#4a5462'), K([-0.8, -4.6, -3], [1.6, 1.6, 0.6], '#35e6ff', isik), ...cift(K([-4.8, -10, -4], [3.4, 8.6, 3.6], '#d8dde4', dort(['....', '....', 'rrrr', '....', '....', '....', '....', '....'])), K([-4.3, -1.5, -3.5], [2.4, 1.6, 2.6], '#c8382e'), K([-3.8, 0, -3], [1.4, 1, 1.6], '#e04a3c'), K([-4.5, -11.4, -3.7], [2.8, 1.5, 3], '#3a4350'), K([-6, -9.4, -2.6], [1.3, 3.4, 0.8], '#c8382e'))], [-1, 1].map((s) => kemik('al' + s, [s * 3.1, -11.3, -2.2], [K([-1.1, -2, -1.1], [2.2, 2, 2.2], '#ff9a3c', isik), K([-0.7, -4, -0.7], [1.4, 2.2, 1.4], '#ffd768', isik), K([-0.35, -5.4, -0.35], [0.7, 1.6, 0.7], '#fff4c9', isik)]))), { pal: { r: '#c8382e' }, can(t, b) { for (const s of [-1, 1]) b['al' + s].p[1] = -11.1 + Math.abs(sin(t * 11 + s)) * 0.9; } }),
    kilic: sirt('Çift katana', () => kemik('kl', [0, 0, 0], [K([-1.4, -7, -0.9], [2.8, 2.4, 0.9], '#3a2a20')], [-1, 1].map((s) => kemik('ka' + s, [0, -6, s < 0 ? -1 : -2.1], [K([-0.75, -10, -0.5], [1.5, 14.6, 1], s < 0 ? '#1d1e25' : '#7f1d24', { on: undefined }), K([-0.85, -10.4, -0.6], [1.7, 1.2, 1.2], ALTIN), K([-1.5, 4.6, -1.1], [3, 0.7, 2.2], ALTIN), K([-0.6, 5.3, -0.5], [1.2, 5.2, 1], '#e9dfc9', dort(['.k', 'k.', '.k', 'k.', '.k'])), K([-0.7, 10.4, -0.6], [1.4, 0.7, 1.2], ALTIN)], [], [0, 0, s * 38]))), { pal: { k: '#1d1e25' } }),
    kalkan: sirt('Kraliyet kalkanı', () => { const m = ['kkkkkkkkkk', 'k....yy..k'.replace('yy', '..'), 'k...yy...k', 'k...yy...k', 'k.yyyyyy.k', 'k.yyyyyy.k', 'k...yy...k', 'k...yy...k', 'k...yy...k', 'kk......kk', '_kk....kk_', '__kkkkkk__'];
      return kemik('kln', [0, 0, 0], [K([-5.5, -13.4, -1.9], [11, 13, 1.1], '#24488c', { arka: m, on: ayna(m), ...INCE, sag: [...Array(10).fill('k'), '_', '_'], sol: [...Array(10).fill('k'), '_', '_'] }), K([-1.2, -7, -2.6], [2.4, 2.4, 0.9], '#ffd768', isik), K([-3.4, -8, -0.9], [6.8, 4, 0.9], '#4e3220')]); }, { pal: { k: CELIK, y: ALTIN } }),
    gitar: sirt('Elektro gitar', () => kemik('gt0', [0, -6.5, -1.2], [], [kemik('gt', [0, 0, 0], [K([-3, -5.4, -1], [6, 4.4, 1.4], '#c62f3a'), K([-2.4, -1.4, -1], [4.8, 1.2, 1.4], '#c62f3a'), K([-2.8, -0.4, -1], [2.1, 2.6, 1.4], '#c62f3a'), K([1, -0.4, -1], [1.8, 1.7, 1.4], '#c62f3a'), K([-1.5, -4.2, -1.3], [3, 3.6, 0.5], '#f4efe2', { arka: ['...', 'kkk', '...', 'kkk'] }), K([-0.65, 0, -1.2], [1.3, 10.2, 0.9], '#8a5a34', { arka: ['.', 'k', '.', 'k', '.', 'k', '.', 'k', '.', 'k'] }), K([-1, 10, -1.2], [2, 2.8, 1], '#1f2026'), ...cift(K([-1.5, 10.5, -1], [0.6, 0.6, 0.6], '#d5dae0'), K([-1.5, 11.7, -1], [0.6, 0.6, 0.6], '#d5dae0')), K([-0.2, -3.8, -1.5], [0.4, 14, 0.3], '#e8ecf0')], [], [0, 0, 34])]), { pal: { k: '#23252c' } }),
    sadak: sirt('Yay ve sadak', () => kemik('sd0', [0, -6, -1.4], [], [kemik('sd', [0, 0, 0], [K([-1.7, -6, -1.6], [3.4, 10, 2.8], '#6b4329'), K([-1.9, 2.6, -1.8], [3.8, 1.2, 3.2], ALTIN), K([-1.9, -5, -1.8], [3.8, 0.8, 3.2], '#3f2818'), ...[[-1.1, 3.4, -0.9], [0.3, 4.2, -0.4], [-0.5, 2.8, 0.4]].flatMap(([x, h, z]) => [K([x, 3.6, z], [0.5, h, 0.5], '#d9c49a'), K([x - 0.4, 3 + h, z - 0.1], [1.3, 1.7, 0.7], x > 0 ? '#f4efe2' : '#c8322c')])], [], [0, 0, -26]), kemik('yay', [0, 0, -2], [K([-0.6, -2, -0.5], [1.2, 4, 1.1], '#3f2818')], [-1, 1].map((s) => kemik('yy' + s, [0, s * 1.8, 0], [K([-0.5, s < 0 ? -4.4 : 0, -0.4], [1, 4.4, 0.8], '#a06c42')], [kemik('yz' + s, [0, s * 4.2, 0], [K([-0.45, s < 0 ? -3.4 : 0, -0.4], [0.9, 3.4, 0.8], '#b98433')], [], [0, 0, s * 28])], [0, 0, s * 18])), [0, 0, 36])])),
    askercanta: sirt('Asker çantası', () => kemik('ac', [0, 0, 0], [K([-4.2, -11, -5], [8.4, 10.4, 4.8], HAKI, kamu(8, 10, 5, 2)), K([-4.4, -3.4, -5.4], [8.8, 3.2, 5.3], '#4a5336'), K([-3.2, -9.8, -6.4], [6.4, 4.6, 1.5], '#59633f', { arka: ['kkkkkk', '......', '......', '......'] }), ...cift(K([-5.8, -10, -4.4], [1.7, 5, 3.4], '#4a5336'), K([-2.8, -5, -5.7], [0.8, 4.8, 0.5], '#2f3226')), K([-4.8, -0.3, -4.4], [9.6, 2.7, 3], '#7a7450', { g: 0.1 }), ...cift(K([-3.3, -0.5, -4.6], [0.8, 3.1, 3.4], '#2f3226')), K([4, -1, -2.2], [0.5, 9, 0.5], KOYU), K([-1.8, -3.1, -5.7], [3.6, 2.4, 0.4], '#d32f2f', { arka: ['.......', '.ww....', '.w..w..', '.ww....', '.......'], g: 0 })]), { pal: { ...KAMU, k: '#353c26', w: '#ffffff' } }),
  });
  /* ---------- Yeni petler: hayvanlar, mini sen, kahramanlar ---------- */
  const bacakAl = (en, boy, c, pati) => (n, x, z, y = -1.8) => kemik(n, [x, y, z], [K([-en / 2, -boy, -en / 2], [en, boy + 0.6, en], c), K([-en / 2 - 0.05, -boy, -en / 2 - 0.05], [en + 0.1, 1, en + 0.6], pati)]);
  const yuru = (hiz, aci, y, zipla) => (t, b) => { const s = sin(t * hiz) * aci; b.kok.p[1] = y + Math.abs(sin(t * hiz)) * zipla; b.b1.r[0] = s; b.b4.r[0] = s; b.b2.r[0] = -s; b.b3.r[0] = -s; b.kafa.r = [sin(t * 1.4) * 4, sin(t * 0.8) * 16, sin(t * 0.7) * 5]; };

  PET.tavsan = {
    ad: 'Ponçik', tur: 'Tavşan', grup: 'hayvan', yer: 'yurur', boy: 16, pal: { k: '#241a1c', w: '#ffffff', p: '#f3a6b2', n: '#e8808f', b: '#c99f74' },
    kur() {
      const B = '#e3c19a', A = '#fbf3e6';
      const kul = (t) => { const s = t === 'S' ? -1 : 1; return kemik('kul' + t, [s * 1.7, 4.6, -0.4], [K([-1.1, 0, -0.6], [2.2, 4.4, 1.2], B, { on: ['.p.', '.p.', '.p.', '.p.'] })], [kemik('uc' + t, [0, 4.2, 0], [K([-1, 0, -0.55], [2, 2.8, 1.1], '#d8b288', { on: ['...', '.p.', '.p.'] })])], [-10, 0, s * -8]); };
      return kemik('kok', [0, 3.8, 0], [K([-2.6, -1.8, -4], [5.2, 4.8, 6.6], B), K([-2.1, -2, -3], [4.2, 0.8, 5.6], A), K([-2.2, -1.2, 2.2], [4.4, 3.6, 0.9], A), K([-1.4, 0, -5.6], [2.8, 2.8, 2], A, { g: 0.1 }), ...cift(K([-3.3, -2.4, -3.8], [1.4, 3.6, 3.8], '#d8b288'))], [
        kemik('kafa', [0, 2.8, 2.6], [K([-3.2, -0.8, -2.4], [6.4, 5.4, 5.4], B, { on: ['.......', '.......', '.w...w.', '.k...k.', 'p.....p'], sag: ['.....', '.....', '.....', '.....', '.....'] }), K([-1.5, -0.7, 2.9], [3, 2, 0.8], A), K([-0.6, 0.7, 3.6], [1.2, 0.8, 0.4], '#e8808f', { g: 0 }), K([-0.6, -1.2, 3], [1.2, 0.8, 0.5], '#ffffff', { g: 0 })], [kul('S'), kul('D')]),
        kemik('on', [0, -1.6, 1.8], cift(K([-2.2, -2.2, -0.9], [1.6, 2.6, 1.8], A))), kemik('ark', [0, -2, -2], cift(K([-3.4, -1.8, -1], [1.7, 1.2, 4.2], A)))]);
    },
    can(t, b) { const c = (t * 1.6) % 1, h = Math.max(0, sin(c * 2 * Math.PI)); b.kok.p[1] = 3.8 + h * 2.4; b.kok.r = [c < 0.25 ? -h * 12 : h * 8, 0, 0]; b.on.r = [-h * 40, 0, 0]; b.ark.r = [h * 45, 0, 0]; b.kafa.r = [h * 6, sin(t * 0.8) * 14, 0]; b.kulS.r = [-10 - h * 28, 0, 8]; b.kulD.r = [-10 - h * 28, 0, -8]; b.ucD.r = [0, 0, sin(t * 0.9) > 0.6 ? 24 : 0]; }
  };

  const kus = (o) => ({
    ad: o.ad, tur: o.tur, grup: 'hayvan', yer: 'ucar', boy: 14, pal: o.pal,
    kur() {
      const kanat = (t) => { const s = t === 'S', f = s ? ayna(o.tuy) : o.tuy; return kemik('kanat' + t, [s ? -2.1 : 2.1, 1.8, 0.6], [K(s ? [-8.6, -0.45, -3.4] : [0, -0.45, -3.4], [8.6, 0.9, 5], o.kanat, { ust: f, alt: f, g: 0.05, on: undefined })]); };
      return kemik('kok', [0, 7, 0], [K([-2.4, -2.4, -2.8], [4.8, 5.4, 5.2], o.govde, { on: o.gogus }), K([-1.8, -2, -4.4], [3.6, 3.4, 2], o.govde)], [
        kemik('kafa', [0, 2.6, 0.6], [K([-2.7, -0.2, -2.4], [5.4, 5, 5.2], o.kafa, { on: o.yuz, sag: o.yan, sol: ayna(o.yan), arka: o.ense }), K([-0.8, 0.8, 2.7], [1.6, 1.8, 1.4], o.gaga), K([-0.6, 0.3, 3], [1.2, 0.8, 0.8], o.gaga2), ...(o.ek || [])]),
        kanat('S'), kanat('D'), kemik('kuyruk', [0, -0.8, -4], [K([-1.2, -0.4, -4.6], [2.4, 0.8, 5], o.kuy), K([-0.7, -0.5, -7.2], [1.4, 0.8, 3], o.kuy2)], [], [-22, 0, 0]),
        kemik('ayak', [0, -2.3, 0.4], cift(K([-1.5, -0.8, -0.8], [1, 1.2, 1.8], o.ayak || '#d99a8a')))]);
    },
    can(t, b) { const c = sin(t * 7); b.kok.p[1] = 7.5 + cos(t * 7) * 0.4; b.kok.r = [-8, 0, 0]; b.kanatS.r = [0, 10, -8 - c * 32]; b.kanatD.r = [0, -10, 8 + c * 32]; b.kafa.r = [8 + sin(t * 1.4) * 4, sin(t * 0.9) * 22, sin(t * 0.9) * 10]; b.kuyruk.r = [-18 + sin(t * 3.5) * 5, 0, 0]; }
  });
  PET.muhabbet = kus({ ad: 'Fıstık', tur: 'Muhabbet kuşu', govde: '#5fc24a', kafa: '#ffe04d', kanat: '#8ccf4e', gaga: '#e9b04a', gaga2: '#c98a2c', kuy: '#2f7fb8', kuy2: '#235f92',
    pal: { k: '#1c1c20', w: '#ffffff', b: '#3a72d8', s: '#2f3a24', y: '#ffe04d', g: '#4aa63b' }, gogus: ['yy.yy', '.....', '..g..', '.....', '.g.g.'], yuz: ['.....', 'w...w', 'k...k', '.....', 'b.k.b'], yan: ['s.s..', '.s.s.', 's.s.k', '.s...', 's.s..'], ense: ['s.s.s', '.s.s.', 's.s.s', '.s.s.', 's.s.s'],
    tuy: ['s.s.s.s.k', '.y.y.y.sk', 's.s.s.s.k', '.y.y.y.kk', 'ss.s.skkk'] });
  PET.papagan = kus({ ad: 'Paşa', tur: 'Papağan', govde: '#d62f2f', kafa: '#e23a36', kanat: '#d62f2f', gaga: '#f4ead2', gaga2: '#26222a', kuy: '#c22828', kuy2: '#2c62c4', ayak: '#4a4650',
    pal: { k: '#1a171c', w: '#fff8ee', y: '#ffc933', b: '#2c62c4', B: '#234f9e', r: '#b32424' }, gogus: ['.....', '.r.r.', '.....', 'r.r.r', '.....'], yuz: ['.....', 'ww.ww', 'kw.wk', 'ww.ww', '.....'], yan: ['.....', '..www', '..wkw', '..www', '.....'], ense: ['.....', '.r.r.', '.....', 'r.r.r', '.....'],
    tuy: ['..yybbBBB', '..yybbbBB', '..yyybbBB', '...yybbBB', '...yybBBB'], ek: [K([-0.9, 4.6, -1.8], [1.8, 1, 3], '#c22828')] });

  PET.baykus = {
    ad: 'Pofuduk', tur: 'Baykuş', grup: 'hayvan', yer: 'ucar', boy: 14, pal: { k: '#17131a', y: '#ffc53a', c: '#f3e6cc', b: '#6b4a30', w: '#ffffff', d: '#8a6242' },
    kur() {
      const B = '#9a7050', tuy = ['bdbdbdbbb', '.b.b.b.bb', 'd.d.d.dbb', '.c.c.c.bb', 'cc.c.cbbb'];
      const kanat = (t) => { const s = t === 'S', f = s ? ayna(tuy) : tuy; return kemik('kanat' + t, [s ? -2.8 : 2.8, 1.8, 0], [K(s ? [-8.4, -0.45, -3.2] : [0, -0.45, -3.2], [8.4, 0.9, 5], B, { ust: f, alt: f })]); };
      return kemik('kok', [0, 7, 0], [K([-3, -3, -2.6], [6, 5.8, 5.2], B, { on: ['cccccc', 'cbccbc', 'cccccc', 'ccbbcc', 'cbccbc', 'cccccc'] })], [
        kemik('kafa', [0, 2.4, 0.2], [K([-3.7, 0, -2.8], [7.4, 5.6, 5.8], B, { on: ['b......b', 'bcccbccc'.replace('cccbccc', 'ccbbccb'), 'cyyccyyc', 'cykcckyc', 'cyyccyyc', '.cc..cc.'], arka: ['.d..d...', '........', '..d..d..', '........', '.d...d..', '........'] }), ...cift(K([-3.3, 1.6, 2.9], [2.8, 2.8, 0.4], '#ffc53a', { on: ['yyy', 'ykk', 'ykw'].map((x) => x), e: 1, g: 0 }), K([-3.6, 5.3, 0.2], [1.6, 1.6, 1.8], '#6b4a30')), K([-0.6, 1, 2.9], [1.2, 1.5, 1.1], '#f08a2c')]),
        kanat('S'), kanat('D'), kemik('kuyruk', [0, -1.6, -2.4], [K([-1.8, -0.4, -2.8], [3.6, 0.8, 3.2], '#7d5840')], [], [-30, 0, 0]), kemik('ayak', [0, -3, 0.4], cift(K([-2, -0.8, -0.6], [1.4, 1, 2], '#f0a63a')))]);
    },
    can(t, b) { const c = sin(t * 4.2); b.kok.p[1] = 7.4 + cos(t * 4.2) * 0.5; b.kanatS.r = [0, 8, -6 - c * 28]; b.kanatD.r = [0, -8, 6 + c * 28]; const q = (t * 0.22) % 1; b.kafa.r = [0, q < 0.5 ? sin(t * 0.9) * 18 : sin(t * 0.9) * 46, sin(t * 0.5) * 14]; }
  };

  PET.penguen = {
    ad: 'Paytak', tur: 'Penguen', grup: 'hayvan', yer: 'yurur', boy: 16, pal: { k: '#14161c', w: '#ffffff', y: '#ffc54a', b: '#23293a' },
    kur() {
      const S = '#2b3348', ayak = (n, x) => kemik(n, [x, -4.2, 0.4], [K([-1.2, -0.9, -1.2], [2.4, 1, 3.8], '#f5a12c')]);
      return kemik('kok', [0, 5.1, 0], [K([-3.4, -4.4, -2.8], [6.8, 7.4, 5.6], S), K([-2.7, -4.2, 2.6], [5.4, 6.8, 0.8], '#fbfaf5', { on: ['.yyy.', '.....', '.....', '.....', '.....', '.....'] }), K([-1.2, -4, -3.8], [2.4, 1.4, 1.4], '#23293a')], [
        kemik('kafa', [0, 2.8, 0], [K([-3.2, 0, -2.8], [6.4, 5.2, 5.6], S, { on: ['..bbb..', '.wwbww.', 'wwwwwww', 'wkwwwkw', 'wwwwwww'], sag: ['......', '......', '....ww', '....ww', '...www'], sol: ['......', '......', 'ww....', 'ww....', 'www...'] }), K([-1, 1, 2.8], [2, 1.1, 1.6], '#f5a12c'), ...cift(K([-2.4, 2.1, 2.75], [0.45, 0.45, 0.2], '#ffffff', isik)), K([-3.4, -0.6, -3], [6.8, 1.3, 6.2], '#d63f3f', dort(['w.w.w.w'], { g: 0.04 })), K([1.2, -3, 2.7], [1.7, 3, 0.9], '#d63f3f', { on: ['.', 'w', '.', 'w'] })]),
        kemik('kanS', [-3.4, 2.2, 0], [K([-0.9, -5, -1.5], [1, 5.2, 3], '#23293a')]), kemik('kanD', [3.4, 2.2, 0], [K([-0.1, -5, -1.5], [1, 5.2, 3], '#23293a')]), ayak('ayS', -1.7), ayak('ayD', 1.7)]);
    },
    can(t, b) { const s = sin(t * 5.5); b.kok.r = [0, s * 5, s * 8]; b.kok.p[1] = 5.1 + Math.abs(s) * 0.4; b.ayS.r = [s * 18, 0, 0]; b.ayD.r = [-s * 18, 0, 0]; b.kanS.r = [0, 0, -16 - Math.abs(sin(t * 5.5)) * 16]; b.kanD.r = [0, 0, 16 + Math.abs(sin(t * 5.5)) * 16]; b.kafa.r = [0, sin(t * 0.8) * 16, -s * 5]; }
  };

  PET.panda = {
    ad: 'Bambu', tur: 'Yavru panda', grup: 'hayvan', yer: 'yurur', boy: 15, pal: { k: '#26252b', w: '#ffffff', p: '#f4b9bd', d: '#4f8a2c' },
    kur() {
      const B = '#f7f4ec', S = '#26252b', bk = bacakAl(2.8, 3, S, '#33323a');
      return kemik('kok', [0, 4.8, 0], [K([-3.6, -2.2, -5], [7.2, 6.2, 9.2], B), K([-3.75, -2.3, 0.6], [7.5, 6.5, 3], S), K([-1.1, 0.6, -5.9], [2.2, 2, 1.2], B)], [
        kemik('kafa', [0, 2.6, 4.2], [K([-4, -1.2, -2], [8, 6.6, 5.6], B, { on: ['........', '........', '.kk..kk.', 'kwk..kwk', 'kkk..kkk', 'p......p', '........'] }), K([-1.5, -0.9, 3.5], [3, 2.2, 1.1], '#ffffff'), K([-0.8, 0.5, 4.4], [1.6, 0.9, 0.5], S, { g: 0 }), ...cift(K([-4.5, 4.2, -0.8], [2.6, 2.5, 1.5], S))], [kemik('bambu', [1, -0.6, 4.8], [K([-0.5, -0.5, -0.5], [5.6, 1, 1], '#6fae3f', { on: ['..k...'.replace('k', 'd')] }), K([4.4, 0.3, -0.2], [1.2, 2, 0.5], '#8fce55'), K([3, 0.4, -0.2], [0.9, 1.4, 0.5], '#7fbf49')], [], [0, 0, 8])]),
        bk('b1', -2.1, 2.2), bk('b2', 2.1, 2.2), bk('b3', -2.1, -3.2), bk('b4', 2.1, -3.2)]);
    },
    can(t, b) { yuru(4.4, 18, 4.8, 0.3)(t, b); b.bambu.r = [0, 0, 8 + sin(t * 9) * 4]; b.kok.r = [0, 0, sin(t * 4.4) * 3]; }
  };

  PET.tilkicik = {
    ad: 'Alaz', tur: 'Yavru tilki', grup: 'hayvan', yer: 'yurur', boy: 15, pal: { k: '#211a1d', w: '#fff7ea', o: '#c8571d', a: '#e8a33a' },
    kur() {
      const B = '#e8762c', A = '#fff3e0', bk = bacakAl(1.9, 3.4, '#3a2a26', '#2a1e1c');
      return kemik('kok', [0, 5, 0], [K([-2.5, -1.8, -4.4], [5, 4.4, 8.4], B), K([-2, -2, -3.8], [4, 0.8, 7.6], A), K([-2.2, -1.6, 3.8], [4.4, 3.8, 1], A)], [
        kemik('kafa', [0, 2.8, 4], [K([-3.5, -0.8, -2], [7, 5.4, 5.2], B, { on: ['..o.o..', '.......', '.w...w.', '.k...k.', 'ww...ww'] }), K([-1.3, -0.8, 3], [2.6, 1.9, 2.6], A, { ust: ['...', 'ooo', 'ooo'] }), K([-0.6, 0.5, 5.4], [1.2, 0.8, 0.5], '#211a1d', { g: 0 }), ...cift(K([-3.4, 4.4, -0.8], [2.5, 1.8, 1.4], B, { on: ['...', '.w.'] }), K([-3, 6, -0.7], [1.5, 1.7, 1.2], '#3a2a26'))]),
        bk('b1', -1.5, 2.8, -1.6), bk('b2', 1.5, 2.8, -1.6), bk('b3', -1.5, -3, -1.6), bk('b4', 1.5, -3, -1.6),
        kemik('kuy1', [0, 1.4, -4], [K([-1.1, -1.1, -2.6], [2.2, 2.2, 3], B)], [kemik('kuy2', [0, 0, -2.2], [K([-1.8, -1.7, -4.2], [3.6, 3.6, 4.6], '#df6c24', { g: 0.1 })], [kemik('kuy3', [0, 0, -4], [K([-1.4, -1.3, -2.8], [2.8, 2.8, 3], A, { g: 0.08 })])])])]);
    },
    can(t, b) { yuru(5.6, 22, 5, 0.4)(t, b); b.kuy1.r = [18, sin(t * 2.4) * 14, 0]; b.kuy2.r = [14, sin(t * 2.4 - 0.7) * 16, 0]; b.kuy3.r = [10, sin(t * 2.4 - 1.4) * 16, 0]; }
  };

  PET.sincap = {
    ad: 'Palamut', tur: 'Sincap', grup: 'hayvan', yer: 'yurur', boy: 16, pal: { k: '#1e1612', w: '#ffffff', d: '#7a3f1f' },
    kur() {
      const B = '#b0602f', A = '#f7e4c6';
      return kemik('kok', [0, 3, 0], [K([-2.6, -2.4, -2.4], [5.2, 6, 4.8], B), K([-1.9, -2.2, 2.2], [3.8, 5.2, 0.7], A), ...cift(K([-3.3, -2.9, -2], [1.8, 3, 4], '#a15528'), K([-3, -3, 0.6], [1.7, 0.9, 3], A))], [
        kemik('kafa', [0, 3.2, 0.6], [K([-3, -0.2, -2.2], [6, 5, 5], B, { on: ['..d.d..', '.......', '.w...w.', '.k...k.', '.......'] }), K([-1.5, -0.1, 2.7], [3, 1.9, 0.9], A), K([-0.5, 1.2, 3.4], [1, 0.7, 0.4], '#1e1612', { g: 0 }), ...cift(K([-3, 4.6, -0.8], [1.9, 1.5, 1.2], B), K([-2.6, 6, -0.6], [1, 1, 0.8], '#7a3f1f'))]),
        kemik('kollar', [0, 1.6, 2], [...cift(K([-2.7, -1.2, -0.4], [1.3, 1.4, 2.8], '#a15528')), K([-1.2, -1.6, 1.8], [2.4, 2, 2], '#c98a3c'), K([-1.4, 0.3, 1.6], [2.8, 1, 2.4], '#6b4226'), K([-0.3, 1.2, 2.5], [0.6, 0.7, 0.6], '#4a2d18')]),
        kemik('kuy1', [0, -1.4, -2.2], [K([-1.5, -0.8, -2.4], [3, 2.8, 2.8], '#a15528', { g: 0.1 })], [kemik('kuy2', [0, 1, -1.6], [K([-2, 0, -1.9], [4, 5, 3.6], '#b86a36', { g: 0.12 })], [kemik('kuy3', [0, 4.6, -0.1], [K([-2.2, 0, -2], [4.4, 3.8, 3.6], '#c67a42', { g: 0.12 }), K([-1.7, 1.6, -3.6], [3.4, 2.8, 2.2], '#d48d55', { g: 0.12 })])])])]);
    },
    can(t, b) { const h = Math.max(0, sin(t * 5)); b.kok.p[1] = 3 + h * 0.9; b.kafa.r = [sin(t * 1.2) * 5, sin(t * 1.1) * 20, 0]; b.kollar.r = [sin(t * 7) * 6, 0, 0]; b.kuy2.r = [6 + sin(t * 2.2) * 6, 0, sin(t * 1.7) * 5]; b.kuy3.r = [-4 + sin(t * 2.2 - 0.8) * 8, 0, sin(t * 1.7 - 0.6) * 6]; }
  };

  PET.kaplumbaga = {
    ad: 'Tosbik', tur: 'Kaplumbağa', grup: 'hayvan', yer: 'yurur', boy: 13, pal: { k: '#1c2016', w: '#ffffff', d: '#3f6a2d', a: '#8fbf55', p: '#f09a9a' },
    kur() {
      const D = '#8cbf5a', bk = bacakAl(2.4, 1.8, D, '#79aa4a');
      return kemik('kok', [0, 3, 0], [K([-4.2, -1, -4.6], [8.4, 1.5, 9.2], '#e6d08e'), K([-4.4, 0.4, -4.8], [8.8, 1.4, 9.6], '#4c7d36'), K([-3.9, 1.7, -4.2], [7.8, 2, 8.4], '#5a9140', { ust: undefined, ...dort(['.d..d..d', 'd..d..d.']) }), K([-2.9, 3.6, -3.1], [5.8, 1.4, 6.2], '#6aa24b', { ust: ['d....d', '.aaaa.', '.a..a.', '.a..a.', '.aaaa.', 'd....d'] })], [
        kemik('kafa', [0, 1, 4.4], [K([-1.3, -0.8, -0.6], [2.6, 2.2, 2], D), K([-2.4, -0.6, 1], [4.8, 4.2, 4.2], D, { on: ['.....', 'w...w', 'k...k', 'p...p'] }), K([-1, 0, 5.1], [2, 0.5, 0.3], '#5d8a38')]),
        bk('b1', -3.4, 3, -0.6), bk('b2', 3.4, 3, -0.6), bk('b3', -3.4, -3, -0.6), bk('b4', 3.4, -3, -0.6), kemik('kuy', [0, 0, -4.4], [K([-0.6, -0.5, -1.8], [1.2, 1, 2], D)])]);
    },
    can(t, b) { yuru(3, 22, 2.9, 0.1)(t, b); b.kafa.p[2] = 4.2 + sin(t * 0.8) * 0.8; b.kuy.r = [0, sin(t * 4) * 20, 0]; }
  };

  /* ---------- 2027 petleri ---------- */
  PET.kapibara = {
    ad: 'Keyif', tur: 'Kapibara', grup: 'hayvan', yer: 'yurur', boy: 15, pal: { k: '#1d1512', w: '#ffffff', d: '#8f623c' },
    kur() {
      const B = '#a9774a', D = '#8f623c', bk = bacakAl(2.2, 2.8, D, '#5f4029');
      return kemik('kok', [0, 5.2, 0], [K([-3.4, -2.6, -5.2], [6.8, 6, 9.8], B), K([-2.8, -2.8, -4.6], [5.6, 0.8, 8.6], '#c79a66')], [
        kemik('kafa', [0, 2.4, 4], [K([-2.8, -1.2, -1.4], [5.6, 5, 4.8], B, { on: ['.....', 'k...k', '.....', '.....', '.....'], sag: ['.....', '...kk', '...kw', '.....', '.....'], sol: ['.....', 'kk...', 'wk...', '.....', '.....'] }),
          K([-2.3, -1.3, 3], [4.6, 3.6, 2.8], D, { on: ['k...k', '.....', '..k..', '.kkk.'] }), ...cift(K([-2.9, 3.4, -0.8], [1.3, 1.3, 1], D))], [
          kemik('mandalina', [0, 3.8, 1], [K([-1.5, 0, -1.5], [3, 2.4, 3], '#ff9426', { g: 0.05 }), K([-1, 2.3, -1], [2, 0.4, 2], '#ffa640'), K([-0.25, 2.6, -0.25], [0.5, 0.8, 0.5], '#5a3d22'), K([0.1, 2.9, -0.5], [1.8, 0.4, 1], '#57a83c')])]),
        bk('b1', -1.9, 2.8, -2.4), bk('b2', 1.9, 2.8, -2.4), bk('b3', -1.9, -3.6, -2.4), bk('b4', 1.9, -3.6, -2.4)]);
    },
    can(t, b) { yuru(3.6, 16, 5.2, 0.2)(t, b); b.kafa.r = [sin(t * 1.1) * 3, sin(t * 0.6) * 12, 0]; b.mandalina.r = [0, 0, sin(t * 3.6) * 4]; }
  };

  PET.aksolot = {
    ad: 'Lokum', tur: 'Aksolot', grup: 'hayvan', yer: 'yurur', boy: 14, pal: { k: '#2a1a24', w: '#ffffff', p: '#ff8fb0', m: '#b84a72' },
    kur() {
      const P = '#f7b6cb', A = '#fde3eb', S = '#e0517f', bk = bacakAl(1.6, 1.5, '#f2a3bd', '#f2a3bd');
      const dal = (t) => { const s = t === 'S' ? -1 : 1; return kemik('dal' + t, [s * 3.7, 1, 0.4], [[2.2, 26], [0.4, 0], [-1.4, -24]].flatMap(([y]) => [K([s < 0 ? -3 : 0, y - 0.4, -0.4], [3, 0.9, 0.9], '#f07ea2'), K([s < 0 ? -3.4 : 1, y + 0.4, -0.3], [2.4, 0.7, 0.7], S), K([s < 0 ? -3.4 : 1, y - 1, -0.3], [2.4, 0.7, 0.7], S)]), [], [0, s * 22, 0]); };
      return kemik('kok', [0, 2.9, 0], [K([-2.6, -1.6, -4.6], [5.2, 3.6, 8.4], P), K([-2.1, -1.8, -4], [4.2, 0.7, 7.6], A), K([-0.35, 1.9, -4.4], [0.7, 1.1, 6.4], S)], [
        kemik('kafa', [0, 0.5, 3.6], [K([-3.8, -1.8, -1], [7.6, 5, 4.8], P, { on: ['........', '........', 'kw....wk', 'kk....kk', 'p.m..m.p', '...mm...'] })], [dal('S'), dal('D')]),
        bk('b1', -2.7, 2.2, -1.4), bk('b2', 2.7, 2.2, -1.4), bk('b3', -2.7, -3, -1.4), bk('b4', 2.7, -3, -1.4),
        kemik('kuy1', [0, 0, -4.2], [K([-1, -1, -3], [2, 2.2, 3.4], P), K([-0.3, -1.5, -3], [0.6, 3.8, 3.2], S)], [kemik('kuy2', [0, 0, -2.8], [K([-0.7, -0.7, -2.8], [1.4, 1.6, 3], P), K([-0.28, -1.5, -2.8], [0.56, 3.6, 2.9], S)], [kemik('kuy3', [0, 0, -2.6], [K([-0.26, -1, -2.2], [0.52, 2.4, 2.4], S)])])])]);
    },
    can(t, b) { yuru(4.2, 26, 2.9, 0.1)(t, b); b.kafa.r = [sin(t * 1.1) * 4, sin(t * 0.8) * 12, 0]; b.dalS.r = [0, -22 + sin(t * 2.2) * 9, sin(t * 2.2) * 6]; b.dalD.r = [0, 22 - sin(t * 2.2) * 9, -sin(t * 2.2) * 6]; KUY.forEach((n, i) => { b[n].r = [0, sin(t * 4.2 - i * 0.8) * 18, 0]; }); }
  };

  PET.ordek = {
    ad: 'Vakvak', tur: 'Ördek yavrusu', grup: 'hayvan', yer: 'yurur', boy: 14, pal: { k: '#1c1a16', w: '#ffffff', p: '#ffab5e' },
    kur() {
      const Y = '#ffd94a', D = '#f0bf2e', T = '#f5892a', ayak = (n, x) => kemik(n, [x, -2.3, 0], [K([-0.4, -1.6, -0.4], [0.8, 1.8, 0.8], T), K([-1.2, -2.1, -0.8], [2.4, 0.7, 3], T)]);
      return kemik('kok', [0, 4.4, 0], [K([-2.8, -2.4, -3.2], [5.6, 4.6, 6.2], Y), K([-2.2, -2.6, -2.6], [4.4, 0.8, 5], '#ffe98f'), K([-1.5, 0.6, -4.6], [3, 1.4, 1.8], D), K([-0.9, 1.6, -5.2], [1.8, 1, 1.4], D)], [
        kemik('kafa', [0, 1.8, 1.4], [K([-2.7, 0, -2.2], [5.4, 5, 4.8], Y, { on: ['.....', 'w...w', 'k...k', 'p...p', '.....'] }), K([-1.7, 0.9, 2.5], [3.4, 0.8, 2.4], T), K([-1.4, 0.3, 2.5], [2.8, 0.7, 1.8], '#d9701c'), K([-0.4, 4.9, -0.4], [0.8, 1.2, 0.8], D), K([-0.3, 5.6, -1.2], [0.6, 0.8, 1.2], D)]),
        kemik('kanS', [-2.8, 1.4, -0.2], [K([-0.9, -2.7, -2.2], [1, 3, 4.2], D)]), kemik('kanD', [2.8, 1.4, -0.2], [K([-0.1, -2.7, -2.2], [1, 3, 4.2], D)]), ayak('ayS', -1.5), ayak('ayD', 1.5)]);
    },
    can(t, b) { const s = sin(t * 6); b.kok.p[1] = 4.4 + Math.abs(s) * 0.35; b.kok.r = [0, s * 6, s * 7]; b.ayS.r = [s * 24, 0, 0]; b.ayD.r = [-s * 24, 0, 0]; const c = sin(t * 0.9) > 0.5 ? Math.abs(sin(t * 12)) * 50 : 6; b.kanS.r = [0, 0, -c]; b.kanD.r = [0, 0, c]; b.kafa.r = [sin(t * 3) * 4, sin(t * 0.8) * 20, -s * 4]; }
  };

  PET.kurbaga = {
    ad: 'Zıpzıp', tur: 'Kurbağa', grup: 'hayvan', yer: 'yurur', boy: 13, pal: { k: '#171c12', w: '#ffffff', y: '#ffd94a', m: '#3c7a2c', d: '#4f9a38', p: '#f5a0a0' },
    kur() {
      const G = '#6fbf4a', D = '#5aa63c', A = '#eaf3b8';
      return kemik('kok', [0, 2.9, 0], [K([-3.2, -1.8, -4], [6.4, 4, 6.4], G, { ust: ['d....d', '..dd..', '......', 'd....d', '..d...', '......'] }), K([-2.6, -2, -3.4], [5.2, 0.8, 6], A)], [
        kemik('kafa', [0, 0.2, 2.2], [K([-3.7, -1.2, -1.6], [7.4, 3.8, 5], G, { on: ['........', '........', 'p......p', 'mmmmmmmm'] }), K([-3.2, -2, -1], [6.4, 1, 4.2], A), ...cift(K([-3.5, 2.4, 0.4], [2.7, 2.4, 2.6], G, { on: ['yyy', 'ykk', 'ykw'] }))]),
        kemik('on', [0, -0.8, 2.4], cift(K([-3.6, -2.1, -0.8], [1.5, 2.8, 1.6], D), K([-4, -2.1, -0.2], [2.2, 0.6, 2.4], D))), kemik('ark', [0, -1, -2.2], cift(K([-4.6, -0.8, -1.6], [2, 2.8, 4], D), K([-5, -1.9, -0.8], [2.4, 0.7, 4], D)))]);
    },
    can(t, b) { const c = (t * 0.9) % 1, h = c < 0.5 ? Math.max(0, sin(c * 2 * Math.PI)) : 0; b.kok.p[1] = 2.9 + h * 4; b.kok.r = [h * -10, 0, 0]; b.on.r = [-h * 46, 0, 0]; b.ark.r = [h * 60, 0, 0]; b.kafa.r = [h * 6 + sin(t * 2) * 2, sin(t * 0.7) * 12, 0]; }
  };

  PET.ari = {
    ad: 'Vızvız', tur: 'Bal arısı', grup: 'hayvan', yer: 'ucar', boy: 13, pal: { k: '#1d1712', w: '#ffffff', p: '#ff9e7a', c: '#a9d4ee' },
    kur() {
      const Y = '#ffc931', S = '#33261c', tuy = ['..c....', '.....c.', '...c...', '.c....c'];
      const kanat = (t) => { const s = t === 'S', m = s ? ayna(tuy) : tuy; return kemik('kanat' + t, [s ? -1.2 : 1.2, 2.6, 0], [K(s ? [-6.4, -0.2, -2.4] : [0, -0.2, -2.4], [6.4, 0.5, 4], '#dff2ff', { ust: m, alt: m, g: 0.03 })]); };
      return kemik('kok', [0, 7, 0], [K([-2.8, -2.4, -4.2], [5.6, 5, 7.6], Y), K([-2.95, -2.55, -2.8], [5.9, 5.3, 1.5], S), K([-2.95, -2.55, 0.2], [5.9, 5.3, 1.5], S), K([-2, -1.6, -5], [4, 3.4, 1], S), K([-0.35, -0.3, -6.4], [0.7, 0.7, 1.6], '#1d1712')], [
        kemik('kafa', [0, 0, 3.2], [K([-2.6, -2, 0], [5.2, 4.6, 3.6], Y, { on: ['.....', 'kw.wk', 'kk.kk', 'p...p', '..k..'] })], [-1, 1].map((s) => kemik(s < 0 ? 'antS' : 'antD', [s * 1.3, 2.4, 2.6], [K([-0.25, 0, -0.25], [0.5, 2, 0.5], S), K([-0.55, 1.8, -0.1], [1.1, 1.1, 1.1], S)], [], [24, 0, s * -14]))),
        kanat('S'), kanat('D'), kemik('ayak', [0, -2.4, 0], cift(K([-1.9, -0.9, 1.2], [0.7, 1.1, 0.7], S), K([-1.9, -0.9, -1], [0.7, 1.1, 0.7], S)))]);
    },
    can(t, b) { const c = sin(t * 24); b.kok.p[1] = 7 + sin(t * 2.4) * 0.8; b.kok.r = [4, sin(t * 1.2) * 10, sin(t * 1.9) * 5]; b.kanatS.r = [0, 14, -18 - c * 30]; b.kanatD.r = [0, -14, 18 + c * 30]; b.kafa.r = [sin(t * 1.6) * 6, sin(t * 0.9) * 14, 0]; b.antS.r = [24 + sin(t * 3) * 8, 0, 14]; b.antD.r = [24 - sin(t * 3) * 8, 0, -14]; }
  };

  PET.dino = {
    ad: 'Kıtır', tur: 'Yavru dinozor', grup: 'fantastik', yer: 'yurur', boy: 16, pal: { k: '#14201c', w: '#ffffff', y: '#ffd24a', d: '#2f8f74' },
    kur() {
      const G = '#42b08f', D = '#2f8f74', A = '#f3ecc4', T = '#ff8f3a', diken = (y, z, b) => K([-0.5, y, z], [1, b, b + 0.3], T);
      const bacak = (n, x) => kemik(n, [x, -2.2, -0.2], [K([-1.2, -2.8, -1.3], [2.4, 3.4, 2.8], D), K([-1.3, -2.8, -0.6], [2.6, 0.9, 3], D), K([-1.1, -2.8, 2.3], [0.7, 0.6, 0.5], A), K([0.4, -2.8, 2.3], [0.7, 0.6, 0.5], A)]);
      return kemik('kok', [0, 5, 0], [K([-2.8, -2.4, -3], [5.6, 5.6, 5.8], G, { arka: ['d...d', '..d..', 'd...d', '..d..', '.....'] }), K([-2.1, -2.2, 2.6], [4.2, 5, 0.7], A, { on: ['....', 'dddd', '....', 'dddd', '....'].map((x) => x.replace(/d/g, '.')) }), diken(3, -2, 1.5), diken(1.4, -4, 1.5)], [
        kemik('kafa', [0, 3, 0.8], [K([-3.2, 0, -2.4], [6.4, 4.8, 5], G, { on: ['......', '......', '......', '......', '......'] }), K([-2.8, 0, 2.4], [5.6, 2.9, 2.8], G, { on: ['.d..d.', '......', 'wkwwkw'], sag: ['...', '...', 'wkw'], sol: ['...', '...', 'wkw'] }), K([-2.5, -0.8, 1.6], [5, 0.9, 3.2], D), ...cift(K([-3.35, 2.3, 0.6], [0.4, 1.9, 1.7], '#ffffff', { sag: ['.k', 'kk'] }), K([-2.9, 3, 2.3], [1.8, 1.4, 0.4], '#ffffff', { on: ['.k', '.k'] })), diken(4.6, 0.4, 1.4), diken(4.6, -1.6, 1.6)]),
        kemik('kanS', [-2.6, 0.8, 2], [K([-0.8, -0.6, 0], [1, 1.1, 2.4], D)]), kemik('kanD', [2.6, 0.8, 2], [K([-0.2, -0.6, 0], [1, 1.1, 2.4], D)]), bacak('ayS', -1.8), bacak('ayD', 1.8),
        kemik('kuy1', [0, -0.8, -2.6], [K([-1.8, -1.3, -3], [3.6, 3, 3.4], G), diken(1.6, -2, 1.3)], [kemik('kuy2', [0, -0.2, -2.7], [K([-1.2, -0.9, -2.8], [2.4, 2, 3.2], G), diken(1, -1.8, 1)], [kemik('kuy3', [0, -0.1, -2.6], [K([-0.7, -0.6, -2.2], [1.4, 1.2, 2.5], D)])])])]);
    },
    can(t, b) { const s = sin(t * 5); b.kok.p[1] = 5 + Math.abs(s) * 0.4; b.kok.r = [4, s * 4, s * 4]; b.ayS.r = [s * 24, 0, 0]; b.ayD.r = [-s * 24, 0, 0]; b.kanS.r = [12 + s * 14, 0, 0]; b.kanD.r = [12 - s * 14, 0, 0]; b.kafa.r = [sin(t * 1.5) * 5, sin(t * 0.8) * 18, -s * 3]; KUY.forEach((n, i) => { b[n].r = [6, sin(t * 2.5 - i * 0.7) * 12, 0]; }); }
  };

  PET.hayalet = {
    ad: 'Puf', tur: 'Minik hayalet', grup: 'fantastik', yer: 'ucar', boy: 14, pal: { k: '#232a4a', p: '#ffb3cf', s: '#d5def8', w: '#ffffff' },
    kur() {
      const B = '#eef2ff', S = '#d5def8', kol = (t) => { const s = t === 'S' ? -1 : 1; return kemik('kol' + t, [s * 3.3, 0.4, 0.6], [K([s < 0 ? -1.4 : -0.2, -2.2, -0.8], [1.6, 2.8, 1.7], S)], t === 'D' ? [kemik('fener', [0.8, -2, 0.8], [K([-0.2, -1.2, -0.2], [0.4, 1.4, 0.4], '#4a3a2a'), K([-1.2, -1.6, -1.2], [2.4, 0.5, 2.4], '#4a3a2a'), K([-0.9, -3.4, -0.9], [1.8, 1.9, 1.8], '#ffc34a', { e: 1, g: 0.05 }), K([-1.2, -3.8, -1.2], [2.4, 0.5, 2.4], '#4a3a2a')])] : []); };
      return kemik('kok', [0, 7.4, 0], [K([-3.3, -2.6, -3], [6.6, 6, 6], B, { g: 0.03, on: ['.......', '.......', '.k...k.', '.k...k.', 'p.....p', '...k...'] }), K([-2.8, 3.3, -2.5], [5.6, 1.2, 5], B, { g: 0.03 })], [
        kol('S'), kol('D'), kemik('et1', [0, -2.5, 0], [K([-3.1, -1.8, -2.8], [1.9, 2, 5.4], B), K([1.2, -1.8, -2.8], [1.9, 2, 5.4], B), K([-1.2, -1, -2.7], [2.4, 1.2, 5.2], S)], [kemik('et2', [0, -1.6, -0.6], [K([-2.8, -1.4, -2], [1.3, 1.6, 2.4], S), K([1.5, -1.4, -2], [1.3, 1.6, 2.4], S), K([-0.7, -1, -1.6], [1.4, 1.8, 1.8], S)])])]);
    },
    can(t, b) { b.kok.p[1] = 7.6 + sin(t * 1.8) * 1; b.kok.r = [6 + sin(t * 1.8) * 4, sin(t * 0.9) * 14, sin(t * 1.3) * 5]; b.kolS.r = [-36 + sin(t * 1.8) * 12, 0, -24]; b.kolD.r = [-30 + sin(t * 1.8 + 1) * 8, 0, 18]; b.fener.r = [30 - sin(t * 1.8 + 1) * 8, 0, -18 + sin(t * 2.4) * 10]; b.et1.r = [10 + sin(t * 2.2) * 8, 0, 0]; b.et2.r = [12 + sin(t * 2.2 - 0.8) * 12, 0, 0]; }
  };

  PET.tekboynuz = {
    ad: 'Gökçe', tur: 'Tekboynuz', grup: 'fantastik', yer: 'yurur', boy: 18, pal: { k: '#2a2340', w: '#ffffff', p: '#ffb9d6' },
    kur() {
      const B = '#fbf7ff', P = '#ff8cc6', M = '#a77cf0', V = '#6cc4f5', bk = bacakAl(1.8, 3.6, '#efe7fb', '#f2c14a');
      return kemik('kok', [0, 5.6, 0], [K([-2.6, -2, -4.6], [5.2, 4.8, 8.8], B, { g: 0.03 })], [
        kemik('kafa', [0, 2, 3.2], [K([-1.6, -1.4, -1], [3.2, 5.4, 3], B, { g: 0.03 }), K([-2.5, 3, -1.4], [5, 4.6, 5], B, { g: 0.03, on: ['.....', '.....', 'w...w', 'k...k', '.....'], sag: ['.....', '.....', '...kk', '...kw', '.....'], sol: ['.....', '.....', 'kk...', 'wk...', '.....'] }), K([-1.8, 2.8, 3.4], [3.6, 2.6, 1.8], '#ffd9ea', { on: ['....', 'k..k', '....'] }),
          ...cift(K([-2.4, 7.4, -0.8], [1.2, 1.8, 1], B), K([-2.2, 7.6, 0], [0.8, 1.2, 0.4], '#ffb9d6')), K([-0.7, 7.4, 1.6], [1.4, 1.4, 1.4], '#ffd768', isik), K([-0.5, 8.7, 1.8], [1, 1.5, 1], '#ffe08a', isik), K([-0.3, 10.1, 2], [0.6, 1.4, 0.6], '#fff0b3', isik),
          K([-1.2, 7.3, -0.6], [2.4, 1.1, 2], P), K([-0.9, 5, -2.5], [1.8, 3.2, 1.4], P), K([-0.9, 2.2, -2.5], [1.8, 3, 1.6], M), K([-0.9, -0.4, -2.2], [1.8, 2.8, 1.5], V)]),
        bk('b1', -1.6, 2.8, -2), bk('b2', 1.6, 2.8, -2), bk('b3', -1.6, -3.2, -2), bk('b4', 1.6, -3.2, -2),
        kemik('kuy1', [0, 2, -4.4], [K([-0.9, -0.9, -2.2], [1.8, 1.8, 2.6], P)], [kemik('kuy2', [0, 0, -2], [K([-1.1, -1.1, -2.6], [2.2, 2.2, 3], M)], [kemik('kuy3', [0, 0, -2.4], [K([-0.9, -0.9, -2.6], [1.8, 1.8, 2.9], V)])])])]);
    },
    can(t, b) { yuru(5, 22, 5.6, 0.5)(t, b); b.kafa.r = [4 + sin(t * 1.3) * 4, sin(t * 0.8) * 14, 0]; b.kuy1.r = [-34, sin(t * 2.2) * 10, 0]; b.kuy2.r = [-18, sin(t * 2.2 - 0.6) * 12, 0]; b.kuy3.r = [-8, sin(t * 2.2 - 1.2) * 14, 0]; }
  };

  const adim = (t, b) => { const s = sin(t * 6); b.kok.p[1] = Math.abs(s) * 0.6; b.kolS.r = [-s * 34, 0, -6]; b.kolD.r = [s * 34, 0, 6]; b.bacS.r = [s * 32, 0, 0]; b.bacD.r = [-s * 32, 0, 0]; b.kafa.r = [0, sin(t * 0.9) * 14, sin(t * 3) * 3]; if (b.pelerin) b.pelerin.r = [20 + sin(t * 3) * 8, 0, 0]; };
  PET.mini = {
    ad: 'Mini sen', tur: 'Kendi skinin', grup: 'kahraman', yer: 'yurur', boy: 18, can: adim,
    kur(skin) {
      const S = SKIN[skin] || SKIN.kcz, d = dokular[skin] || (dokular[skin] = coz(S.d)), ko = S.ince ? 3 : 4;
      const p = (n, piv, a, s, uv, kat, olcu, bu, k) => kemik(n, piv, [[uv, 0], [kat, bu]].map(([u, e]) => ({ a: a.map((v) => v - e), s: s.map((v) => v + 2 * e), uv: u, olcu, d })), k);
      return kemik('kok', [0, 0, 0], [], [p('govde', [0, 0, 0], [-2.7, 4, -1.6], [5.4, 5.2, 3.2], [16, 16], [16, 32], [8, 12, 4], 0.2), p('kafa', [0, 9, 0], [-4, 0, -4], [8, 8, 8], [0, 0], [32, 0], [8, 8, 8], 0.45),
        p('kolS', [-2.8, 8.6, 0], [-1.9, -4.4, -1.2], [1.9, 5, 2.4], [40, 16], [40, 32], [ko, 12, 4], 0.18), p('kolD', [2.8, 8.6, 0], [0, -4.4, -1.2], [1.9, 5, 2.4], [32, 48], [48, 48], [ko, 12, 4], 0.18),
        p('bacS', [-1.35, 4.2, 0], [-1.3, -4.2, -1.4], [2.6, 4.4, 2.8], [0, 16], [0, 32], [4, 12, 4], 0.15), p('bacD', [1.35, 4.2, 0], [-1.3, -4.2, -1.4], [2.6, 4.4, 2.8], [16, 48], [0, 48], [4, 12, 4], 0.15)]);
    }
  };
  // Özgün mini kahramanlar: kimsenin karakteri değil
  const kahraman = (ad, tur, o) => ({
    ad, tur, grup: 'kahraman', yer: 'yurur', boy: 18, pal: { k: '#17151c', w: '#ffffff', ...o.pal }, can(t, b) { adim(t, b); if (o.can) o.can(t, b); },
    kur() {
      const uz = (n, x) => { const s = x < 0 ? -1 : 1; return n === 'kol' ? kemik('kol' + (s < 0 ? 'S' : 'D'), [s * 2.8, 8.6, 0], [K(s < 0 ? [-1.9, -2.6, -1.2] : [0, -2.6, -1.2], [1.9, 3.2, 2.4], o.kol || o.govde), K(s < 0 ? [-2.1, -4.5, -1.4] : [-0.1, -4.5, -1.4], [2.2, 2.2, 2.8], o.eldiven)]) : kemik('bac' + (s < 0 ? 'S' : 'D'), [s * 1.35, 4.2, 0], [K([-1.3, -2.4, -1.4], [2.6, 2.6, 2.8], o.bacak || o.govde), K([-1.4, -4.2, -1.5], [2.8, 2.1, 3.3], o.cizme)]); };
      return kemik('kok', [0, 0, 0], [K([-2.7, 4, -1.6], [5.4, 5.2, 3.2], o.govde, { on: o.gogus }), K([-2.8, 4, -1.7], [5.6, 0.9, 3.4], o.kemer), K([-0.7, 3.9, 1.5], [1.4, 1.1, 0.5], ALTIN)], [
        kemik('kafa', [0, 9, 0], [K([-4, 0, -4], [8, 8, 8], o.ten, { on: o.yuz, arka: o.ense, sag: o.yan, sol: o.yan && ayna(o.yan), ust: o.tepe, g: 0.04 }), ...(o.bas || [])], o.basKemik ? o.basKemik() : []), uz('kol', -1), uz('kol', 1), uz('bac', -1), uz('bac', 1),
        ...(o.pel ? [kemik('pelerin', [0, 9, -1.8], [K([-3, -7.4, -0.5], [6, 7.6, 0.6], o.pel), K([-2.9, -0.6, 0], [5.8, 0.9, 0.5], o.pel)])] : [])]);
    }
  });
  const dolu = (c) => Array(8).fill(c.repeat(8));
  PET.yildirim = kahraman('Yıldırım', 'Hız kahramanı', { ten: '#e8b48c', govde: '#f5c22e', eldiven: '#26283a', cizme: '#26283a', bacak: '#30334a', kemer: '#26283a', pel: '#26283a', pal: { m: '#30334a', y: '#f5c22e', h: '#5a3620', c: '#4fd8ff', s: '#c98f68' },
    gogus: ['...kk.', '..kk..', '.kkkk.', '...kk.', '..kk..', '......'], yuz: ['hhhhhhhh', 'hhyhhhhh', 'mmmmmmmm', 'mwcmmcwm', 'mmmmmmmm', '........', '..skks..', '........'], yan: ['hhhhhhhh', 'hhhhhhhh', 'mmmmmmmm', 'mmmmmmmm', 'hhhmmmmm', 'hhh.....', '........', '........'], ense: ['hhhhhhhh', 'hhhhhhhh', 'mmmmmmmm', 'mmmmmmmm', 'hhhhhhhh', 'hhhhhhhh', '.hhhhhh.', '........'], tepe: dolu('h'),
    bas: [K([-4.2, 7.4, -3.6], [8.4, 1.4, 7.4], '#5a3620', { g: 0.12 }), K([-2.8, 8.6, -1], [5.2, 1.3, 4.6], '#6b4226', { g: 0.12 }), K([-1, 9.6, 1.4], [3, 1.2, 2.4], '#7a4d2e'), ...cift(K([-4.9, 4, -1.4], [1, 1.6, 3], '#f5c22e'), K([-5, 5.4, -3], [0.8, 1.6, 2.4], '#f5c22e'))] });
  PET.kuzgun = kahraman('Kuzgun', 'Gecenin koruyucusu', { ten: '#262433', govde: '#2f2c40', eldiven: '#6d3fc0', cizme: '#1d1b27', kemer: '#6d3fc0', pel: '#1d1b27', pal: { v: '#b58cff', t: '#d9a380', p: '#6d3fc0', s: '#b37f5e' },
    gogus: ['p....p', 'vv..vv', '.vvvv.', '..vv..', '......'], yuz: ['........', '...pp...', '..pppp..', '.vv..vv.', '.vv..vv.', '........', '.tttttt.', '.ttsstt.'], yan: ['........', '........', '........', '......p.', '........', '........', '.......t', '.......t'],
    bas: [K([-4.3, 5.4, 3.6], [8.6, 1.2, 1.4], '#1d1b27'), K([-1, 3, 3.9], [2, 2.6, 2], '#e0a63a'), K([-0.7, 2.4, 4.6], [1.4, 1, 1.6], '#c58a24'), ...cift(K([-4.8, 5, -4.2], [1, 2.6, 6], '#6d3fc0'), K([-5.2, 6.6, -5.6], [1, 2.2, 5], '#7d4fd0'))] });
  PET.ayaz = kahraman('Ayaz', 'Buz kahramanı', { ten: '#f0cdb4', govde: '#3f9bd8', eldiven: '#f4fbff', cizme: '#f4fbff', bacak: '#2b6ea8', kemer: '#f4fbff', pel: '#bfe8fa', pal: { h: '#e6f6ff', g: '#b5dcf0', b: '#2f86d0', l: '#d8788a', i: '#9fe4ff' },
    gogus: ['w.ii.w', '.wiiw.', 'iiwwii', '.wiiw.', '..ii..'], yuz: ['hhhhhhhh', 'hhhhhhhh', 'hg....gh', 'hwb..bwh', 'hkb..bkh', 'hl....lh', 'h..ll..h', 'h......h'], yan: ['hhhhhhhh', 'hhhhhhhh', 'hhhhhhhh', 'hghhghhh', 'hhhghh.h', 'hhhhh..h', 'hghhh..h', 'hhhhh..h'], ense: ['hhhhhhhh', 'hghhhghh', 'hhhhhhhh', 'hhghhhgh', 'hhhhhhhh', 'hghhghhh', 'hhhhhhhh', 'hhhghhhh'], tepe: dolu('h'),
    bas: [K([-4.3, 6.8, -4.3], [8.6, 1.6, 8.6], '#e6f6ff', { g: 0.05 }), ...cift(K([-5, -2.6, -2.4], [1.4, 8, 3.4], '#d4eefb'), K([-5.1, -3.4, -2.6], [1.6, 1.2, 3.8], '#3f9bd8'), K([-3, 8.2, 2.8], [1.2, 1.8, 1], '#8fdcff', isik)), K([-0.7, 8.2, 2.8], [1.4, 3, 1], '#c9f1ff', isik), K([-3.6, 7.7, 2.7], [7.2, 0.9, 1.2], '#5cc2ee', isik)] });
  PET.pars = kahraman('Pars', 'Orman kahramanı', { ten: '#f0962e', govde: '#f0962e', eldiven: '#fff1da', cizme: '#fff1da', kemer: '#2f8a4a', pal: { a: '#fff1da', g: '#4fd06a', p: '#e77b86', o: '#c96f16' }, pel: '#2f8a4a',
    gogus: ['k.aa.k', '.aaaa.', 'kaaaak', '.aaaa.', 'kaaaak'], yuz: ['.k.kk.k.', '...kk...', '........', 'k.gk.gkk'.replace('k.gk.gkk', 'kkg..gkk'), '.kg..gk.', 'kaapp aak'.replace('kaapp aak', 'kaappaak'), 'aaakkaaa', '.aaaaaa.'], yan: ['..k..k..', '..k..k..', '.....k..', 'kk......', '..kk..kk', 'kk......', '..kk..aa', '........'], ense: ['..k..k..', 'kkkkkkkk', '........', '.kkkkkk.', '........', 'kkkkkkkk', '........', '.kkkkkk.'], tepe: ['.k.kk.k.', '...kk...', '.k....k.', '...kk...', '.k.kk.k.', '........', '.k.kk.k.', '...kk...'],
    bas: [...cift(K([-4.3, 7.4, -0.8], [2.8, 2.4, 1.6], '#f0962e', { on: ['...', '.p.'] })), K([-1.6, 1, 3.9], [3.2, 2, 0.8], '#fff1da', { on: ['.pp.', '.kk.'] })] });
  PET.celik = kahraman('Çelik', 'Robot kahraman', { ten: '#c9d1da', govde: '#3b6fc4', kol: '#c9d1da', eldiven: '#3b6fc4', cizme: '#3b6fc4', bacak: '#c9d1da', kemer: '#2a3240', pal: { c: '#58f0ff', d: '#1b2230', b: '#3b6fc4', s: '#9aa5b3', r: '#ff5a4c' },
    gogus: ['s.dd.s', '.dccd.', '.dccd.', 's.dd.s', '......'], yuz: ['bbb..bbb', 'bb....bb', '.dddddd.', 'dccddccd', 'dccddccd', '.dddddd.', '..s..s..', '.ssssss.'], yan: ['bbb.....', 'bb......', '......dd', '..ss..dd', '..ss..dd', '........', '........', 'ssssssss'], tepe: ['bbb..bbb', 'bbb..bbb', 'bbb..bbb', 'bbb..bbb', 'bbb..bbb', 'bbb..bbb', 'bbb..bbb', 'bbb..bbb'],
    bas: [...cift(K([-5.2, 2.4, -1.4], [1.3, 3.2, 2.8], '#3b6fc4'), K([-5.5, 3.2, -0.6], [0.5, 1.4, 1.2], '#58f0ff', isik)), K([-0.8, 7.8, -3.6], [1.6, 1.4, 7], '#ff5a4c')] });
  PET.kor2 = kahraman('Harlı', 'Ateş kahramanı', { ten: '#d99a72', govde: '#a82420', eldiven: '#ffb02e', cizme: '#2a1a1c', bacak: '#3a2022', kemer: '#ffb02e', pal: { r: '#ff5a1f', o: '#ff9a2e', y: '#ffd95a', m: '#7d1512', s: '#b67a55' },
    gogus: ['m.yy.m', '..yo..', '.yooy.', '.oroo.', '..rr..'], yuz: ['rorroror', 'r.rr.ror', 'mmmmmmmm', 'mwymmywm', 'mmmmmmmm', '........', '..skks..', '........'], yan: ['rorrorro', 'rrorrror', 'mmmmmmmm', 'mmmmmmmm', 'rrrmmmmm', 'rr......', '........', '........'], ense: ['rorrorro', 'rrorrror', 'mmmmmmmm', 'mmmmmmmm', 'rrrrrrrr', 'rrorrorr', '.rrrrrr.', '........'], tepe: dolu('r'),
    basKemik: () => [kemik('alev', [0, 7.6, 0], [K([-4.2, 0, -4.2], [8.4, 1.6, 8.2], '#ff5a1f', { g: 0.14, e: 1 }), K([-3.4, 1.4, -3.2], [6.6, 1.8, 6], '#ff7d24', { g: 0.12, e: 1 })], [kemik('al1', [-1.6, 3, 0.6], [K([-1, 0, -1.2], [2, 2.4, 2.4], '#ffa52e', isik), K([-0.5, 2.2, -0.6], [1, 1.4, 1.2], '#ffe27a', isik)]), kemik('al2', [1.5, 3, -0.8], [K([-1.1, 0, -1.3], [2.2, 3.4, 2.6], '#ff9a2e', isik), K([-0.6, 3.2, -0.7], [1.2, 1.6, 1.4], '#ffe27a', isik)]), kemik('al3', [0.4, 3, 2], [K([-0.8, 0, -0.8], [1.6, 1.5, 1.6], '#ffd95a', isik)])])],
    can(t, b) { b.al1.r = [sin(t * 7) * 8, 0, 6 + sin(t * 5) * 8]; b.al2.r = [sin(t * 6 + 1) * 8, 0, -4 + sin(t * 5.5) * 8]; b.al3.p[1] = 3 + sin(t * 8) * 0.4; } });
  PET.komur.grup = PET.boncuk.grup = PET.tik.grup = 'fantastik'; PET.pamuk.grup = PET.karabas.grup = PET.marti.grup = 'hayvan';

  const pel = (ad, c, pal, m) => ({ ad, tur: 'pelerin', yer: 'sirt', pal, kur: () => pelerin(c, m), can: salla });
  Object.assign(TAKI, {
    kral: { ad: 'Kral pelerini', tur: 'pelerin', yer: 'sirt', pal: { y: ALTIN, w: '#f6f1e6', k: '#2a2226', d: '#8c1c28' }, can: salla, kur() { const k = pelerin('#a82231', ['wwkwwwwkww', 'wwwwkwwwww', 'd..d..d..d', '..........', '..y.yy.y..', '..yyyyyy..', '...yyyy...', '..........', 'd..d..d..d', '..........', '..........', '..........', 'd..d..d..d', 'yyyyyyyyyy', 'wkwwwkwwkw', 'wwwkwwwwww']); k.b.push(K([-5.4, -2, -1.5], [10.8, 2.6, 2.1], '#f6f1e6', dort(['..k....k..', '....k.....'], { g: 0.1 }))); return k; } },
    ayyildiz: pel('Ay yıldız pelerini', '#c8202c', { w: '#ffffff', k: '#a81a25' }, ['..........', '..........', '..wwww....', '.www......', '.ww.......', '.ww....w..', '.ww...www.', '.ww....w..', '.www......', '..wwww....', '..........', '..........', '..........', '.k..k..k..', 'kkkkkkkkkk', 'kkkkkkkkkk']),
    kamuflaj: pel('Kamuflaj pelerini', HAKI, KAMU, desen(10, 16, 2.4)),
    buz: pel('Buz pelerini', '#2f78b4', { w: '#f2fbff', a: '#8fd4f2', k: '#1f5a8e' }, ['kkkkkkkkkk', '..........', '....ww....', '.a..ww..a.', '..w.ww.w..', '...wwww...', '.wwwwwwww.', '...wwww...', '..w.ww.w..', '.a..ww..a.', '....ww....', '..........', 'a...a....a', 'aa.aaa..aa', 'waaawaaaaw', 'wwawwwawww']),
    simsek: pel('Şimşek pelerini', '#20242f', { y: '#ffd83d', o: '#ff9d1f', k: '#2d3342' }, ['..........', 'k........k', '.....yyy..', '....yyy...', '....yyo...', '...yyy....', '...yyyyy..', '..oyyyyo..', '....yyo...', '....yy....', '...yyo....', '...yy.....', '..yo......', '..y.......', 'k........k', 'kkkkkkkkkk']),
    galaksi: pel('Galaksi pelerini', '#1a1238', { p: '#6a2fa0', m: '#c04fc9', w: '#ffffff', b: '#3153b8', y: '#ffe9a8' }, ['w......w..', '...w......', '.......bb.', '.w...bbb..', '....bbp..w', '...bppp...', '..bppmp...', '.bppmwmp..', '..pmwwmpb.', '..pmmmppb.', 'w..pmppb..', '...ppbb...', '..bbb...w.', '.bb.......', '.....y....', 'w.......w.']),
    kuru: pel('Korsan pelerini', '#1b1a20', { w: '#efe8d8', r: '#a32828' }, ['rrrrrrrrrr', '..........', '...wwww...', '..wwwwww..', '..w..w..w.'.replace('w..w..w.', 'w.ww.w..'), '..w.ww.w..', '..wwwwww..', '...wwww...', '...w..w...', '.w......w.', '..ww..ww..', '....ww....', '..ww..ww..', '.w......w.', '..........', 'rrrrrrrrrr']),
    neon: pel('Neon pelerini', '#14121f', { c: '#35e6ff', m: '#ff3fa4', k: '#241f38' }, ['cccccccccc', '..........', '....mm....', '...m..m...', '..m.cc.m..', '.m.c..c.m.', 'm.c....c.m', '.c..mm..c.', 'c..m..m..c', '..m....m..', '.m..cc..m.', 'm..c..c..m', '..c....c..', '.c......c.', 'k.k.k.k.k.', 'mmmmmmmmmm']),
  });
  /* Özel gün parçaları: launcher sadece o günlerde açar (alan: gun) */
  const balon = (n, x, y, z, c, a) => kemik(n, [x, y, z], [K([-0.15, -9, -0.15], [0.3, 9, 0.3], '#e8e4da', { g: 0 }), K([-0.5, -0.5, -0.5], [1, 0.6, 1], a), K([-1.5, 0, -1.5], [3, 1, 3], c), K([-2.2, 0.8, -2.2], [4.4, 4, 4.4], c, { on: ['w..', '...', '...'], g: 0.05 }), K([-1.5, 4.6, -1.5], [3, 0.8, 3], c)]);
  const gunlu = (gun, l) => { for (const [k, v] of Object.entries(l)) TAKI[k] = Object.assign(v, { gun }); };
  gunlu('dogum', {
    parti: sapka('Parti şapkası', () => bas('par', [K([-3.9, 7.4, -3.9], [7.8, 1, 7.8], '#ffd24a'), K([-3.4, 8.3, -3.4], [6.8, 1.8, 6.8], '#ff4f7b', dort(['.w...c.', '...y...'])), K([-2.5, 10, -2.5], [5, 1.8, 5], '#38b6ff', dort(['..w..', 'y...w'])), K([-1.5, 11.7, -1.5], [3, 1.6, 3], '#ff4f7b', dort(['.y.', 'w..']))],
      [kemik('pon', [0, 13.2, 0], [K([-1.1, 0, -1.1], [2.2, 2, 2.2], '#fff3c4', { g: 0.12 })])]), { pal: { w: '#ffffff', y: '#ffe066', c: '#9be7ff' }, can(t, b) { b.pon.r = [0, t * 30, sin(t * 3) * 6]; } }),
    balonlar: { ad: 'Uçan balonlar', tur: 'sirt', yer: 'sirt', boy: 30, pal: { w: '#ffffff' }, kur: () => kemik('bl', [0, 0, 0], [K([-1.2, -5, -1.6], [2.4, 2.4, 1.6], '#ffd24a')], [balon('b1', -8, 3, -3, '#ff4f7b', '#d93762'), balon('b2', 8, 4.5, -3, '#38b6ff', '#1f93d8'), balon('b3', 2, 6.5, -6, '#ffd24a', '#e0ad1c')]),
      can(t, b) { b.b1.r = [sin(t * 1.3) * 4, 0, 30 + sin(t) * 4]; b.b2.r = [sin(t * 1.1 + 1) * 4, 0, -30 + sin(t * 1.2) * 4]; b.b3.r = [-4 + sin(t * 1.4) * 4, 0, sin(t * 0.9) * 5]; } },
  });
  gunlu('yilbasi', {
    noel: sapka('Yılbaşı şapkası', () => bas('noe', [K([-5, 5.6, -5], [10, 2.4, 10], '#f7f4ee', { g: 0.1 }), K([-4.5, 7.9, -4.5], [9, 2.4, 9], '#c9252d')], [kemik('n1', [0, 10.1, 0], [K([-3.5, 0, -3.5], [7, 2.4, 7], '#d32d35')], [kemik('n2', [0, 2.1, 0], [K([-2.4, 0, -2.4], [4.8, 2.6, 4.8], '#c9252d')], [kemik('n3', [0, 2.3, 0], [K([-1.4, 0, -1.4], [2.8, 2.6, 2.8], '#b81f27'), K([-1.5, 2.3, -1.5], [3, 2.8, 3], '#ffffff', { g: 0.1 })], [], [0, 0, -42])], [0, 0, -34])], [-4, 0, -12])]), { can(t, b) { b.n3.r = [sin(t * 1.5) * 5, 0, -42 + sin(t * 1.9) * 5]; } }),
    hediye: { ad: 'Hediye çuvalı', tur: 'sirt', yer: 'sirt', boy: 18, kur: () => kemik('hed', [0, 0, 0], [K([-4.6, -13, -6.4], [9.2, 8.6, 6.2], '#a8262c', { g: 0.1 }), K([-3.8, -4.6, -5.6], [7.6, 2.4, 4.8], '#b82f35', { g: 0.1 }), K([-4.1, -3, -5.9], [8.2, 1, 5.4], ALTIN), K([-3.4, -2, -5.2], [3.4, 3.6, 3.6], '#2f8f5b'), K([-2.1, -1.9, -5.4], [0.8, 3.7, 4], '#ffe9a8'), K([0.6, -2, -5], [3, 2.4, 3.2], '#3d7fd0'), K([1.7, -1.9, -5.2], [0.7, 2.5, 3.6], '#ffffff'), K([-2.6, 1.6, -3.8], [1.8, 0.8, 0.9], '#ffe9a8'), K([-0.2, 0.4, -2.2], [0.8, 5, 0.8], '#ffffff', dort(['r', 'w', 'r', 'w', 'r'])), K([-0.2, 4.8, -2.2], [2.8, 0.8, 0.8], '#d32d35')]), pal: { r: '#d32d35', w: '#ffffff' } },
    karpel: pel('Kar pelerini', '#b3242b', { w: '#ffffff', k: '#8f1b21' }, ['wwwwwwwwww', '..........', '.....w....', '..w.www.w.', '...w.w.w..', '....www...', '.wwwwwwww.'.replace('wwwwwwww', 'wwwwwwww'), '....www...', '...w.w.w..', '..w.www.w.', '.....w....', '..........', '..k....k..', '.k.k..k.k.', 'wwwwwwwwww', 'wwwwwwwwww']),
  });
  gunlu('bayram', {
    takke: sapka('Bayram takkesi', () => bas('tak', [K([-4.6, 6.4, -4.6], [9.2, 2.4, 9.2], '#f7f3e8', dort(['.g.g.g.g.', 'g.g.g.g.g'])), K([-4.2, 8.7, -4.2], [8.4, 1, 8.4], '#fffaf0'), K([-2.6, 9.6, -2.6], [5.2, 0.5, 5.2], '#e9d9a6')]), { pal: { g: '#c9a13a' } }),
    sekerlik: { ad: 'Bayram şekeri sepeti', tur: 'sirt', yer: 'sirt', boy: 17, pal: { k: '#8a5a2c' }, kur: () => kemik('sek', [0, 0, 0], [K([-4.4, -11.5, -6], [8.8, 6.4, 5.8], '#b87f45', { ...dort(['k.k.k.k.', '.k.k.k.k', 'k.k.k.k.', '.k.k.k.k']), g: 0.05 }), K([-4.8, -5.4, -6.4], [9.6, 1.3, 6.6], '#d19a5b'), ...[[-3.2, -4.4, -4.6, '#ff4f7b'], [-0.6, -3.9, -5.2, '#ffd24a'], [2, -4.4, -4.4, '#38b6ff'], [-1.9, -3.2, -3, '#6fd46a'], [0.9, -3, -2.8, '#c06bff']].flatMap(([x, y, z, c]) => [K([x, y, z], [1.9, 1.9, 1.9], c), K([x - 0.8, y + 0.5, z + 0.5], [0.8, 0.9, 0.9], '#fff6e0'), K([x + 1.9, y + 0.5, z + 0.5], [0.8, 0.9, 0.9], '#fff6e0')])]) },
  });
  gunlu('milli', {
    albayrak: pel('Al bayrak pelerini', '#d81e2c', { w: '#ffffff', k: '#b01522' }, ['..........', '..........', '..www.....', '.ww.......', '.w........', '.w....w...', '.w...www..', '.w....w...', '.ww.......', '..www.....', '..........', '..........', '..........', '.k..k..k..', 'kkkkkkkkkk', 'kkkkkkkkkk']),
    bayrakli: { ad: 'Çift bayrak', tur: 'sirt', yer: 'sirt', boy: 26, pal: { w: '#ffffff' }, kur: () => { const ay = ['..............', '...www........', '..ww..........', '..ww...w......', '..ww...w......', '...www........', '..............'];
      return kemik('cb', [0, 0, 0], [K([-2.2, -8, -1.6], [4.4, 4, 1.6], '#2b2d36'), K([-1.2, -7, -2], [2.4, 2, 0.6], ALTIN)], [-1, 1].map((s) => kemik('cb' + s, [s * 1.4, -7, -1.4], [K([-0.35, 0, -0.35], [0.7, 22, 0.7], '#d9c08a'), K([-0.7, 21.8, -0.7], [1.4, 1.4, 1.4], ALTIN)], [kemik('cf' + s, [s * 0.35, 13.6, 0], [K(s > 0 ? [0, 0, -0.2] : [-10, 0, -0.2], [10, 7, 0.4], '#d81e2c', { on: ay, arka: ay, g: 0.03 })])], [-4, 0, s * -26]))); },
      can(t, b) { b['cf1'].r = [0, sin(t * 2.2) * 12, 0]; b['cf-1'].r = [0, sin(t * 2.2 + 1) * 12, 0]; } },
  });
  gunlu('cadi', {
    balkabak: sapka('Balkabağı kafa', () => bas('bal', [K([-5, -0.6, -5], [10, 9.2, 10], '#e8791c', { g: 0.05, sag: ['.k..k..k..'], sol: ['.k..k..k..'], arka: ['.k..k..k..'], on: ['..........', '..........', '.yy....yy.', '.yyy..yyy.', '..........', '....yy....', '.y......y.', '.yy.yy.yy.', '..yyyyyy..', '..........'] }), K([-4.2, 8.5, -4.2], [8.4, 0.9, 8.4], '#f08a2c'), K([-1, 9.2, -1], [2, 2.6, 2], '#4f7a34'), K([0.6, 11, -0.8], [1.8, 1, 1.6], '#5d8c3e')]), { tam: 1, pal: { k: '#c45f10', y: '#ffe27a' } }),
    yarasa: { ad: 'Yarasa kanadı', tur: 'sirt', yer: 'sirt', boy: 20, pal: { k: '#17131f' }, kur: () => { const z = ['kkkkkkkkkkkk', 'k..k...k...k', 'k..k...k...k', 'k..k...k...k', 'k..k...k..kk', 'kk.k..kk._k_', '_kkkk_kk__k_', '__k___k_____'];
      return kemik('yr', [0, 0, 0], [K([-1.4, -5, -1], [2.8, 4, 1.2], '#2c2438')], [kemik('yS', [-1.2, -2, -0.6], [K([-12, 0, -0.6], [12, 1.1, 1.2], '#2c2438'), K([-12, -8.6, -0.2], [12, 9, 0.5], '#4b3a63', { on: ayna(z), arka: z, ...INCE })]), kemik('yD', [1.2, -2, -0.6], [K([0, 0, -0.6], [12, 1.1, 1.2], '#2c2438'), K([0, -8.6, -0.2], [12, 9, 0.5], '#4b3a63', { on: z, arka: ayna(z), ...INCE })])]); },
      can(t, b) { const c = sin(t * 3) * 14; b.yS.r = [0, 22 + c, -10]; b.yD.r = [0, -22 - c, 10]; } },
  });
  /* ---------- 2027 aksesuarları ---------- */
  Object.assign(TAKI, {
    asci: sapka('Aşçı şapkası', () => bas('asc', [K([-4.7, 6, -4.7], [9.4, 3.2, 9.4], '#f4f5f7', dort(['.........', '.........', 'kkkkkkkkk'], { g: 0.03 })), K([-5.6, 9.1, -5.4], [11.2, 3.2, 10.8], '#ffffff', dort(['...........', '..k..k..k..', '..k..k..k..'], { g: 0.03 })), K([-4.7, 12.2, -4.5], [9.4, 1.5, 9], '#fafbfd', { g: 0.03 })]), { pal: { k: '#dde1e8' } }),
    cicek: sapka('Çiçek tacı', () => { const c = ['#ff8fb8', '#ffffff', '#ffc94a', '#b48cff'], l = [[-4.5, 3.6], [-1.7, 4.9], [1.7, 4.9], [4.5, 3.6], [5, 0], [4.5, -3.6], [0, -4.9], [-4.5, -3.6], [-5, 0]];
      return bas('cic', [K([-4.8, 6.4, 4], [9.6, 1, 0.9], '#4f8f3a'), K([-4.8, 6.4, -4.9], [9.6, 1, 0.9], '#4f8f3a'), ...cift(K([-4.9, 6.4, -4.6], [0.9, 1, 9.2], '#5aa042')), ...l.flatMap(([x, z], i) => { const on = Math.abs(z) > 4.5, yan = Math.abs(x) >= 4.9; return [K([x - (yan ? 0.6 : 1.3), 5.7, z - (on ? 0.6 : 1.3)], [yan ? 1.2 : 2.6, 2.4, on ? 1.2 : 2.6], c[i % 4], { g: 0.05 }), K([x - (yan ? 0.9 : 0.5), 6.4, z - (on ? 0.9 : 0.5)].map((v, j) => j === 1 ? 6.5 : v), [yan ? 1.8 : 1, 0.9, on ? 1.8 : 1], c[i % 4] === '#ffc94a' ? '#c9762a' : '#ffd84a')]; })]); }),
    kurbere: sapka('Kurbağa bere', () => bas('krb', [K([-4.9, 5.6, -4.9], [9.8, 1.9, 9.8], '#58a53c', dort(['.k.k.k.k.k'], { g: 0.05 })), K([-4.7, 7.4, -4.7], [9.4, 2.4, 9.4], '#74c552', { g: 0.05, on: ['.........', 'p.......p', '...kkk...'].slice(0, 3) }), K([-3.8, 9.7, -3.8], [7.6, 1, 7.6], '#7dce5a'), ...cift(K([-4.3, 9.4, 0.8], [3.2, 2.8, 3], '#74c552', { on: ['www', 'wdd', 'wdd'] }))]), { pal: { k: '#3f7d2a', w: '#ffffff', d: '#1a1f16', p: '#ff9fae' } }),
    kedikulak: sapka('Kedi kulaklık', () => bas('kdk', [K([-5.2, 8.6, -1.2], [10.4, 1.3, 2.4], '#2b2d3a'), ...cift(K([-5.6, 4.5, -1], [1, 5, 2], '#2b2d3a'), K([-6.5, 1.6, -2.2], [2, 4.6, 4.4], '#343748'), K([-4.9, 1.9, -1.9], [0.5, 4, 3.8], '#17181f'), K([-7, 2.5, -1.3], [0.6, 2.8, 2.6], '#ff7ac0', isik), K([-4.9, 9.8, -0.8], [3.4, 1.4, 1.6], '#2b2d3a'), K([-4.5, 11.1, -0.8], [2.4, 1.2, 1.6], '#2b2d3a'), K([-4.1, 12.2, -0.7], [1.3, 1.1, 1.4], '#2b2d3a'), K([-4.2, 10, 0.7], [2, 1.2, 0.4], '#ff7ac0', isik), K([-3.9, 11.1, 0.7], [1.2, 0.9, 0.4], '#ff7ac0', isik)), K([-6, 1.2, 1.6], [0.7, 0.8, 4], '#17181f'), K([-5.8, 0.9, 5.2], [2.4, 1.2, 1], '#ff7ac0', isik)])),
    kalpgoz: maske('Kalp gözlük', () => bas('klp', [K([-1, 4, 4.6], [2, 0.7, 0.6], '#c21f4a'), ...cift(K([-4.6, 1.8, 4.5], [4, 3.6, 0.8], '#f23a68', { on: ['_rr_rr_', 'rwrrrrr', 'rrrrrrr', '_rrrrr_', '__rrr__', '___r___'].map((s) => s.replace(/r/g, '.')), arka: ['_.._.._', '.......', '.......', '_....._', '__...__', '___.___'], sag: ['_'], sol: ['_'], ust: ['_'], alt: ['_'], g: 0 }), K([-4.9, 4.2, -2.4], [0.4, 0.8, 7], '#c21f4a'))]), { pal: { w: '#ffd0dc' } }),
    pikselgoz: maske('Piksel gözlük', () => bas('pkg', [K([-4.8, 4.4, 4.5], [9.6, 0.95, 0.8], '#0f1014'), ...cift(K([-4.3, 3.5, 4.5], [3.9, 0.95, 0.8], '#0f1014', { on: ['w.w.'], g: 0 }), K([-4.3, 2.6, 4.5], [3.9, 0.95, 0.8], '#0f1014', { on: ['.w..'], g: 0 }), K([-3.4, 1.7, 4.5], [2.1, 0.95, 0.8], '#0f1014'), K([-4.9, 4.4, -2.4], [0.4, 0.95, 7], '#0f1014'))]), { pal: { w: '#ffffff' } }),
    kelebek: sirt('Kelebek kanadı', () => {
      const u = ['___kkkkkk___', '__kbbbbbbkk_', '_kbbwwbbbbbk', 'kbbbwwbbbwbk', 'kbccbbbbbbbk', 'kbcccbbbwbk_', 'kbbcccbbbbk_', '_kkbbbbbkk__'], a = ['kkbbbbkk', 'kbbcccbk', 'kbccwcbk', '_kbccbbk', '_kbbbbk_', '__kkkk__'];
      const kan = (s) => { const U = s < 0 ? ayna(u) : u, A = s < 0 ? ayna(a) : a; return kemik('ke' + s, [s * 0.8, -4, -0.8], [K(s < 0 ? [-12, -1, -0.2] : [0, -1, -0.2], [12, 8, 0.5], '#3f8df0', { on: U, arka: ayna(U), ...INCE, ust: ['_'], g: 0.03 }), K(s < 0 ? [-8.6, -7, -0.25] : [0.6, -7, -0.25], [8, 6, 0.5], '#3f8df0', { on: A, arka: ayna(A), ...INCE, ust: ['_'], g: 0.03 })]); };
      return kemik('kb', [0, 0, 0], [K([-0.7, -9, -1.4], [1.4, 8, 1.3], '#1a2440')], [kan(-1), kan(1)]); }, { pal: { k: '#1a2440', b: '#3f8df0', c: '#7fd0ff', w: '#ffffff' }, can(t, b) { const c = sin(t * 2.6) * 16; b['ke-1'].r = [0, -26 - c, 0]; b.ke1.r = [0, 26 + c, 0]; } }),
    kaykay: sirt('Kaykay', () => { const m = ['oooo', 'oyyo', 'ykky', 'yk.k', 'ykky', 'yk.k', 'ykky', 'oyyo', 'oooo', 'rrrr', 'rrrr', 'rppr', 'rppr', 'rrrr', 'oooo'];
      return kemik('ky0', [0, -6.4, -1.3], [], [kemik('ky', [0, 0, 0], [K([-2, -6.5, -0.4], [4, 13, 0.7], '#f0662e', { arka: m, on: ['kkkk'], g: 0.03 }), K([-1.7, 6.4, -0.1], [3.4, 1.7, 0.7], '#f0662e'), K([-1.7, -8.1, -0.1], [3.4, 1.7, 0.7], '#f0662e'), ...[-4.8, 3.6].flatMap((y) => [K([-1.6, y, -1.2], [3.2, 0.9, 0.9], CELIK), ...cift(K([-2.5, y - 0.4, -2], [1.1, 1.7, 1.7], '#f6f1e4', { sag: ['..', '..'], g: 0.1 }))])], [], [0, 0, 32])]); }, { pal: { o: '#ff9a3c', y: '#ffd24a', k: '#23252e', r: '#d8412f', p: '#ffffff' } }),
    ayicik: sirt('Ayıcık çanta', () => { const B = '#b9824f', D = '#9c6a3c', A = '#f0d9b4';
      return kemik('ay', [0, 0, 0], [K([-3, -11, -4.6], [6, 6, 4.2], B, { g: 0.1 }), K([-2, -10.4, -5.1], [4, 4.4, 0.7], A, { g: 0.1 }), K([-3.6, -5.4, -5], [7.2, 5.6, 4.8], B, { g: 0.1, arka: ['.......', '.......', '.k...k.', '.......', '.......'] }), K([-1.5, -5, -5.9], [3, 2.2, 1], A, { arka: ['.k.', '...'] }), K([-2, -6.2, -5.4], [4, 1.1, 0.9], '#d63b4a'), K([-0.6, -6.4, -5.8], [1.2, 1.5, 0.6], '#f2596a'), ...cift(K([-4.2, -0.8, -3.6], [2.4, 2.4, 1.6], D, { g: 0.1 }), K([-3.6, -0.3, -4], [1.2, 1.3, 0.5], A))], [-1, 1].flatMap((s) => [kemik('ak' + s, [s * 3, -6.4, -2.6], [K([-1, -3.4, -1], [2, 3.8, 2], D, { g: 0.1 })], [], [0, 0, s * 26]), kemik('ab' + s, [s * 1.7, -10.6, -4.4], [K([-1.2, -1.2, -2.2], [2.4, 2.4, 3], D, { g: 0.1 }), K([-0.8, -0.8, -2.5], [1.6, 1.6, 0.4], A)])])); }, { pal: { k: '#241812' }, can(t, b) { for (const s of [-1, 1]) { b['ak' + s].r = [sin(t * 1.8 + s) * 8, 0, s * 26]; b['ab' + s].r = [sin(t * 1.8) * 6, 0, 0]; } } }),
    sakura: { ad: 'Kiraz çiçeği pelerini', tur: 'pelerin', yer: 'sirt', pal: { d: '#6b4632', p: '#ff9cc4', w: '#ffe3ef', k: '#f47aac', g: '#f3c3d6' }, kur: () => pelerin('#fbeaf1', ['dd........', '.ddd..pp..', '...ddpkwp.', '..pp.ddpp.', '.pwkp..dd.', '..ppp...dd', '...d.pp..d', '..dd.pwp..', 'pp...pkp..', 'kwp...p...', 'pp......g.', '...g......', '........p.', '.p...g....', '......p...', 'gpgpggpgpg']), can: salla },
    okyanus: { ad: 'Okyanus pelerini', tur: 'pelerin', yer: 'sirt', pal: { w: '#f2fbff', a: '#5cc8ea', b: '#2a8cc8', c: '#1c5f9c', d: '#153f72', o: '#ff9a3c', k: '#14202c' }, kur: () => pelerin('#8fdcf0', ['..........', '..ww......', '.wwww..ww.', '..........', 'w...ww...w', 'aawwaaawwa', 'aaaaaaaaaa', 'abbaaabbaa', 'bbbbbbbbbb', 'bboobobbbb', 'bkowooobbb', 'bboobobbcc', 'ccccbccccc', 'cccccccoco', 'dcddccdooc', 'dddddddddd']), can: salla },
    // ozel: herkese açık değil, KCZ Core sahibine izin verir (240-arkadasini-getir.sql)
    dostluk: { ad: 'Dostluk pelerini', tur: 'pelerin', yer: 'sirt', ozel: 'davet', pal: { g: '#ffc94a', h: '#ff4d6d', w: '#ffd3dc', a: '#5a3420', b: '#f2c14e', k: '#14161c', s: '#e9b48c', m: '#35c98f', n: '#4d9bff' }, kur: () => pelerin('#2a2350', ['gggggggggg', '..........', '..hh..hh..', '.hwhhhhhh.', '.hhhhhhhh.', '..hhhhhh..', '...hhhh...', '....hh....', '..........', '.aaa..bbb.', '.ksk..ksk.', '.sss..sss.', 'mmmmssnnnn', '.mmm..nnn.', '.m.m..n.n.', 'gggggggggg']), can: salla },
    gunbatimi: { ad: 'Gün batımı pelerini', tur: 'pelerin', yer: 'sirt', pal: { a: '#4b2a7a', b: '#8c3a8c', c: '#d94f7c', d: '#ff7d4f', e: '#ffb04a', y: '#fff0a0', k: '#1b1230' }, kur: () => pelerin('#2e1f5e', ['..........', '.y.....y..', '....y.....', 'aaaaaaaaaa', 'abaababaab', 'bbbbbbbbbb', 'bcbbcbccbb', 'cccyyyyccc', 'ccyyyyyycc', 'dcyyyyyycd', 'ddyyyyyydd', 'ekeyyyyeke', 'kkkeeeekkk', 'kkkkeekkkk', 'kkkkkkkkkk', 'kkkkkkkkkk']), can: salla }
  });

  /* Tek tıkla giyilen takımlar */
  const TAKIM = {
    asker: { ad: 'Komando', sapka: 'migfer', maske: 'gecegorus', zirh: 'asker', sirt: 'askercanta' }, kovboy: { ad: 'Şerif', sapka: 'kovboy', zirh: 'serif', sirt: 'gitar' },
    sovalye: { ad: 'Kraliyet şövalyesi', sapka: 'sovalye', zirh: 'plaka', sirt: 'kalkan' }, samuray: { ad: 'Samuray', sapka: 'samuray', maske: 'oni', zirh: 'samurayz', sirt: 'kilic' },
    ejder: { ad: 'Ejder lordu', sapka: 'boynuz', maske: 'kurukafa', zirh: 'ejder', sirt: 'kanat' }, siber: { ad: 'Siber ajan', sapka: 'kulaklik', maske: 'vizor', zirh: 'siber', sirt: 'mekanik' },
    sokak: { ad: 'Sokak tarzı', sapka: 'kedikulak', maske: 'pikselgoz', sirt: 'kaykay' }, peri: { ad: 'Bahar perisi', sapka: 'cicek', sirt: 'kelebek' },
    uzay: { ad: 'Astronot', sapka: 'astronot', zirh: 'uzay', sirt: 'jet' }, viking: { ad: 'Viking', sapka: 'viking', zirh: 'kurk', pelerin: 'kuru' },
  };

  /* ---------- Karakter ---------- */
  function coz(b64) { const s = typeof atob === 'function' ? atob(b64) : Buffer.from(b64, 'base64').toString('binary'); const a = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) a[i] = s.charCodeAt(i); return a; }
  const dokular = {};
  function skinEkle(id, piksel, ince) { if (SKIN[id] && dokular[id] === piksel && SKIN[id].ince === !!ince) return; SKIN[id] = { ince: !!ince }; dokular[id] = piksel; delete kisiler[id]; delete onbellek['mini:' + id]; }
  function skinKutu(a, s, uv, d, bu) { const [w, h, dd] = s; bu = bu || 0; return { a: a.map((v) => v - bu), s: s.map((v) => v + 2 * bu), uv, olcu: [w, h, dd], d }; }
  const kisiler = {};
  function karakter(skin) {
    if (kisiler[skin]) { const x = kisiler[skin]; for (const q of x.yer) q.k.length = 0; x.sirt.p[2] = -2.3; return x.a; }
    const S = SKIN[skin] || SKIN.kcz, d = dokular[skin] || (dokular[skin] = coz(S.d)), ko = S.ince ? 3 : 4;
    const p = (n, piv, a, s, uv, kat, b) => kemik(n, piv, [skinKutu(a, s, uv, d), skinKutu(a, s, kat, d, b)]);
    const bas = p('bas', [0, 24, 0], [-4, 0, -4], [8, 8, 8], [0, 0], [32, 0], 0.5);
    const govde = p('govde', [0, 24, 0], [-4, -12, -2], [8, 12, 4], [16, 16], [16, 32], 0.25);
    govde.k.push(kemik('sirt', [0, 0, -2.3]));
    const a = kemik('adam', [0, 0, 0], [], [bas, govde,
      p('kolS', [-5, 22, 0], [-ko + 1, -10, -2], [ko, 12, 4], [40, 16], [40, 32], 0.25), p('kolD', [5, 22, 0], [-1, -10, -2], [ko, 12, 4], [32, 48], [48, 48], 0.25),
      p('bacS', [-2, 12, 0], [-2, -12, -2], [4, 12, 4], [0, 16], [0, 32], 0.25), p('bacD', [2, 12, 0], [-2, -12, -2], [4, 12, 4], [16, 48], [0, 48], 0.25)]);
    a.k.slice(1).forEach((q) => q.k.push(kemik('z' + q.n, [0, 0, 0])));
    kisiler[skin] = { a, sirt: govde.k[0], yer: [bas, ...a.k.slice(1).flatMap((q) => q.k)] }; return a;
  }

  /* ---------- Çizici: derinlik tamponlu, ortografik ---------- */
  const carp = (A, B) => { const r = new Array(12); for (let i = 0; i < 3; i++) for (let j = 0; j < 4; j++) r[i * 4 + j] = A[i * 4] * B[j] + A[i * 4 + 1] * B[4 + j] + A[i * 4 + 2] * B[8 + j] + (j === 3 ? A[i * 4 + 3] : 0); return r; };
  function don(p, r) { const [a, b, c] = r.map((x) => x * R), ca = cos(a), sa = sin(a), cb = cos(b), sb = sin(b), cc = cos(c), sc = sin(c);
    return [cb * cc, sa * sb * cc - ca * sc, ca * sb * cc + sa * sc, p[0], cb * sc, sa * sb * sc + ca * cc, ca * sb * sc - sa * cc, p[1], -sb, sa * cb, ca * cb, p[2]]; }
  const olcekle = (M, s) => carp(M, [s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0]);
  // yüz: [köşe, u yönü, v yönü, normal, ad] (kutunun en/boy/derinliğine göre; v aşağı)
  const YUZ = { on: [[0, 1, 1], [1, 0, 0], [0, -1, 0], [0, 0, 1]], arka: [[1, 1, 0], [-1, 0, 0], [0, -1, 0], [0, 0, -1]], sol: [[1, 1, 1], [0, 0, -1], [0, -1, 0], [1, 0, 0]], sag: [[0, 1, 0], [0, 0, 1], [0, -1, 0], [-1, 0, 0]], ust: [[0, 1, 0], [1, 0, 0], [0, 0, 1], [0, 1, 0]], alt: [[0, 0, 1], [1, 0, 0], [0, 0, -1], [0, -1, 0]] };
  const YON = [-0.42, 0.74, 0.62];
  function Tuval(w, h) { return { w, h, px: new Uint8ClampedArray(w * h * 4), z: new Float32Array(w * h) }; }
  function temizle(T) { if (T.gl) { T.gl.basla(T); return; } T.px.fill(0); T.z.fill(-1e9); }
  /** Bir yüzün tek pikseli: [renk, parlaklık] ya da null (delik). Oyundaki mod da (istemci-mod/pet-uret.mjs) bunu kullanır. */
  function piksel(b, pal, ad, harita, nu, tu, tv) {
    const ch = harita ? harita[tv][tu] : '.'; if (ch === '_') return null;
    let c = b.c, l = 1; const ph = ch !== '.' && pal && pal[ch]; if (ph) { if (ph.length > 7) l = 0.86; else c = ph; }
    if (b.g) { const r = Math.imul(tu * 73 + tv * 151 + nu * 31 + ad.length * 17 + (b.a[0] * 13 | 0), 2654435761) >>> 0; l *= 1 + (((r >>> 13) & 3) - 1.5) / 1.5 * b.g; }
    return [c, l];
  }
  function kutuCiz(T, M, b, pal, kam) {
    const [w, h, d] = b.s, o = b.uv ? b.olcu : b.os || b.s;
    for (const ad in YUZ) {
      const [ko, uy, vy, n] = YUZ[ad];
      const nx = M[0] * n[0] + M[1] * n[1] + M[2] * n[2], ny = M[4] * n[0] + M[5] * n[1] + M[6] * n[2], nz = M[8] * n[0] + M[9] * n[1] + M[10] * n[2];
      const nl = Math.hypot(nx, ny, nz) || 1;
      const V = kam.m, kz = V[8] * nx + V[9] * ny + V[10] * nz; if (kz <= 1e-4) continue;
      const nok = (x, y, z) => { const X = M[0] * x + M[1] * y + M[2] * z + M[3], Y = M[4] * x + M[5] * y + M[6] * z + M[7], Z = M[8] * x + M[9] * y + M[10] * z + M[11]; return [kam.cx + (V[0] * X + V[1] * Y + V[2] * Z) * kam.s, kam.cy - (V[4] * X + V[5] * Y + V[6] * Z) * kam.s, V[8] * X + V[9] * Y + V[10] * Z]; };
      const k0 = [b.a[0] + ko[0] * w, b.a[1] + ko[1] * h, b.a[2] + ko[2] * d], P = nok(...k0), U = nok(k0[0] + uy[0] * w, k0[1] + uy[1] * h, k0[2] + uy[2] * d), W = nok(k0[0] + vy[0] * w, k0[1] + vy[1] * h, k0[2] + vy[2] * d);
      const ux = U[0] - P[0], uY = U[1] - P[1], vx = W[0] - P[0], vY = W[1] - P[1], det = ux * vY - uY * vx; if (Math.abs(det) < 1e-3) continue;
      // Işık: kameraya göre sabit yön, yumuşak
      const lx = V[0] * nx + V[1] * ny + V[2] * nz, ly = V[4] * nx + V[5] * ny + V[6] * nz;
      let isik = 0.62 + 0.46 * Math.max(0, (lx * YON[0] + ly * YON[1] + kz * YON[2]) / nl); if (b.e) isik = Math.max(0.94, isik);
      const en = Math.abs(uy[0] * o[0] + uy[1] * o[1] + uy[2] * o[2]), bo = Math.abs(vy[0] * o[0] + vy[1] * o[1] + vy[2] * o[2]);
      const harita = b[ad], nu = harita ? harita[0].length : Math.max(1, Math.round(en)), nv = harita ? harita.length : Math.max(1, Math.round(bo));
      let su = 0, sv = 0;
      if (b.uv) { const [w0, h0, d0] = o, [u0, v0] = b.uv; [su, sv] = { on: [u0 + d0, v0 + d0], arka: [u0 + 2 * d0 + w0, v0 + d0], sag: [u0, v0 + d0], sol: [u0 + d0 + w0, v0 + d0], ust: [u0 + d0, v0], alt: [u0 + d0 + w0, v0] }[ad]; }
      const anah = ad + nu + '_' + nv, ob = b._t || (b._t = {}); let dk = ob[anah];
      if (!dk || dk.h !== harita) {
        dk = ob[anah] = { h: harita, p: new Float32Array(nu * nv * 4) }; const taban = b.c && renk(b.c);
        for (let tv = 0; tv < nv; tv++) for (let tu = 0; tu < nu; tu++) {
          const q = (tv * nu + tu) * 4, D = dk.p; if (b.uv) { const o2 = ((sv + tv) * 64 + su + tu) * 4; if (b.d[o2 + 3] >= 128) { D[q] = b.d[o2]; D[q + 1] = b.d[o2 + 1]; D[q + 2] = b.d[o2 + 2]; D[q + 3] = 1; } continue; }
          const x = piksel(b, pal, ad, harita, nu, tu, tv); if (!x) continue;
          const c = x[0] === b.c ? taban : renk(x[0]), l = x[1];
          D[q] = c[0] * l; D[q + 1] = c[1] * l; D[q + 2] = c[2] * l; D[q + 3] = 1;
        }
      }
      if (T.gl) { T.gl.yuz(P, U, W, dk, nu, nv, b.kk && ad !== 'ust' && ad !== 'alt' ? 1 - b.kk : 0, isik); continue; } // ekran kartı (cizim-gl.js)
      boya(T.px, T.z, T.w, T.h, dk.p, nu, nv, b.kk && ad !== 'ust' && ad !== 'alt' ? b.kk : 1, isik, P[0], P[1], P[2], ux, uY, U[2] - P[2], vx, vY, W[2] - P[2], det);
    }
  }
  /* Tek yüzü işlemciyle boyar. Ayrı ve küçük bir işlev: büyük kutuCiz'in içindeyken Linux'taki motor (WebKit)
     bunu hızlandıramıyor, çizim 20 kat yavaşlıyordu. */
  function boya(px, Z, TW, TH, D, nu, nv, kk, isik, p0, p1, p2, ux, uY, za, vx, vY, zb, det) {
    const x0 = Math.max(0, Math.floor(p0 + Math.min(0, ux, vx, ux + vx))), x1 = Math.min(TW - 1, Math.ceil(p0 + Math.max(0, ux, vx, ux + vx)));
    const y0 = Math.max(0, Math.floor(p1 + Math.min(0, uY, vY, uY + vY))), y1 = Math.min(TH - 1, Math.ceil(p1 + Math.max(0, uY, vY, uY + vY)));
    const k0v = 1 - kk, ua = vY / det, ub = -vx / det, va = -uY / det, vb = ux / det;
    for (let y = y0; y <= y1; y++) {
      const dy = y + 0.5 - p1, eu = ub * dy, ev = vb * dy; let bas = x0, son = x1;
      // 0 <= a*dx + e < 1
      if (Math.abs(ua) < 1e-9) { if (eu < 0 || eu >= 1) continue; }
      else { const q = -eu / ua, r = (1 - eu) / ua; bas = Math.max(bas, Math.floor(p0 + Math.min(q, r) - 0.5)); son = Math.min(son, Math.ceil(p0 + Math.max(q, r) - 0.5)); }
      if (Math.abs(va) < 1e-9) { if (ev < 0 || ev >= 1) continue; }
      else { const q = -ev / va, r = (1 - ev) / va; bas = Math.max(bas, Math.floor(p0 + Math.min(q, r) - 0.5)); son = Math.min(son, Math.ceil(p0 + Math.max(q, r) - 0.5)); }
      for (let x = bas; x <= son; x++) {
        const dx = x + 0.5 - p0, u = dx * ua + eu, v = dx * va + ev;
        if (u < 0 || v < 0 || u >= 1 || v >= 1) continue;
        const z = p2 + u * za + v * zb, i = y * TW + x; if (z <= Z[i]) continue;
        const q = ((((k0v + v * kk) * nv) | 0) * nu + ((u * nu) | 0)) * 4; if (D[q + 3] === 0) continue;
        Z[i] = z; const j = i * 4; px[j] = D[q] * isik; px[j + 1] = D[q + 1] * isik; px[j + 2] = D[q + 2] * isik; px[j + 3] = 255;
      }
    }
  }
  function agacCiz(T, k, M, ust, kam) { const pal = k.pal || ust, N = carp(M, don(k.p, k.r)); for (const b of k.b) kutuCiz(T, N, b, pal, kam); for (const c of k.k) agacCiz(T, c, N, pal, kam); }
  function adlar(k, o) { o = o || {}; o[k.n] = k; k.k.forEach((c) => adlar(c, o)); return o; }
  function kamera(T, yaw, pitch, s, oy, ox) { const a = don([0, 0, 0], [pitch, 0, 0]), b = don([0, 0, 0], [0, yaw, 0]); return { m: carp(a, b), cx: T.w / 2 + (ox || 0), cy: T.h / 2 + oy * s, s }; }
  const BIRIM = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0];
  const onbellek = {};
  function ayir(k) {
    const yuz = (b) => [0, 1, 2].flatMap((e) => [b.a[e], b.a[e] + b.s[e]]);
    k.b.forEach((q, j) => { if (q.uv) return;
      for (let d = 0; d < 8; d++) {
        const Q = yuz(q), carpan = k.b.slice(0, j).some((p) => { const P = yuz(p); return P.some((v, i) => Math.abs(v - Q[i]) < 0.03 && [0, 1, 2].every((x) => x === i >> 1 || Math.min(P[2 * x + 1], Q[2 * x + 1]) - Math.max(P[2 * x], Q[2 * x]) > 0.04)); });
        if (!carpan) break; q.a = q.a.map((v) => v - 0.04); q.s = q.s.map((v) => v + 0.08);
      } });
    k.k.forEach(ayir); return k;
  }
  // Şapkanın başladığı yükseklik: maskenin bunun üstünde kalan kısmı çizilmez
  const SINIR = { parti: 7.4, noel: 5.6, takke: 6.4, tac: 7.2, bere: 5.6, kovboy: 6.3, migfer: 5.4, komando: 5.8, viking: 5.2, buyucu: 6.2, korsan: 6.4, samuray: 5.6, silindir: 6.4, fes: 6.6, kep: 6, asci: 6, cicek: 6.4, kurbere: 5.6 };
  function kes(k, y) {
    const d = y - k.p[1]; if (k.r.some((v) => v)) { k.p[1] = Math.min(k.p[1], y - 0.5); return k; }
    k.b = k.b.filter((b) => b.a[1] < d - 0.05).map((b) => { const h = d - b.a[1]; return h >= b.s[1] ? b : { ...b, os: b.s, s: [b.s[0], h, b.s[2]], kk: h / b.s[1] }; });
    k.k.forEach((c) => kes(c, d)); return k;
  }
  function maskeModel(id, sapka) {
    const y = SINIR[sapka]; if (!y) return model(id);
    const an = id + '@' + sapka; if (onbellek[an]) return onbellek[an];
    const t = TAKI[id], k = ayir(t.kur()); if (id === 'pilot') k.p = [0, y - 7.75, 0]; else kes(k, y);
    return (onbellek[an] = { t, k, b: adlar(k) });
  }
  /* Pet renkleri: petin ana rengi (ilk sıradaki) ve onunla birlikte değişen tonlar. Göz, burun, karın gibi yerler aynı kalır. */
  const BOYA = {
    komur: 'ff8a2b e0601f ff9a3c ffe08a c8431b', pamuk: 'f4f1ea ece7dc ffffff', karabas: 'd9b67c f2e2c0 ecd7ae e6c78f ead3a6', marti: 'f6f7f8 c6ccd3 e7eaed 9aa3ad 808a95',
    boncuk: '1d3fae 16318c 3f6fe0', tik: 'ece8df e2ddd2', tavsan: 'e3c19a d8b288 c99f74', muhabbet: '8ccf4e 5fc24a 4aa63b', papagan: 'd62f2f e23a36 c22828 b32424', baykus: '9a7050 7d5840 6b4a30 8a6242',
    penguen: '2b3348 23293a', panda: '33323a 26252b', tilkicik: 'e8762c df6c24 c8571d', sincap: 'b0602f a15528 b86a36 c67a42 d48d55 c98a3c 7a3f1f', kaplumbaga: '5a9140 4c7d36 5d8a38 6aa24b 3f6a2d',
    yildirim: 'f5c22e', kuzgun: '6d3fc0 7d4fd0 b58cff', ayaz: '3f9bd8 2b6ea8 5cc2ee 2f86d0 8fdcff', pars: 'f0962e c96f16', celik: '3b6fc4', kor2: 'ff5a1f ff7d24 ff9a2e ffa52e ffb02e ffd95a a82420 7d1512',
    kapibara: 'a9774a 8f623c c79a66', aksolot: 'f7b6cb f2a3bd fde3eb f07ea2', ordek: 'ffd94a f0bf2e ffe98f', kurbaga: '6fbf4a 5aa63c 4f9a38 3c7a2c',
    dino: '42b08f 2f8f74', hayalet: 'eef2ff d5def8', tekboynuz: 'ff8cc6 a77cf0 6cc4f5 ffd9ea ffb9d6'
  };
  for (const k of Object.keys(BOYA)) BOYA[k] = BOYA[k].split(' ').map((x) => '#' + x);
  function hsl(h) { const [r, g, b] = renk(h).map((x) => x / 255), u = Math.max(r, g, b), a = Math.min(r, g, b), f = u - a, l = (u + a) / 2; return [f ? (u === r ? ((g - b) / f + 6) % 6 : u === g ? (b - r) / f + 2 : (r - g) / f + 4) * 60 : 0, f ? f / (1 - Math.abs(2 * l - 1)) : 0, l]; }
  function hex(h, s, l) { const a = s * Math.min(l, 1 - l); return '#' + [0, 8, 4].map((n) => { const k = (n + h / 30 + 12) % 12; return Math.round(255 * (l - a * Math.max(-1, Math.min(k - 3, 9 - k, 1)))).toString(16).padStart(2, '0'); }).join(''); }
  const arada = (v, a, b) => Math.max(a, Math.min(b, v));
  /** Tonlar arasındaki fark korunur: gölge gölge kalır, kor renginin sarısı yine daha açık olur */
  function boyaci(pet, hedef) {
    const l = BOYA[pet], m = hsl(l[0]), y = hsl(hedef);
    return (c) => { if (!l.includes(c)) return c; const q = hsl(c), canli = m[1] > 0.2 && q[1] > 0.2; return hex((y[0] + (canli ? (q[0] - m[0] + 540) % 360 - 180 : 0) + 360) % 360, arada(y[1] * (canli ? arada(q[1] / m[1], 0.7, 1.15) : 1), 0, 1), arada(y[2] + q[2] - m[2], 0.05, 0.96)); };
  }
  // Bazı kutular (kahramanların kulakları) tanımda bir kez üretilir: her modelin kendi kopyası olmalı
  const kopya = (k) => ({ ...k, b: k.b.map((b) => ({ ...b, _t: undefined })), k: k.k.map(kopya) });
  const boyali = []; // renk seçerken biriken modeller: en eskisi silinir
  /** id: 'tilkicik', 'mini:<skin>' ya da boyalı 'tilkicik#d63b3b' */
  function model(id) {
    if (onbellek[id]) return onbellek[id];
    const [ad, boya] = id.split('#'), [kk, sk] = ad.split(':'); let t = PET[kk] || TAKI[kk]; const k = ayir(kopya(t.kur(sk)));
    if (boya && BOYA[kk]) {
      const f = boyaci(kk, '#' + boya), gez = (q) => { for (const b of q.b) if (b.c) b.c = f(b.c); if (q.pal) q.pal = cevir(q.pal); q.k.forEach(gez); }, cevir = (p) => Object.fromEntries(Object.entries(p).map(([h, c]) => [h, h === 'w' || h === 'k' ? c : f(c)]));
      gez(k); t = Object.assign(Object.create(t), { pal: t.pal && cevir(t.pal) }); boyali.push(id); if (boyali.length > 40) delete onbellek[boyali.shift()];
    }
    return (onbellek[id] = { t, k, b: adlar(k) });
  }
  const petKimligi = (pet, r, skin) => pet === 'mini' ? 'mini:' + (skin || 'kcz') : BOYA[pet] && /^#[0-9a-f]{6}$/.test(r || '') ? pet + r : pet;

  /** Tek parça (kart resmi) */
  function parcaCiz(T, id, t, yaw, doner) {
    temizle(T);
    if (SKIN[id]) { const a = karakter(id); agacCiz(T, a, BIRIM, null, kamera(T, yaw, 8, T.h / 37, 16)); return; }
    const m = model(id); dinlen(m); if (m.t.can) m.t.can(t, m.b);
    const ek = m.t.yer === 'sirt' ? 180 : 0, an = id.split('#')[0] + '|' + T.w + 'x' + T.h + (doner ? 'd' : yaw), o = sigdir[an] || (sigdir[an] = olc(m, T, yaw + ek, doner));
    agacCiz(T, m.k, BIRIM, m.t.pal, { ...kamera(T, yaw + ek, 16, o.s, 0), cx: T.w / 2 - o.x * o.s, cy: T.h / 2 + o.y * o.s });
  }
  // Modelin ekrandaki sınırları: karta tam otursun (dönen modelde bütün açılar)
  const sigdir = {};
  function olc(m, T, yaw, doner) {
    let x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
    for (const a of doner ? [0, 45, 90, 135, 180, 225, 270, 315] : [yaw]) {
      const V = kamera(T, a, 16, 1, 0).m;
      const gez = (k, M) => { const N = carp(M, don(k.p, k.r)); for (const b of k.b) for (let i = 0; i < 8; i++) { const c = [0, 1, 2].map((q) => b.a[q] + (i >> q & 1) * b.s[q]), w = [0, 4, 8].map((q) => N[q] * c[0] + N[q + 1] * c[1] + N[q + 2] * c[2] + N[q + 3]), X = V[0] * w[0] + V[1] * w[1] + V[2] * w[2], Y = V[4] * w[0] + V[5] * w[1] + V[6] * w[2]; x0 = Math.min(x0, X); x1 = Math.max(x1, X); y0 = Math.min(y0, Y); y1 = Math.max(y1, Y); } k.k.forEach((c) => gez(c, N)); };
      gez(m.k, BIRIM);
    }
    if (doner) { const e = Math.max(-x0, x1); x0 = -e; x1 = e; }
    return { s: 0.84 * Math.min(T.w / (x1 - x0), T.h / (y1 - y0)), x: (x0 + x1) / 2, y: (y0 + y1) / 2 };
  }
  /** Giyinmiş karakter: k = { skin, pet, sapka, sirt, pelerin, yer: 'omuz' | 'yan' } */
  /* ---------- Omuz duruşları: pet yürümez ve uçmaz; türüne göre oturur, yatar ya da tüner. Sadece nefes alır ve etrafa bakar. ---------- */
  const DURUS = {
    // Karnının üstünde yatar: ön ayaklar önde, arka ayaklar karnın altında
    yatar(t, b, o) { const n = sin(t * 1.5); b.kok.r = [0, 0, n * 0.6]; for (const x of ['b1', 'b2']) b[x].r = [-84, 0, 0]; for (const x of ['b3', 'b4']) b[x].r = [-78, 0, 0]; b.kafa.p[1] += o.bas || 0; b.kafa.r = [8 + n * 1.5, sin(t * 0.45) * 12, 6]; },
    // Köpek gibi oturur: sırt dik, ön ayaklar yere basar
    oturur(t, b) { const n = sin(t * 1.5); b.kok.r = [-34, 0, 0]; b.b1.r = b.b2.r = [32, 0, 0]; b.b3.r = b.b4.r = [-52, 0, 0]; b.kafa.r = [32 + n * 1.5, sin(t * 0.45) * 16, sin(t * 0.3) * 5]; },
    tuner(t, b) { const n = sin(t * 1.5); b.kok.r = [-14 + n * 0.6, 0, 0]; b.kanatS.r = [180, -62, 90]; b.kanatD.r = [180, 62, -90]; b.kafa.r = [14 + n, sin(t * 0.45) * 24, sin(t * 0.3) * 6]; if (b.kuyruk) b.kuyruk.r = [-30, 0, 0]; },
    insan(t, b) { const n = sin(t * 1.5), s = sin(t * 1.1) * 5; b.kok.p[1] = 0; b.kok.r = [0, 0, 0]; b.bacS.r = [-84 + s, 7, 0]; b.bacD.r = [-84 - s, -7, 0]; b.kolS.r = [-22 + n, 0, -7]; b.kolD.r = [-22 + n, 0, 7]; b.kafa.r = [2 + n, sin(t * 0.45) * 16, sin(t * 0.3) * 4]; if (b.pelerin) b.pelerin.r = [6, 0, 0]; }
  };
  const kuyruk = (t, b, a) => { const n = sin(t * 0.9) * 5; b.kuy1.r = [a[0], a[1], 0]; b.kuy2.r = [0, a[2], 0]; b.kuy3.r = [0, a[3] + n, 0]; };
  const OMUZ = {
    komur(t, b) { DURUS.yatar(t, b, { bas: -1 }); b.kanatS.r = [0, -66, -10]; b.kanatD.r = [0, 66, 10]; kuyruk(t, b, [-6, 40, 45, 45]); },
    pamuk(t, b) { DURUS.oturur(t, b); kuyruk(t, b, [34, 50, 50, 40]); },
    karabas(t, b) { DURUS.oturur(t, b); b.kuy.r = [0, sin(t * 2.4) * 12, 0]; },
    panda(t, b) { DURUS.oturur(t, b); b.b1.r = b.b2.r = [-30, 0, 0]; b.bambu.r = [0, 0, 8 + sin(t * 2) * 4]; },
    tilkicik(t, b) { DURUS.yatar(t, b, { bas: -1.6 }); kuyruk(t, b, [0, 62, 58, 50]); },
    kaplumbaga(t, b) { const n = sin(t * 1.2); b.b1.r = [0, 0, -70]; b.b3.r = [0, 0, -70]; b.b2.r = [0, 0, 70]; b.b4.r = [0, 0, 70]; b.kafa.r = [6 + n * 2, sin(t * 0.45) * 14, 0]; },
    tavsan(t, b) { const n = sin(t * 1.8); b.kafa.r = [4 + n, sin(t * 0.45) * 14, 0]; b.kulS.r = [-34 + n * 2, 0, 10]; b.kulD.r = [-34 + n * 2, 0, -10]; b.ucD.r = [0, 0, sin(t * 0.6) > 0.8 ? 18 : 0]; },
    sincap(t, b) { const n = sin(t * 1.5); b.kafa.r = [4 + n, sin(t * 0.45) * 18, 0]; b.kollar.r = [sin(t * 3) * 3, 0, 0]; b.kuy2.r = [6 + n * 2, 0, 0]; b.kuy3.r = [-4 + n * 3, 0, 0]; },
    penguen(t, b) { const n = sin(t * 1.5); b.kok.r = [-6, 0, n * 0.8]; b.ayS.r = [-40, 0, 0]; b.ayD.r = [-40, 0, 0]; b.kanS.r = [0, 0, -8 - n * 2]; b.kanD.r = [0, 0, 8 + n * 2]; b.kafa.r = [6, sin(t * 0.45) * 18, 0]; },
    marti: DURUS.tuner, muhabbet: DURUS.tuner, papagan: DURUS.tuner, baykus: DURUS.tuner,
    boncuk(t, b) { const n = sin(t * 1.3); b.kok.r = [-6, 0, n * 1.5]; b.kanatS.r = [0, -50, 14]; b.kanatD.r = [0, 50, -14]; b.puskul.r = [78, 0, 0]; b.kapak.r = [0, 0, 0]; },
    kapibara(t, b) { DURUS.yatar(t, b, { bas: -0.6 }); b.mandalina.r = [0, 0, sin(t * 0.9) * 3]; },
    aksolot(t, b) { const n = sin(t * 1.3); for (const [x, a] of [['b1', -62], ['b3', -62], ['b2', 62], ['b4', 62]]) b[x].r = [0, 0, a]; b.kafa.r = [4 + n * 2, sin(t * 0.45) * 12, 0]; b.dalS.r = [0, -22 + n * 6, 0]; b.dalD.r = [0, 22 - n * 6, 0]; kuyruk(t, b, [0, 34, 34, 30]); },
    ordek(t, b) { const n = sin(t * 1.5); b.ayS.r = b.ayD.r = [-82, 0, 0]; b.kanS.r = [0, 0, -4 - n]; b.kanD.r = [0, 0, 4 + n]; b.kafa.r = [4 + n, sin(t * 0.45) * 22, sin(t * 0.3) * 8]; },
    kurbaga(t, b) { const n = sin(t * 1.6); b.kafa.r = [-4 + n * 2, sin(t * 0.45) * 12, 0]; },
    dino(t, b) { const n = sin(t * 1.5); b.ayS.r = [-78, 12, 0]; b.ayD.r = [-78, -12, 0]; b.kanS.r = [14 + n * 6, 0, 0]; b.kanD.r = [14 - n * 6, 0, 0]; b.kafa.r = [2 + n, sin(t * 0.45) * 18, sin(t * 0.3) * 5]; kuyruk(t, b, [10, 24, 30, 30]); },
    tekboynuz(t, b) { DURUS.yatar(t, b, { bas: 0 }); b.kafa.r = [2 + sin(t * 1.5) * 1.5, sin(t * 0.45) * 12, 0]; kuyruk(t, b, [-20, 30, 34, 30]); },
    ari(t, b) { const n = sin(t * 1.5); b.kanatS.r = [0, -52, 8]; b.kanatD.r = [0, 52, -8]; b.kafa.r = [4 + n * 2, sin(t * 0.45) * 16, 0]; b.antS.r = [24 + n * 6, 0, 14]; b.antD.r = [24 - n * 6, 0, -14]; },
    hayalet(t, b) { const n = sin(t * 1.4); b.kok.r = [0, sin(t * 0.45) * 10, n * 2]; b.kolS.r = [-20 + n * 5, 0, -10]; b.kolD.r = [-40, 0, 12]; b.fener.r = [40, 0, -12 + n * 5]; b.et1.r = [0, 0, 0]; b.et2.r = [24 + n * 4, 0, 0]; },
    tik(t, b) { const n = sin(t * 1.5); b.kok.r = [0, sin(t * 0.45) * 10, 0]; b.kolS.r = [-10 + n * 3, 0, -6]; b.kolD.r = [-10 - n * 3, 0, 6]; }
  };
  /* ---------- Yürüme ve koşma (oyunda sahibini takip ederken): f = adım döngüsündeki yer (0..2π) ----------
     yuru: yavaş, kos: hızlı; tur: [yürürken, koşarken] bir döngüde kaç blok gider. Adımlar gidilen yola uyar, ayak kaymaz. */
  const iki = (f) => (1 - cos(2 * f)) / 2; // her adımda bir yükselme
  const kuyrukSalla = (b, l, f, a) => l.forEach((n, i) => { if (b[n]) b[n].r[1] = sin(f - i * 0.8) * a; });
  const KUY = ['kuy1', 'kuy2', 'kuy3'];
  const dortAyak = (o) => ({ tur: o.tur,
    yuru(f, b) { const s = sin(f) * o.a; b.b1.r = [s, 0, 0]; b.b4.r = [s, 0, 0]; b.b2.r = [-s, 0, 0]; b.b3.r = [-s, 0, 0]; b.kok.p[1] += iki(f) * 0.7; b.kok.r = [0, sin(f) * 2, sin(f) * 2.5]; b.kafa.r = [cos(2 * f) * 3, 0, -sin(f) * 2.5]; kuyrukSalla(b, KUY, f, 12); if (b.kuy) b.kuy.r = [0, sin(2 * f) * 16, 0]; },
    kos(f, b) { const A = o.a * 1.45, h = Math.max(0, sin(f + 0.9)); // ön ve arka ayaklar çift çalışır, arada havada süzülür
      b.b1.r = [-sin(f) * A, 0, 0]; b.b2.r = [-sin(f - 0.5) * A, 0, 0]; b.b3.r = [sin(f + 0.35) * A, 0, 0]; b.b4.r = [sin(f - 0.1) * A, 0, 0];
      b.kok.p[1] += 0.2 + h * o.h; b.kok.r = [cos(f + 0.9) * -o.e, 0, 0]; b.kafa.r = [cos(f + 0.9) * o.e * 0.8, 0, 0]; if (b.kuy1) b.kuy1.r[0] = 4 + cos(f) * 12; kuyrukSalla(b, KUY, f, 7); if (b.kuy) b.kuy.r = [cos(f) * 14, 0, 0]; } });
  const insanca = { tur: [1.5, 2.3],
    yuru(f, b) { const s = sin(f); b.kok.p[1] = iki(f) * 0.5; b.kok.r = [3, s * 4, 0]; b.bacS.r = [s * 42, 0, 0]; b.bacD.r = [-s * 42, 0, 0]; b.kolS.r = [-s * 40, 0, -5]; b.kolD.r = [s * 40, 0, 5]; b.kafa.r = [-2, -s * 4, 0]; if (b.pelerin) b.pelerin.r = [26 + sin(2 * f) * 5, 0, 0]; },
    kos(f, b) { const s = sin(f); b.kok.p[1] = iki(f + 0.5) * 1.5; b.kok.r = [13, s * 7, 0]; b.bacS.r = [s * 66 - 8, 0, 0]; b.bacD.r = [-s * 66 - 8, 0, 0]; b.kolS.r = [-s * 72 - 14, 0, -9]; b.kolD.r = [s * 72 - 14, 0, 9]; b.kafa.r = [-10, -s * 6, 0]; if (b.pelerin) b.pelerin.r = [50 + sin(2 * f) * 9, 0, 0]; } };
  const tavsanca = (k) => (f, b) => { const h = Math.max(0, sin(f)), i = cos(f); b.kok.p[1] += h * 3.4 * k - Math.max(0, -sin(f)) * 0.5; b.kok.r = [h > 0 ? -i * 16 * k : 0, 0, 0]; b.on.r = [h * -58, 0, 0]; b.ark.r = [h * 62, 0, 0]; b.kafa.r = [i * 9 * k, 0, 0]; b.kulS.r = [-14 - h * 36, 0, 8]; b.kulD.r = [-14 - h * 36, 0, -8]; };
  const sincapca = (k) => (f, b) => { const h = Math.max(0, sin(f)), i = cos(f); b.kok.p[1] += h * 3.2 * k; b.kok.r = [14 - i * 15 * k, 0, 0]; b.kafa.r = [-12 + i * 10 * k, 0, 0]; b.kollar.r = [-h * 46, 0, 0]; b.kuy2.r = [4 - i * 16, 0, 0]; b.kuy3.r = [-6 - sin(f - 0.8) * 16, 0, 0]; };
  const paytak = (a, y, e, k) => (f, b) => { const s = sin(f); b.kok.p[1] += iki(f) * 0.8; b.kok.r = [e, s * 7, s * y]; b.ayS.r = [s * a, 0, 0]; b.ayD.r = [-s * a, 0, 0]; b.kanS.r = [e, 0, -k - s * 10]; b.kanD.r = [e, 0, k - s * 10]; b.kafa.r = [-e, -s * 5, -s * y * 0.6]; };
  const tosca = (a) => (f, b) => { const s = sin(f); b.b1.r = [s * a, 0, 0]; b.b4.r = [s * a, 0, 0]; b.b2.r = [-s * a, 0, 0]; b.b3.r = [-s * a, 0, 0]; b.kok.p[1] += 0.3 + iki(f) * 0.4; b.kok.r = [0, s * 4, s * 4]; b.kafa.r = [-6, -s * 5, 0]; b.kafa.p[2] += 0.5; b.kuy.r = [0, s * 24, 0]; };
  const kurbaca = (k) => (f, b) => { const h = Math.max(0, sin(f)), i = cos(f); b.kok.p[1] += h * 3.8 * k; b.kok.r = [h > 0 ? -i * 18 * k : 0, 0, 0]; b.on.r = [h * -56, 0, 0]; b.ark.r = [h * 74, 0, 0]; b.kafa.r = [i * 8 * k, 0, 0]; };
  const dinoca = (a, e) => (f, b) => { const s = sin(f); b.kok.p[1] += iki(f) * 0.9; b.kok.r = [e, s * 6, s * 4]; b.ayS.r = [s * a - e, 0, 0]; b.ayD.r = [-s * a - e, 0, 0]; b.kanS.r = [10 + s * 20, 0, 0]; b.kanD.r = [10 - s * 20, 0, 0]; b.kafa.r = [-e, -s * 5, -s * 3]; kuyrukSalla(b, KUY, f, 14); };
  const KOSU = {
    kapibara: dortAyak({ a: 32, h: 1.4, e: 7, tur: [0.8, 1.5] }), tekboynuz: dortAyak({ a: 36, h: 2.8, e: 10, tur: [0.95, 1.95] }), aksolot: dortAyak({ a: 34, h: 0.7, e: 4, tur: [0.5, 0.95] }),
    ordek: { tur: [0.6, 1.1], yuru: paytak(36, 9, 0, 8), kos: paytak(54, 11, 10, 56) }, kurbaga: { tur: [1, 1.8], yuru: kurbaca(0.7), kos: kurbaca(1.2) }, dino: { tur: [0.9, 1.6], yuru: dinoca(34, 4), kos: dinoca(52, 14) },
    pamuk: dortAyak({ a: 36, h: 2.6, e: 9, tur: [0.85, 1.7] }), karabas: dortAyak({ a: 36, h: 2.2, e: 8, tur: [0.9, 1.8] }), tilkicik: dortAyak({ a: 38, h: 2.6, e: 10, tur: [0.85, 1.75] }), panda: dortAyak({ a: 34, h: 1.6, e: 11, tur: [0.8, 1.45] }),
    tavsan: { tur: [1.1, 1.9], yuru: tavsanca(0.7), kos: tavsanca(1.2) }, sincap: { tur: [0.9, 1.6], yuru: sincapca(0.6), kos: sincapca(1.1) },
    penguen: { tur: [0.6, 1.1], yuru: paytak(38, 11, 0, 14), kos: paytak(56, 14, 13, 48) }, kaplumbaga: { tur: [0.5, 0.9], yuru: tosca(38), kos: tosca(54) }
  };
  function kosuDurusu(m, pet, f, hizli) { const k = KOSU[pet] || insanca; dinlen(m); if (m.t.can) m.t.can(0, m.b); m.k.p = m.ilk[0][1].slice(); if (KOSU[pet] && m.b.kafa) m.b.kafa.p = m.ilk.find((x) => x[0] === m.b.kafa)[1].slice(); k[hizli ? 'kos' : 'yuru'](f, m.b); }
  function kosuCiz(T, pet, f, hizli, yaw = -70) { temizle(T); const m = model(pet); kosuDurusu(m, pet, f, hizli); agacCiz(T, m.k, BIRIM, m.t.pal, kamera(T, yaw, 8, T.h / 22, 8)); }
  const kosuTuru = (pet) => (KOSU[pet] || insanca).tur;

  // Modelin ilk duruşu: yan ve omuz aynı modeli paylaşır, birinin açısı ötekine kalmasın
  function dinlen(m) {
    if (!m.ilk) { m.ilk = []; const gez = (k) => { m.ilk.push([k, k.p.slice(), k.r.slice()]); k.k.forEach(gez); }; gez(m.k); }
    for (const [k, p, r] of m.ilk) { k.p = p.slice(); k.r = r.slice(); }
  }
  function enAlt(k, M) { let y = 1e9; const N = carp(M, don(k.p, k.r)); for (const b of k.b) for (let i = 0; i < 8; i++) y = Math.min(y, N[4] * (b.a[0] + (i & 1) * b.s[0]) + N[5] * (b.a[1] + (i >> 1 & 1) * b.s[1]) + N[6] * (b.a[2] + (i >> 2) * b.s[2]) + N[7]); for (const c of k.k) if (!/^(kuy|kanat|kan|pelerin|puskul|bambu|simit)/.test(c.n)) y = Math.min(y, enAlt(c, N)); return y; }
  function omuzDurusu(m, pet, t) {
    const f = OMUZ[pet] || DURUS.insan; dinlen(m);
    if (m.alt === undefined) { if (!OMUZ[pet] && m.t.can) m.t.can(0, m.b); f(0, m.b); m.alt = enAlt(m.k, BIRIM); dinlen(m); }
    if (!OMUZ[pet] && m.t.can) m.t.can(t, m.b); f(t, m.b); m.k.p[1] -= m.alt;
  }
  // Omzun üstü: zırhın omuzluğu varsa onun üstü
  function omuzUstu(zirh) { if (!zirh) return 24.2; const z = model(zirh).b.zkolD; return Math.max(24.2, ...z.b.filter((b) => b.a[0] < 2.6 && b.a[0] + b.s[0] > 0.4).map((b) => 22 + b.a[1] + b.s[1])); }

  function sahneCiz(T, k, t, yaw) {
    temizle(T);
    const a = karakter(k.skin || 'kcz', 1), b = adlar(a), sn = sin(t * 1.6);
    b.kolS.r = [sn * 4, 0, -4 - sn * 1.5]; b.kolD.r = [-sn * 4, 0, 4 + sn * 1.5]; b.bas.r = [sn * 1.5, sin(t * 0.5) * 10, 0];
    if (k.bak) b.bas.r = [b.bas.r[0] * (1 - k.bak[2]) + k.bak[0], b.bas.r[1] * (1 - k.bak[2]) + k.bak[1], 0];
    b.bacS.r = [0, 0, 0]; b.bacD.r = [0, 0, 0]; b.govde.r = [0, 0, 0]; a.p = [0, 0, 0]; a.r = [0, 0, 0]; if (k.poz) k.poz(b, a);
    const tak = (id, kem, kay) => { if (!id) return; const m = kem === b.bas && id === k.maske ? maskeModel(id, k.sapka) : model(id); if (m.t.can) m.t.can(t, m.b); m.k.pal = m.t.pal; kem.k.push({ n: '', p: kay || [0, 0, 0], r: [0, 0, 0], b: [], k: [m.k], pal: m.t.pal }); };
    if (k.resmi && !k.pelerin) b.sirt.k.push(kemik('', [0, 0, -0.1], [{ a: [-5, -16, 0], s: [10, 16, 1], uv: [0, 0], olcu: [10, 16, 1], d: k.resmi }], [], [6 + sn * 2, 180, 0]));
    if (k.zirh) { const m = model(k.zirh); for (const c of m.k.k) b[c.n].k.push({ ...c, p: c.n === 'zbacD' ? [0.01, 0.01, 0.03] : [0, 0, 0], pal: m.t.pal }); b.sirt.p[2] = -3.2; }
    tak(k.sapka, b.bas, [0.013, 0.021, 0.017]); tak(k.maske, b.bas); tak(k.pelerin, b.sirt); tak(k.sirt, b.sirt);
    const kam = kamera(T, yaw, 9, T.h / 46, 17.5, k.pet ? -T.w * 0.07 : 0);
    agacCiz(T, a, BIRIM, null, kam);
    if (k.pet) {
      const m = model(petKimligi(k.pet, k.petRenk, k.skin)), ucar = m.t.yer === 'ucar', omuz = k.yer === 'omuz', sv = Math.max(1, Math.min(50, k.sv || 1)), by = 0.94 + sv * 0.0046; if (omuz) omuzDurusu(m, k.pet, t); else { dinlen(m); if (m.t.can) m.t.can(t, m.b); }
      // Omuzdaki pet gövdeyle birlikte hareket eder (zıplama, dans)
      const M = omuz ? olcekle(carp(don(a.p, a.r), don([6.5, omuzUstu(k.zirh) - 0.1, 0.3], [0, 10, 0])), 0.5 * by) : ucar ? olcekle(don([13.5, 15 + sin(t * 1.1), 3], [0, -16, 0]), 0.78 * by) : olcekle(don([13, 0, 4], [0, -22, 0]), 0.85 * by);
      agacCiz(T, m.k, M, m.t.pal, kam);
      // Seviye ışıltısı: 10'dan sonra gümüş, 25'ten sonra altın, 50'de renkli
      if (sv >= 10) {
        const n = sv >= 50 ? 8 : sv >= 25 ? 6 : 4, R = sv >= 50 ? ['#ff6b8b', '#ffd24a', '#6fe08a', '#5cc8ff', '#c08bff'] : sv >= 25 ? ['#ffd24a', '#fff0b3'] : ['#dfe8f5', '#ffffff'];
        agacCiz(T, kemik('', [0, 0, 0], [], Array.from({ length: n }, (_, i) => { const q = t * 0.9 + i * 2 * Math.PI / n, b = 0.9 + sin(t * 3 + i * 2) * 0.35; return kemik('', [Math.cos(q) * 8.5, 6 + sin(t * 1.3 + i * 1.7) * 5, sin(q) * 8.5], [K([-b / 2, -b / 2, -b / 2], [b, b, b], R[i % R.length], { e: 1, g: 0 })], [], [45, i * 40, 45]); })), M, null, kam);
      }
    }
    if (T.gl) T.gl.bitir();
  }

  kok.KCZ3D = { model, PET, TAKI, TAKIM, SKIN, Tuval, BOYA, petKimligi, YUZ, piksel, dinlen, omuzDurusu, kosuDurusu, kosuTuru, kosuCiz, maskeModel, SINIR, omuzUstu, parcaCiz, sahneCiz, skinEkle };
})(typeof window !== 'undefined' ? window : globalThis);
