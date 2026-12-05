#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float CANLILIK = 0.28;
const float KARSITLIK = 0.12;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float doygunluk = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(l), c, 1.0 + CANLILIK * (1.0 - doygunluk));
    c = clamp(c, 0.0, 1.0);
    c = mix(c, c * c * (3.0 - 2.0 * c), KARSITLIK);
    fragColor = vec4(c, 1.0);
}
