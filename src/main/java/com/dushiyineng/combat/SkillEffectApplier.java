package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** 把数据包里的状态效果挂到实体上。服务端唯一入口。 */
public final class SkillEffectApplier {
	private SkillEffectApplier() {
	}

	public static void applySelf(LivingEntity caster, @Nullable SkillEffectSpec effect) {
		apply(caster, effect);
	}

	public static void applyHit(LivingEntity victim, @Nullable SkillEffectSpec effect) {
		apply(victim, effect);
	}

	private static void apply(LivingEntity entity, @Nullable SkillEffectSpec effect) {
		if (effect == null) {
			return;
		}
		var holder = BuiltInRegistries.MOB_EFFECT.getHolder(effect.id());
		if (holder.isEmpty()) {
			Dushiyineng.LOGGER.warn("[effect] 未知状态效果 {}，已忽略", effect.id());
			return;
		}
		entity.addEffect(new MobEffectInstance(holder.get(), effect.duration(), effect.amplifier()));
	}
}
