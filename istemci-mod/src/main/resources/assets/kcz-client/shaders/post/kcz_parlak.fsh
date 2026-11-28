#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: bloom icin parlak yerleri ayirir (gunes, mesale, lav, pariltitasi, gokyuzu)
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
    if (Etki.x <= 0.001) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    // 4 cift dogrusal ornek = 4x4 piksel ortalamasi (kuculturken titreme olmasin)
    vec2 t = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord + vec2(-t.x, -t.y)).rgb;
    c += texture(InSampler, texCoord + vec2(t.x, -t.y)).rgb;
    c += texture(InSampler, texCoord + vec2(-t.x, t.y)).rgb;
    c += texture(InSampler, texCoord + vec2(t.x, t.y)).rgb;
    vec3 lin = pow(c * 0.25, vec3(2.2));
    float l = kcz_parlaklik(lin);
    // Gece esik duser: mesaleler ve lav daha cok parlar
    float esik = mix(0.16, 0.42, kcz_gunduz());
    if (SisRengi.w > 0.5) esik = 0.22;
    // Gokyuzu sadece cok parlaksa (gunes, ay) parlar: yoksa butun ekran sutlu gorunur
    if (kcz_gokyuzu(texture(DepthSampler, texCoord).r)) esik = max(esik, 0.8);
    float diz = esik * 0.5;
    float yumusak = clamp(l - esik + diz, 0.0, 2.0 * diz);
    yumusak = yumusak * yumusak / (4.0 * diz + 0.00001);
    float katki = max(yumusak, l - esik) / max(l, 0.0001);
    fragColor = vec4(lin * katki, 1.0);
}
