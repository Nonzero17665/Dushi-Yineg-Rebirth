package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 冲击环。一根铺在任意平面上的环带：半径、厚度、亮度各自从出生值变到结束值。
 *
 * <p>不用"一整张方形环贴图"而是用一圈小方片拼：半径和厚度才能各自独立变化
 * （真实的冲击波是越扩越薄），也能沿圆周调制亮度，避免画出一根完美的圆。
 *
 * <p>半径走 ease-out —— 空气冲击波刚离手时最快，推到射程尽头时已经泄了力。
 */
final class RingFx extends Effect {
	private static final Vector3f NORMAL = new Vector3f();
	private static final Vector3f RIGHT = new Vector3f();
	private static final Vector3f UP = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	private final float nx;
	private final float ny;
	private final float nz;
	private final float r;
	private final float g;
	private final float b;
	private final float radius0;
	private final float radius1;
	private final float thick0;
	private final float thick1;
	private final float alpha0;
	private final float alpha1;
	/** 0～1：沿圆周的亮度起伏有多强。0 是一根均匀的环。 */
	private final float turbulence;
	/** 面向镜头：法线每帧朝镜头现算。环不论从哪个角度看都是正圆，不会侧成一条线。 */
	private final boolean facingCamera;
	/** 起伏图案绕法线转动的速度（弧度/tick），让环看起来在"翻滚"。 */
	private final float spin;
	private final float phase;
	/** 扇扫角：只画圆周上的一段。{@code TWO_PI} 是整圈（默认）。 */
	private final float sweep0;
	private final float sweep1;
	/** 扇扫起点相对相位的位置（弧度）。用来看住"刀光朝哪边鼓"。 */
	private final float arcOffset;
	/** 两端收尖：沿扇扫方向按正弦淡入淡出，画出来是月牙而不是扇形。 */
	private final boolean taper;
	private double vx;
	private double vy;
	private double vz;

	private RingFx(Builder builder) {
		super(builder.x, builder.y, builder.z, builder.life);
		this.texture = builder.texture;
		this.additive = builder.additive;
		this.nx = (float) builder.nx;
		this.ny = (float) builder.ny;
		this.nz = (float) builder.nz;
		this.r = builder.r;
		this.g = builder.g;
		this.b = builder.b;
		this.radius0 = builder.radius0;
		this.radius1 = builder.radius1;
		this.thick0 = builder.thick0;
		this.thick1 = builder.thick1;
		this.alpha0 = builder.alpha0;
		this.alpha1 = builder.alpha1;
		this.turbulence = builder.turbulence;
		this.facingCamera = builder.facingCamera;
		this.spin = builder.spin;
		this.phase = builder.phase;
		this.sweep0 = builder.sweep0;
		this.sweep1 = builder.sweep1;
		this.arcOffset = builder.arcOffset;
		this.taper = builder.taper;
		this.vx = builder.vx;
		this.vy = builder.vy;
		this.vz = builder.vz;
	}

	static Builder at(ResourceLocation texture, boolean additive, double x, double y, double z) {
		return new Builder(texture, additive, x, y, z);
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
		float time = time(partialTick);
		float p = progress(partialTick);
		float alpha = Mth.lerp(p, alpha0, alpha1);
		if (alpha <= 0.004F) {
			return;
		}
		float eased = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
		float sweep = Mth.lerp(eased, sweep0, sweep1);
		if (sweep <= 0.02F) {
			return;
		}
		float radius = Mth.lerp(eased, radius0, radius1);
		float thick = Mth.lerp(p, thick0, thick1);
		float inner = radius - thick * 0.5F;
		float outer = radius + thick * 0.5F;

		double centerX = lerpX(partialTick);
		double centerY = lerpY(partialTick);
		double centerZ = lerpZ(partialTick);
		if (facingCamera) {
			NORMAL.set((float) (centerX - frame.camX), (float) (centerY - frame.camY),
					(float) (centerZ - frame.camZ));
		} else {
			NORMAL.set(nx, ny, nz);
		}
		NORMAL.normalize();
		// 法线接近竖直时把"上"参考换成水平方向，否则叉积退化成零向量
		boolean vertical = Math.abs(NORMAL.y) > 0.9F;
		RIGHT.set(NORMAL).cross(0.0F, vertical ? 0.0F : 1.0F, vertical ? -1.0F : 0.0F).normalize();
		UP.set(RIGHT).cross(NORMAL).normalize();

		double cx = centerX;
		double cy = centerY;
		double cz = centerZ;
		int segments = Mth.clamp((int) (radius * 16.0F * (sweep / Mth.TWO_PI)), 8, 96);
		float step = sweep / segments;
		float base = phase + spin * time + arcOffset;
		float previous = base;
		for (int i = 0; i < segments; i++) {
			float next = base + (i + 1) * step;
			float u0 = (float) i / segments;
			float u1 = (float) (i + 1) / segments;
			// 两端收尖：alpha 沿扇扫长度乘 sin(πu)，中间最亮、两头归零
			float taperA = taper ? Mth.sin((float) Math.PI * u0) : 1.0F;
			float taperB = taper ? Mth.sin((float) Math.PI * u1) : 1.0F;
			float alphaA = alpha * taperA * modulation(previous + time * 0.31F);
			float alphaB = alpha * taperB * modulation(next + time * 0.31F);
			float ca = Mth.cos(previous);
			float sa = Mth.sin(previous);
			float cb = Mth.cos(next);
			float sb = Mth.sin(next);

			// 每个小方片：内缘 a → 外缘 a → 外缘 b → 内缘 b；v=0 是贴图的内软一侧
			corner(buffer, frame, cx, cy, cz, ca, sa, inner, u0, 0.0F, alphaA);
			corner(buffer, frame, cx, cy, cz, ca, sa, outer, u0, 1.0F, alphaA);
			corner(buffer, frame, cx, cy, cz, cb, sb, outer, u1, 1.0F, alphaB);
			corner(buffer, frame, cx, cy, cz, cb, sb, inner, u1, 0.0F, alphaB);
			previous = next;
		}
	}

