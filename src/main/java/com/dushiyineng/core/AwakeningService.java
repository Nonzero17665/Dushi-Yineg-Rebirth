package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 觉醒与个人评定的服务端唯一入口。
 *
 * <p>觉醒方式两种：指定异能，或按稀有度权重随机。
 * 稀有度只影响随机权重与公开评级，<b>不影响个人评定的上限</b>。
 */
public final class AwakeningService {
	public enum Result {
		OK,
		ALREADY_AWOKEN,
		UNKNOWN_ABILITY,
		NO_ABILITIES
	}

	private AwakeningService() {
	}

	public static AbilityState of(LivingEntity entity) {
		return entity.getAttachedOrCreate(DshAttachments.ABILITY);
	}

	/** 玩家上线：同步当前状态；没觉醒就发一份候选列表。 */
	public static void onJoin(ServerPlayer player) {
		AbilityState state = of(player);
		DshNetworking.sendAbility(player, state);
		if (!state.isAwakened()) {
			DshNetworking.sendAwakeningOptions(player);
		}
	}

	/** 重新推一份觉醒候选（命令/世界事件用）。 */
	public static void sendOptions(ServerPlayer player) {
		DshNetworking.sendAwakeningOptions(player);
	}

	/**
	 * 觉醒。{@code random} 为真时忽略 {@code chosen}，按稀有度权重抽一个。
	 */
	public static Result awaken(ServerPlayer player, @Nullable ResourceLocation chosen, boolean random) {
		AbilityState state = of(player);
		if (state.isAwakened()) {
			return Result.ALREADY_AWOKEN;
		}

		ResourceLocation id = chosen;
		if (random) {
			id = AbilityTable.get().random(player.getRandom());
			if (id == null) {
				return Result.NO_ABILITIES;
			}
		}
		if (id == null) {
			return Result.UNKNOWN_ABILITY;
		}
		AbilityType type = AbilityTable.get().get(id);
		if (type == null) {
			return Result.UNKNOWN_ABILITY;
		}

		state.awaken(id);
		LoadoutState loadout = LoadoutService.of(player);
		grantBasics(loadout);
		grantSkills(player, type.allSkillsThrough(0));
		ProfileService.of(player).grantPoints(3);
		StageStats.apply(player, true);

		LoadoutService.sync(player);
		DshNetworking.sendProfile(player);
		DshNetworking.sendAbility(player, state);
		Dushiyineng.LOGGER.info("[awaken] {} 觉醒 {}（{}）",
				player.getGameProfile().getName(), id, type.rarity().getSerializedName());
		return Result.OK;
	}

	/** 技能成功起手后累积个人评定。只有玩家参与成长，世界生物不涨。 */
	public static void onSkillUsed(LivingEntity entity, double amount) {
		if (!(entity instanceof ServerPlayer player)) {
			return;
		}
		AbilityState state = player.getAttached(DshAttachments.ABILITY);
		if (state == null || !state.isAwakened()) {
			return;
		}
		int before = state.grade();
		int gained = state.addProgress(amount);
		if (gained <= 0) {
			return;
		}
		AbilityType type = AbilityTable.get().get(state.abilityId());
		if (type != null) {
			for (int grade = before + 1; grade <= state.grade(); grade++) {
				grantSkills(player, type.unlockedAt(grade));
			}
		}
		LoadoutService.sync(player);
		DshNetworking.sendAbility(player, state);
		// 每升一档发 5 点自由点，并重算生命/能量上限。
		ProfileService.of(player).grantPoints(gained * 5);
		StageStats.apply(player, true);
		LoadoutService.sync(player);
		DshNetworking.sendAbility(player, state);
		DshNetworking.sendProfile(player);
		Dushiyineng.LOGGER.info("[grade] {} 个人评定升至 {}（{} 档，+{} 自由点）",
				player.getGameProfile().getName(),
				AbilityRarity.byOrdinal(state.grade()).getSerializedName().toUpperCase(),
				AbilityState.MAX_GRADE + 1, gained * 5);
	}

	/** 开发者命令：强制升一级并授予该级技能。 */
	public static boolean promote(ServerPlayer player) {
		AbilityState state = of(player);
		if (!state.isAwakened() || !state.promote()) {
			return false;
		}
		AbilityType type = AbilityTable.get().get(state.abilityId());
		if (type != null) {
			grantSkills(player, type.unlockedAt(state.grade()));
		}
		ProfileService.of(player).grantPoints(5);
		StageStats.apply(player, true);
		LoadoutService.sync(player);
		DshNetworking.sendAbility(player, state);
		DshNetworking.sendProfile(player);
		return true;
	}

	/** 开发者命令：重置觉醒，重新走选择/随机。已学会的技能保留。 */
	public static void reset(ServerPlayer player) {
		of(player).reset();
		// 换异能要重新登记：旧测定的等级不再代表现在的你。
		AssessmentService.forget(player);
		StageStats.apply(player, false);
		DshNetworking.sendProfile(player);
		DshNetworking.sendAbility(player, of(player));
		DshNetworking.sendAwakeningOptions(player);
	}

	private static void grantBasics(LoadoutState loadout) {
		ResourceLocation[] basics = {SkillIds.BASIC_STRIKE, SkillIds.HEAVY_STRIKE, SkillIds.COMBO,
				SkillIds.FLIP};
		for (int i = 0; i < basics.length; i++) {
			loadout.learn(basics[i]);
			if (loadout.slot(i) == null) {
				loadout.put(i, basics[i]);
			}
		}
		if (loadout.activeSkill() == null) {
			loadout.setActive(0);
		}
	}

	/** 只授予确实存在的技能，避免异能数据引用坏 id 时给客户端塞幽灵技能。 */
	private static void grantSkills(ServerPlayer player, java.util.List<ResourceLocation> skills) {
		LoadoutState loadout = LoadoutService.of(player);
		for (ResourceLocation id : skills) {
			if (SkillTable.get().get(id) == null) {
				Dushiyineng.LOGGER.warn("[awaken] 异能技能 {} 不在技能表里，已跳过", id);
				continue;
			}
			loadout.learn(id);
		}
	}
}
