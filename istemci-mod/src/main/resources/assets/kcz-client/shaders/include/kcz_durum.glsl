#ifndef KCZ_DURUM_GLSL
#define KCZ_DURUM_GLSL

// KCZ Shader: KCZ Client bu blogu her karede doldurur (Shader.java'daki sirayla ayni).
// post_effect dosyalarindaki degerler sadece yedek: oyun yazamazsa onlar kullanilir.
layout(std140) uniform KczDurum {
    vec4 Kamera;   // x yakin duzlem, y uzak duzlem, z tan(dikey gorus acisi / 2), w en / boy
    vec4 Gunes;    // xy gunesin ekrandaki yeri (0..1), z ekranda gorunurlugu (0..1), w gunesin yuksekligi (-1..1)
    vec4 Hava;     // x yagmur, y firtina, z gozdeki gok isigi (0..1), w sivi (0 yok, 1 su, 2 lav, 3 toz kar)
    vec4 SisRengi; // xyz oyunun sis rengi, w boyut (0 Dunya, 1 Nether, 2 End)
    vec4 Etki;     // x bloom, y ortam golgesi, z gunes huzmesi, w alan derinligi
    vec4 Renk;     // x doygunluk, y kontrast, z sicaklik (-1 soguk .. 1 sicak), w kenar kararmasi
    vec4 Film;     // x pozlama, y pus, z film greni, w keskinlik
    vec4 Golge;    // xyz karanlik yerlerin tonu (carpan), w siyah noktasi
    vec4 Isik;     // xyz aydinlik yerlerin tonu (carpan), w canlilik
    vec4 Ek;       // x saniye (gren icin), yzw bos
};

// Ters derinlik (yakin 1, uzak 0). OpenGL ve Vulkan derinlik araliginda da formul ayni.
float kcz_lineer(float d) {
    float n = Kamera.x;
    float f = Kamera.y;
    return n * f / (max(d, 0.0000001) * (f - n) + n);
}

// Gokyuzu: derinlik tamponu hic yazilmamis (0'a temizlenmis)
bool kcz_gokyuzu(float d) {
    return d <= 0.0000001;
}

// Ekrandaki noktanin kameraya gore konumu (blok)
vec3 kcz_konum(vec2 uv, float z) {
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x * Kamera.w * Kamera.z * z, ndc.y * Kamera.z * z, -z);
}

float kcz_parlaklik(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// Titresimsiz desenli gurultu (interleaved gradient noise)
float kcz_gurultu(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

float kcz_gunduz() {
    return smoothstep(-0.08, 0.25, Gunes.w);
}

#endif
