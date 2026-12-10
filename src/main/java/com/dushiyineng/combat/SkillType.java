package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 一个技能的全部定义。数据包驱动，改 JSON 不需要重编译。
 *
 * <p>id 由数据包文件路径决定（{@code data/<命名空间>/skill/<id>.json}），不写在 JSON 里。
 *
 * <p>时序单位是 tick（20 tick = 1 秒）。命中帧由 windup 决定，动画片段只是表现——
 * 两者通过 {@code animation} 字段关联，但判定不依赖动画是否已加载。
 *
 * <p>刻意不含任何"战力"字段：同一个技能可以被多类本源学会，但每类本源用自己的计量扣费，
 * 换算是不存在的。
 */
public record SkillType(
		int windup,
		int impactWindow,
		int recovery,
		SkillShape shape,
		double range,
		double angle,
		double damage,
		double cost,
		@Nullable ResourceLocation animation,
		@Nullable ResourceLocation next
) {
	public static final Codec<SkillType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 100).fieldOf("windup").forGetter(SkillType::windup),
			Codec.intRange(1, 100).fieldOf("impact_window").forGetter(SkillType::impactWindow),
			Codec.intRange(0, 100).fieldOf("recovery").forGetter(SkillType::recovery),
			SkillShape.CODEC.optionalFieldOf("shape", SkillShape.FORWARD_BOX).forGetter(SkillType::shape),
			Codec.doubleRange(0.5, 16.0).optionalFieldOf("range", 3.0).forGetter(SkillType::range),
			Codec.doubleRange(1.0, 360.0).optionalFieldOf("angle", 90.0).forGetter(SkillType::angle),
			Codec.doubleRange(0.0, 200.0).optionalFieldOf("damage", 2.0).forGetter(SkillType::damage),
			Codec.doubleRange(0.0, 100.0).optionalFieldOf("cost", 0.0).forGetter(SkillType::cost),
			ResourceLocation.CODEC.optionalFieldOf("animation")
					.forGetter(s -> Optional.ofNullable(s.animation())),
			ResourceLocation.CODEC.optionalFieldOf("next")
					.forGetter(s -> Optional.ofNullable(s.next()))
	).apply(instance, (windup, impact, recovery, shape, range, angle, damage, cost, animation, next) ->
			new SkillType(windup, impact, recovery, shape, range, angle, damage, cost,
					animation.orElse(null), next.orElse(null))));

	public SkillType {
		if (windup + impactWindow + recovery <= 0) {
			throw new IllegalArgumentException("技能总时长为零");
		}
	}

	/** 总帧数。 */
	public int total() {
		return windup + impactWindow + recovery;
	}

	/** 当前 tick 所处的阶段。 */
	public SkillPhase phaseAt(int tick) {
		if (tick < 0 || tick >= total()) {
			return SkillPhase.IDLE;
		}
		if (tick < windup) {
			return SkillPhase.WINDUP;
		}
		if (tick < windup + impactWindow) {
			return SkillPhase.IMPACT;
		}
		return SkillPhase.RECOVERY;
	}

	/**
	 * 收招末段的取消窗口（tick 数）。
	 *
	 * <p>只允许同层级技能接续，避免"取消收招"变成免费取消全部后摇。
	 */
	public int cancelWindow() {
		return Math.min(4, recovery);
	}

	public boolean inCancelWindow(int tick) {
		return recovery > 0 && tick >= total() - cancelWindow() && tick < total();
	}

	/** 是否为旋身类技能（横扫一周）。 */
	public boolean isSpin() {
		return angle >= 180.0;
	}
}
