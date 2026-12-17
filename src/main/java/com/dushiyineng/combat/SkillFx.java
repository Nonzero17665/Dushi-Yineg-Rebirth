package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.dushiyineng.core.DshSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;

/**
 * 技能表现预设。数据包只写一个 {@code fx} 名字。
 *
 * <p>服务端这一侧只负责音色：出手的挥空音、命中的打击音。粒子与发光体不在这里 ——
 * 它们由 {@link SkillFxBroadcast} 报事件、客户端的技能特效引擎按事件现画，
 * 这样每个技能可以有自己的样子，而服务端不需要认识任何贴图。
 *
 * <p>预设的序号会随事件包发给客户端（{@code style}），没有专属配方的技能按这个归到各自的家族外观。
 */
public enum SkillFx implements StringRepresentable {
	/** 基础招式与旧技能：通用打击音。 */
	NONE("none"),
	/** 蛮力：声音沉，像一记实心的钝击。 */
	BRUTE("brute"),
	/** 硬化：铁傀儡式的金属重击声。 */
	STONE("stone"),
	/** 电流：晶石清鸣起手，命中是一声雷击。 */
	ELECTRIC("electric"),
	/** 气流：风冲起手，命中是气团爆开。 */
	GALE("gale"),
	/** 极速：掠风起手，命中是短促的锐响。 */
	SPEED("speed"),
	/** 重力：低沉的蓄能声，命中是压缩空气的闷响。 */
	GRAVITY("gravity"),
	/** 共振：尖啸蓄能，命中是短促的声爆。 */
	SONIC("sonic"),
	/** 暗影：低沉的传送声，命中是闷住的切割。 */
	SHADOW("shadow"),
	/** 空间：晶石清鸣，命中是玻璃碎裂。 */
	SPATIAL("spatial"),
	/** 矢量：掠风与沉实的动能撞击，配色是白热 / 赤红。 */
	VECTOR("vector"),
	/** 原子崩坏：清越的高能电子束，配色是酸绿 / 电子黄。 */
	MELTDOWNER("meltdowner"),
	/** 未元物质：奇异物质的低鸣，配色是品红 / 紫。 */
	DARKMATTER("darkmatter"),
	/** 心理掌握：定音鼓似的精神低语，配色是长春花蓝 / 冷白。 */
	MENTALOUT("mentalout");

	public static final Codec<SkillFx> CODEC = StringRepresentable.fromEnum(SkillFx::values);

	private final String name;

