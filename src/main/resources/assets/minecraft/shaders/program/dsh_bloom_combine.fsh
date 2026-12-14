#version 150
uniform sampler2D DiffuseSampler;
uniform sampler2D BloomSampler;
uniform float Strength;
in vec2 texCoord;
out vec4 fragColor;
void main(){
	vec3 base = texture(DiffuseSampler, texCoord).rgb;
	vec3 bloom = texture(BloomSampler, texCoord).rgb;
	vec3 col = base + bloom * Strength;
	fragColor = vec4(col, 1.0);
}
