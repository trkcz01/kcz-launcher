#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float GUC = 0.55;

void main() {
    vec2 px = 1.0 / InSize;
    vec3 u = texture(InSampler, texCoord + vec2(0.0, -px.y)).rgb;
    vec3 s = texture(InSampler, texCoord + vec2(-px.x, 0.0)).rgb;
    vec3 m = texture(InSampler, texCoord).rgb;
    vec3 r = texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb;
    vec3 d = texture(InSampler, texCoord + vec2(0.0, px.y)).rgb;
    vec3 enAz = min(m, min(min(u, d), min(s, r)));
    vec3 enCok = max(m, max(max(u, d), max(s, r)));
    vec3 pay = clamp(min(enAz, 2.0 - enCok) / max(enCok, vec3(1e-4)), 0.0, 1.0);
    vec3 w = sqrt(pay) * (-1.0 / mix(8.0, 5.0, GUC));
    vec3 c = (m + (u + s + r + d) * w) / (1.0 + 4.0 * w);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
