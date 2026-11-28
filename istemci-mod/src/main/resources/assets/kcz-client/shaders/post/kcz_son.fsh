#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: hepsini birlestirir (ortam golgesi, pus, bloom, gunes huzmesi, alan derinligi, renk)
#include <kcz-client:kcz_durum.glsl>
#include <kcz-client:kcz_renk.glsl>

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D AoSampler;
uniform sampler2D Bloom1Sampler;
uniform sampler2D Bloom2Sampler;
uniform sampler2D HuzmeSampler;
uniform sampler2D DofSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
    vec2 AoSize;
    vec2 Bloom1Size;
    vec2 Bloom2Size;
    vec2 HuzmeSize;
    vec2 DofSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 renk = texture(InSampler, texCoord).rgb;
    float d = texture(DepthSampler, texCoord).r;
    bool gok = kcz_gokyuzu(d);
    float z = gok ? Kamera.y : kcz_lineer(d);

    // Alan derinligi: ekranin ortasina odaklanir, odaktan uzaklastikca bulaniklasir
    if (Etki.w > 0.001) {
        float o = kcz_lineer(texture(DepthSampler, vec2(0.5)).r);
        o = min(o, kcz_lineer(texture(DepthSampler, vec2(0.47, 0.5)).r));
        o = min(o, kcz_lineer(texture(DepthSampler, vec2(0.53, 0.5)).r));
        o = min(o, kcz_lineer(texture(DepthSampler, vec2(0.5, 0.46)).r));
        o = min(o, kcz_lineer(texture(DepthSampler, vec2(0.5, 0.54)).r));
        float coc = clamp(abs(z - o) / (o * 0.8 + 3.0), 0.0, 1.0);
        renk = mix(renk, texture(DofSampler, texCoord).rgb, coc * Etki.w);
    }

    vec3 lin = pow(renk, vec3(2.2));

    if (!gok) {
        // Ortam golgesi
        lin *= mix(1.0, texture(AoSampler, texCoord).r, Etki.y);
        // Pus: uzaklar havanin rengine karisir (yagmurda daha cok)
        if (Film.y > 0.001 && Hava.w < 0.5) {
            float pus = (1.0 - exp(-z * 0.0045 * (1.0 + Hava.x * 2.0))) * Film.y;
            lin = mix(lin, pow(SisRengi.rgb, vec3(2.2)), clamp(pus, 0.0, 0.55));
        }
    }

    // Bloom (iki boyutta)
    vec3 bloom = texture(Bloom1Sampler, texCoord).rgb * 0.55 + texture(Bloom2Sampler, texCoord).rgb * 0.6;
    lin += bloom * Etki.x * 1.3;

    // Gunes huzmesi: gunes alcaldikca turuncu
    vec3 gunesRengi = mix(vec3(1.0, 0.46, 0.18), vec3(1.0, 0.9, 0.74), smoothstep(0.02, 0.45, Gunes.w));
    lin += texture(HuzmeSampler, texCoord).rgb * gunesRengi * 0.9;

    // Su altinda hafif mavi-yesil
    if (Hava.w > 0.5 && Hava.w < 1.5) lin *= vec3(0.86, 0.98, 1.06);

    fragColor = vec4(kcz_renklendir(lin, texCoord, gl_FragCoord.xy), 1.0);
}
