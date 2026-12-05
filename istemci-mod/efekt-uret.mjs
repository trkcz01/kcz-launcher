// Güçlü sistem ekran efektleri (KCZ Menü > Performans > Güçlü sistem): kenar yumuşatma, keskinleştirme, renk,
// hareket bulanıklığı. Oyunun kendi efekt sistemiyle (post_effect) çalışır; PostEfektMixin dünya çizildikten
// hemen sonra, arayüzden önce uygular. Çalıştır: node istemci-mod/efekt-uret.mjs
//
// 26.2 ve 26.3'ün GLSL girişi farklı (26.3: separate_shader_objects + location), o yüzden gölgelendiriciler
// sürüm klasörüne (src/mc<sürüm>/resources) ayrı yazılır; efekt zincirleri (JSON) ikisinde aynı (src/yeni).
// Gölgelendiricilerde SADECE ASCII (oyun dosyayı farklı kodlamayla okuyabilir).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const KOK = path.dirname(fileURLToPath(import.meta.url));
const NS = 'kcz-client';

const BASLIK = {
  '26.2': { uzanti: '', giris: 'in vec2 texCoord;', cikis: 'out vec4 fragColor;' },
  '26.3': {
    uzanti: '#extension GL_ARB_separate_shader_objects : require\n',
    giris: 'layout(location = 0) in vec2 texCoord;',
    cikis: 'layout(location = 0) out vec4 fragColor;',
  },
};

// {U} uzantı, {G} giriş, {C} çıkış
const GOLGELENDIRICI = {
  // Kopya: zincirin sonunda ara hedefi ana ekrana geri yazar
  kcz_kopya: `#version 330
{U}
uniform sampler2D InSampler;

{G}
{C}

void main() {
    fragColor = vec4(texture(InSampler, texCoord).rgb, 1.0);
}
`,
  // Kenar yumuşatma: FXAA (kenar yönünde iki örnek; düz alanlara dokunmaz)
  kcz_fxaa: `#version 330
{U}
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

{G}
{C}

const float AZALT_MIN = 1.0 / 128.0;
const float AZALT_CARPAN = 1.0 / 8.0;
const float UZUNLUK = 8.0;

float parlaklik(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec2 px = 1.0 / InSize;
    vec3 kb = texture(InSampler, texCoord + vec2(-1.0, -1.0) * px).rgb;
    vec3 kd = texture(InSampler, texCoord + vec2(1.0, -1.0) * px).rgb;
    vec3 gb = texture(InSampler, texCoord + vec2(-1.0, 1.0) * px).rgb;
    vec3 gd = texture(InSampler, texCoord + vec2(1.0, 1.0) * px).rgb;
    vec3 m = texture(InSampler, texCoord).rgb;
    float lkb = parlaklik(kb);
    float lkd = parlaklik(kd);
    float lgb = parlaklik(gb);
    float lgd = parlaklik(gd);
    float lm = parlaklik(m);
    float enAz = min(lm, min(min(lkb, lkd), min(lgb, lgd)));
    float enCok = max(lm, max(max(lkb, lkd), max(lgb, lgd)));
    // Duz alan: hic dokunma (yazi ve dokular net kalsin)
    if (enCok - enAz < max(0.0312, enCok * 0.125)) {
        fragColor = vec4(m, 1.0);
        return;
    }
    vec2 yon = vec2(-((lkb + lkd) - (lgb + lgd)), (lkb + lgb) - (lkd + lgd));
    float azalt = max((lkb + lkd + lgb + lgd) * 0.25 * AZALT_CARPAN, AZALT_MIN);
    float ters = 1.0 / (min(abs(yon.x), abs(yon.y)) + azalt);
    yon = clamp(yon * ters, vec2(-UZUNLUK), vec2(UZUNLUK)) * px;
    vec3 a = 0.5 * (texture(InSampler, texCoord + yon * (1.0 / 3.0 - 0.5)).rgb
                  + texture(InSampler, texCoord + yon * (2.0 / 3.0 - 0.5)).rgb);
    vec3 b = a * 0.5 + 0.25 * (texture(InSampler, texCoord + yon * -0.5).rgb
                             + texture(InSampler, texCoord + yon * 0.5).rgb);
    float lb = parlaklik(b);
    fragColor = vec4((lb < enAz || lb > enCok) ? a : b, 1.0);
}
`,
  // Keskinleştirme: karşıtlığa uyumlu (CAS benzeri); zaten keskin yerleri abartmaz, hale yapmaz
  kcz_keskin: `#version 330
{U}
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

{G}
{C}

const float GUC = 0.55;

void main() {
    vec2 px = 1.0 / InSize;
    vec3 u = texture(InSampler, texCoord + vec2(0.0, -px.y)).rgb;
    vec3 s = texture(InSampler, texCoord + vec2(-px.x, 0.0)).rgb;
    vec3 m = texture(InSampler, texCoord).rgb;
    vec3 r = texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb;
    vec3 d = texture(InSampler, texCoord + vec2(0.0, px.y)).rgb;
    vec3 enAz = min(m, min(min(u, d), min(s, r)));
    vec3 enCok = max(m, max(max(u, d), max(s, r)));
    vec3 pay = clamp(min(enAz, 2.0 - enCok) / max(enCok, vec3(1e-4)), 0.0, 1.0);
    vec3 w = sqrt(pay) * (-1.0 / mix(8.0, 5.0, GUC));
    vec3 c = (m + (u + s + r + d) * w) / (1.0 + 4.0 * w);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
`,
  // Renk: soluk renkleri biraz canlandırır (zaten doygun olanlara az dokunur) + hafif karşıtlık
  kcz_renk: `#version 330
{U}
uniform sampler2D InSampler;

{G}
{C}

const float CANLILIK = 0.28;
const float KARSITLIK = 0.12;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float doygunluk = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(l), c, 1.0 + CANLILIK * (1.0 - doygunluk));
    c = clamp(c, 0.0, 1.0);
    c = mix(c, c * c * (3.0 - 2.0 * c), KARSITLIK);
    fragColor = vec4(c, 1.0);
}
`,
  // Hareket bulanıklığı: önceki karelerin izi (kalıcı hedefte birikir)
  kcz_iz: `#version 330
{U}
uniform sampler2D InSampler;
uniform sampler2D OncekiSampler;

{G}
{C}

const float IZ = 0.5;

void main() {
    vec3 simdi = texture(InSampler, texCoord).rgb;
    vec3 onceki = texture(OncekiSampler, texCoord).rgb;
    fragColor = vec4(mix(simdi, onceki, IZ), 1.0);
}
`,
};

