package com.dushiyineng.combat;

import org.jetbrains.annotations.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * 技能的行为钩子。时序由 {@link SkillType} 决定，行为只填内容。
 *
 * <p>刻意做成三个方法而不是一个 tick 回调：不给实现者"每帧乱改实体"的机会，
 * 这是保持手感一致、避免各技能互相污染的唯一办法。
 */
public interface SkillBehavior {
	/** 起手瞬间：扣能量、播动画、开始锁定。 */
	default void onStart(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target) {
	}

	/** 起手段每 tick：蓄势粒子、聚气表现。判定不在这里发生。 */
	default void onWindupTick(ServerLevel level, LivingEntity caster, int windupTick) {
	}

	/** 命中窗口内每 tick 调用。伤害与位移只能在这里发生。 */
	default void onImpactTick(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, int impactTick) {
	}

	/** 收招结束或被打断时调用。 */
	default void onEnd(ServerLevel level, LivingEntity caster, boolean interrupted) {
	}
}
