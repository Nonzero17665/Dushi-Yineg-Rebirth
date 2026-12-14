package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 光带。沿一条折线铺开的带状面片，宽度从尾到头渐变，颜色也从尾到头过渡。
 *
 * <p>宽度方向默认"面向镜头"：每个点上的带宽都转成正对视线 —— 一条线无论从哪个角度看都看得见，
 * 这是速度线、拳风拖尾的标准做法（固定朝向的面片从侧面看会细成一条缝）。
 * 需要固定朝向时（贴着某个面铺的带）调用 {@link Builder#widthDirection}。
 */
final class RibbonFx extends Effect {
	private static final Vector3f TANGENT = new Vector3f();
	private static final Vector3f VIEW = new Vector3f();
	private static final Vector3f WIDTH = new Vector3f();
	private static final Vector3f NEXT_WIDTH = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	/** 路径点，尾 → 头。 */
	private final double[] xs;
	private final double[] ys;
	private final double[] zs;
	/** 每个点的半宽。 */
	private final float[] half;
	private final boolean fixedWidth;
	private final float wx;
	private final float wy;
	private final float wz;
	private final float[] tail;
	private final float[] head;
	private final float alpha0;
	private final float alpha1;
	private double vx;
	private double vy;
	private double vz;

	private RibbonFx(Builder builder) {
		super(builder.xs[0], builder.ys[0], builder.zs[0], builder.life);
		this.texture = builder.texture;
		this.additive = builder.additive;
		this.xs = builder.xs;
		this.ys = builder.ys;
		this.zs = builder.zs;
		this.half = builder.half;
		this.fixedWidth = builder.fixedWidth;
		this.wx = builder.wx;
		this.wy = builder.wy;
		this.wz = builder.wz;
		this.tail = builder.tail;
		this.head = builder.head;
		this.alpha0 = builder.alpha0;
		this.alpha1 = builder.alpha1;
		this.vx = builder.vx;
		this.vy = builder.vy;
		this.vz = builder.vz;
	}

	static Builder along(ResourceLocation texture, boolean additive, double[] xs, double[] ys, double[] zs) {
		return new Builder(texture, additive, xs, ys, zs);
	}

	/** 两点的快捷构造：从 (x0,y0,z0) 到 (x1,y1,z1)。 */
	static Builder segment(ResourceLocation texture, boolean additive,
			double x0, double y0, double z0, double x1, double y1, double z1) {
		return along(texture, additive, new double[] {x0, x1}, new double[] {y0, y1}, new double[] {z0, z1});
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
		x += vx;
		y += vy;
		z += vz;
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
		float alpha = Mth.lerp(progress(partialTick), alpha0, alpha1);
		if (alpha <= 0.004F) {
			return;
		}
		// 整条带跟着速度走：第一个点的当前插值位置相对它的出生位置
		double ox = lerpX(partialTick) - xs[0];
		double oy = lerpY(partialTick) - ys[0];
		double oz = lerpZ(partialTick) - zs[0];
		int points = xs.length;
		for (int i = 0; i < points - 1; i++) {
			widthAt(i, ox, oy, oz, frame, WIDTH);
			widthAt(i + 1, ox, oy, oz, frame, NEXT_WIDTH);
			float t0 = (float) i / (points - 1);
			float t1 = (float) (i + 1) / (points - 1);
			float u0 = t0;
			float u1 = t1;
			float r0 = Mth.lerp(t0, tail[0], head[0]);
			float g0 = Mth.lerp(t0, tail[1], head[1]);
			float b0 = Mth.lerp(t0, tail[2], head[2]);
			float r1 = Mth.lerp(t1, tail[0], head[0]);
			float g1 = Mth.lerp(t1, tail[1], head[1]);
			float b1 = Mth.lerp(t1, tail[2], head[2]);
			float h0 = half[i];
			float h1 = half[i + 1];
			double ax = xs[i] + ox;
			double ay = ys[i] + oy;
			double az = zs[i] + oz;
			double bx = xs[i + 1] + ox;
			double by = ys[i + 1] + oy;
			double bz = zs[i + 1] + oz;

			Vertices.put(buffer, frame, ax + WIDTH.x * h0, ay + WIDTH.y * h0, az + WIDTH.z * h0, u0, 0.0F, r0, g0, b0, alpha, light);
			Vertices.put(buffer, frame, ax - WIDTH.x * h0, ay - WIDTH.y * h0, az - WIDTH.z * h0, u0, 1.0F, r0, g0, b0, alpha, light);
			Vertices.put(buffer, frame, bx - NEXT_WIDTH.x * h1, by - NEXT_WIDTH.y * h1, bz - NEXT_WIDTH.z * h1, u1, 1.0F, r1, g1, b1, alpha, light);
			Vertices.put(buffer, frame, bx + NEXT_WIDTH.x * h1, by + NEXT_WIDTH.y * h1, bz + NEXT_WIDTH.z * h1, u1, 0.0F, r1, g1, b1, alpha, light);
		}
	}

	/** 求第 {@code index} 个点上的半宽方向（单位向量）。 */
	private void widthAt(int index, double ox, double oy, double oz, Frame frame, Vector3f out) {
		if (fixedWidth) {
			out.set(wx, wy, wz).normalize();
			return;
		}
		int previous = Math.max(0, index - 1);
		int next = Math.min(xs.length - 1, index + 1);
		TANGENT.set((float) (xs[next] - xs[previous]), (float) (ys[next] - ys[previous]),
				(float) (zs[next] - zs[previous]));
		VIEW.set((float) (xs[index] + ox - frame.camX), (float) (ys[index] + oy - frame.camY),
				(float) (zs[index] + oz - frame.camZ));
		out.set(TANGENT).cross(VIEW);
		if (out.lengthSquared() < 1.0E-8F) {
			// 正好顺着带的方向看：随便取一个垂直方向
			out.set(TANGENT).cross(0.0F, 1.0F, 0.0F);
			if (out.lengthSquared() < 1.0E-8F) {
				out.set(1.0F, 0.0F, 0.0F);
			}
		}
		out.normalize();
	}

	static final class Builder {
		private final ResourceLocation texture;
		private final boolean additive;
		private final double[] xs;
		private final double[] ys;
		private final double[] zs;
		private float[] half;
		private boolean fixedWidth;
		private float wx;
		private float wy;
		private float wz;
		private float[] tail = {1.0F, 1.0F, 1.0F};
		private float[] head = {1.0F, 1.0F, 1.0F};
		private float alpha0 = 1.0F;
		private float alpha1;
		private int life = 3;
		private double vx;
		private double vy;
		private double vz;

		private Builder(ResourceLocation texture, boolean additive, double[] xs, double[] ys, double[] zs) {
			this.texture = texture;
			this.additive = additive;
			this.xs = xs;
			this.ys = ys;
			this.zs = zs;
			this.half = new float[xs.length];
		}

		/** 尾半宽 → 头半宽（格），中间线性过渡。 */
		Builder width(float tailHalf, float headHalf) {
			for (int i = 0; i < half.length; i++) {
				half[i] = Mth.lerp((float) i / (half.length - 1), tailHalf, headHalf);
			}
			return this;
		}

		/** 固定宽度方向（不必单位长，会被归一化）。不调用则面向镜头。 */
		Builder widthDirection(float x, float y, float z) {
			this.fixedWidth = true;
			this.wx = x;
			this.wy = y;
			this.wz = z;
			return this;
		}

		Builder tailColor(float r, float g, float b) {
			this.tail = new float[] {r, g, b};
			return this;
		}

		Builder headColor(float r, float g, float b) {
			this.head = new float[] {r, g, b};
			return this;
		}

		Builder alpha(float from, float to) {
			this.alpha0 = from;
			this.alpha1 = to;
			return this;
		}

		Builder life(int ticks) {
			this.life = ticks;
			return this;
		}

		Builder motion(double vx, double vy, double vz) {
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			return this;
		}

		RibbonFx build() {
			return new RibbonFx(this);
		}
	}
}
