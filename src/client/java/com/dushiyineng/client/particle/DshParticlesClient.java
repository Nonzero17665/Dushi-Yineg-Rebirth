package com.dushiyineng.client.particle;

import com.dushiyineng.core.DshParticles;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteProvider;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;

/**
 * 模组粒子的客户端工厂注册。
 *
 * <p>只注册走原版渲染类型的粒子（受光照、带碰撞的碎屑）。发光体另有一套批量渲染器，
 * 见 {@code client.vfx.SkillFxEngine} —— 原版粒子引擎不会渲染它排序表以外的渲染类型。
 *
 * <p>注册的是"延迟工厂"：贴图集在资源重载时才就绪，所以顺带把三套精灵留下来，
 * 供技能特效直接构造带颜色、带指定速度的粒子。
 */
public final class DshParticlesClient {
	private static FabricSpriteProvider dustSprites;
	private static FabricSpriteProvider shardSprites;
	private static FabricSpriteProvider emberSprites;

	private DshParticlesClient() {
	}

	public static void init() {
		ParticleFactoryRegistry registry = ParticleFactoryRegistry.getInstance();
		registry.register(DshParticles.DUST_MOTE, sprites -> {
			dustSprites = sprites;
			return new DustMoteParticle.Provider(sprites);
		});
		registry.register(DshParticles.STONE_SHARD, sprites -> {
			shardSprites = sprites;
			return new StoneShardParticle.Provider(sprites);
		});
		registry.register(DshParticles.EMBER, sprites -> {
			emberSprites = sprites;
			return new EmberParticle.Provider(sprites);
		});
		registry.register(DshParticles.BLOOD_DROP, sprites ->
				new TintedShardParticle.Provider(sprites, 0.55F, 0.05F, 0.05F, 1.25F));
		registry.register(DshParticles.GLASS_SHARD, sprites ->
				new TintedShardParticle.Provider(sprites, 0.62F, 0.90F, 0.96F, 0.95F));
		registry.register(DshParticles.IMPACT_SPARK, sprites ->
				new SparkParticle.Provider(sprites, 1.0F, 0.84F, 0.42F, 1.0F));
		registry.register(DshParticles.GUARD_SPARK, sprites ->
				new SparkParticle.Provider(sprites, 1.0F, 0.92F, 0.58F, 1.35F));
		registry.register(DshParticles.CRIT_STAR, sprites ->
				new SparkParticle.Provider(sprites, 1.0F, 1.0F, 0.92F, 1.9F));
		registry.register(DshParticles.SMOKE_PUFF, sprites ->
				new SmokePuffParticle.Provider(sprites, 0.42F, 0.40F, 0.37F, 1.0F));
		registry.register(DshParticles.CURSE_MOTE_CYAN, sprites ->
				new TintedMoteParticle.Provider(sprites, 0.35F, 0.86F, 1.0F, 1.0F));
		registry.register(DshParticles.CURSE_MOTE_VIOLET, sprites ->
				new TintedMoteParticle.Provider(sprites, 0.66F, 0.46F, 1.0F, 1.0F));
		registry.register(DshParticles.CURSE_MOTE_DARK, sprites ->
				new TintedMoteParticle.Provider(sprites, 0.36F, 0.22F, 0.52F, 1.0F));
	}

	/** 尘点的精灵集；资源重载前为 null。 */
	public static FabricSpriteProvider dustSprites() {
		return dustSprites;
	}

	/** 石屑的精灵集；资源重载前为 null。 */
	public static FabricSpriteProvider shardSprites() {
		return shardSprites;
	}

	/** 火星的精灵集；资源重载前为 null。 */
	public static FabricSpriteProvider emberSprites() {
		return emberSprites;
	}
}
