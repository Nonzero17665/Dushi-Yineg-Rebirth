package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 防御三态的判定核心。
 *
 * <p>三态：
 * <ul>
 *   <li><b>完美防御</b>：按下后的 {@value #PERFECT_WINDOW_TICKS} tick 内，免伤 92%，不耗体力；</li>
 *   <li><b>普通防御</b>：持续按住，免伤 60%，按伤害量扣体力；</li>
 *   <li><b>破防</b>：体力不足时触发，{@value #BREAK_TICKS} tick 内无法防御也无法起手。</li>
 * </ul>
 *
 * <p>只挡"有攻击者"的伤害。摔落、火焰、窒息这类环境伤害不进入这个判定 —— 举着手不该免疫掉进岩浆。
 */
public final class GuardController {
	/** 按下后多久内算完美防御。 */
	public static final int PERFECT_WINDOW_TICKS = 20;
	/** 破防硬直时长。 */
	public static final int BREAK_TICKS = 40;
	/** 完美防御的伤害系数。 */
	private static final float PERFECT_FACTOR = 0.08F;
	/** 普通防御的伤害系数。 */
	private static final float GUARD_FACTOR = 0.4F;
	/** 每点伤害消耗的体力倍率。 */
	private static final float STAMINA_PER_DAMAGE = 4.0F;

	/** 正在防御的玩家 → 防御起始 tick。 */
	private static final Map<UUID, Long> GUARDING = new ConcurrentHashMap<>();

	private GuardController() {
	}

	public static boolean isGuarding(LivingEntity entity) {
		return GUARDING.containsKey(entity.getUUID());
	}

	/** @return 是否成功进入防御；破防期间与施法期间都不接受 */
	public static boolean start(ServerLevel level, LivingEntity entity) {
		if (isGuarding(entity)) {
			return true;
		}
		GuardState guard = entity.getAttachedOrCreate(DshAttachments.GUARD);
		if (guard.isBroken(level.getGameTime())) {
			return false;
		}
		CombatState combat = entity.getAttached(DshAttachments.COMBAT);
		if (combat != null && !combat.isIdle()) {
			return false;
		}
		GUARDING.put(entity.getUUID(), level.getGameTime());
		return true;
	}

	public static void stop(LivingEntity entity) {
		GUARDING.remove(entity.getUUID());
	}

	/**
	 * 改写入射伤害。由 {@code LivingEntity#hurt} 的 mixin 调用。
	 *
	 * @return 修正后的伤害量
	 */
	public static float modifyIncoming(LivingEntity target, DamageSource source, float amount) {
		Long startTick = GUARDING.get(target.getUUID());
		if (startTick == null || amount <= 0.0F) {
			return amount;
		}
		if (!(target.level() instanceof ServerLevel level)) {
			return amount;
		}
		// 只有"有攻击者"的伤害能被挡。环境伤害照常。
		if (source.getEntity() == null) {
			return amount;
		}

		GuardState guard = target.getAttachedOrCreate(DshAttachments.GUARD);
		long now = level.getGameTime();
		if (guard.isBroken(now)) {
			GUARDING.remove(target.getUUID());
			return amount;
		}

		boolean perfect = now - startTick <= PERFECT_WINDOW_TICKS;
		float cost = amount * STAMINA_PER_DAMAGE;

		if (!perfect && guard.stamina() < cost) {
			// 体力打空：破防，本次伤害全额进账，并且一段时间内不能再防。
			guard.breakUntil(now + BREAK_TICKS);
			GUARDING.remove(target.getUUID());
			feedback(level, target, true);
			return amount;
		}

		if (!perfect) {
			guard.consume(cost);
		}
		feedback(level, target, false);
		return perfect ? amount * PERFECT_FACTOR : amount * GUARD_FACTOR;
	}

	/** 每 tick 恢复体力。只在防御者身上跑，没有防御者时开销为零。 */
	public static void tick(ServerLevel level) {
		if (GUARDING.isEmpty()) {
			return;
		}
		for (var player : level.players()) {
			GuardState guard = player.getAttached(DshAttachments.GUARD);
			if (guard == null) {
				continue;
			}
			if (isGuarding(player)) {
				guard.regenerate();
			}
		}
	}

	/** 格挡反馈：火花 + 闷响。没有面板，也不该有。 */
	private static void feedback(ServerLevel level, LivingEntity target, boolean broken) {
		double x = target.getX();
		double y = target.getY() + target.getBbHeight() * 0.6;
		double z = target.getZ();
		level.sendParticles(ParticleTypes.CRIT, x, y, z, broken ? 18 : 8, 0.3, 0.3, 0.3, 0.12);
		level.playSound(null, target.blockPosition(),
				broken ? SoundEvents.SHIELD_BREAK : SoundEvents.SHIELD_BLOCK,
				SoundSource.PLAYERS, 0.7F, broken ? 0.9F : 1.2F);
	}
}
