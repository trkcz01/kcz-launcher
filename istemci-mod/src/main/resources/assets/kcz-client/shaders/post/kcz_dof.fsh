#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: alan derinligi icin sahnenin bulanik kopyasi (altin acili disk, 16 okuma)
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 t = 1.0 / OutSize;
    vec3 c = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float r = sqrt((float(i) + 0.5) / 16.0) * 3.0;
        float a = float(i) * 2.3999632;
        c += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r * t).rgb;
    }
    fragColor = vec4(c / 16.0, 1.0);
}