	SkillFx(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	/** 起手瞬间的挥空/聚气音。命中音另算，二者叠起来才有"出手"的层次。 */
	public void cast(ServerLevel level, LivingEntity caster) {
		double x = caster.getX();
		double y = caster.getY();
		double z = caster.getZ();
		// 每个事件在 sounds.json 里有 2–3 个变体，客户端随机挑一个；
		// 再抹一点音高抖动，连招时同一招不会"一模一样地重复"。
		float pitch = jitter(level);
		switch (this) {
			case BRUTE -> level.playSound(null, x, y, z,
					DshSounds.CAST_BRUTE, SoundSource.PLAYERS, 0.85F, pitch);
			case STONE -> level.playSound(null, x, y, z,
					DshSounds.CAST_STONE, SoundSource.PLAYERS, 0.80F, pitch);
			case ELECTRIC -> level.playSound(null, x, y, z,
					DshSounds.CAST_ELECTRIC, SoundSource.PLAYERS, 0.85F, pitch);
			case GALE -> level.playSound(null, x, y, z,
					DshSounds.CAST_GALE, SoundSource.PLAYERS, 0.85F, pitch);
			case SPEED -> level.playSound(null, x, y, z,
					DshSounds.CAST_SPEED, SoundSource.PLAYERS, 0.80F, pitch);
			case GRAVITY -> level.playSound(null, x, y, z,
					DshSounds.CAST_GRAVITY, SoundSource.PLAYERS, 0.90F, pitch);
			case SONIC -> level.playSound(null, x, y, z,
					DshSounds.CAST_SONIC, SoundSource.PLAYERS, 0.70F, pitch);
			case SHADOW -> level.playSound(null, x, y, z,
					DshSounds.CAST_SHADOW, SoundSource.PLAYERS, 0.80F, pitch);
			case SPATIAL -> level.playSound(null, x, y, z,
					DshSounds.CAST_SPATIAL, SoundSource.PLAYERS, 0.80F, pitch);
			case VECTOR -> level.playSound(null, x, y, z,
					DshSounds.CAST_SPEED, SoundSource.PLAYERS, 0.85F, pitch);
			case MELTDOWNER -> level.playSound(null, x, y, z,
					DshSounds.CAST_ELECTRIC, SoundSource.PLAYERS, 0.92F, pitch);
			case DARKMATTER -> level.playSound(null, x, y, z,
					DshSounds.CAST_SHADOW, SoundSource.PLAYERS, 0.86F, pitch);
			case MENTALOUT -> level.playSound(null, x, y, z,
					DshSounds.CAST_SONIC, SoundSource.PLAYERS, 0.74F, pitch);
			case NONE -> {
			}
		}
	}

	/** 命中音。非 NONE 的预设把音色也换掉，让不同异能"听得出区别"。 */
	public void sound(ServerLevel level, LivingEntity victim, double damage) {
		double x = victim.getX();
		double y = victim.getY();
		double z = victim.getZ();
		float pitch = jitter(level);
		switch (this) {
			case BRUTE -> level.playSound(null, x, y, z,
					DshSounds.HIT_BRUTE, SoundSource.PLAYERS, 1.0F, pitch);
			case STONE -> level.playSound(null, x, y, z,
					DshSounds.HIT_STONE, SoundSource.PLAYERS, 0.95F, pitch);
			case ELECTRIC -> level.playSound(null, x, y, z,
					DshSounds.HIT_ELECTRIC, SoundSource.PLAYERS, 0.90F, pitch);
			case GALE -> level.playSound(null, x, y, z,
					DshSounds.HIT_GALE, SoundSource.PLAYERS, 0.90F, pitch);
			case SPEED -> level.playSound(null, x, y, z,
					DshSounds.HIT_SPEED, SoundSource.PLAYERS, 0.90F, pitch);
			case GRAVITY -> level.playSound(null, x, y, z,
					DshSounds.HIT_GRAVITY, SoundSource.PLAYERS, 1.0F, pitch);
			case SONIC -> level.playSound(null, x, y, z,
					DshSounds.HIT_SONIC, SoundSource.PLAYERS, 0.75F, pitch);
			case SHADOW -> level.playSound(null, x, y, z,
					DshSounds.HIT_SHADOW, SoundSource.PLAYERS, 0.90F, pitch);
			case SPATIAL -> level.playSound(null, x, y, z,
					DshSounds.HIT_SPATIAL, SoundSource.PLAYERS, 0.85F, pitch);
			case VECTOR -> level.playSound(null, x, y, z,
					DshSounds.HIT_BRUTE, SoundSource.PLAYERS, 0.95F, pitch);
			case MELTDOWNER -> level.playSound(null, x, y, z,
					DshSounds.HIT_ELECTRIC, SoundSource.PLAYERS, 0.95F, pitch);
			case DARKMATTER -> level.playSound(null, x, y, z,
					DshSounds.HIT_SHADOW, SoundSource.PLAYERS, 0.92F, pitch);
			case MENTALOUT -> level.playSound(null, x, y, z,
					DshSounds.HIT_SONIC, SoundSource.PLAYERS, 0.72F, pitch);
			case NONE -> {
				var sound = damage >= 7.0 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_SWEEP;
				level.playSound(null, x, y, z, sound, SoundSource.PLAYERS, 1.0F, pitch);
			}
		}
	}

	/** ±5% 的音高抖动。超出这个范围会让人听出"变声"，再小又不解决重复感。 */
	private static float jitter(ServerLevel level) {
		return 1.0F + (level.getRandom().nextFloat() - 0.5F) * 0.10F;
	}
}
