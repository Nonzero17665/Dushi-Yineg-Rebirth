package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DshParticles;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.gear.GearService;
import com.dushiyineng.net.DshNetworking;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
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
	/** 每点伤害消耗的体力倍率。高武能量池更大，降到 2.0。 */
	private static final float STAMINA_PER_DAMAGE = 2.0F;

	/** 正在防御的玩家 → 防御起始 tick。 */
	private static final Map<UUID, Long> GUARDING = new ConcurrentHashMap<>();

	private GuardController() {
	}

	public static boolean isGuarding(LivingEntity entity) {
		return GUARDING.containsKey(entity.getUUID());
	}

	/** 当前状态是否允许起防（结果会被 start/startNormal 再次校验）。 */
	public static boolean canStart(ServerLevel level, LivingEntity entity) {
		if (isGuarding(entity)) {
			return true;
		}
		GuardState guard = entity.getAttachedOrCreate(DshAttachments.GUARD);
		if (guard.isBroken(level.getGameTime())) {
			return false;
		}
		CombatState combat = entity.getAttached(DshAttachments.COMBAT);
		return combat == null || combat.isIdle();
	}

	/** @return 是否成功进入防御；破防期间与施法期间都不接受 */
	public static boolean start(ServerLevel level, LivingEntity entity) {
		return start(level, entity, true);
	}

	/**
	 * AI 用的普通防御：不占 20 tick 完美窗口，起手即按 60% 减伤与耗能结算。
	 * 仍然遵守破防与施法期间不可起手。
	 */
	public static boolean startNormal(ServerLevel level, LivingEntity entity) {
		return start(level, entity, false);
	}

	private static boolean start(ServerLevel level, LivingEntity entity, boolean allowPerfect) {
		if (isGuarding(entity)) {
			return true;
		}
		if (!canStart(level, entity)) {
			return false;
		}
		long startTick = level.getGameTime();
		if (!allowPerfect) {
			startTick -= PERFECT_WINDOW_TICKS + GearService.guardWindow(entity) + 1L;
		}
		GUARDING.put(entity.getUUID(), startTick);
		// 防御是持续姿态，不能等 5 tick 的 profile 快照；起手和松手都即时广播。
		DshNetworking.sendGuardState(level, entity, true);
		return true;
	}

	public static void stop(LivingEntity entity) {
		if (GUARDING.remove(entity.getUUID()) != null && entity.level() instanceof ServerLevel level) {
			DshNetworking.sendGuardState(level, entity, false);
		}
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
		EnergyPool energy = target.getAttachedOrCreate(DshAttachments.ENERGY);
		long now = level.getGameTime();
		if (guard.isBroken(now)) {
			GUARDING.remove(target.getUUID());
			DshNetworking.sendGuardState(level, target, false);
			return amount;
		}

		int perfectWindow = PERFECT_WINDOW_TICKS + GearService.guardWindow(target);
		boolean perfect = now - startTick <= perfectWindow;
		com.dushiyineng.core.ProfileState profile = target.getAttached(DshAttachments.PROFILE);
		float cost = amount * STAMINA_PER_DAMAGE
				* (profile == null ? 1.0F : (float) com.dushiyineng.core.StageStats.staminaFactor(profile))
				* GearService.guardCostMultiplier(target);

		if (!perfect && !energy.has(cost)) {
			// 能量打空：破防，本次伤害全额进账，并且一段时间内不能再防。
			guard.breakUntil(now + BREAK_TICKS);
			GUARDING.remove(target.getUUID());
			DshNetworking.sendGuardState(level, target, false);
			feedback(level, target, true, false);
			return amount;
		}

		if (!perfect) {
			energy.spend(cost, now);
		}
		if (perfect) {
			com.dushiyineng.trial.TrialService.onPerfectGuard(target);
		}
		feedback(level, target, false, perfect);
		return perfect ? amount * PERFECT_FACTOR : amount * GUARD_FACTOR;
	}

	/** 格挡反馈：火花 + 专属金属声。没有面板，也不该有。 */
	private static void feedback(ServerLevel level, LivingEntity target, boolean broken, boolean perfect) {
		double x = target.getX();
		double y = target.getY() + target.getBbHeight() * 0.6;
		double z = target.getZ();
		if (perfect) {
			level.sendParticles(DshParticles.CRIT_STAR, x, y, z, 14, 0.25, 0.25, 0.25, 0.18);
		} else {
			level.sendParticles(DshParticles.GUARD_SPARK, x, y, z, broken ? 18 : 8, 0.3, 0.3, 0.3, 0.12);
		}
		level.playSound(null, target.blockPosition(),
				broken ? DshSounds.GUARD_BREAK : perfect ? DshSounds.GUARD_PARRY : DshSounds.GUARD_BLOCK,
				SoundSource.PLAYERS, 0.8F, broken ? 0.9F : perfect ? 1.1F : 1.0F);
	}
}
