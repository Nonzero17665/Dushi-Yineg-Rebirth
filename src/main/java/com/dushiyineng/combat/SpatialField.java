package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 空间域：以施法者为圆心、每 20 tick 对半径内敌人结算一次"空间切割"的持续场。
 *
 * <p>和重力井/暗域共用同一套场循环与 {@link SkillFxBroadcast#fieldPulse}；
 * 伤害走 {@link DshDamageTypes#spaceCut}，带 {@code bypasses_armor} 与 {@code bypasses_cooldown}，
 * 所以护甲与无敌帧都不会吞掉这次切割。
 */
public final class SpatialField {
	private static final float DRAIN = 0.45F;
	private static final int FX_INTERVAL = 4;
	private static final int CUT_INTERVAL = 20;
	private static final float CUT_DAMAGE = 6.0F;
	private static final int SLOWNESS_TICKS = 60;

	private static final class Field {
		private final ServerPlayer owner;
		private final double radius;
		private final ResourceLocation skill;
		private final SkillType type;
		private long nextFx;
		private long nextCut;

		private Field(ServerPlayer owner, double radius, ResourceLocation skill, SkillType type) {
			this.owner = owner;
			this.radius = radius;
			this.skill = skill;
			this.type = type;
		}
	}

	private static final Map<UUID, Field> FIELDS = new HashMap<>();

	private SpatialField() {
	}

	public static boolean active(ServerPlayer owner) {
		return FIELDS.containsKey(owner.getUUID());
	}

	public static boolean toggle(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		if (FIELDS.remove(owner.getUUID()) != null) {
			return true;
		}
		EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(DRAIN * 4.0F)) {
			return false;
		}
		Field field = new Field(owner, Math.max(2.0D, type.range()), skill, type);
		field.nextFx = level.getGameTime() + FX_INTERVAL;
		field.nextCut = level.getGameTime();
		FIELDS.put(owner.getUUID(), field);
		cut(level, field);
		pulse(level, field);
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				com.dushiyineng.core.DshSounds.DOMAIN_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 0.85F, 1.0F);
		return true;
	}

	public static void forget(ServerPlayer player) {
		FIELDS.remove(player.getUUID());
	}

	public static void clear() {
		FIELDS.clear();
	}

	public static void tickLevel(ServerLevel level) {
		if (FIELDS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Field>> iterator = FIELDS.entrySet().iterator();
		while (iterator.hasNext()) {
			Field field = iterator.next().getValue();
			ServerPlayer owner = field.owner;
			if (owner.level() != level) {
				continue;
			}
			if (owner.isRemoved() || !owner.isAlive()) {
				iterator.remove();
				continue;
			}
			EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
			if (!energy.spend(DRAIN, level.getGameTime())) {
				iterator.remove();
				continue;
			}
			long now = level.getGameTime();
			if (now >= field.nextCut) {
				field.nextCut = now + CUT_INTERVAL;
				cut(level, field);
			}
			if (now >= field.nextFx) {
				field.nextFx = now + FX_INTERVAL;
				pulse(level, field);
			}
		}
	}

	private static void cut(ServerLevel level, Field field) {
		Vec3 center = field.owner.position();
		AABB box = new AABB(center, center).inflate(field.radius);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != field.owner && e.isAlive())) {
			if (victim.position().distanceToSqr(center) > field.radius * field.radius) {
				continue;
			}
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS, 0,
					false, false, false));
			boolean applied = victim.hurt(DshDamageTypes.spaceCut(level, field.owner), CUT_DAMAGE);
			if (applied) {
				SkillFxBroadcast.hit(level, field.owner, victim, field.skill, field.type, CUT_DAMAGE);
			}
		}
	}

	private static void pulse(ServerLevel level, Field field) {
		SkillFxBroadcast.fieldPulse(level, field.owner, field.skill, field.type,
				field.owner.position(), field.radius, 1.0F);
	}
}
