package com.dushiyineng.client.particle;

import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteProvider;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * 短命火花。自发光、带一点重力与碰撞，用来补命中点的"亮点"。
 */
public final class SparkParticle extends TextureSheetParticle {
	public SparkParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z,
			float r, float g, float b, float scale) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.90F;
		this.gravity = 0.15F;
		this.hasPhysics = true;
		setSize(0.02F, 0.02F);
		this.lifetime = (int) (4.0F + this.random.nextFloat() * 5.0F);
		this.quadSize = (0.05F + this.random.nextFloat() * 0.04F) * scale;
		this.setColor(r, g, b);
	}

	public SparkParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.age > this.lifetime - 3) {
			this.alpha = Math.max(0.0F, (this.lifetime - this.age) / 3.0F);
		}
	}

	@Override
	public int getLightColor(float partialTick) {
		return 0xF000F0;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	public static final class Provider implements ParticleProvider<SimpleParticleType> {
		private final FabricSpriteProvider sprites;
		private final float r;
		private final float g;
		private final float b;
		private final float scale;

		public Provider(FabricSpriteProvider sprites, float r, float g, float b, float scale) {
			this.sprites = sprites;
			this.r = r;
			this.g = g;
			this.b = b;
			this.scale = scale;
		}

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
				double x, double y, double z, double vx, double vy, double vz) {
			return new SparkParticle(level, this.sprites, x, y, z, this.r, this.g, this.b, this.scale)
					.velocity(vx, vy, vz);
		}
	}
}
