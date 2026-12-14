package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

/**
 * 技能对地形的破坏。数据包在技能 JSON 里写一段 {@code destruction}。
 *
 * <p>只描述"多大、什么形状、能打穿多硬的方块、掉不掉落"，具体怎么挖在
 * {@link Craters} 里 —— 服务端算方块，客户端只负责扬尘、碎石和裂坑贴片。
 *
 * <p>刻意不用原版爆炸：爆炸会额外伤实体、掉方块、点燃，和技能自己的命中结算冲突。
 * 这里只借原版碎块粒子与音效（{@code Level.destroyBlock} 自带）。
 */
public record SkillDestruction(double radius, Shape shape, double hardness, boolean drops, double debris) {
	public static final SkillDestruction EMPTY =
			new SkillDestruction(0.0D, Shape.SPHERE, 0.0D, false, 0.0D);

	public static final MapCodec<SkillDestruction> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.doubleRange(0.0, 8.0).optionalFieldOf("radius", 0.0D).forGetter(SkillDestruction::radius),
			// 键名不能叫 shape：外层的命中盒 shape 也在同一个 JSON 对象里，同名会让两个 codec 抢同一个值
			Shape.CODEC.optionalFieldOf("crater", Shape.SPHERE).forGetter(SkillDestruction::shape),
			// 能打穿多硬的方块。石头 1.5、铁矿 3.0、黑曜石 50；默认 2.5 = 土/木/石都碎，矿石留一半。
			Codec.doubleRange(0.0, 50.0).optionalFieldOf("hardness", 2.5D).forGetter(SkillDestruction::hardness),
			// 是否掉落方块。默认 false：高武破坏是"打碎"，不是"送你一组圆石"。
			Codec.BOOL.optionalFieldOf("drops", false).forGetter(SkillDestruction::drops),
			// 0～1：坑沿扬起的碎块比例（客户端表现用，越多越"炸"）。
			Codec.doubleRange(0.0, 1.0).optionalFieldOf("debris", 0.6D).forGetter(SkillDestruction::debris)
	).apply(instance, SkillDestruction::new));

	/** 作为 {@code "destruction"} 整个对象读写。 */
	public static final Codec<SkillDestruction> CODEC = MAP_CODEC.codec();

	public SkillDestruction {
		shape = shape == null ? Shape.SPHERE : shape;
	}

	public boolean active() {
		return radius > 0.0D;
	}

	/** 挖的形状。 */
	public enum Shape implements StringRepresentable {
		/** 球形坑：周身爆发、终结技。 */
		SPHERE("sphere"),
		/** 圆柱坑：贴地的环状冲击，不往天上挖。 */
		CYLINDER("cylinder");

		public static final Codec<Shape> CODEC = StringRepresentable.fromEnum(Shape::values);

		private final String name;

		Shape(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