	private void corner(BufferBuilder buffer, Frame frame, double cx, double cy, double cz,
			float cosine, float sine, float distance, float u, float v, float alpha) {
		double dx = RIGHT.x * cosine + UP.x * sine;
		double dy = RIGHT.y * cosine + UP.y * sine;
		double dz = RIGHT.z * cosine + UP.z * sine;
		Vertices.put(buffer, frame, cx + dx * distance, cy + dy * distance, cz + dz * distance,
				u, v, r, g, b, alpha, light);
	}

	/** 沿圆周的亮度调制，范围 1 - 0.75·turbulence ～ 1。两个不通约的正弦相乘，看起来像噪声。 */
	private float modulation(float angle) {
		if (turbulence <= 0.0F) {
			return 1.0F;
		}
		float wave = Mth.sin(angle * 3.0F + phase) * Mth.sin(angle * 5.0F - phase * 1.7F);
		return 1.0F - turbulence * 0.75F * (0.5F + 0.5F * wave);
	}

	/** 配方用的链式参数表。参数多，逐个具名可读性比一长串构造参数好。 */
	static final class Builder {
		private final ResourceLocation texture;
		private final boolean additive;
		private final double x;
		private final double y;
		private final double z;
		private int life = 6;
		private double nx;
		private double ny = 1.0;
		private double nz;
		private float radius0 = 0.2F;
		private float radius1 = 3.0F;
		private float thick0 = 0.3F;
		private float thick1 = 0.1F;
		private float alpha0 = 1.0F;
		private float alpha1;
		private float r = 1.0F;
		private float g = 1.0F;
		private float b = 1.0F;
		private float turbulence;
		private boolean facingCamera;
		private float spin;
		private float phase;
		private float sweep0 = Mth.TWO_PI;
		private float sweep1 = Mth.TWO_PI;
		private float arcOffset;
		private boolean taper;
		private double vx;
		private double vy;
		private double vz;

		private Builder(ResourceLocation texture, boolean additive, double x, double y, double z) {
			this.texture = texture;
			this.additive = additive;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		Builder life(int ticks) {
			this.life = ticks;
			return this;
		}

		/** 环所在平面的法线。竖直平面（比如垂直于拳路）传方向向量，平铺地面传 (0,1,0)。 */
		Builder normal(double x, double y, double z) {
			this.nx = x;
			this.ny = y;
			this.nz = z;
			return this;
		}

		/** 中线半径：出生 → 结束（格）。 */
		Builder radius(float from, float to) {
			this.radius0 = from;
			this.radius1 = to;
			return this;
		}

		/** 径向厚度：出生 → 结束（格）。 */
		Builder thickness(float from, float to) {
			this.thick0 = from;
			this.thick1 = to;
			return this;
		}

		Builder alpha(float from, float to) {
			this.alpha0 = from;
			this.alpha1 = to;
			return this;
		}

		Builder color(float r, float g, float b) {
			this.r = r;
			this.g = g;
			this.b = b;
			return this;
		}

		Builder color(float[] rgb) {
			return color(rgb[0], rgb[1], rgb[2]);
		}

		/** 面向镜头，忽略 {@link #normal}。有朝向的环从侧面看会细成一条线，这一层保证任何角度都读得出"一圈"。 */
		Builder facingCamera() {
			this.facingCamera = true;
			return this;
		}

		Builder turbulence(float amount) {
			this.turbulence = amount;
			return this;
		}

		/** 亮度起伏图案转多快（弧度/tick）。 */
		Builder spin(float radiansPerTick) {
			this.spin = radiansPerTick;
			return this;
		}

		Builder phase(float radians) {
			this.phase = radians;
			return this;
		}

		/**
		 * 只画圆周上的一段（扇扫）：出生角 → 结束角，弧度。
		 * 刀光就是这样"从窄扫到宽"的一小段，而不是一圈同心环。
		 */
		Builder sweep(float from, float to) {
			this.sweep0 = from;
			this.sweep1 = to;
			return this;
		}

		/** 扇扫的起点角（弧度）。要它朝目标鼓出去就传目标在屏幕平面上的角度。 */
		Builder arcOffset(float radians) {
			this.arcOffset = radians;
			return this;
		}

		/** 两端收尖：画出来是月牙，不是扇形。 */
		Builder taper() {
			this.taper = true;
			return this;
		}

		Builder motion(double vx, double vy, double vz) {
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			return this;
		}

		RingFx build() {
			return new RingFx(this);
		}
	}
}
