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
 * 石屑。带重力、边飞边翻滚、撞到方块会停下来的碎块，受场景光照。
 *
 * <p>物理交给 {@code Particle#tick}（含与方块的碰撞），这里只管外观和淡出。
 */
public final class StoneShardParticle extends TextureSheetParticle {
	private final float spin;

	public StoneShardParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.98F;
		this.gravity = 0.7F;
		this.hasPhysics = true;
		setSize(0.08F, 0.08F);
		this.lifetime = (int) (16.0F + this.random.nextFloat() * 16.0F);
		this.quadSize = 0.06F + this.random.nextFloat() * 0.09F;
		this.oRoll = this.random.nextFloat() * Mth.TWO_PI;
		this.roll = this.oRoll;
		this.spin = (this.random.nextFloat() - 0.5F) * 0.9F;
		float tint = 0.52F + this.random.nextFloat() * 0.28F;
		this.rCol = tint;
		this.gCol = tint;
		this.bCol = tint * 1.03F;
	}

	public StoneShardParticle velocity(double vx, double vy, double vz) {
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

	/** {@code /particle} 与原版广播走的工厂。 */
	public static final class Provider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;

		public Provider(FabricSpriteProvider sprites) {
			this.sprites = sprites;
		}

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
				double x, double y, double z, double vx, double vy, double vz) {
			return new StoneShardParticle(level, this.sprites, x, y, z).velocity(vx, vy, vz);
		}
	}
}
