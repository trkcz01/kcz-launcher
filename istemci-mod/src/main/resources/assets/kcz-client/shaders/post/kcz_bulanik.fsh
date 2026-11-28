#version 330
#extension GL_ARB_separate_shader_objects : require

// KCZ Shader: tek yonlu Gauss bulanikligi (9 dokunus, dogrusal orneklemeyle 5 okuma)
uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BulanikAyar {
    vec2 Yon;
    float Olcek;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 t = Yon * Olcek / InSize;
    vec3 c = texture(InSampler, texCoord).rgb * 0.2270270270;
    c += (texture(InSampler, texCoord + t * 1.3846153846).rgb + texture(InSampler, texCoord - t * 1.3846153846).rgb) * 0.3162162162;
    c += (texture(InSampler, texCoord + t * 3.2307692308).rgb + texture(InSampler, texCoord - t * 3.2307692308).rgb) * 0.0702702703;
    fragColor = vec4(c, 1.0);
}
