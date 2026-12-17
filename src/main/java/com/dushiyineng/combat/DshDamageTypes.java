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
	/** 空间斩：额外的 {@code bypasses_armor} 标签，护甲减伤对它无效。 */
	public static final ResourceKey<DamageType> SPACE_CUT = ResourceKey.create(
			Registries.DAMAGE_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "space_cut"));
	/**
	 * 矢量反射：被反射回去的伤害。单独一种伤害类型，VectorFieldService 用它做重入判断 ——
	 * 反射出去的那一下即使弹到另一位开着反射场的玩家，也不会被二次反射成无限乒乓。
	 */
	public static final ResourceKey<DamageType> VECTOR_REFLECT = ResourceKey.create(
			Registries.DAMAGE_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "vector_reflect"));

	private DshDamageTypes() {
	}

	public static DamageSource skillImpact(ServerLevel level, LivingEntity caster) {
		return source(level, caster, SKILL_IMPACT);
	}

	public static DamageSource spaceCut(ServerLevel level, LivingEntity caster) {
		return source(level, caster, SPACE_CUT);
	}

	/** 矢量反射：{@code caster} 是开反射场的人（伤害归属给他），{@code direct} 是被弹回去的实体（箭头等）。 */
	public static DamageSource vectorReflect(ServerLevel level, LivingEntity caster,
			@org.jetbrains.annotations.Nullable net.minecraft.world.entity.Entity direct) {
		Holder<DamageType> holder = level.registryAccess()
				.registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolderOrThrow(VECTOR_REFLECT);
		return new DamageSource(holder, caster, direct != null ? direct : caster);
	}

	private static DamageSource source(ServerLevel level, LivingEntity caster, ResourceKey<DamageType> key) {
		Holder<DamageType> holder = level.registryAccess()
				.registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolderOrThrow(key);
		return new DamageSource(holder, caster, caster);
	}
}
