#version 150
uniform sampler2D DiffuseSampler;
uniform float Radius;
in vec2 texCoord;
out vec4 fragColor;
void main(){
	vec2 px = vec2(Radius * 0.0028, Radius * 0.0028);
	vec3 sum = texture(DiffuseSampler, texCoord).rgb * 0.24;
	sum += texture(DiffuseSampler, texCoord + vec2(px.x, 0.0)).rgb * 0.12;
	sum += texture(DiffuseSampler, texCoord - vec2(px.x, 0.0)).rgb * 0.12;
	sum += texture(DiffuseSampler, texCoord + vec2(0.0, px.y)).rgb * 0.12;
	sum += texture(DiffuseSampler, texCoord - vec2(0.0, px.y)).rgb * 0.12;
	sum += texture(DiffuseSampler, texCoord + px).rgb * 0.07;
	sum += texture(DiffuseSampler, texCoord - px).rgb * 0.07;
	sum += texture(DiffuseSampler, texCoord + vec2(px.x, -px.y)).rgb * 0.07;
	sum += texture(DiffuseSampler, texCoord + vec2(-px.x, px.y)).rgb * 0.07;
	fragColor = vec4(sum, 1.0);
}
