package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 可变网格面片。不是一张固定方片，而是一张 8×8 顶点网格：
 * 每个顶点按空间波函数沿法线位移，形成真正会“变形”的面，而不是只做缩放/旋转。
 */
final class MorphMeshFx extends Effect {
	private static final Vector3f RIGHT = new Vector3f();
	private static final Vector3f UP = new Vector3f();
	private static final Vector3f NORMAL = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	private final boolean cameraFacing;
	private final float nx;
	private final float ny;
	private final float nz;
	private final float width;
	private final float height;
	private final int segments;
	private final int sheetColumns;
	private final int sheetRows;
	private final float amplitude;
	private final float dissolve;
	private final float r0;
	private final float g0;
	private final float b0;
	private final float r1;
	private final float g1;
	private final float b1;
	private final float alpha0;
	private final float alpha1;

	private MorphMeshFx(Builder builder) {
		super(builder.x, builder.y, builder.z, builder.life);
		this.texture = builder.texture;
		this.additive = builder.additive;
		this.cameraFacing = builder.cameraFacing;
		this.nx = builder.nx;
		this.ny = builder.ny;
		this.nz = builder.nz;
		this.width = builder.width;
		this.height = builder.height;
		this.segments = builder.segments;
		this.sheetColumns = builder.sheetColumns;
		this.sheetRows = builder.sheetRows;
		this.amplitude = builder.amplitude;
		this.dissolve = builder.dissolve;
		this.r0 = builder.r0;
		this.g0 = builder.g0;
		this.b0 = builder.b0;
		this.r1 = builder.r1;
		this.g1 = builder.g1;
		this.b1 = builder.b1;
		this.alpha0 = builder.alpha0;
		this.alpha1 = builder.alpha1;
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
		float t = time(partialTick);
		float alpha = Mth.lerp(p, alpha0, alpha1);
		if (alpha <= 0.004F) {
			return;
		}
		if (cameraFacing) {
			RIGHT.set(frame.right);
			UP.set(frame.up);
			NORMAL.set(RIGHT).cross(UP).normalize();
		} else {
			NORMAL.set(nx, ny, nz).normalize();
			RIGHT.set(NORMAL).cross(0.0F, 1.0F, 0.0F);
			if (RIGHT.lengthSquared() < 1.0E-6F) {
				RIGHT.set(NORMAL).cross(0.0F, 0.0F, -1.0F);
			}
			RIGHT.normalize();
			UP.set(RIGHT).cross(NORMAL).normalize();
		}
		double cx = lerpX(partialTick);
		double cy = lerpY(partialTick);
		double cz = lerpZ(partialTick);
		float fade = 1.0F - (1.0F - p) * (1.0F - p);
		int frameCount = sheetColumns * sheetRows;
		int frameIndex = Math.min(frameCount - 1, (int) (p * frameCount));
		float sheetU = (float) (frameIndex % sheetColumns) / sheetColumns;
		float sheetV = (float) (frameIndex / sheetColumns) / sheetRows;
		float sheetW = 1.0F / sheetColumns;
		float sheetH = 1.0F / sheetRows;
		for (int iz = 0; iz < segments; iz++) {
			for (int ix = 0; ix < segments; ix++) {
				// 后段逐格溶解：不是整张面一起淡出，而是先掉出一些格子，留下被撕开的边缘。
				if (dissolve > 0.0F && p > dissolve) {
					float threshold = Mth.clamp((p - dissolve) / (1.0F - dissolve), 0.0F, 1.0F);
					float cell = Mth.frac(Mth.sin(ix * 12.9898F + iz * 78.233F) * 43758.5453F);
					if (cell < threshold * 0.72F) {
						continue;
					}
				}
				float u0 = (float) ix / segments;
				float u1 = (float) (ix + 1) / segments;
				float v0 = (float) iz / segments;
				float v1 = (float) (iz + 1) / segments;
				corner(buffer, frame, cx, cy, cz, u0, v0, sheetU, sheetV, sheetW, sheetH, t, p, fade);
				corner(buffer, frame, cx, cy, cz, u1, v0, sheetU, sheetV, sheetW, sheetH, t, p, fade);
				corner(buffer, frame, cx, cy, cz, u1, v1, sheetU, sheetV, sheetW, sheetH, t, p, fade);
				corner(buffer, frame, cx, cy, cz, u0, v1, sheetU, sheetV, sheetW, sheetH, t, p, fade);
			}
		}
	}

