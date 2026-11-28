#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: sonucu ekrana yazar; istenirse uyarlanabilir keskinlestirme (CAS benzeri)
#include <kcz-client:kcz_durum.glsl>

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    if (Film.w > 0.001) {
        vec2 t = 1.0 / InSize;
        vec3 k = texture(InSampler, texCoord + vec2(0.0, t.y)).rgb;
        vec3 g = texture(InSampler, texCoord - vec2(0.0, t.y)).rgb;
        vec3 d = texture(InSampler, texCoord + vec2(t.x, 0.0)).rgb;
        vec3 b = texture(InSampler, texCoord - vec2(t.x, 0.0)).rgb;
        vec3 en_az = min(c, min(min(k, g), min(d, b)));
        vec3 en_cok = max(c, max(max(k, g), max(d, b)));
        vec3 genlik = sqrt(clamp(min(en_az, 1.0 - en_cok) / max(en_cok, vec3(0.0001)), 0.0, 1.0));
        vec3 w = genlik * (-1.0 / mix(8.0, 5.0, clamp(Film.w, 0.0, 1.0)));
        c = clamp((c + (k + g + d + b) * w) / (1.0 + 4.0 * w), 0.0, 1.0);
    }
    fragColor = vec4(c, 1.0);
}
