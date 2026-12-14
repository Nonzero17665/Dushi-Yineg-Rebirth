package com.dushiyineng.client.particle;

import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteProvider;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * 可上色的碎屑。血滴、玻璃片、石屑共用一套物理，只换颜色/大小。
 *
 * <p>走受光渲染（{@link ParticleRenderType#PARTICLE_SHEET_LIT}）：它们是场景里的实体碎片，
 * 不该像发光体一样无视环境亮度。
 */
public final class TintedShardParticle extends TextureSheetParticle {
	private final float spin;

	public TintedShardParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z,
			float r, float g, float b, float scale) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.96F;
		this.gravity = 0.55F;
		this.hasPhysics = true;
		setSize(0.04F, 0.04F);
		this.lifetime = (int) (14.0F + this.random.nextFloat() * 12.0F);
		this.quadSize = (0.045F + this.random.nextFloat() * 0.05F) * scale;
		this.oRoll = this.random.nextFloat() * Mth.TWO_PI;
		this.roll = this.oRoll;
		this.spin = (this.random.nextFloat() - 0.5F) * 1.2F;
		this.setColor(r, g, b);
	}

	public TintedShardParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		this.oRoll = this.roll;
		this.roll += this.spin;
		super.tick();
		if (this.age > this.lifetime - 4) {
			this.alpha = Math.max(0.0F, (this.lifetime - this.age) / 4.0F);
		}
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_LIT;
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
			return new TintedShardParticle(level, this.sprites, x, y, z, this.r, this.g, this.b, this.scale)
					.velocity(vx, vy, vz);
		}
	}
}
