package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.net.DshNetworking;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 蓄力通道（服务端）。
 *
 * <p>按住施法键开始蓄力，松手出招；蓄力时长换算成 {@link ChargeTier}。
 * 蓄力只对 {@code damage > 0} 的技能开放，且起手条件与普通施法一致：
 * 空闲、该技能不在冷却、能量足够。
 *
 * <p>蓄力不是"白嫖前摇"：期间可以移动，但受伤会立即打断，能量在出手时才按档位扣。
 */
public final class ChargeController {
	public static final int MAX_TICKS = 40;

	private record Charge(long startTick, ResourceLocation skill, int maxTicks,
			ResourceLocation chargeAnimation) {
	}

	private static final Map<UUID, Charge> CHARGING = new ConcurrentHashMap<>();

	private ChargeController() {
	}

	public static boolean isCharging(LivingEntity entity) {
		return CHARGING.containsKey(entity.getUUID());
	}

	/** 开始蓄力。返回 false 表示没有可蓄力的伤害技能。 */
	public static boolean start(ServerLevel level, ServerPlayer player) {
		if (isCharging(player)) {
			return false;
		}
		LoadoutState loadout = player.getAttached(DshAttachments.LOADOUT);
		if (loadout == null) {
			return false;
		}
		ResourceLocation skill = loadout.activeSkill();
		if (skill == null) {
			return false;
		}
		SkillType type = SkillTable.get().get(skill);
		if (type == null) {
			return false;
		}
		// 顺发技能（后空翻/瞬移/无伤辅助）：不蓄力，按下即出。
		// 之前这里用 damage<=0 直接拒绝，结果后空翻按 R 永远没反应 —— 而 dsh cast 绕开蓄力，所以能放。
		if (type.isInstant() || type.damage() <= 0.0) {
			return SkillCaster.castActive(level, player);
		}
		CombatState state = player.getAttachedOrCreate(DshAttachments.COMBAT);
		SkillCaster.clearIfStale(player, state);
		long now = level.getGameTime();
		if (!state.isIdle() || state.onCooldown(skill, now)) {
			return false;
		}
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(SkillCaster.costFor(player, type, ChargeTier.NONE))) {
			return false;
			}
		// 蓄力与防御互斥：要蓄力就得先放下防御。
		GuardController.stop(player);
		ProfileState profile = player.getAttachedOrCreate(DshAttachments.PROFILE);
		int maxTicks = StageStats.chargeTicks(profile);
		ResourceLocation stance = SkillAnimationCatalog.chargeStance(skill);
		CHARGING.put(player.getUUID(), new Charge(now, skill, maxTicks, stance));
		DshNetworking.sendChargeState(level, player, true, maxTicks, stance.toString());
		Dushiyineng.LOGGER.info("[charge] {} 开始蓄力 {} · 姿态 {}", player.getGameProfile().getName(),
				skill, stance.getPath());
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				DshSounds.CHARGE_1, SoundSource.PLAYERS, 0.65F, 1.0F);
		return true;
	}

	/** 松手：按实际按住时长出招。 */
	public static void release(ServerLevel level, ServerPlayer player) {
		Charge charge = CHARGING.remove(player.getUUID());
		if (charge == null) {
			return;
		}
		DshNetworking.sendChargeState(level, player, false, charge.maxTicks(), "");
		int ticks = (int) Math.min(charge.maxTicks(), Math.max(0L, level.getGameTime() - charge.startTick()));
		Dushiyineng.LOGGER.info("[charge] {} 松开 {} · {} tick → {}", player.getGameProfile().getName(),
				charge.skill(), ticks, ChargeTier.fromTicks(ticks));
		if (ticks >= charge.maxTicks()) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					DshSounds.CHARGE_3, SoundSource.PLAYERS, 0.80F, 1.0F);
		} else if (ticks > 10) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					DshSounds.CHARGE_2, SoundSource.PLAYERS, 0.70F, 1.0F);
		}
		SkillCaster.castCharged(level, player, charge.skill(), ChargeTier.fromTicks(ticks));
	}

	/** 取消蓄力但不放技能（打开界面、切换槽位等）。 */
	public static void cancel(ServerLevel level, LivingEntity entity) {
		Charge charge = CHARGING.remove(entity.getUUID());
		if (charge != null) {
			DshNetworking.sendChargeState(level, entity, false, charge.maxTicks(), "");
			Dushiyineng.LOGGER.info("[charge] {} 取消 {}（{} tick）", entity.getName().getString(),
					charge.skill(), Math.max(0L, level.getGameTime() - charge.startTick()));
		}
	}

	/** 受伤打断：与 {@code SkillCaster.interrupt} 同一入口调用。 */
	public static void interrupt(ServerLevel level, LivingEntity entity) {
		cancel(level, entity);
	}

	/** 玩家退出：只清状态，不再广播。 */
	public static void forget(LivingEntity entity) {
		CHARGING.remove(entity.getUUID());
	}
}
