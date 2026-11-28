#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader (hafif): sadece bloom ve renk. Zayif bilgisayarlar icin.
#include <kcz-client:kcz_durum.glsl>
#include <kcz-client:kcz_renk.glsl>

uniform sampler2D InSampler;
uniform sampler2D Bloom1Sampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 Bloom1Size;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 lin = pow(texture(InSampler, texCoord).rgb, vec3(2.2));
    lin += texture(Bloom1Sampler, texCoord).rgb * Etki.x * 1.3;
    if (Hava.w > 0.5 && Hava.w < 1.5) lin *= vec3(0.86, 0.98, 1.06);
    fragColor = vec4(kcz_renklendir(lin, texCoord, gl_FragCoord.xy), 1.0);
}
