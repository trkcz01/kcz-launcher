#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: ortam golgesindeki gurultuyu kenarlari bozmadan yumusatir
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
    float d0 = texture(DepthSampler, texCoord).r;
    if (kcz_gokyuzu(d0) || Etki.y <= 0.001) {
        fragColor = vec4(1.0);
        return;
    }
    float z0 = kcz_lineer(d0);
    vec2 t = 1.0 / InSize;
    float toplam = 0.0;
    float agirlik = 0.0;
    for (int x = 0; x < 4; x++) {
        for (int y = 0; y < 4; y++) {
            vec2 uv = texCoord + (vec2(float(x), float(y)) - 1.5) * t;
            float z = kcz_lineer(texture(DepthSampler, uv).r);
            float w = 1.0 / (1.0 + abs(z - z0) / (0.04 * z0 + 0.05));
            w *= w;
            toplam += texture(InSampler, uv).r * w;
            agirlik += w;
        }
    }
    float ao = toplam / max(agirlik, 0.0001);
    fragColor = vec4(ao, ao, ao, 1.0);
}
