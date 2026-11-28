#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: ortam golgesi (koseler, yaratiklarin alti, dar araliklar kararir). Yarim cozunurlukte.
#include <kcz-client:kcz_durum.glsl>

uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 DepthSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 konumAl(vec2 uv) {
    return kcz_konum(uv, kcz_lineer(texture(DepthSampler, uv).r));
}

void main() {
    float d = texture(DepthSampler, texCoord).r;
    if (Etki.y <= 0.001 || kcz_gokyuzu(d)) {
        fragColor = vec4(1.0);
        return;
    }
    float z = kcz_lineer(d);
    if (z > 96.0) {
        fragColor = vec4(1.0);
        return;
    }
    vec3 p = kcz_konum(texCoord, z);

    // Yuzey yonu: komsu piksellerden; kenarda (derinlik sicramasinda) yakin olan taraf secilir
    vec2 t = 1.0 / DepthSize;
    vec3 sag = konumAl(texCoord + vec2(t.x, 0.0)) - p;
    vec3 sol = p - konumAl(texCoord - vec2(t.x, 0.0));
    vec3 ust = konumAl(texCoord + vec2(0.0, t.y)) - p;
    vec3 alt = p - konumAl(texCoord - vec2(0.0, t.y));
    vec3 dx = abs(sag.z) < abs(sol.z) ? sag : sol;
    vec3 dy = abs(ust.z) < abs(alt.z) ? ust : alt;
    vec3 n = normalize(cross(dx, dy));
    if (dot(n, -p) < 0.0) n = -n;

    // Ekranda 1,2 blokluk daire
    const float YARICAP = 1.2;
    float ekran = min(YARICAP / (2.0 * z * Kamera.z), 0.12);
    const int ORNEK = 12;
    float aci = kcz_gurultu(gl_FragCoord.xy) * 6.2831853;
    float toplam = 0.0;
    for (int i = 0; i < ORNEK; i++) {
        float k = (float(i) + 0.5) / float(ORNEK);
        float a = aci + float(i) * 2.3999632;
        vec2 uv = texCoord + vec2(cos(a) / Kamera.w, sin(a)) * ekran * k;
        vec3 q = konumAl(uv) - p;
        float qq = dot(q, q);
        float katki = max(dot(q, n) - 0.015 * z, 0.0) / (qq + 0.02);
        // Daireden cok uzaktaki (arkada kalan) noktalar golge yapmaz
        katki *= clamp(1.0 - qq / (YARICAP * YARICAP * 4.0), 0.0, 1.0);
        toplam += katki;
    }
    float ao = clamp(1.0 - 1.1 * toplam / float(ORNEK), 0.0, 1.0);
    ao = mix(ao, 1.0, smoothstep(48.0, 96.0, z));
    fragColor = vec4(ao, ao, ao, 1.0);
}
