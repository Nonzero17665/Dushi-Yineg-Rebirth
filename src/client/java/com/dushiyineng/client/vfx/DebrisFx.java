package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 真正有体积的碎片：旋转的小立方体，补足只有平面方片时的“纸片感”。 */
final class DebrisFx extends Effect {
	private final ResourceLocation texture;
	private final boolean additive;
	private final float size;
	private final float r;
	private final float g;
	private final float b;
	private final float alpha0;
	private double vx;
	private double vy;
	private double vz;
	private final double gravity;
	private final double drag;
	private final float spinX;
	private final float spinY;
	private final float spinZ;
	private final Quaternionf rotation = new Quaternionf();
	private float roll;

	private DebrisFx(Builder builder) {
		super(builder.x, builder.y, builder.z, builder.life);
		this.texture = builder.texture;
		this.additive = builder.additive;
		this.size = builder.size;
		this.r = builder.r;
		this.g = builder.g;
		this.b = builder.b;
		this.alpha0 = builder.alpha0;
		this.vx = builder.vx;
		this.vy = builder.vy;
		this.vz = builder.vz;
		this.gravity = builder.gravity;
		this.drag = builder.drag;
		this.spinX = builder.spinX;
		this.spinY = builder.spinY;
		this.spinZ = builder.spinZ;
		this.roll = builder.roll;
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
		vy -= gravity;
		vx *= drag;
		vy *= drag;
		vz *= drag;
		x += vx;
		y += vy;
		z += vz;
		roll += 0.1F;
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
		float alpha = alpha0 * (1.0F - p);
		if (alpha <= 0.004F) {
			return;
		}
		double cx = lerpX(partialTick);
		double cy = lerpY(partialTick);
		double cz = lerpZ(partialTick);
		rotation.identity().rotateXYZ(spinX * time(partialTick), spinY * time(partialTick),
				spinZ * time(partialTick) + roll);
		float h = size * 0.5F;
		Vector3f[] corners = {
				new Vector3f(-h, -h, -h).rotate(rotation),
				new Vector3f(h, -h, -h).rotate(rotation),
				new Vector3f(h, h, -h).rotate(rotation),
				new Vector3f(-h, h, -h).rotate(rotation),
				new Vector3f(-h, -h, h).rotate(rotation),
				new Vector3f(h, -h, h).rotate(rotation),
				new Vector3f(h, h, h).rotate(rotation),
				new Vector3f(-h, h, h).rotate(rotation)};
		int[][] faces = {
				{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 5, 1, 0},
				{3, 2, 6, 7}, {4, 0, 3, 7}, {1, 5, 6, 2}};
		float[][] uvs = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
		for (int[] face : faces) {
			for (int i = 0; i < 4; i++) {
				Vector3f v = corners[face[i]];
				Vertices.put(buffer, frame, cx + v.x, cy + v.y, cz + v.z,
						uvs[i][0], uvs[i][1], r, g, b, alpha, light);
			}
		}
	}

	static final class Builder {
		private final ResourceLocation texture;
		private final boolean additive;
		private final double x;
		private final double y;
		private final double z;
		private int life = 9;
		private float size = 0.2F;
		private float r = 1.0F;
		private float g = 1.0F;
		private float b = 1.0F;
		private float alpha0 = 0.9F;
		private double vx;
		private double vy;
		private double vz;
		private double gravity = 0.08D;
		private double drag = 0.92D;
		private float spinX;
		private float spinY;
		private float spinZ;
		private float roll;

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

		Builder size(float value) {
			this.size = value;
			return this;
		}

		Builder color(float[] rgb) {
			this.r = rgb[0];
			this.g = rgb[1];
			this.b = rgb[2];
			return this;
		}

		Builder alpha(float value) {
			this.alpha0 = value;
			return this;
		}

		Builder motion(double vx, double vy, double vz, double gravity, double drag) {
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			this.gravity = gravity;
			this.drag = drag;
			return this;
		}

		Builder spin(float x, float y, float z) {
			this.spinX = x;
			this.spinY = y;
			this.spinZ = z;
			return this;
		}

		DebrisFx build() {
			return new DebrisFx(this);
		}
	}
}
