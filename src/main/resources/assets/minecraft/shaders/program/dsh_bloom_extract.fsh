#version 150
uniform sampler2D DiffuseSampler;
uniform float Threshold;
uniform float Strength;
in vec2 texCoord;
out vec4 fragColor;
void main(){
	vec3 c = texture(DiffuseSampler, texCoord).rgb;
	float lum = max(c.r, max(c.g, c.b));
	float w = smoothstep(Threshold, Threshold + 0.22, lum);
	fragColor = vec4(c * w * Strength, 1.0);
}
