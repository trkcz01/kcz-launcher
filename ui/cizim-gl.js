/* =========================================================
   Karakter ve petleri ekran kartıyla çizer (WebGL2). kozmetik.js yüzleri buraya verir.
   Ekran kartı yoksa ya da bağlantısı koparsa KczGL(...) null döner / olu olur; kozmetik.js'in
   işlemciyle çizen eski yolu kullanılır.
   ========================================================= */
(function () {
  const BOY = 1024, YUZ_EN_COK = 4096, SAYI = 10; // köşe: x y z | u v | atlastaki yer x y w h | ışık
  const KOSE = `#version 300 es
    in vec3 p; in vec2 uv; in vec4 yer; in float isik; uniform vec2 boy; out vec2 vUv; flat out vec4 vYer; flat out float vIsik;
    void main() { gl_Position = vec4(p.x / boy.x * 2. - 1., 1. - p.y / boy.y * 2., -p.z / 400., 1.); vUv = uv; vYer = yer; vIsik = isik; }`;
  // Pikseller keskin kalır, sadece kenarları bir ekran noktası kadar yumuşar (dönerken titremez)
  const RENK = `#version 300 es
    precision highp float; in vec2 vUv; flat in vec4 vYer; flat in float vIsik; uniform sampler2D doku; out vec4 renk;
    void main() {
      vec2 g = max(fwidth(vUv), vec2(1e-4)), s = floor(vUv + .5);
      vec2 q = clamp(s + clamp((vUv - s) / g, -.5, .5), vec2(.5), vYer.zw - .5);
      vec4 c = texture(doku, (vYer.xy + q) / ${BOY}.); if (c.a < .5) discard;
      renk = vec4(min(c.rgb / c.a * vIsik, vec3(1.)), 1.);
    }`;
  let sayac = 0;
  window.KczGL = function (tuval) {
    let gl = null;
    try { gl = tuval.getContext('webgl2', { alpha: true, antialias: true, depth: true, premultipliedAlpha: true, failIfMajorPerformanceCaveat: true }); } catch { /* yok */ }
    if (!gl || window.KczGL.yavas) return null;
    // Ekran kartı yerine işlemciyle taklit ediliyorsa bizim kendi çizimimiz daha hızlı
    const bilgi = gl.getExtension('WEBGL_debug_renderer_info'), kart = String(gl.getParameter(bilgi ? bilgi.UNMASKED_RENDERER_WEBGL : gl.RENDERER) || '');
    if (/swiftshader|llvmpipe|softpipe|software|basic render/i.test(kart) && !window.__KCZ_GL_DENEME) { window.KczGL.yavas = true; return null; }
    const parca = (tur, kod) => { const s = gl.createShader(tur); gl.shaderSource(s, kod); gl.compileShader(s); return s; };
    const pr = gl.createProgram(); gl.attachShader(pr, parca(gl.VERTEX_SHADER, KOSE)); gl.attachShader(pr, parca(gl.FRAGMENT_SHADER, RENK)); gl.linkProgram(pr);
    if (!gl.getProgramParameter(pr, gl.LINK_STATUS)) { console.error('cizim-gl', gl.getProgramInfoLog(pr)); return null; }
    gl.useProgram(pr); const boyYeri = gl.getUniformLocation(pr, 'boy');
    const veri = new Float32Array(YUZ_EN_COK * 4 * SAYI), sira = new Uint16Array(YUZ_EN_COK * 6);
    for (let i = 0; i < YUZ_EN_COK; i++) sira.set([0, 1, 2, 2, 1, 3].map((k) => i * 4 + k), i * 6);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, veri.byteLength, gl.DYNAMIC_DRAW);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, sira, gl.STATIC_DRAW);
    let o = 0; for (const [ad, n] of [['p', 3], ['uv', 2], ['yer', 4], ['isik', 1]]) { const y = gl.getAttribLocation(pr, ad); gl.enableVertexAttribArray(y); gl.vertexAttribPointer(y, n, gl.FLOAT, false, SAYI * 4, o * 4); o += n; }
    gl.bindTexture(gl.TEXTURE_2D, gl.createTexture()); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, BOY, BOY, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
    gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LESS); gl.enable(gl.SCISSOR_TEST); gl.clearColor(0, 0, 0, 0);

    // Küçük dokular tek büyük dokuda raf raf durur; dolunca baştan başlanır
    const no = 'gl' + (++sayac); let nesil = 1, raflar = new Map(), alt = 0, n = 0;
    function bosalt() { if (!n) return; gl.bufferSubData(gl.ARRAY_BUFFER, 0, veri, 0, n * 4 * SAYI); gl.drawElements(gl.TRIANGLES, n * 6, gl.UNSIGNED_SHORT, 0); n = 0; }
    function yerAl(w, h) {
      let r = raflar.get(h);
      if (!r || r.x + w > BOY) {
        if (alt + h > BOY) { bosalt(); nesil++; raflar = new Map(); alt = 0; }
        r = { x: 0, y: alt }; alt += h; raflar.set(h, r);
      }
      const y = [r.x, r.y, w, h]; r.x += w; return y;
    }
    function doku(dk, w, h) {
      const e = dk[no]; if (e && e.nesil === nesil) return e.yer;
      const b = new Uint8Array(w * h * 4), D = dk.p; for (let i = 0; i < b.length; i += 4) if (D[i + 3]) { b[i] = Math.min(255, D[i]); b[i + 1] = Math.min(255, D[i + 1]); b[i + 2] = Math.min(255, D[i + 2]); b[i + 3] = 255; }
      const yer = yerAl(w, h); gl.texSubImage2D(gl.TEXTURE_2D, 0, yer[0], yer[1], w, h, gl.RGBA, gl.UNSIGNED_BYTE, b); dk[no] = { nesil, yer }; return yer;
    }
    const G = {
      tuval, olu: false,
      /** w x h çizim yüzeyi; tuval gerekirse büyür */
      yuzey(w, h) { return { w, h, gl: G }; },
      basla(T) {
        if (tuval.width < T.w || tuval.height < T.h) { tuval.width = Math.max(tuval.width, T.w); tuval.height = Math.max(tuval.height, T.h); }
        n = 0; gl.viewport(0, tuval.height - T.h, T.w, T.h); gl.scissor(0, tuval.height - T.h, T.w, T.h); gl.uniform2f(boyYeri, T.w, T.h); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      },
      /** P, U, W: sol üst, sağ üst, sol alt köşe (ekran x, y, derinlik); v0: dokunun başladığı satır */
      yuz(P, U, W, dk, nu, nv, v0, isik) {
        const y = doku(dk, nu, nv); if (n === YUZ_EN_COK) bosalt(); let i = n++ * 4 * SAYI;
        for (let k = 0; k < 4; k++) {
          for (let e = 0; e < 3; e++) veri[i + e] = k === 0 ? P[e] : k === 1 ? U[e] : k === 2 ? W[e] : U[e] + W[e] - P[e];
          veri[i + 3] = k & 1 ? nu : 0; veri[i + 4] = k > 1 ? nv : v0 * nv; veri[i + 5] = y[0]; veri[i + 6] = y[1]; veri[i + 7] = y[2]; veri[i + 8] = y[3]; veri[i + 9] = isik; i += SAYI;
        }
      },
      bitir: bosalt,
      /** Çizimin gerçekten bitmesini bekler (hız ölçmek için) */
      bekle() { gl.readPixels(0, tuval.height - 1, 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4)); }
    };
    tuval.addEventListener('webglcontextlost', () => { G.olu = true; });
    return G;
  };
})();
