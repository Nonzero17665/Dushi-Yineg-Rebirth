package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * 等离子体的飞行段（PLASMA_SHOT 事件）：一颗离手的等离子核心从头顶聚能点飞向目标点。
 *
 * <p>位置按事件给的起点 / 终点与飞行 tick 数做匀速插值（与 {@code PlasmaStrike.TRAVEL_SPEED}
 * 一致的服务端时间轴）；飞到头时服务端正好发 {@code PLASMA_BOOM}，由 {@link VectorFx} 在落点
 * 画爆炸。飞行中自身只画一颗朝向镜头、缓慢旋转的 {@code plasma_core} 光球 + 外圈光晕；
 * 轨迹光带 / 沿途电弧 / 起点推出环在 {@code VectorFx.plasmaShot} 里一次性铺好。
 */
final class PlasmaShotFx extends Effect {
	private static final float[] ICE = {0.58F, 0.80F, 1.00F};
	private static final float[] WHITE = {1.00F, 0.97F, 0.94F};

	private final Vec3 from;
	private final Vec3 to;
	private final float baseSize;

	PlasmaShotFx(Vec3 from, Vec3 to, int travelTicks) {
		super(from.x, from.y, from.z, Math.max(1, travelTicks));
		this.from = from;
		this.to = to;
		double distance = Math.sqrt(from.distanceToSqr(to));
		this.baseSize = Mth.clamp((float) (2.8D + distance * 0.07D), 3.2F, 6.0F);
	}

	@Override
	void tick(ClientLevel level) {
		px = x;
		py = y;
		pz = z;
		if (age++ >= life) {
			dead = true;
			return;
		}
		double t = Math.min(1.0D, age / (double) life);
		x = from.x + (to.x - from.x) * t;
		y = from.y + (to.y - from.y) * t;
		z = from.z + (to.z - from.z) * t;
	}

	@Override
	void write(BufferBuilder buffer, Frame frame, float partialTick) {
		float t = Math.min(1.0F, (age + partialTick) / (float) life);
		double cx = from.x + (to.x - from.x) * t;
		double cy = from.y + (to.y - from.y) * t;
		double cz = from.z + (to.z - from.z) * t;
		float alpha = t < 0.82F ? 1.0F : Math.max(0.0F, (1.0F - t) / 0.18F);
		float size = baseSize * (0.86F + 0.20F * (float) Math.sin(t * Math.PI));
		float half = size * 0.5F;
		float roll = (float) (age * 0.35D);
		float cs = Mth.cos(roll);
		float sn = Mth.sin(roll);
		// 镜头平面里的两个轴（roll 旋转）
		float rx = frame.right.x * cs + frame.up.x * sn;
		float ry = frame.right.y * cs + frame.up.y * sn;
		float rz = frame.right.z * cs + frame.up.z * sn;
		float ux = frame.up.x * cs - frame.right.x * sn;
		float uy = frame.up.y * cs - frame.right.y * sn;
		float uz = frame.up.z * cs - frame.right.z * sn;
		float r = ICE[0] + (WHITE[0] - ICE[0]) * t;
		float g = ICE[1] + (WHITE[1] - ICE[1]) * t;
		float b = ICE[2] + (WHITE[2] - ICE[2]) * t;
		double ax = cx - rx * half - ux * half;
		double ay = cy - ry * half - uy * half;
		double az = cz - rz * half - uz * half;
		// 四个角：左下、右下、右上、左上
		skillPut(buffer, frame, ax, ay, az, 0.0F, 1.0F, r, g, b, alpha);
		skillPut(buffer, frame, ax + rx * size, ay + ry * size, az + rz * size, 1.0F, 1.0F, r, g, b, alpha);
		skillPut(buffer, frame, ax + rx * size + ux * size, ay + ry * size + uy * size,
				az + rz * size + uz * size, 1.0F, 0.0F, r, g, b, alpha);
		skillPut(buffer, frame, ax + ux * size, ay + uy * size, az + uz * size, 0.0F, 0.0F, r, g, b, alpha);
	}

	private static void skillPut(BufferBuilder buffer, Frame frame, double x, double y, double z,
			float u, float v, float r, float g, float b, float a) {
		Vertices.put(buffer, frame, x, y, z, u, v, r, g, b, a, FULL_BRIGHT);
	}

	@Override
	boolean additive() {
		return true;
	}

	@Override
	ResourceLocation texture() {
		return VfxTextures.PLASMA_CORE;
	}
}
