package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/**
 * 战斗音效登记。
 *
 * <p>音源由 {@code tools/soundgen.py} 程序合成，资源在
 * {@code assets/dushiyineng/sounds/*.ogg} 与 {@code sounds.json}。
 * 服务端只认识 SoundEvent，客户端资源包负责实际播放。
 *
 * <p>按"起手 / 命中"成对拆开：施法瞬间是挥空/聚气，命中是另一记打击；
 * 两段叠起来才有"出手"的层次，也让空挥和打中听得出区别。
 */
public final class DshSounds {
	public static final SoundEvent CAST_BRUTE = register("cast_brute");
	public static final SoundEvent HIT_BRUTE = register("hit_brute");
	public static final SoundEvent CAST_STONE = register("cast_stone");
	public static final SoundEvent HIT_STONE = register("hit_stone");
	public static final SoundEvent CAST_ELECTRIC = register("cast_electric");
	public static final SoundEvent HIT_ELECTRIC = register("hit_electric");
	public static final SoundEvent CAST_GALE = register("cast_gale");
	public static final SoundEvent HIT_GALE = register("hit_gale");
	public static final SoundEvent CAST_SPEED = register("cast_speed");
	public static final SoundEvent HIT_SPEED = register("hit_speed");
	public static final SoundEvent CAST_GRAVITY = register("cast_gravity");
	public static final SoundEvent HIT_GRAVITY = register("hit_gravity");
	public static final SoundEvent CAST_SONIC = register("cast_sonic");
	public static final SoundEvent HIT_SONIC = register("hit_sonic");
	public static final SoundEvent CAST_SHADOW = register("cast_shadow");
	public static final SoundEvent HIT_SHADOW = register("hit_shadow");
	public static final SoundEvent CAST_SPATIAL = register("cast_spatial");
	public static final SoundEvent HIT_SPATIAL = register("hit_spatial");
	public static final SoundEvent GUARD_BLOCK = register("guard_block");
	public static final SoundEvent GUARD_PARRY = register("guard_parry");
	public static final SoundEvent GUARD_BREAK = register("guard_break");
	public static final SoundEvent CHARGE_1 = register("charge_1");
	public static final SoundEvent CHARGE_2 = register("charge_2");
	public static final SoundEvent CHARGE_3 = register("charge_3");
	public static final SoundEvent DODGE = register("dodge");
	public static final SoundEvent DOMAIN_OPEN = register("domain_open");
	/** 城市维度环境循环：车流底噪、远处车声、极轻的鸣笛，由客户端循环播放。 */
	public static final SoundEvent CITY_AMBIENCE = register("city_ambience");

	private DshSounds() {
	}

	/** 被主入口调用一次，触发类加载与注册。 */
	public static void init() {
	}

	private static SoundEvent register(String path) {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id,
				SoundEvent.createVariableRangeEvent(id));
	}
}
