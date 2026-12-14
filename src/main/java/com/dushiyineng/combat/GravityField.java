package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 重力使的两种持续场：
 *
 * <ul>
 *   <li><b>重力井</b>（{@code gravity_well}）：开关型。半径内的生物被持续拉向中心，
 *       跳跃/移动都会被打断；按 tick 抽能量，抽干自动关。</li>
 *   <li><b>事件视界</b>（{@code event_horizon}）：限时坍缩。拉扯更狠、定期结算伤害，
 *       结束时在原地炸开一个坑。</li>
 * </ul>
 *
 * <p>为什么移动不用原版击退：击退是一次性冲量，这里要的是"每 tick 都被拽一下"的持续感。
 * 对怪物直接叠加速度；对其他玩家走 {@link DshNetworking#sendMotion} —— 他们的位置是客户端权威的，
 * 服务端改速度会被盖回去，只能把冲量发给客户端。
 *
 * <p>半径由技能 JSON 的 {@code range} 决定，视觉半径随包发给客户端，所以画出来的范围和
 * 实际拉扯范围永远一致。
 */
public final class GravityField {
	/** 重力井每 tick 抽的能量。 */
	private static final float WELL_DRAIN = 0.4F;
	/** 重力井每 tick 的牵引强度（格/tick）。 */
	private static final double WELL_PULL = 0.09D;
	/** 坍缩每 tick 的牵引强度。 */
	private static final double COLLAPSE_PULL = 0.16D;
	/** 坍缩每 10 tick 结算一次的伤害。 */
	private static final float COLLAPSE_DAMAGE = 5.0F;
	private static final int COLLAPSE_DAMAGE_INTERVAL = 10;
	/** 视觉脉冲间隔：客户端每道环活 6 tick，4 tick 一发正好接上。 */
	private static final int FX_INTERVAL = 4;
	/** 对玩家发送牵引冲量的间隔（每 tick 发会把他们的输入完全盖掉）。 */
	private static final int PLAYER_PULL_INTERVAL = 2;

	private static final class Well {
		private final ServerPlayer owner;
		private final double radius;
		private final ResourceLocation skill;
		private final SkillType type;
		private long nextFx;

		private Well(ServerPlayer owner, double radius, ResourceLocation skill, SkillType type) {
			this.owner = owner;
			this.radius = radius;
			this.skill = skill;
			this.type = type;
		}
	}

	private static final class Collapse {
		private final ServerPlayer owner;
		private final Vec3 center;
		private final double radius;
		private final ResourceLocation skill;
		private final SkillType type;
		private final long until;
		/** 下一次伤害结算的 tick。可变，结算后往后推。 */
		private long nextDamage;
		private long nextFx;

		private Collapse(ServerPlayer owner, Vec3 center, double radius, ResourceLocation skill,
				SkillType type, long until, long nextDamage) {
			this.owner = owner;
			this.center = center;
			this.radius = radius;
			this.skill = skill;
			this.type = type;
			this.until = until;
			this.nextDamage = nextDamage;
		}
	}

	private static final Map<UUID, Well> WELLS = new HashMap<>();
	private static final Map<UUID, Collapse> COLLAPSES = new HashMap<>();

	private GravityField() {
	}

	public static boolean wellActive(ServerPlayer owner) {
		return WELLS.containsKey(owner.getUUID());
	}

	/** 重力井开/关。返回 true 表示切换成功（关掉也算成功）。 */
	public static boolean toggleWell(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		if (WELLS.remove(owner.getUUID()) != null) {
			return true;
		}
		EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(WELL_DRAIN * 4.0F)) {
			return false;
		}
		Well well = new Well(owner, Math.max(2.0D, type.range()), skill, type);
		well.nextFx = level.getGameTime() + FX_INTERVAL;
		WELLS.put(owner.getUUID(), well);
		pulse(level, owner, skill, type, owner.position(), well.radius, 1.0F);
		return true;
	}

	/** 事件视界：起手触发一次限时坍缩。 */
	public static void triggerCollapse(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		int ticks = type.gravityTicks();
		if (ticks <= 0) {
			return;
		}
		long now = level.getGameTime();
		Collapse collapse = new Collapse(owner, owner.position(), Math.max(2.0D, type.range()),
				skill, type, now + ticks, now + COLLAPSE_DAMAGE_INTERVAL);
		collapse.nextFx = now + FX_INTERVAL;
		COLLAPSES.put(owner.getUUID(), collapse);
		pulse(level, owner, skill, type, collapse.center, collapse.radius, 1.0F);
	}

	public static void forget(ServerPlayer player) {
		WELLS.remove(player.getUUID());
		COLLAPSES.remove(player.getUUID());
	}

	public static void clear() {
		WELLS.clear();
		COLLAPSES.clear();
	}

	public static void tickLevel(ServerLevel level) {
		if (!WELLS.isEmpty()) {
			Iterator<Map.Entry<UUID, Well>> iterator = WELLS.entrySet().iterator();
			while (iterator.hasNext()) {
				Well well = iterator.next().getValue();
				ServerPlayer owner = well.owner;
				if (owner.level() != level) {
					continue;
				}
				if (owner.isRemoved() || !owner.isAlive()) {
					iterator.remove();
					continue;
				}
				EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
				if (!energy.spend(WELL_DRAIN, level.getGameTime())) {
					iterator.remove();
					continue;
				}
				pull(level, owner, owner.position(), well.radius, WELL_PULL);
				if (level.getGameTime() >= well.nextFx) {
					well.nextFx = level.getGameTime() + FX_INTERVAL;
					pulse(level, owner, well.skill, well.type, owner.position(), well.radius, 1.0F);
				}
			}
		}
		if (!COLLAPSES.isEmpty()) {
			Iterator<Map.Entry<UUID, Collapse>> iterator = COLLAPSES.entrySet().iterator();
			while (iterator.hasNext()) {
				Collapse collapse = iterator.next().getValue();
				ServerPlayer owner = collapse.owner;
				if (owner.level() != level) {
					continue;
				}
				if (owner.isRemoved() || !owner.isAlive()) {
					iterator.remove();
					continue;
				}
				long now = level.getGameTime();
				if (now >= collapse.until) {
					iterator.remove();
					finishCollapse(level, collapse);
					continue;
				}
				pull(level, owner, collapse.center, collapse.radius, COLLAPSE_PULL);
				if (now >= collapse.nextDamage) {
					collapse.nextDamage = now + COLLAPSE_DAMAGE_INTERVAL;
					damage(level, owner, collapse.center, collapse.radius);
				}
				if (now >= collapse.nextFx) {
					collapse.nextFx = now + FX_INTERVAL;
					pulse(level, owner, collapse.skill, collapse.type, collapse.center, collapse.radius, 1.0F);
				}
			}
		}
	}

	private static void damage(ServerLevel level, ServerPlayer owner, Vec3 center, double radius) {
		AABB box = new AABB(center, center).inflate(radius);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != owner && e.isAlive())) {
			if (victim.position().distanceToSqr(center) > radius * radius) {
				continue;
			}
			victim.hurt(DshDamageTypes.skillImpact(level, owner), COLLAPSE_DAMAGE);
		}
	}

	/** 把半径内的生物往中心拖。中心高度取胸口附近，避免把地面上的实体往下拽穿地。 */
	private static void pull(ServerLevel level, ServerPlayer owner, Vec3 center, double radius,
			double strength) {
		AABB box = new AABB(center, center).inflate(radius);
		boolean sendPlayers = level.getGameTime() % PLAYER_PULL_INTERVAL == 0;
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != owner && e.isAlive())) {
			Vec3 to = center.add(0.0, 0.4, 0.0).subtract(victim.position());
			if (to.lengthSqr() > radius * radius || to.lengthSqr() < 0.36D) {
				continue;
			}
			Vec3 dir = to.normalize().scale(strength);
			if (victim instanceof ServerPlayer player) {
				if (sendPlayers) {
					DshNetworking.sendMotion(player, new Vec3(dir.x, 0.0, dir.z));
				}
			} else {
				Vec3 velocity = victim.getDeltaMovement();
				victim.setDeltaMovement(velocity.x + dir.x, velocity.y, velocity.z + dir.z);
				victim.hurtMarked = true;
			}
		}
	}

	private static void finishCollapse(ServerLevel level, Collapse collapse) {
		if (collapse.type.destruction().active()) {
			int destroyed = Craters.carve(level, collapse.center, collapse.type.destruction());
			if (destroyed > 0) {
				SkillFxBroadcast.crater(level, collapse.owner, collapse.skill, collapse.type,
						collapse.center, collapse.type.destruction().radius());
			}
		}
		pulse(level, collapse.owner, collapse.skill, collapse.type, collapse.center,
				collapse.radius, 0.0F);
	}

	private static void pulse(ServerLevel level, ServerPlayer owner, ResourceLocation skill,
			SkillType type, Vec3 center, double radius, float phase) {
		SkillFxBroadcast.fieldPulse(level, owner, skill, type, center, radius, phase);
	}
}
