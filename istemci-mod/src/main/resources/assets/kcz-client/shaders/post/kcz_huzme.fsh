#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: gunes huzmeleri. Gokyuzu gorunen yerlerden gunese dogru isik suzulur,
// bloklar ve bulutlar onunu kesince isik seritleri olusur.
#include <kcz-client:kcz_durum.glsl>

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    float guc = Etki.z * Gunes.z * smoothstep(-0.02, 0.12, Gunes.w) * (1.0 - Hava.x * 0.85) * Hava.z;
    if (SisRengi.w > 0.5 || Hava.w > 0.5) guc = 0.0;
    if (guc <= 0.001) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    vec2 hedef = Gunes.xy;
    vec2 fark = hedef - texCoord;
    float uzaklik = length(fark * vec2(Kamera.w, 1.0));
    const int ORNEK = 28;
    vec2 adim = fark / float(ORNEK);
    vec2 uv = texCoord + adim * kcz_gurultu(gl_FragCoord.xy);
    float azalma = 1.0;
    float toplam = 0.0;
    for (int i = 0; i < ORNEK; i++) {
        if (uv.x > 0.0 && uv.x < 1.0 && uv.y > 0.0 && uv.y < 1.0) {
            if (kcz_gokyuzu(texture(DepthSampler, uv).r)) {
                float acik = kcz_parlaklik(texture(InSampler, uv).rgb);
                float yakin = exp(-length((uv - hedef) * vec2(Kamera.w, 1.0)) * 6.0);
                toplam += azalma * yakin * (0.5 + acik);
            }
        }
        azalma *= 0.965;
        uv += adim;
    }
    toplam = toplam / float(ORNEK) * guc * exp(-uzaklik * 2.2);
    // Gun dogumu / batiminda daha guclu
    toplam *= 1.0 + 0.6 * (1.0 - smoothstep(0.05, 0.45, Gunes.w));
    fragColor = vec4(vec3(toplam), 1.0);
}
