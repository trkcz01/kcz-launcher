#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D OncekiSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float IZ = 0.5;

void main() {
    vec3 simdi = texture(InSampler, texCoord).rgb;
    vec3 onceki = texture(OncekiSampler, texCoord).rgb;
    fragColor = vec4(mix(simdi, onceki, IZ), 1.0);
}