const gecis = (golge, girisler, cikis) => ({
  vertex_shader: 'minecraft:core/screenquad',
  fragment_shader: `${NS}:post/${golge}`,
  inputs: girisler.map(([ad, hedef, bilinear]) => ({ sampler_name: ad, target: hedef, ...(bilinear ? { bilinear: true } : {}) })),
  output: cikis,
});
const tekGecis = (golge, bilinear) => ({
  targets: { swap: {} },
  passes: [gecis(golge, [['In', 'minecraft:main', bilinear]], 'swap'), gecis('kcz_kopya', [['In', 'swap']], 'minecraft:main')],
});

const ZINCIR = {
  kenar: tekGecis('kcz_fxaa', true),
  keskin: tekGecis('kcz_keskin', false),
  renk: tekGecis('kcz_renk', false),
  bulanik: {
    targets: { swap: {}, onceki: { persistent: true } },
    passes: [
      gecis('kcz_iz', [['In', 'minecraft:main'], ['Onceki', 'onceki']], 'swap'),
      gecis('kcz_kopya', [['In', 'swap']], 'onceki'),
      gecis('kcz_kopya', [['In', 'swap']], 'minecraft:main'),
    ],
  },
};

const yaz = (dosya, icerik) => {
  fs.mkdirSync(path.dirname(dosya), { recursive: true });
  fs.writeFileSync(dosya, icerik.replace(/\r\n/g, '\n'), 'utf8');
};

for (const [ad, z] of Object.entries(ZINCIR)) {
  yaz(path.join(KOK, 'src/yeni/resources/assets', NS, 'post_effect', `${ad}.json`), JSON.stringify(z, null, 4) + '\n');
}
for (const [surum, b] of Object.entries(BASLIK)) {
  for (const [ad, kaynak] of Object.entries(GOLGELENDIRICI)) {
    const metin = kaynak.replace('{U}\n', b.uzanti).replace('{G}', b.giris).replace('{C}', b.cikis);
    if (/[^\x00-\x7f]/.test(metin)) throw new Error(`${ad}: ASCII olmayan karakter`);
    yaz(path.join(KOK, `src/mc${surum}/resources/assets`, NS, 'shaders/post', `${ad}.fsh`), metin);
  }
}

