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
 * 可上色的能量光点。诅咒能量/蓄力/领域用，始终全亮，轻微上浮后淡出。
 */
public final class TintedMoteParticle extends TextureSheetParticle {
	private final float peakAlpha;

	public TintedMoteParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z,
			float r, float g, float b, float scale) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.93F;
		this.gravity = -0.002F;
		this.hasPhysics = false;
		setSize(0.03F, 0.03F);
		this.lifetime = (int) (12.0F + this.random.nextFloat() * 14.0F);
		this.quadSize = (0.055F + this.random.nextFloat() * 0.075F) * scale;
		this.peakAlpha = 0.55F + this.random.nextFloat() * 0.35F;
		this.setColor(r, g, b);
		this.alpha = 0.0F;
	}

	public TintedMoteParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		super.tick();
		float t = this.age / (float) this.lifetime;
		this.alpha = (t < 0.15F ? t / 0.15F : 1.0F - (t - 0.15F) / 0.85F) * this.peakAlpha;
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
			return new TintedMoteParticle(level, this.sprites, x, y, z, this.r, this.g, this.b, this.scale)
					.velocity(vx, vy, vz);
		}
	}
}
