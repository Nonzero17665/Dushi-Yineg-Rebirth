package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 模组的原版粒子。只放"需要受光照、需要和方块碰撞的碎屑"。
 *
 * <p>发光体（冲击环、刀光、拖尾火星）不在这里。它们要加法混合，而 1.21.1 的粒子引擎
 * 只渲染它自己排序表里的那几种渲染类型，模组自定义的渲染类型不会被画出来。
 * 那一部分走客户端的技能特效引擎 {@code client.vfx.SkillFxEngine}。
 *
 * <p>粒子工厂在客户端注册（{@code client.particle.DshParticlesClient}）；
 * 贴图定义在 {@code assets/dushiyineng/particles/*.json}，和原版粒子同一套资源管线。
 */
public final class DshParticles {
	/** 柔尘点：烟尘的基本单元，半透明，受光照。 */
	public static final SimpleParticleType DUST_MOTE = FabricParticleTypes.simple();
	/** 石屑：带重力、会翻滚、落地会停的碎块，受光照。 */
	public static final SimpleParticleType STONE_SHARD = FabricParticleTypes.simple();
	/** 火星：自发光的小火花，带重力和碰撞。 */
	public static final SimpleParticleType EMBER = FabricParticleTypes.simple();
	/** 血滴：受光的碎屑，命中物理攻击时喷出。 */
	public static final SimpleParticleType BLOOD_DROP = FabricParticleTypes.simple();
	/** 玻璃碎片：空间系命中时炸出的锐片。 */
	public static final SimpleParticleType GLASS_SHARD = FabricParticleTypes.simple();
	/** 命中火花：自发光、短命，补命中点的亮点。 */
	public static final SimpleParticleType IMPACT_SPARK = FabricParticleTypes.simple();
	/** 格挡火花：偏金色、比普通火花更亮。 */
	public static final SimpleParticleType GUARD_SPARK = FabricParticleTypes.simple();
	/** 暴击星：完美防御/重击的白色十字星。 */
	public static final SimpleParticleType CRIT_STAR = FabricParticleTypes.simple();
	/** 烟团：受光、膨胀、淡出。 */
	public static final SimpleParticleType SMOKE_PUFF = FabricParticleTypes.simple();
	/** 青色能量点：电/风/音波。 */
	public static final SimpleParticleType CURSE_MOTE_CYAN = FabricParticleTypes.simple();
	/** 紫色能量点：重力/空间。 */
	public static final SimpleParticleType CURSE_MOTE_VIOLET = FabricParticleTypes.simple();
	/** 暗色能量点：暗影。 */
	public static final SimpleParticleType CURSE_MOTE_DARK = FabricParticleTypes.simple();

	private DshParticles() {
	}

	public static void init() {
		register("dust_mote", DUST_MOTE);
		register("stone_shard", STONE_SHARD);
		register("ember", EMBER);
		register("blood_drop", BLOOD_DROP);
		register("glass_shard", GLASS_SHARD);
		register("impact_spark", IMPACT_SPARK);
		register("guard_spark", GUARD_SPARK);
		register("crit_star", CRIT_STAR);
		register("smoke_puff", SMOKE_PUFF);
		register("curse_mote_cyan", CURSE_MOTE_CYAN);
		register("curse_mote_violet", CURSE_MOTE_VIOLET);
		register("curse_mote_dark", CURSE_MOTE_DARK);
	}

	private static void register(String path, SimpleParticleType type) {
		Registry.register(BuiltInRegistries.PARTICLE_TYPE,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path), type);
	}
}
