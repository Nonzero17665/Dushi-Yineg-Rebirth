#version 150

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float Time;
uniform vec2 InSize;

in vec2 texCoord;
out vec4 fragColor;

void main(){
	vec2 uv = texCoord;
	vec2 delta = uv - vec2(0.5);
	delta.x *= InSize.x / max(InSize.y, 1.0);
	float r = length(delta);
	// 冲击从屏幕中心向外扩散：一圈锐利波前 + 中心亮核，波前经过的地方才发生位移。
	float radius = Time * 0.86;
	float ring = exp(-pow((r - radius) * 9.0, 2.0));
	float core = exp(-pow(r * 6.0, 2.0));
	float warp = (ring * 0.011 + core * 0.005) * Strength;
	uv += normalize(delta + vec2(1.0e-5)) * warp;
	// 只在波前附近做色散，避免整幅画面一直泛红蓝边。
	float ca = (ring * 0.0024 + 0.0006) * Strength;
	float rr = texture(DiffuseSampler, uv + vec2(ca, 0.0)).r;
	float gg = texture(DiffuseSampler, uv).g;
	float bb = texture(DiffuseSampler, uv - vec2(ca, 0.0)).b;
	float flash = max(core, ring) * Strength * 0.09;
	fragColor = vec4(clamp(vec3(rr, gg, bb) + flash, 0.0, 1.0), 1.0);
}
