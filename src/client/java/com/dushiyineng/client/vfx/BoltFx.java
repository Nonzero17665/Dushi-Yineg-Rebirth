package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * 电弧。一条从 {@code from} 到 {@code to} 的折线，中间每帧重新抖一次。
 *
 * <p>为什么不用平滑的弧线：电的"噼啪"感来自<b>不连续的跳变</b>。平滑插值出来的曲线
 * 看起来像一根发光的绳子；每隔几十分之一秒换一套抖动图案，才像电。
 *
 * <p>抖动落在镜头平面上（用和面向镜头的方片同一套基向量算），所以从任何角度看都是锯齿，
 * 不会出现"从侧面看变成一条直线"的问题。厚度沿长度两端收尖，接在拳面或目标身上不突兀。
 */
final class BoltFx extends Effect {
	private static final Vector3f RIGHT = new Vector3f();
	private static final Vector3f UP = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	private final double fromX;
	private final double fromY;
	private final double fromZ;
	private final double toX;
	private final double toY;
	private final double toZ;
	private final int segments;
	private final float halfWidth;
	private final float amplitude;
	private final float r;
	private final float g;
	private final float b;
	private final float alpha0;
	private final float alpha1;
	/** 抖动相位：出生时随机，同一帧的两道电弧不会抖成同一条。 */
	private final long seed;

	BoltFx(ResourceLocation texture, boolean additive, double fromX, double fromY, double fromZ,
			double toX, double toY, double toZ, int life, int segments, float halfWidth, float amplitude,
			float[] rgb, float alpha0, float alpha1) {
		super((fromX + toX) * 0.5D, (fromY + toY) * 0.5D, (fromZ + toZ) * 0.5D, life);
		this.texture = texture;
		this.additive = additive;
		this.fromX = fromX;
		this.fromY = fromY;
		this.fromZ = fromZ;
		this.toX = toX;
		this.toY = toY;
		this.toZ = toZ;
		this.segments = Math.max(2, segments);
		this.halfWidth = halfWidth;
		this.amplitude = amplitude;
		this.r = rgb[0];
		this.g = rgb[1];
		this.b = rgb[2];
		this.alpha0 = alpha0;
		this.alpha1 = alpha1;
		this.seed = Double.doubleToLongBits(fromX * 31.0D + toZ * 17.0D) + (long) (Math.random() * 1_000_000L);
	}

	@Override
	void tick(ClientLevel level) {
		if (age++ >= life) {
			dead = true;
		}
	}

	@Override
	boolean additive() {
		return additive;
	}

	@Override
	ResourceLocation texture() {
		return texture;
	}

	@Override
	void write(BufferBuilder buffer, Frame frame, float partialTick) {
		float p = progress(partialTick);
		float alpha = Mth.lerp(p, alpha0, alpha1);
		if (alpha <= 0.004F) {
			return;
		}
		RIGHT.set(frame.right);
		UP.set(frame.up);
		// 每 1/12 秒换一套抖动：比每帧都换更稳，比每 tick 换更"电"
		long pattern = seed + (long) (time(partialTick) * 12.0F) * 0x9E3779B9L;
		RandomSource rng = RandomSource.create(pattern);

		double[] xs = new double[segments + 1];
		double[] ys = new double[segments + 1];
		double[] zs = new double[segments + 1];
		float[] hw = new float[segments + 1];
		for (int i = 0; i <= segments; i++) {
			float u = (float) i / segments;
			// 两端不抖：接在拳面和目标身上才不会"脱手"
			float envelope = Mth.sin((float) Math.PI * u);
			double dx = (rng.nextDouble() - 0.5D) * 2.0D * amplitude * envelope;
			double dy = (rng.nextDouble() - 0.5D) * 2.0D * amplitude * envelope;
			double zx = (rng.nextDouble() - 0.5D) * 2.0D * amplitude * envelope;
			xs[i] = lerp(fromX, toX, u) + RIGHT.x * dx + UP.x * dy;
			ys[i] = lerp(fromY, toY, u) + RIGHT.y * dx + UP.y * dy;
			zs[i] = lerp(fromZ, toZ, u) + RIGHT.z * dx + UP.z * dy;
			// 尾巴再补一点镜头方向的偏移，避免抖动只在一个平面上看起来发扁
			xs[i] += frame.right.x * zx * 0.25D;
			ys[i] += frame.right.y * zx * 0.25D;
			zs[i] += frame.right.z * zx * 0.25D;
			hw[i] = halfWidth * (0.35F + 0.65F * envelope);
		}
		for (int i = 0; i < segments; i++) {
			float u0 = (float) i / segments;
			float u1 = (float) (i + 1) / segments;
			double ax = xs[i];
			double ay = ys[i];
			double az = zs[i];
			double bx = xs[i + 1];
			double by = ys[i + 1];
			double bz = zs[i + 1];
			double rx0 = RIGHT.x * hw[i];
			double ry0 = RIGHT.y * hw[i];
			double rz0 = RIGHT.z * hw[i];
			double rx1 = RIGHT.x * hw[i + 1];
			double ry1 = RIGHT.y * hw[i + 1];
			double rz1 = RIGHT.z * hw[i + 1];
			Vertices.put(buffer, frame, ax - rx0, ay - ry0, az - rz0, u0, 0.0F, r, g, b, alpha, light);
			Vertices.put(buffer, frame, ax + rx0, ay + ry0, az + rz0, u0, 1.0F, r, g, b, alpha, light);
			Vertices.put(buffer, frame, bx + rx1, by + ry1, bz + rz1, u1, 1.0F, r, g, b, alpha, light);
			Vertices.put(buffer, frame, bx - rx1, by - ry1, bz - rz1, u1, 0.0F, r, g, b, alpha, light);
		}
	}

	private static double lerp(double from, double to, float u) {
		return from + (to - from) * u;
	}
}
