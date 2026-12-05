#version 330

uniform sampler2D InSampler;

in vec2 texCoord;

layout(std140) uniform AuraConfig {
    float Saturation;
    float Contrast;
    float Brightness;
    float Warmth;
};

out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float gray = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(gray), c, Saturation);
    c = (c - 0.5) * Contrast + 0.5 + Brightness;
    c *= vec3(1.0 + 0.10 * Warmth, 1.0 + 0.02 * Warmth, 1.0 - 0.10 * Warmth);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
