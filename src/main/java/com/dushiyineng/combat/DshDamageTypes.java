package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/**
 * 技能伤害类型。
 *
 * <p>关键在数据包标签里：{@code bypasses_cooldown} 让技能命中不占用原版的 10 tick 无敌帧，
 * 否则技能打中之后玩家紧接的左键攻击会被吞掉 —— 那就事实上破坏了原版战斗。
 * 同时 {@code no_anger} / {@code no_knockback} 保证不污染原版 AI 的仇恨与击退。
 */
public final class DshDamageTypes {
	public static final ResourceKey<DamageType> SKILL_IMPACT = ResourceKey.create(
			Registries.DAMAGE_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_impact"));

	private DshDamageTypes() {
	}

	public static DamageSource skillImpact(ServerLevel level, LivingEntity caster) {
		Holder<DamageType> holder = level.registryAccess()
				.registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolderOrThrow(SKILL_IMPACT);
		return new DamageSource(holder, caster, caster);
	}
}
