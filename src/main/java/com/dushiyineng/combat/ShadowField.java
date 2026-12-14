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
 * 暗域：以施法者为圆心的压制领域。
 *
 * <p>半径内除自己以外的生物持续被黑暗（原版 darkness 脉冲）与缓慢覆盖；
 * 每 tick 抽能量，抽干自动关。视觉脉冲交给客户端，半径随包发送，
 * 所以画出来的边界和实际作用范围一致。
 *
 * <p>和重力井共用 {@link SkillFxBroadcast#fieldPulse}，只是把"牵引"换成"上 debuff"。
 */
public final class ShadowField {
	private static final float DRAIN = 0.35F;
	private static final int FX_INTERVAL = 4;
	/** 每 20 tick 补一次 debuff，和原版效果自身时长错开，保证整段领域内都覆盖。 */
	private static final int DEBUFF_INTERVAL = 20;
	private static final int DARKNESS_TICKS = 80;
	private static final int SLOWNESS_TICKS = 60;

	private static final class Field {
		private final ServerPlayer owner;
		private final double radius;
		private final ResourceLocation skill;
		private final SkillType type;
		private long nextFx;
		private long nextDebuff;

		private Field(ServerPlayer owner, double radius, ResourceLocation skill, SkillType type) {
			this.owner = owner;
			this.radius = radius;
			this.skill = skill;
			this.type = type;
		}
	}

	private static final Map<UUID, Field> FIELDS = new HashMap<>();

	private ShadowField() {
	}

	public static boolean active(ServerPlayer owner) {
		return FIELDS.containsKey(owner.getUUID());
	}

	/** 开/关。返回 true 表示切换成功（关掉也算成功）。 */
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
		field.nextDebuff = level.getGameTime();
		FIELDS.put(owner.getUUID(), field);
		applyDebuffs(level, field);
		pulse(level, field);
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
			if (now >= field.nextDebuff) {
				field.nextDebuff = now + DEBUFF_INTERVAL;
				applyDebuffs(level, field);
			}
			if (now >= field.nextFx) {
				field.nextFx = now + FX_INTERVAL;
				pulse(level, field);
			}
		}
	}

	private static void applyDebuffs(ServerLevel level, Field field) {
		Vec3 center = field.owner.position();
		AABB box = new AABB(center, center).inflate(field.radius);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != field.owner && e.isAlive())) {
			if (victim.position().distanceToSqr(center) > field.radius * field.radius) {
				continue;
			}
			victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, DARKNESS_TICKS, 0,
					false, false, false));
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS, 0,
					false, false, false));
		}
	}

	private static void pulse(ServerLevel level, Field field) {
		SkillFxBroadcast.fieldPulse(level, field.owner, field.skill, field.type,
				field.owner.position(), field.radius, 1.0F);
	}
}
