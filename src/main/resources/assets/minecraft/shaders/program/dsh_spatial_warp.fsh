#version 150

uniform sampler2D DiffuseSampler;
uniform float Warp;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

void main(){
	vec2 uv = texCoord;
	vec2 delta = uv - vec2(0.5);
	float r = length(delta);
	float wave = sin(r * 38.0 - Time * 9.0) * Warp * exp(-r * 8.0);
	float chromatic = Warp * 0.0018;
	uv += normalize(delta + vec2(1.0e-5)) * wave * 0.012;
	float rr = texture(DiffuseSampler, uv + vec2(chromatic, 0.0)).r;
	float gg = texture(DiffuseSampler, uv).g;
	float bb = texture(DiffuseSampler, uv - vec2(chromatic, 0.0)).b;
	fragColor = vec4(rr, gg, bb, 1.0);
}
