package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 球形冲击罩。一层从身体里撑出去的薄壳，正对镜头的部分几乎透明，只有掠过视线的外沿发亮 ——
 * 所以看上去是一道贴着地皮往外推的弧面，而不是一个发光的球。
 *
 * <p>每个顶点的亮度按"法线与视线夹角"现算：中心透明、边缘发亮，这是菲涅尔式的轮廓光。
 */
final class SphereShellFx extends Effect {
	private static final int LONGITUDE = 28;
	private static final int LATITUDE = 14;

	private final ResourceLocation texture;
	private final float radius0;
	private final float radius1;
	private final float alpha0;
	private final float r;
	private final float g;
	private final float b;

	SphereShellFx(ResourceLocation texture, double x, double y, double z, int life,
			float radius0, float radius1, float alpha, float r, float g, float b) {
		super(x, y, z, life);
		this.texture = texture;
		this.radius0 = radius0;
		this.radius1 = radius1;
		this.alpha0 = alpha;
		this.r = r;
		this.g = g;
		this.b = b;
	}

	@Override
	void tick(ClientLevel level) {
		px = x;
		py = y;
		pz = z;
		if (age++ >= life) {
			dead = true;
		}
	}

	@Override
	boolean additive() {
		return true;
	}

	@Override
	ResourceLocation texture() {
		return texture;
	}

	@Override
	void write(BufferBuilder buffer, Frame frame, float partialTick) {
		float p = progress(partialTick);
		if (p >= 1.0F) {
			return;
		}
		float eased = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
		float radius = Mth.lerp(eased, radius0, radius1);
		// 先保持一阵再收尾：罩子推到尽头才散
		float fade = 1.0F - p * p * p;
		double cx = lerpX(partialTick);
		double cy = lerpY(partialTick);
		double cz = lerpZ(partialTick);

		for (int lat = 0; lat < LATITUDE; lat++) {
			float theta0 = Mth.PI * lat / LATITUDE;
			float theta1 = Mth.PI * (lat + 1) / LATITUDE;
			float st0 = Mth.sin(theta0);
			float ct0 = Mth.cos(theta0);
			float st1 = Mth.sin(theta1);
			float ct1 = Mth.cos(theta1);
			float v0 = (float) lat / LATITUDE;
			float v1 = (float) (lat + 1) / LATITUDE;
			for (int lon = 0; lon < LONGITUDE; lon++) {
				float phi0 = Mth.TWO_PI * lon / LONGITUDE;
				float phi1 = Mth.TWO_PI * (lon + 1) / LONGITUDE;
				float u0 = (float) lon / LONGITUDE;
				float u1 = (float) (lon + 1) / LONGITUDE;
				float cp0 = Mth.cos(phi0);
				float sp0 = Mth.sin(phi0);
				float cp1 = Mth.cos(phi1);
				float sp1 = Mth.sin(phi1);
				corner(buffer, frame, cx, cy, cz, radius, st0 * cp0, ct0, st0 * sp0, u0, v0, fade);
				corner(buffer, frame, cx, cy, cz, radius, st1 * cp0, ct1, st1 * sp0, u0, v1, fade);
				corner(buffer, frame, cx, cy, cz, radius, st1 * cp1, ct1, st1 * sp1, u1, v1, fade);
				corner(buffer, frame, cx, cy, cz, radius, st0 * cp1, ct0, st0 * sp1, u1, v0, fade);
			}
		}
	}

	/** {@code nx/ny/nz} 是单位球面上的方向；按它与视线的夹角决定这个顶点亮不亮。 */
	private void corner(BufferBuilder buffer, Frame frame, double cx, double cy, double cz, float radius,
			float nx, float ny, float nz, float u, float v, float fade) {
		double x = cx + nx * radius;
		double y = cy + ny * radius;
		double z = cz + nz * radius;
		double dx = x - frame.camX;
		double dy = y - frame.camY;
		double dz = z - frame.camZ;
		double viewLength = Math.sqrt(dx * dx + dy * dy + dz * dz);
		// facing = 1 正对镜头（面的正中），= 0 与视线相切（轮廓）
		double facing = viewLength < 1.0E-6D ? 1.0D
				: Math.abs((nx * dx + ny * dy + nz * dz) / viewLength);
		float rim = (float) (1.0D - facing);
		float alpha = alpha0 * fade * (0.05F + 0.95F * rim * rim);
		Vertices.put(buffer, frame, x, y, z, u, v, r, g, b, alpha, light);
	}
}
