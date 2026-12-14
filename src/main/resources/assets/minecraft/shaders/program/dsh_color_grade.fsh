#version 150
uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float TintR;
uniform float TintG;
uniform float TintB;
uniform float Vignette;
in vec2 texCoord;
out vec4 fragColor;
void main(){
	vec3 base = texture(DiffuseSampler, texCoord).rgb;
	float lum = dot(base, vec3(0.299, 0.587, 0.114));
	base = mix(base, vec3(lum) + base * 0.35, Strength * 0.12);
	base = (base - 0.5) * (1.0 + Strength * 0.10) + 0.5;
	vec3 tint = vec3(TintR, TintG, TintB);
	base = mix(base, base + tint, Strength * 0.25);
	vec2 d = texCoord - vec2(0.5);
	float r = length(d);
	float vig = smoothstep(0.28, 0.72, r) * Vignette;
	base *= (1.0 - vig * Strength);
	fragColor = vec4(clamp(base, 0.0, 1.0), 1.0);
}
