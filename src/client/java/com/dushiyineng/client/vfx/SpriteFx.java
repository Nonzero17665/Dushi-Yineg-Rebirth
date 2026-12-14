package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 逐帧序列方片。贴图是 cols×rows 的 sprite sheet，播放时按寿命取当前帧。
 * 用来给电弧、裂缝、气旋和重力核心提供“有重心的主体”，而不是只靠程序化面片。
 */
final class SpriteFx extends Effect {
	private static final Vector3f RIGHT = new Vector3f();
	private static final Vector3f UP = new Vector3f();

	private final ResourceLocation texture;
	private final boolean additive;
	private final int columns;
	private final int rows;
	private final int frames;
	private final float size0;
	private final float size1;
	private final int growTicks;
	private final float ratio;
	private final float r0;
	private final float g0;
	private final float b0;
	private final float r1;
	private final float g1;
	private final float b1;
	private final float a0;
	private final float a1;
	private final float roll0;
	private final float roll1;
	private final int fadeIn;

	private SpriteFx(Builder builder) {
		super(builder.x, builder.y, builder.z, builder.life);
		this.texture = builder.texture;
		this.additive = builder.additive;
		this.columns = builder.columns;
		this.rows = builder.rows;
		this.frames = builder.frames;
		this.size0 = builder.size0;
		this.size1 = builder.size1;
		this.growTicks = builder.growTicks;
		this.ratio = builder.ratio;
		this.r0 = builder.r0;
		this.g0 = builder.g0;
		this.b0 = builder.b0;
		this.r1 = builder.r1;
		this.g1 = builder.g1;
		this.b1 = builder.b1;
		this.a0 = builder.a0;
		this.a1 = builder.a1;
		this.roll0 = builder.roll0;
		this.roll1 = builder.roll1;
		this.fadeIn = builder.fadeIn;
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
		float t = time(partialTick);
		float p = progress(partialTick);
		float grow = growTicks <= 0 ? 1.0F : Math.min(1.0F, t / growTicks);
		grow = 1.0F - (1.0F - grow) * (1.0F - grow) * (1.0F - grow);
		float size = Mth.lerp(grow, size0, size1);
		float alpha = Mth.lerp(p, a0, a1);
		if (fadeIn > 0) {
			alpha *= Math.min(1.0F, t / fadeIn);
		}
		if (alpha <= 0.004F || size <= 0.001F) {
			return;
		}
		int frameIndex = Math.min(frames - 1, (int) (p * frames));
		int column = frameIndex % columns;
		int row = frameIndex / columns;
		float u0 = (float) column / columns;
		float u1 = (float) (column + 1) / columns;
		float v0 = (float) row / rows;
		float v1 = (float) (row + 1) / rows;
		float roll = Mth.lerp(p, roll0, roll1);
		float cosine = Mth.cos(roll);
		float sine = Mth.sin(roll);
		RIGHT.set(frame.right).mul(cosine).add(frame.up.x * sine, frame.up.y * sine, frame.up.z * sine);
		UP.set(frame.up).mul(cosine).add(-frame.right.x * sine, -frame.right.y * sine, -frame.right.z * sine);
		float width = size * 0.5F;
		float height = size * ratio * 0.5F;
		double cx = lerpX(partialTick);
		double cy = lerpY(partialTick);
		double cz = lerpZ(partialTick);
		float r = Mth.lerp(p, r0, r1);
		float g = Mth.lerp(p, g0, g1);
		float b = Mth.lerp(p, b0, b1);
		Vertices.put(buffer, frame, cx - RIGHT.x * width + UP.x * height,
				cy - RIGHT.y * width + UP.y * height, cz - RIGHT.z * width + UP.z * height,
				u0, v0, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx + RIGHT.x * width + UP.x * height,
				cy + RIGHT.y * width + UP.y * height, cz + RIGHT.z * width + UP.z * height,
				u1, v0, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx + RIGHT.x * width - UP.x * height,
				cy + RIGHT.y * width - UP.y * height, cz + RIGHT.z * width - UP.z * height,
				u1, v1, r, g, b, alpha, light);
		Vertices.put(buffer, frame, cx - RIGHT.x * width - UP.x * height,
				cy - RIGHT.y * width - UP.y * height, cz - RIGHT.z * width - UP.z * height,
				u0, v1, r, g, b, alpha, light);
	}

	static final class Builder {
		private final ResourceLocation texture;
		private final boolean additive;
		private final double x;
		private final double y;
		private final double z;
		private int life = 8;
		private int columns = 4;
		private int rows = 4;
		private int frames = 16;
		private float size0 = 0.3F;
		private float size1 = 1.6F;
		private int growTicks = 5;
		private float ratio = 1.0F;
		private float r0 = 1.0F;
		private float g0 = 1.0F;
		private float b0 = 1.0F;
		private float r1 = 1.0F;
		private float g1 = 1.0F;
		private float b1 = 1.0F;
		private float a0 = 0.0F;
		private float a1 = 1.0F;
		private float roll0;
		private float roll1;
		private int fadeIn;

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

		Builder size(float from, float to, int growTicks) {
			this.size0 = from;
			this.size1 = to;
			this.growTicks = growTicks;
			return this;
		}

		Builder ratio(float value) {
			this.ratio = value;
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
			this.a0 = from;
			this.a1 = to;
			return this;
		}

		Builder roll(float from, float to) {
			this.roll0 = from;
			this.roll1 = to;
			return this;
		}

		Builder fadeIn(int ticks) {
			this.fadeIn = ticks;
			return this;
		}

		SpriteFx build() {
			return new SpriteFx(this);
		}
	}
}