// ---------- 1.21.1 / 1.20.1 (eski efekt biçimi) ----------
// Zincir: assets/kcz-client/shaders/post/<ad>.json (EskiEfekt yükler). Programlar oyunun "shaders/program/"
// klasöründen ADLA aranır (ad alanı yok), o yüzden minecraft ad alanına kcz_ önekiyle konur.
// Köşe gölgelendiricisi oyunun "sobel"i (texCoord + oneTexel verir).
const ESKI_ORNEKLEYICI = { kcz_iz: ['DiffuseSampler', 'OncekiSampler'] };
const eskiGolge = (kaynak) =>
  kaynak
    .replace('#version 330', '#version 150')
    .replace('{U}\n', '')
    .replace('uniform sampler2D InSampler;', 'uniform sampler2D DiffuseSampler;\n#define InSampler DiffuseSampler')
    .replace(/layout\(std140\) uniform SamplerInfo \{[^}]*\};/, 'uniform vec2 InSize;\nuniform vec2 OutSize;')
    .replace('{G}', 'in vec2 texCoord;\nin vec2 oneTexel;')
    .replace('{C}', 'out vec4 fragColor;');
const eskiProgram = (ad) => ({
  blend: { func: 'add', srcrgb: 'one', dstrgb: 'zero' },
  vertex: 'sobel',
  fragment: ad,
  attributes: ['Position'],
  samplers: (ESKI_ORNEKLEYICI[ad] || ['DiffuseSampler']).map((name) => ({ name })),
  uniforms: [
    { name: 'ProjMat', type: 'matrix4x4', count: 16, values: [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1] },
    { name: 'InSize', type: 'float', count: 2, values: [1, 1] },
    { name: 'OutSize', type: 'float', count: 2, values: [1, 1] },
  ],
});
// "use_linear_filter" 1.21.1'de var; 1.20.1 bilmediği alanı yok sayar (orada FXAA en yakın örnekle çalışır)
const eskiTek = (golge, dogrusal) => ({
  targets: ['swap'],
  passes: [
    { name: golge, intarget: 'minecraft:main', outtarget: 'swap', ...(dogrusal ? { use_linear_filter: true } : {}) },
    { name: 'kcz_kopya', intarget: 'swap', outtarget: 'minecraft:main' },
  ],
});
const ESKI_ZINCIR = {
  kenar: eskiTek('kcz_fxaa', true),
  keskin: eskiTek('kcz_keskin', false),
  renk: eskiTek('kcz_renk', false),
  // "onceki" sadece 2. geçişte yazılır: 1. geçiş onu okurken bir önceki karenin hali durur
  bulanik: {
    targets: ['swap', 'onceki'],
    passes: [
      { name: 'kcz_iz', intarget: 'minecraft:main', outtarget: 'swap', auxtargets: [{ name: 'OncekiSampler', id: 'onceki' }] },
      { name: 'kcz_kopya', intarget: 'swap', outtarget: 'onceki' },
      { name: 'kcz_kopya', intarget: 'swap', outtarget: 'minecraft:main' },
    ],
  },
};
for (const [ad, z] of Object.entries(ESKI_ZINCIR)) {
  yaz(path.join(KOK, 'src/eski/resources/assets', NS, 'shaders/post', `${ad}.json`), JSON.stringify(z, null, 4) + '\n');
}
for (const [ad, kaynak] of Object.entries(GOLGELENDIRICI)) {
  const metin = eskiGolge(kaynak);
  if (/[^\x00-\x7f]/.test(metin) || /\{[UGC]\}|SamplerInfo/.test(metin)) throw new Error(`${ad}: eski gölgelendirici bozuk`);
  const kok = path.join(KOK, 'src/eski/resources/assets/minecraft/shaders/program');
  yaz(path.join(kok, `${ad}.fsh`), metin);
  yaz(path.join(kok, `${ad}.json`), JSON.stringify(eskiProgram(ad), null, 4) + '\n');
}
console.log('efektler yazildi:', Object.keys(ZINCIR).join(', '), '| golgelendiriciler:', Object.keys(GOLGELENDIRICI).length, 'x', Object.keys(BASLIK).length, '+ eski');
