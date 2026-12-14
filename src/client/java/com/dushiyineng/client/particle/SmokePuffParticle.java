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
 * 烟团。受光、无碰撞、边飘边膨胀，补在命中点后方拉开层次。
 */
public final class SmokePuffParticle extends TextureSheetParticle {
	private final float peakAlpha;

	public SmokePuffParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z,
			float r, float g, float b, float scale) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.95F;
		this.gravity = -0.002F;
		this.hasPhysics = false;
		setSize(0.08F, 0.08F);
		this.lifetime = (int) (18.0F + this.random.nextFloat() * 10.0F);
		this.quadSize = (0.09F + this.random.nextFloat() * 0.06F) * scale;
		this.peakAlpha = 0.22F + this.random.nextFloat() * 0.16F;
		this.setColor(r, g, b);
		this.alpha = 0.0F;
	}

	public SmokePuffParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		super.tick();
		this.quadSize += 0.0025F;
		float t = this.age / (float) this.lifetime;
		this.alpha = (t < 0.2F ? t / 0.2F : 1.0F - (t - 0.2F) / 0.8F) * this.peakAlpha;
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
			return new SmokePuffParticle(level, this.sprites, x, y, z, this.r, this.g, this.b, this.scale)
					.velocity(vx, vy, vz);
		}
	}
}
