package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 一张贴图方片。四种摆法：
 * <ul>
 *   <li>{@link #CAMERA}：面向镜头 —— 闪光、光晕、烟团；</li>
 *   <li>{@link #NORMAL}：按给定法线摆放 —— 护盾甲片、垂直于拳路的冲击面；</li>
 *   <li>{@link #GROUND}：平铺在地面 —— 裂纹、地面冲击环；</li>
 *   <li>{@link #MOTION}：沿自身速度方向拉长 —— 飞出去的拖尾火星。</li>
 * </ul>
 *
 * <p>尺寸、颜色、不透明度都是"出生值 → 结束值"的线性插值，尺寸那一段走 ease-out：
 * 真实世界的爆闪都是先瞬间撑开再慢慢暗下去，没有匀速长大的。
 */
final class QuadFx extends Effect {
	static final int CAMERA = 0;
	static final int NORMAL = 1;
	static final int GROUND = 2;
	static final int MOTION = 3;

	private static final Vector3f RIGHT = new Vector3f();
	private static final Vector3f UP = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	private int facing = CAMERA;
	private double nx;
	private double ny = 1.0;
	private double nz;
	private double vx;
	private double vy;
	private double vz;
	private double gravity;
	private double drag = 1.0;
	private float size0;
	private float size1;
	private int growTicks;
	private float ratio = 1.0F;
	private float r0 = 1.0F;
	private float g0 = 1.0F;
	private float b0 = 1.0F;
	private float r1 = 1.0F;
	private float g1 = 1.0F;
	private float b1 = 1.0F;
	private float a0 = 1.0F;
	private float a1;
	private float roll0;
	private float roll1;
	private int fadeIn;
	private boolean lit;

	QuadFx(ResourceLocation texture, boolean additive, double x, double y, double z, int life) {
		super(x, y, z, life);
		this.texture = texture;
		this.additive = additive;
	}

	/** 出生尺寸 → 结束尺寸（格）。{@code growTicks} 是撑到结束尺寸所用的时间。 */
	QuadFx size(float from, float to, int growTicks) {
		this.size0 = from;
		this.size1 = to;
		this.growTicks = growTicks;
		return this;
	}

	/** 高宽比。1 是正方形。 */
	QuadFx ratio(float value) {
		this.ratio = value;
		return this;
	}

	/** 出生颜色 → 结束颜色（RGB，0～1）。 */
	QuadFx color(float[] from, float[] to) {
		this.r0 = from[0];
		this.g0 = from[1];
		this.b0 = from[2];
		this.r1 = to[0];
		this.g1 = to[1];
		this.b1 = to[2];
		return this;
	}

	/** 全程一个颜色。 */
	QuadFx color(float[] rgb) {
		return color(rgb, rgb);
	}

	QuadFx color(float r, float g, float b) {
		return color(new float[] {r, g, b}, new float[] {r, g, b});
	}

	/** 出生不透明度 → 结束不透明度。 */
	QuadFx alpha(float from, float to) {
		this.a0 = from;
		this.a1 = to;
		return this;
	}

	/** 出生滚转角 → 结束滚转角（弧度）。 */
	QuadFx roll(float from, float to) {
		this.roll0 = from;
		this.roll1 = to;
		return this;
	}

	/** 速度（格/tick）、每 tick 的竖直加速度、每 tick 的速度保留比例。 */
	QuadFx motion(double vx, double vy, double vz, double gravity, double drag) {
		this.vx = vx;
		this.vy = vy;
		this.vz = vz;
		this.gravity = gravity;
		this.drag = drag;
		return this;
	}

	/** 按法线摆放。 */
	QuadFx normal(double x, double y, double z) {
		this.facing = NORMAL;
		this.nx = x;
		this.ny = y;
		this.nz = z;
		return this;
	}

	/** 把法线绕竖轴转一个角（弧度），用来把一排面片撇成扇面。 */
	QuadFx fan(float radians) {
		double cosine = Math.cos(radians);
		double sine = Math.sin(radians);
		double x = nx * cosine - nz * sine;
		double z = nx * sine + nz * cosine;
		this.nx = x;
		this.nz = z;
		return this;
	}

	QuadFx ground() {
		this.facing = GROUND;
		return this;
	}

	/** 沿速度方向拉长。要先调用 {@link #motion}。 */
	QuadFx alongMotion() {
		this.facing = MOTION;
		return this;
	}

	/** 前 {@code ticks} 淡入。 */
	QuadFx fadeIn(int ticks) {
		this.fadeIn = ticks;
		return this;
	}

	/** 取场景光照（烟、尘这些不发光的才要）。 */
	QuadFx lit() {
		this.lit = true;
		return this;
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
		vy -= gravity;
		vx *= drag;
		vy *= drag;
		vz *= drag;
		x += vx;
		y += vy;
		z += vz;
		if (lit) {
			light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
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
		float time = time(partialTick);
		float p = progress(partialTick);
		float grow = growTicks <= 0 ? 1.0F : Math.min(1.0F, time / growTicks);
		grow = 1.0F - (1.0F - grow) * (1.0F - grow) * (1.0F - grow);
		float width = Mth.lerp(grow, size0, size1);
		float height = width * ratio;
		float alpha = Mth.lerp(p, a0, a1);
		if (fadeIn > 0) {
			alpha *= Math.min(1.0F, time / fadeIn);
		}
		if (alpha <= 0.004F) {
			return;
		}
		float r = Mth.lerp(p, r0, r1);
		float g = Mth.lerp(p, g0, g1);
		float b = Mth.lerp(p, b0, b1);
		basis(frame, Mth.lerp(p, roll0, roll1), RIGHT, UP);

		double cx = lerpX(partialTick);
		double cy = lerpY(partialTick);
		double cz = lerpZ(partialTick);
		double hw = width * 0.5D;
		double hh = height * 0.5D;
		double rx = RIGHT.x * hw;
		double ry = RIGHT.y * hw;
		double rz = RIGHT.z * hw;
		double ux = UP.x * hh;
		double uy = UP.y * hh;
		double uz = UP.z * hh;

		Vertices.put(buffer, frame, cx - rx + ux, cy - ry + uy, cz - rz + uz, 0.0F, 0.0F, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx + rx + ux, cy + ry + uy, cz + rz + uz, 1.0F, 0.0F, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx + rx - ux, cy + ry - uy, cz + rz - uz, 1.0F, 1.0F, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx - rx - ux, cy - ry - uy, cz - rz - uz, 0.0F, 1.0F, r, g, b, alpha, light);
	}

	/** 求这一帧的两根轴：{@code right} 是贴图的横向，{@code up} 是贴图的竖向（指向贴图上沿）。 */
	private void basis(Frame frame, float roll, Vector3f right, Vector3f up) {
		if (facing == GROUND) {
			right.set(-1.0F, 0.0F, 0.0F);
			up.set(0.0F, 0.0F, -1.0F);
			if (roll != 0.0F) {
				rotate(right, up, Mth.cos(roll), Mth.sin(roll));
			}
			return;
		}
		if (facing == NORMAL) {
			Vector3f normal = new Vector3f((float) nx, (float) ny, (float) nz).normalize();
			// right = n × up参考，up = right × n：贴图的"上"尽量朝世界正上
			right.set(normal).cross(0.0F, 1.0F, 0.0F);
			if (right.lengthSquared() < 1.0E-6F) {
				right.set(normal).cross(0.0F, 0.0F, -1.0F);
			}
			right.normalize();
			up.set(right).cross(normal).normalize();
			if (roll != 0.0F) {
				rotate(right, up, Mth.cos(roll), Mth.sin(roll));
			}
			return;
		}
		if (facing == MOTION) {
			// 把速度变回镜头空间，取它在屏幕上的方向角
			Vector3f local = new Vector3f((float) vx, (float) vy, (float) vz).rotate(frame.inverse);
			local.z = 0.0F;
			if (local.lengthSquared() > 1.0E-8F) {
				roll = (float) Mth.atan2(local.y, local.x);
			}
		}
		float c = Mth.cos(roll);
		float s = Mth.sin(roll);
		right.set(frame.right).mul(c).add(frame.up.x * s, frame.up.y * s, frame.up.z * s);
		up.set(frame.up).mul(c).add(-frame.right.x * s, -frame.right.y * s, -frame.right.z * s);
	}

	/** 在 right/up 平面内转一个角。 */
	private static void rotate(Vector3f right, Vector3f up, float c, float s) {
		float rx = right.x * c + up.x * s;
		float ry = right.y * c + up.y * s;
		float rz = right.z * c + up.z * s;
		up.set(up.x * c - right.x * s, up.y * c - right.y * s, up.z * c - right.z * s);
		right.set(rx, ry, rz);
	}
}
