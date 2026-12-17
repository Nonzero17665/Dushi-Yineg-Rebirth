package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.CombatState;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;

/**
 * 实体的附属状态。
 *
 * <p>替代 Forge Capability 的位置。三条配置各有理由：
 * <ul>
 *   <li>{@code persistent} —— 服务器重启后战斗状态延续；</li>
 *   <li>{@code initializer} —— 无状态即空闲，读之前不需要判空；</li>
 *   <li>{@code copyOnDeath} —— 玩家死亡重生不重置战斗冷却。</li>
 * </ul>
 */
public final class DshAttachments {
	public static final AttachmentType<CombatState> COMBAT = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "combat"),
			builder -> builder
					.persistent(CombatState.CODEC)
					.initializer(CombatState::new)
					.copyOnDeath());

	private DshAttachments() {
	}

	/** 身体数据：体魄 / 反应 / 负荷。只影响位移、衔接与能量上限。 */
	public static final AttachmentType<com.dushiyineng.core.ProfileState> PROFILE = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "profile"),
			builder -> builder
					.persistent(com.dushiyineng.core.ProfileState.CODEC)
					.initializer(com.dushiyineng.core.ProfileState::new)
					.copyOnDeath());

	/** 技能装载状态：已拥有 / 装填槽 / 当前选中。 */
	public static final AttachmentType<com.dushiyineng.core.LoadoutState> LOADOUT = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "loadout"),
			builder -> builder
					.persistent(com.dushiyineng.core.LoadoutState.CODEC)
					.initializer(com.dushiyineng.core.LoadoutState::new)
					.copyOnDeath());

	/** 通用能量池。全项目只有这一条，本源共用，防御与出手共用。 */
	public static final AttachmentType<com.dushiyineng.combat.EnergyPool> ENERGY = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "energy"),
			builder -> builder
					.persistent(com.dushiyineng.combat.EnergyPool.CODEC)
					.initializer(com.dushiyineng.combat.EnergyPool::new)
					.copyOnDeath());

	/** 防御状态：体力与破防截止。体力落盘，防御姿态本身不落盘。 */
	public static final AttachmentType<com.dushiyineng.combat.GuardState> GUARD = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "guard"),
			builder -> builder
					.persistent(com.dushiyineng.combat.GuardState.CODEC)
					.initializer(com.dushiyineng.combat.GuardState::new)
					.copyOnDeath());

	/** 异能觉醒状态与个人评定。 */
	public static final AttachmentType<AbilityState> ABILITY = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "ability"),
			builder -> builder
					.persistent(AbilityState.CODEC)
					.initializer(AbilityState::new)
					.copyOnDeath());

	/** 能力开发：开发点、已点亮的技能树节点。 */
	public static final AttachmentType<DevelopmentState> DEVELOPMENT = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "development"),
			builder -> builder
					.persistent(DevelopmentState.CODEC)
					.initializer(DevelopmentState::new)
					.copyOnDeath());

	/** 城际通勤：上次主世界返程点与冷却。 */
	public static final AttachmentType<com.dushiyineng.city.CityTravelState> CITY_TRAVEL = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_travel"),
			builder -> builder
					.persistent(com.dushiyineng.city.CityTravelState.CODEC)
					.initializer(com.dushiyineng.city.CityTravelState::new)
					.copyOnDeath());

	/** 社会通缉值：在城区公开用异能的累积后果，会自然衰减。 */
	public static final AttachmentType<WantedState> WANTED = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "wanted"),
			builder -> builder
					.persistent(WantedState.CODEC)
					.initializer(WantedState::new)
					.copyOnDeath());

	/** 极速者的「时感」个人设置：流速百分比 + 自身是否也减速。 */
	public static final AttachmentType<com.dushiyineng.combat.SpeedsterSettings> TIME_SETTINGS =
			AttachmentRegistry.create(
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_settings"),
					builder -> builder
							.persistent(com.dushiyineng.combat.SpeedsterSettings.CODEC)
							.initializer(() -> com.dushiyineng.combat.SpeedsterSettings.DEFAULT)
							.copyOnDeath());

	/** 任务/委托状态：进度、领取、完成记录。落盘，死亡保留。 */
	public static final AttachmentType<com.dushiyineng.quest.QuestState> QUESTS =
			AttachmentRegistry.create(
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "quests"),
					builder -> builder
							.persistent(com.dushiyineng.quest.QuestState.CODEC)
							.initializer(com.dushiyineng.quest.QuestState::new)
							.copyOnDeath());

	/** NPC 世界状态：阵营声望 + 对话旗标。落盘，死亡后保留。 */
	public static final AttachmentType<com.dushiyineng.npc.NpcPlayerState> NPC_STATE =
			AttachmentRegistry.create(
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "npc_state"),
					builder -> builder
							.persistent(com.dushiyineng.npc.NpcPlayerState.CODEC)
							.initializer(com.dushiyineng.npc.NpcPlayerState::new)
							.copyOnDeath());

	/** 极速者被动「闪避」的开关。落盘，死亡后保留。 */
	public static final AttachmentType<Boolean> DODGE_ON = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dodge_on"),
			builder -> builder
					.persistent(com.mojang.serialization.Codec.BOOL)
					.initializer(() -> Boolean.FALSE)
					.copyOnDeath());

	public static void init() {
		// 类加载即完成注册。
	}
}
