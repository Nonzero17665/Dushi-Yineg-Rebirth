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
 * 火星。自发光的小火花：带重力、会落地，从白黄一路烧到暗红再灭。
 *
 * <p>始终全亮 —— 它自己是光源，不该跟着环境变暗。
 */
public final class EmberParticle extends TextureSheetParticle {
	public EmberParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.96F;
		this.gravity = 0.3F;
		this.hasPhysics = true;
		setSize(0.02F, 0.02F);
		this.lifetime = (int) (8.0F + this.random.nextFloat() * 10.0F);
		this.quadSize = 0.05F + this.random.nextFloat() * 0.05F;
	}

	public EmberParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		super.tick();
		float t = this.age / (float) this.lifetime;
		if (t < 0.35F) {
			this.setColor(1.0F, 0.92F - t * 0.6F, 0.55F - t * 1.2F);
		} else {
			this.setColor(1.0F - (t - 0.35F) * 0.7F, 0.71F - (t - 0.35F) * 1.0F, 0.13F);
		}
		this.alpha = 1.0F - Math.max(0.0F, t - 0.5F) * 2.0F;
	}

	@Override
	public int getLightColor(float partialTick) {
		return 0xF000F0;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	/** {@code /particle} 与原版广播走的工厂。 */
	public static final class Provider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;

		public Provider(FabricSpriteProvider sprites) {
			this.sprites = sprites;
		}

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
				double x, double y, double z, double vx, double vy, double vz) {
			return new EmberParticle(level, this.sprites, x, y, z).velocity(vx, vy, vz);
		}
	}
}