	private void corner(BufferBuilder buffer, Frame frame, double cx, double cy, double cz,
			float u, float v, float sheetU, float sheetV, float sheetW, float sheetH,
			float time, float progress, float fade) {
		float wave = Mth.sin(u * 13.0F + v * 7.0F + time * 0.55F) * amplitude * fade;
		double bx = RIGHT.x * (u - 0.5F) * width + UP.x * (v - 0.5F) * height
				+ NORMAL.x * wave;
		double by = RIGHT.y * (u - 0.5F) * width + UP.y * (v - 0.5F) * height
				+ NORMAL.y * wave;
		double bz = RIGHT.z * (u - 0.5F) * width + UP.z * (v - 0.5F) * height
				+ NORMAL.z * wave;
		float r = Mth.lerp(progress, r0, r1);
		float g = Mth.lerp(progress, g0, g1);
		float b = Mth.lerp(progress, b0, b1);
		// 方形网格不能露出硬直边：四周按到边的距离淡出，面片看起来像一团有厚度、会呼吸的场。
		float edge = Math.min(Math.min(u, 1.0F - u), Math.min(v, 1.0F - v));
		float edgeFade = Mth.clamp(edge / 0.16F, 0.0F, 1.0F);
		edgeFade = edgeFade * edgeFade * (3.0F - 2.0F * edgeFade);
		float alpha = Mth.lerp(progress, alpha0, alpha1) * edgeFade
				* (0.82F + 0.18F * Mth.sin(u * 9.0F + v * 5.0F - time * 0.8F));
		Vertices.put(buffer, frame, cx + bx, cy + by, cz + bz,
				sheetU + u * sheetW, sheetV + v * sheetH,
				r, g, b, alpha, light);
	}

	static final class Builder {
		private final ResourceLocation texture;
		private final boolean additive;
		private final double x;
		private final double y;
		private final double z;
		private int life = 9;
		private boolean cameraFacing = true;
		private float nx;
		private float ny;
		private float nz;
		private float width = 2.0F;
		private float height = 2.0F;
		private int segments = 8;
		private int sheetColumns = 1;
		private int sheetRows = 1;
		private float amplitude = 0.12F;
		private float dissolve;
		private float r0 = 1.0F;
		private float g0 = 1.0F;
		private float b0 = 1.0F;
		private float r1 = 1.0F;
		private float g1 = 1.0F;
		private float b1 = 1.0F;
		private float alpha0 = 0.0F;
		private float alpha1 = 0.7F;

		private Builder(ResourceLocation texture, boolean additive, double x, double y, double z) {
			this.texture = texture;
			this.additive = additive;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		Builder life(int value) {
			this.life = value;
			return this;
		}

		Builder size(float w, float h) {
			this.width = w;
			this.height = h;
			return this;
		}

		Builder segments(int value) {
			this.segments = Mth.clamp(value, 2, 24);
			return this;
		}

		Builder sheet(int columns, int rows) {
			this.sheetColumns = Math.max(1, columns);
			this.sheetRows = Math.max(1, rows);
			return this;
		}

		Builder amplitude(float value) {
			this.amplitude = value;
			return this;
		}

		/** 从生命周期的这个比例开始，逐格掉块。0 表示不溶解。 */
		Builder dissolve(float value) {
			this.dissolve = Mth.clamp(value, 0.0F, 0.98F);
			return this;
		}

		Builder normal(float x, float y, float z) {
			this.cameraFacing = false;
			this.nx = x;
			this.ny = y;
			this.nz = z;
			return this;
		}

		Builder color(float[] from, float[] to) {
			this.r0 = from[0];
			this.g0 = from[1];
			this.b0 = from[2];
			this.r1 = to[0];
			this.g1 = to[1];
			this.b1 = to[2];
			return this;
		}

		Builder color(float[] rgb) {
			return color(rgb, rgb);
		}

		Builder alpha(float from, float to) {
			this.alpha0 = from;
			this.alpha1 = to;
			return this;
		}

		MorphMeshFx build() {
			return new MorphMeshFx(this);
		}
	}
}
