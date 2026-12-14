#version 150

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

void main(){
	vec2 uv = texCoord;
	float scan = sin((uv.y + Time * 0.02) * 900.0) * 0.5 + 0.5;
	float jitter = sin(uv.y * 80.0 + Time * 7.0) * Strength * 0.0015;
	vec4 base = texture(DiffuseSampler, vec2(uv.x + jitter, uv.y));
	vec3 tint = vec3(0.55, 0.90, 1.0);
	vec3 col = base.rgb + tint * Strength * (0.10 + scan * 0.12);
	col = mix(col, tint, Strength * 0.06);
	fragColor = vec4(col, 1.0);
}
