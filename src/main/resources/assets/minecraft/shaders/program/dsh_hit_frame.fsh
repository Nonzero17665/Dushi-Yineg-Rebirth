#version 150

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float Time;
uniform vec2 InSize;

in vec2 texCoord;
out vec4 fragColor;

// 一帧白闪 + 从命中点往外冲的放射速度线 + 轻微色散。
// 不是"把画面染白"：白闪只占一帧的大半，速度线承担"有什么东西从中间穿过去"的读感。
float hash(float n) {
	return fract(sin(n * 127.1) * 43758.5453);
}

void main() {
	vec2 uv = texCoord;
	vec2 d = uv - vec2(0.5);
	// 用屏幕长宽比把放射线拉成正圆，宽屏下才不是椭圆
	d.x *= InSize.x / max(InSize.y, 1.0);
	float r = length(d) + 1.0e-5;
	float a = atan(d.y, d.x);

	// 按角度分格：每格是一条速度线，格子宽度和亮度按 id 随机
	float spokes = 26.0;
	float cell = (a + 3.14159265) / 6.2831853 * spokes;
	float lane = abs(fract(cell) - 0.5) * 2.0;
	float id = floor(cell);
	float h = hash(id);
	float halfWidth = mix(0.26, 0.58, h);
	float line = (1.0 - smoothstep(halfWidth, min(halfWidth + 0.08, 1.0), lane)) * step(0.42, h);

	// 由内向外冲：内缘随时间外推，外缘一直推到画面外
	float inner = mix(0.0, 0.45, Time);
	float outer = mix(0.55, 1.25, Time);
	float radial = smoothstep(inner, inner + 0.06, r) * (1.0 - smoothstep(outer - 0.18, outer, r));
	float streak = line * radial;

	// 色散只在白闪最强时明显，衰减得比白闪快，不会留下持续的红蓝边
	float ca = Strength * mix(0.0040, 0.0008, Time);
	vec3 col;
	col.r = texture(DiffuseSampler, uv + vec2(ca, 0.0)).r;
	col.g = texture(DiffuseSampler, uv).g;
	col.b = texture(DiffuseSampler, uv - vec2(ca, 0.0)).b;

	// 白闪：中心更亮，第一帧最狠，随后线性退掉
	float flash = Strength * (0.50 + 0.50 * exp(-r * 3.6)) * (1.0 - Time * 0.72);
	col += vec3(flash * 0.82);
	col += vec3(streak) * Strength * 0.95;

	fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
