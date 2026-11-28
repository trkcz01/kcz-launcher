#ifndef KCZ_RENK_GLSL
#define KCZ_RENK_GLSL

// KCZ Shader renk ayari. kcz_durum.glsl'den sonra eklenmeli.

// Yumusak omuz: 0.75'e kadar dokunmaz, ustunu (bloom tasmasini) yavasca 1'e yaklastirir
vec3 kcz_omuz(vec3 x) {
    const float s = 0.75;
    vec3 ust = s + (1.0 - s) * (1.0 - exp(-(x - s) / (1.0 - s)));
    return mix(x, ust, step(vec3(s), x));
}

// Dogrusal renk -> ekran rengi (gamma) + pozlama, ton, doygunluk, kontrast, kenar kararmasi, gren
vec3 kcz_renklendir(vec3 lin, vec2 uv, vec2 piksel) {
    lin = max(lin, vec3(0.0)) * Film.x;
    // Beyaz dengesi
    lin *= vec3(1.0 + 0.2 * Renk.z, 1.0 + 0.03 * Renk.z, 1.0 - 0.2 * Renk.z);
    // Karanlik / aydinlik tonu
    float l = kcz_parlaklik(lin);
    lin *= mix(Golge.rgb, Isik.rgb, smoothstep(0.0, 0.6, l));
    lin = kcz_omuz(lin);
    vec3 g = pow(max(lin, vec3(0.0)), vec3(1.0 / 2.2));
    // Doygunluk + canlilik (soluk renkler daha cok canlanir)
    float gl = kcz_parlaklik(g);
    float doy = max(g.r, max(g.g, g.b)) - min(g.r, min(g.g, g.b));
    g = mix(vec3(gl), g, Renk.x * (1.0 + Isik.w * (1.0 - doy)));
    // Kontrast ve siyah noktasi
    g = (g - 0.5) * Renk.y + 0.5;
    g = (g - Golge.w) / (1.0 - Golge.w);
    g = clamp(g, 0.0, 1.0);
    // Kenar kararmasi
    float uzak = length((uv - 0.5) * vec2(1.0, 0.82));
    g *= 1.0 - Renk.w * smoothstep(0.28, 0.82, uzak);
    // Film greni
    if (Film.z > 0.001) {
        float n = kcz_gurultu(piksel + vec2(fract(Ek.x * 7.31) * 131.0, fract(Ek.x * 3.17) * 97.0));
        g += (n - 0.5) * Film.z * 0.07;
    }
    return clamp(g, 0.0, 1.0);
}

#endif
