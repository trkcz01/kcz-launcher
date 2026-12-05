#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float AZALT_MIN = 1.0 / 128.0;
const float AZALT_CARPAN = 1.0 / 8.0;
const float UZUNLUK = 8.0;

float parlaklik(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec2 px = 1.0 / InSize;
    vec3 kb = texture(InSampler, texCoord + vec2(-1.0, -1.0) * px).rgb;
    vec3 kd = texture(InSampler, texCoord + vec2(1.0, -1.0) * px).rgb;
    vec3 gb = texture(InSampler, texCoord + vec2(-1.0, 1.0) * px).rgb;
    vec3 gd = texture(InSampler, texCoord + vec2(1.0, 1.0) * px).rgb;
    vec3 m = texture(InSampler, texCoord).rgb;
    float lkb = parlaklik(kb);
    float lkd = parlaklik(kd);
    float lgb = parlaklik(gb);
    float lgd = parlaklik(gd);
    float lm = parlaklik(m);
    float enAz = min(lm, min(min(lkb, lkd), min(lgb, lgd)));
    float enCok = max(lm, max(max(lkb, lkd), max(lgb, lgd)));
    // Duz alan: hic dokunma (yazi ve dokular net kalsin)
    if (enCok - enAz < max(0.0312, enCok * 0.125)) {
        fragColor = vec4(m, 1.0);
        return;
    }
    vec2 yon = vec2(-((lkb + lkd) - (lgb + lgd)), (lkb + lgb) - (lkd + lgd));
    float azalt = max((lkb + lkd + lgb + lgd) * 0.25 * AZALT_CARPAN, AZALT_MIN);
    float ters = 1.0 / (min(abs(yon.x), abs(yon.y)) + azalt);
    yon = clamp(yon * ters, vec2(-UZUNLUK), vec2(UZUNLUK)) * px;
    vec3 a = 0.5 * (texture(InSampler, texCoord + yon * (1.0 / 3.0 - 0.5)).rgb
                  + texture(InSampler, texCoord + yon * (2.0 / 3.0 - 0.5)).rgb);
    vec3 b = a * 0.5 + 0.25 * (texture(InSampler, texCoord + yon * -0.5).rgb
                             + texture(InSampler, texCoord + yon * 0.5).rgb);
    float lb = parlaklik(b);
    fragColor = vec4((lb < enAz || lb > enCok) ? a : b, 1.0);
}
