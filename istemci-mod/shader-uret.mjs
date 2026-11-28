// KCZ Shader zincirlerini (post_effect/*.json) üretir.
// Çalıştır: node istemci-mod/shader-uret.mjs
// Shader kodları: src/main/resources/assets/kcz-client/shaders/post/*.fsh
// KczDurum bloğunun sırası kcz_durum.glsl ve Shader.java ile aynı olmalı.
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const kok = dirname(fileURLToPath(import.meta.url));
const hedef = join(kok, 'src/main/resources/assets/kcz-client/post_effect');
mkdirSync(hedef, { recursive: true });

// Oyun bloğu yazamazsa kullanılacak yedek değerler ("KCZ Canlı" benzeri, güneş huzmesi kapalı)
const DURUM = [
  ['Kamera', [0.05, 768, 0.7, 1.7778]],
  ['Gunes', [0.5, 0.8, 0, 0.6]],
  ['Hava', [0, 0, 1, 0]],
  ['SisRengi', [0.7, 0.8, 1, 0]],
  ['Etki', [0.5, 0.6, 0, 0]],
  ['Renk', [1.2, 1.06, 0.1, 0.3]],
  ['Film', [1, 0.2, 0, 0.3]],
  ['Golge', [1, 1, 1, 0.01]],
  ['Isik', [1, 1, 1, 0.2]],
  ['Ek', [0, 0, 0, 0]]
];
const durum = () => ({ KczDurum: DURUM.map(([name, value]) => ({ name, type: 'vec4', value })) });
const bulanik = (x, y, olcek) => ({
  BulanikAyar: [
    { name: 'Yon', type: 'vec2', value: [x, y] },
    { name: 'Olcek', type: 'float', value: olcek }
  ]
});

const ANA = 'minecraft:main';
const gir = (sampler_name, target, ek = {}) => ({ sampler_name, target, ...ek });
const derinlik = () => gir('Depth', ANA, { use_depth_buffer: true });
const gecis = (ad, inputs, output, uniforms) => ({
  vertex_shader: 'minecraft:core/screenquad',
  fragment_shader: `kcz-client:post/${ad}`,
  inputs,
  output,
  ...(uniforms ? { uniforms } : {})
});

// Bloom: 480x270'te ayır + bulanıklaştır, 240x135'te daha geniş
const bloomGecisleri = [
  gecis('kcz_parlak', [gir('In', ANA, { bilinear: true }), derinlik()], 'b1', durum()),
  gecis('kcz_bulanik', [gir('In', 'b1', { bilinear: true })], 'b2', bulanik(1, 0, 1)),
  gecis('kcz_bulanik', [gir('In', 'b2', { bilinear: true })], 'b1', bulanik(0, 1, 1)),
  gecis('kcz_bulanik', [gir('In', 'b1', { bilinear: true })], 'b4', bulanik(1, 0, 2)),
  gecis('kcz_bulanik', [gir('In', 'b4', { bilinear: true })], 'b3', bulanik(0, 1, 1))
];

function tam(dof) {
  const targets = {
    ao: { width: 960, height: 540 },
    ao2: { width: 960, height: 540 },
    b1: { width: 480, height: 270 },
    b2: { width: 480, height: 270 },
    b3: { width: 240, height: 135 },
    b4: { width: 240, height: 135 },
    isik: { width: 480, height: 270 },
    son: {}
  };
  if (dof) targets.dof = { width: 640, height: 360 };
  const passes = [
    gecis('kcz_ao', [derinlik()], 'ao', durum()),
    gecis('kcz_ao_yumusat', [gir('In', 'ao', { bilinear: true }), derinlik()], 'ao2', durum()),
    ...bloomGecisleri,
    gecis('kcz_huzme', [gir('In', ANA, { bilinear: true }), derinlik()], 'isik', durum())
  ];
  if (dof) passes.push(gecis('kcz_dof', [gir('In', ANA, { bilinear: true })], 'dof'));
  passes.push(
    gecis(
      'kcz_son',
      [
        gir('In', ANA),
        derinlik(),
        gir('Ao', 'ao2', { bilinear: true }),
        gir('Bloom1', 'b1', { bilinear: true }),
        gir('Bloom2', 'b3', { bilinear: true }),
        gir('Huzme', 'isik', { bilinear: true }),
        // Alan derinliği kapalı zincirde örnekleyici boş kalmasın diye bloom bağlanır (kullanılmaz)
        gir('Dof', dof ? 'dof' : 'b1', { bilinear: true })
      ],
      'son',
      durum()
    ),
    gecis('kcz_cikis', [gir('In', 'son')], ANA, durum())
  );
  return { targets, passes };
}

function hafif() {
  return {
    targets: { b1: { width: 480, height: 270 }, b2: { width: 480, height: 270 }, son: {} },
    passes: [
      ...bloomGecisleri.slice(0, 3),
      gecis('kcz_son_hafif', [gir('In', ANA), gir('Bloom1', 'b1', { bilinear: true })], 'son', durum()),
      gecis('kcz_cikis', [gir('In', 'son')], ANA, durum())
    ]
  };
}

const zincirler = { kcz_tam: tam(false), kcz_sinema: tam(true), kcz_hafif: hafif() };
for (const [ad, z] of Object.entries(zincirler)) {
  writeFileSync(join(hedef, `${ad}.json`), JSON.stringify(z, null, 2) + '\n');
  console.log(`${ad}.json: ${z.passes.length} geçiş`);
}
