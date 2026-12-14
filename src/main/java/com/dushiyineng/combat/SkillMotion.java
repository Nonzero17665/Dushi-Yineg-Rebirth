package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;

/**
 * 技能自带的位移。数据包在技能 JSON 里写一段 {@code motion}。
 *
 * <p>为什么要分清"施法者怎么动"和"目标怎么被推"：{@code knockback} 是打中之后推目标，
 * 这里说的是<b>施法者自己</b>冲出去、跳起来或者瞬移。两者可以同时存在（冲拳突进 + 把目标推飞）。
 *
 * <p>{@code during} 决定在起手段还是命中段触发：
 * 突进类技能通常在起手就开始（人先贴上去），瞬移类在命中段（打中的一瞬间换位置）。
 */
public record SkillMotion(MotionType type, double distance, double speed, double vertical, double curve,
		boolean atWindup, boolean backward) {
	public static final SkillMotion NONE =
			new SkillMotion(MotionType.NONE, 0.0D, 0.0D, 0.0D, 0.0D, true, false);

	/** "windup"/"impact" ↔ {@code atWindup}。 */
	private static final Codec<Boolean> DURING = Codec.STRING.xmap(
			value -> value.equalsIgnoreCase("windup"),
			atWindup -> atWindup ? "windup" : "impact");

	public static final MapCodec<SkillMotion> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			MotionType.CODEC.optionalFieldOf("type", MotionType.NONE).forGetter(SkillMotion::type),
			Codec.doubleRange(0.0, 16.0).optionalFieldOf("distance", 0.0D).forGetter(SkillMotion::distance),
			// 每 tick 推进多少格。冲刺默认 0.9，瞬移只用来算射线长度所以无关紧要。
			Codec.doubleRange(0.05, 2.0).optionalFieldOf("speed", 0.9D).forGetter(SkillMotion::speed),
			// 竖直分量：跳跃用（0.42 是玩家跳跃初速），冲刺想往上抬一点也能填。
			Codec.doubleRange(-2.0, 2.0).optionalFieldOf("vertical", 0.0D).forGetter(SkillMotion::vertical),
			// 侧向弧度：每 tick 转多少（弧度），0 就是直线。
			Codec.doubleRange(-1.0, 1.0).optionalFieldOf("curve", 0.0D).forGetter(SkillMotion::curve),
			// true = 起手段就动，false = 命中段第一帧动。JSON 里写 "windup"/"impact"。
			DURING.optionalFieldOf("during", false).forGetter(SkillMotion::atWindup),
			// 向后：后空翻/后撤步用。方向取视线的反方向。
			Codec.BOOL.optionalFieldOf("backward", false).forGetter(SkillMotion::backward)
	).apply(instance, SkillMotion::new));

	/** 作为 {@code "motion"} 整个对象读写。 */
	public static final Codec<SkillMotion> CODEC = MAP_CODEC.codec();

	public SkillMotion {
		type = type == null ? MotionType.NONE : type;
	}

	/** 没有位移，或者数据写了 type=none。 */
	public boolean active() {
		return type != MotionType.NONE && distance > 0.0D;
	}

	/** 位移类型。序号不进网络包，纯数据。 */
	public enum MotionType implements StringRepresentable {
		/** 没有位移。 */
		NONE("none"),
		/** 冲刺：贴着地面（或空中）朝朝向推进，撞墙就停。 */
		DASH("dash"),
		/** 跳跃：给一个瞬时速度，之后走抛物线。 */
		LEAP("leap"),
		/** 瞬移：沿视线打射线，落到射线尽头（撞墙则落在墙前）。 */
		TELEPORT("teleport");

		public static final Codec<MotionType> CODEC = StringRepresentable.fromEnum(MotionType::values);

		private final String name;

		MotionType(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
