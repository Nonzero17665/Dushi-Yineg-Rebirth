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
 * 柔尘点。烟尘的基本单元：慢慢上浮、前段淡入后段淡出，受场景光照。
 *
 * <p>颜色由调用方用 {@link #setColor} 覆盖 —— 蛮力的尘偏土黄，硬化的尘偏石灰。
 */
public final class DustMoteParticle extends TextureSheetParticle {
	private float peakAlpha;

	/**
	 * 用三参构造再由调用方写速度：六参构造会把传入的速度随机打乱，
	 * 不适合"朝指定方向飘"。
	 */
	public DustMoteParticle(ClientLevel level, SpriteSet sprites, double x, double y, double z) {
		super(level, x, y, z);
		pickSprite(sprites);
		this.friction = 0.94F;
		this.gravity = 0.0F;
		this.hasPhysics = false;
		this.lifetime = (int) (10.0F + this.random.nextFloat() * 12.0F);
		this.quadSize = 0.10F + this.random.nextFloat() * 0.16F;
		this.peakAlpha = 0.35F + this.random.nextFloat() * 0.30F;
		this.rCol = 0.62F;
		this.gCol = 0.56F;
		this.bCol = 0.48F;
		this.alpha = 0.0F;
		this.roll = this.random.nextFloat() * Mth.TWO_PI;
		this.oRoll = this.roll;
	}

	/** 尘点的最高不透明度。 */
	public DustMoteParticle peakAlpha(float alpha) {
		this.peakAlpha = alpha;
		return this;
	}

	public DustMoteParticle velocity(double vx, double vy, double vz) {
		this.xd = vx;
		this.yd = vy;
		this.zd = vz;
		return this;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		if (this.age++ >= this.lifetime) {
			this.remove();
			return;
		}
		this.xd *= this.friction;
		this.yd = this.yd * this.friction + 0.0015D;
		this.zd *= this.friction;
		this.x += this.xd;
		this.y += this.yd;
		this.z += this.zd;
		float t = this.age / (float) this.lifetime;
		this.alpha = (t < 0.2F ? t / 0.2F : 1.0F - (t - 0.2F) / 0.8F) * this.peakAlpha;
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
			return new DustMoteParticle(level, this.sprites, x, y, z).velocity(vx, vy, vz);
		}
	}
}
