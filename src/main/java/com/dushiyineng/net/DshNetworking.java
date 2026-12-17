package com.dushiyineng.net;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.AbilityTable;
import com.dushiyineng.core.AbilityType;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端 → 客户端的动作同步。
 *
 * <p>只同步两件事：某实体开始播某段动画、该段结束或被中断。
 * 不传伤害数值、不传技能名、不传任何面板数据 —— 客户端没有可显示的东西。
 */
public final class DshNetworking {
	private DshNetworking() {
	}

	public static void init() {
		PayloadTypeRegistry.playS2C().register(SkillStartPayload.TYPE, SkillStartPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SkillEndPayload.TYPE, SkillEndPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SkillCastPayload.TYPE, SkillCastPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(GuardPayload.TYPE, GuardPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(EquipPayload.TYPE, EquipPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SelectSlotPayload.TYPE, SelectSlotPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CastActivePayload.TYPE, CastActivePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(TrialActionPayload.TYPE, TrialActionPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(PartyActionPayload.TYPE, PartyActionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(LoadoutSyncPayload.TYPE, LoadoutSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ProfileSyncPayload.TYPE, ProfileSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(AbilitySyncPayload.TYPE, AbilitySyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(AwakeningOptionsPayload.TYPE, AwakeningOptionsPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(GuardStatePayload.TYPE, GuardStatePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(AwakenPayload.TYPE, AwakenPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(AwakenRandomPayload.TYPE, AwakenRandomPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestAwakeningPayload.TYPE, RequestAwakeningPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChargeStartPayload.TYPE, ChargeStartPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChargeReleasePayload.TYPE, ChargeReleasePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ChargeCancelPayload.TYPE, ChargeCancelPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(StatAllocatePayload.TYPE, StatAllocatePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ChargeStatePayload.TYPE, ChargeStatePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SkillFxPayload.TYPE, SkillFxPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(MotionPayload.TYPE, MotionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(TimeStatePayload.TYPE, TimeStatePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(TimeSettingsPayload.TYPE, TimeSettingsPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CombatFeedbackSettingsPayload.TYPE, CombatFeedbackSettingsPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(QuestSyncPayload.TYPE, QuestSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(TrialSyncPayload.TYPE, TrialSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PartySyncPayload.TYPE, PartySyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(QuestToastPayload.TYPE, QuestToastPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(QuestActionPayload.TYPE, QuestActionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(DialogueOpenPayload.TYPE, DialogueOpenPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(DialogueNoticePayload.TYPE, DialogueNoticePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(DialogueClosePayload.TYPE, DialogueClosePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(DialogueChoosePayload.TYPE, DialogueChoosePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(DialogueCloseRequestPayload.TYPE, DialogueCloseRequestPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(FactionSyncPayload.TYPE, FactionSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(NpcSkinPayload.TYPE, NpcSkinPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ShopOpenPayload.TYPE, ShopOpenPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ShopBuyPayload.TYPE, ShopBuyPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(DevelopmentSyncPayload.TYPE, DevelopmentSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(DevelopmentActionPayload.TYPE, DevelopmentActionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PowerSyncPayload.TYPE, PowerSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(PowerActionPayload.TYPE, PowerActionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CityTravelSyncPayload.TYPE, CityTravelSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CityTravelActionPayload.TYPE, CityTravelActionPayload.CODEC);
	}

	/**
	 * 把一条技能表现事件发给附近所有客户端。
	 *
	 * <p>按事件发生地算距离，而不是按施法者 —— 命中点可能在射程尽头。
	 */
	public static void sendSkillFx(ServerLevel level, SkillFxPayload payload) {
		for (ServerPlayer player : level.players()) {
			double dx = player.getX() - payload.x();
			double dy = player.getY() - payload.y();
			double dz = player.getZ() - payload.z();
			if (dx * dx + dy * dy + dz * dz <= 64.0 * 64.0) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 给某个玩家发速度冲量（冲刺每 tick 一次，后空翻一次）。 */
	public static void sendMotion(ServerPlayer player, Vec3 impulse) {
		ServerPlayNetworking.send(player,
				new MotionPayload((float) impulse.x, (float) impulse.y, (float) impulse.z));
	}

	/** 服务端 → 客户端：时感开了没有、当前流速多少。残影据此启停。 */
	public static void sendTimeState(ServerPlayer player, boolean active, boolean hasting, int flowPercent) {
		ServerPlayNetworking.send(player, new TimeStatePayload(active, hasting, flowPercent));
	}

	/** 服务端 → 客户端：整张委托板快照。 */
	public static void sendQuestSync(ServerPlayer player, java.util.List<QuestView> quests) {
		ServerPlayNetworking.send(player, new QuestSyncPayload(quests));
	}

	/** 服务端 → 客户端：能力开发树快照（JSON，节点少，整包同步）。 */
	public static void sendDevelopment(ServerPlayer player, String json) {
		ServerPlayNetworking.send(player, new DevelopmentSyncPayload(json));
	}

	/** 服务端 → 客户端：一个电力设施 + 其所在电网的实时快照；open 为真时客户端打开终端界面。 */
	public static void sendPower(ServerPlayer player, String json, boolean open) {
		ServerPlayNetworking.send(player, new PowerSyncPayload(json, open));
	}

	public static void sendCityTravel(ServerPlayer player, String json, boolean open) {
		ServerPlayNetworking.send(player, new CityTravelSyncPayload(json, open));
	}

	/** 服务端 → 客户端：接取/放弃/交付的结果提示。 */
	public static void sendQuestToast(ServerPlayer player, String message, boolean success) {
		ServerPlayNetworking.send(player, new QuestToastPayload(message, success));
	}

	/** 服务端 → 客户端：整张队伍板。 */
	public static void sendPartySync(ServerPlayer player, PartyInfo info) {
		ServerPlayNetworking.send(player, new PartySyncPayload(info));
	}

	/** 服务端 → 客户端：整张试炼板。 */
	public static void sendTrialSync(ServerPlayer player, java.util.List<TrialView> trials) {
		ServerPlayNetworking.send(player, new TrialSyncPayload(trials));
	}

	/** 客户端 → 服务端：开始/停止一轮试炼。action 0=起、1=停。 */
	public record TrialActionPayload(int action, String trialId) implements CustomPacketPayload {
		public static final Type<TrialActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "trial_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, TrialActionPayload> CODEC =
				StreamCodec.of(
						(buf, payload) -> {
							buf.writeVarInt(payload.action());
							buf.writeUtf(payload.trialId());
						},
						buf -> new TrialActionPayload(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：打开一段对话。 */
	public static void sendDialogueOpen(ServerPlayer player, DialogueOpenPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	/** 服务端 → 客户端：对话里的短提示（接取成功/物品给予等）。 */
	public static void sendDialogueNotice(ServerPlayer player, String message, boolean success) {
		ServerPlayNetworking.send(player, new DialogueNoticePayload(message, success));
	}

	/** 服务端 → 客户端：关闭对话。 */
	public static void sendDialogueClose(ServerPlayer player, int entityId) {
		ServerPlayNetworking.send(player, new DialogueClosePayload(entityId));
	}

	/** 推一份异能/个人评定快照。未觉醒时 ability 为空。 */
	public static void sendAbility(ServerPlayer player, AbilityState state) {
		AbilityType type = state.isAwakened() ? AbilityTable.get().get(state.abilityId()) : null;
		int rarity = type == null ? -1 : type.rarity().ordinal();
		ServerPlayNetworking.send(player,
				new AbilitySyncPayload(state.abilityId(), rarity, state.grade(), state.assessedGrade()));
	}

	/** 蓄力状态广播：开始、松手、取消/打断都走这一条。chargeAnimation 只在开始时非空。 */
	public static void sendChargeState(ServerLevel level, LivingEntity entity, boolean charging, int maxTicks,
			String chargeAnimation) {
		ChargeStatePayload payload = new ChargeStatePayload(entity.getId(), charging, maxTicks,
				chargeAnimation == null ? "" : chargeAnimation);
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(entity) <= 64.0 * 64.0) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 防御姿态即时广播：开始、松手、破防都走这一条，客户端据此起停循环动作。 */
	public static void sendGuardState(ServerLevel level, LivingEntity entity, boolean guarding) {
		GuardStatePayload payload = new GuardStatePayload(entity.getId(), guarding);
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(entity) <= 64.0 * 64.0) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 把可选异能列表发给客户端。只给 id 与稀有度，不给技能清单。 */
	public static void sendAwakeningOptions(ServerPlayer player) {
		List<AbilityOption> options = new ArrayList<>();
		AbilityTable.get().snapshot().forEach((id, type) -> {
			if (type.selectable()) {
				options.add(new AbilityOption(id, type.rarity().ordinal()));
			}
		});
		options.sort(Comparator.comparingInt(AbilityOption::rarity).thenComparing(option -> option.id().toString()));
		ServerPlayNetworking.send(player, new AwakeningOptionsPayload(options));
	}

	/** 把整份装载状态推给客户端。面板与轮盘只读这一份。 */
	public static void sendLoadout(ServerPlayer player, LoadoutState state) {
		List<SkillBrief> briefs = new ArrayList<>();
		for (ResourceLocation id : state.known()) {
			SkillType type = SkillTable.get().get(id);
			if (type == null) {
				continue;
			}
			briefs.add(new SkillBrief(id, (float) type.cost(), (float) type.range(),
					(float) type.damage(), type.total(), type.cooldown()));
		}
		ServerPlayNetworking.send(player,
				new LoadoutSyncPayload(new ArrayList<>(state.known()), state.slotList(), state.active(),
						briefs));
	}

	/**
	 * 推一份身体数据快照。
	 *
	 * <p>能量是连续变化的，没有做增量协议 —— 每 5 tick 一份整包，四个玩家也就是每秒八个小包。
	 * 为了省这点带宽去做脏标记，会把同步逻辑复杂到不值得。
	 */
	public static void sendProfile(ServerPlayer player) {
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		ProfileState profile = player.getAttachedOrCreate(DshAttachments.PROFILE);
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		ServerPlayNetworking.send(player, new ProfileSyncPayload(
				energy.current(), energy.max(),
				profile.physique(), profile.reaction(), profile.load(), profile.potency(),
				profile.freePoints(), StageStats.statCap(StageStats.grade(ability)),
				GuardController.isGuarding(player)));
	}

	/** 服务端 → 客户端的身体数据。 */
	public record ProfileSyncPayload(float energy, float max, int physique, int reaction, int load,
			int potency, int freePoints, int statCap, boolean guarding) implements CustomPacketPayload {
		public static final Type<ProfileSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "profile_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ProfileSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeFloat(payload.energy());
					buf.writeFloat(payload.max());
					buf.writeVarInt(payload.physique());
					buf.writeVarInt(payload.reaction());
					buf.writeVarInt(payload.load());
					buf.writeVarInt(payload.potency());
					buf.writeVarInt(payload.freePoints());
					buf.writeVarInt(payload.statCap());
					buf.writeBoolean(payload.guarding());
				},
				buf -> new ProfileSyncPayload(buf.readFloat(), buf.readFloat(),
						buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
						buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求把某个技能装到某槽。null 表示清空该槽。 */
	public record EquipPayload(int slot, java.util.Optional<ResourceLocation> skill) implements CustomPacketPayload {
		public static final Type<EquipPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "equip"));

		public static final StreamCodec<RegistryFriendlyByteBuf, EquipPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.slot());
					buf.writeBoolean(payload.skill().isPresent());
					payload.skill().ifPresent(buf::writeResourceLocation);
				},
				buf -> new EquipPayload(buf.readVarInt(),
						buf.readBoolean() ? java.util.Optional.of(buf.readResourceLocation()) : java.util.Optional.empty()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求切槽。 */
	public record SelectSlotPayload(int slot) implements CustomPacketPayload {
		public static final Type<SelectSlotPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "select_slot"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SelectSlotPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeVarInt(payload.slot()),
				buf -> new SelectSlotPayload(buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求施展"当前选中槽"的技能。不传 id —— 由服务端决定你装的是什么。 */
	public record CastActivePayload() implements CustomPacketPayload {
		public static final Type<CastActivePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "cast_active"));

		public static final StreamCodec<RegistryFriendlyByteBuf, CastActivePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new CastActivePayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 一条已拥有技能的展示数据。
	 *
	 * <p>客户端只收到<b>已拥有</b>技能的这五个数值，不拿完整技能表；
	 * 面板与轮盘用它显示「消耗 / 冷却 / 射程 / 伤害」，不参与任何结算。
	 */
	public record SkillBrief(ResourceLocation id, float cost, float range, float damage,
			int durationTicks, int cooldownTicks) {
	}

	/**
	 * 服务端 → 客户端的装载状态。
	 *
	 * <p>只含<b>已拥有</b>的技能 —— 未拥有的技能客户端根本不知道存在，
	 * 技能表不进客户端这条线守住，「情报要自己摸」才不会变成图鉴。
	 */
	public record LoadoutSyncPayload(List<ResourceLocation> known, List<ResourceLocation> slots,
			int active, List<SkillBrief> briefs)
			implements CustomPacketPayload {
		public static final Type<LoadoutSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "loadout_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, LoadoutSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.known().size());
					for (ResourceLocation id : payload.known()) {
						buf.writeResourceLocation(id);
					}
					buf.writeVarInt(payload.slots().size());
					for (ResourceLocation id : payload.slots()) {
						buf.writeBoolean(id != null);
						if (id != null) {
							buf.writeResourceLocation(id);
						}
					}
					buf.writeVarInt(payload.active());
					buf.writeVarInt(payload.briefs().size());
					for (SkillBrief brief : payload.briefs()) {
						buf.writeResourceLocation(brief.id());
						buf.writeFloat(brief.cost());
						buf.writeFloat(brief.range());
						buf.writeFloat(brief.damage());
						buf.writeVarInt(brief.durationTicks());
						buf.writeVarInt(brief.cooldownTicks());
					}
				},
				buf -> {
					int knownSize = buf.readVarInt();
					List<ResourceLocation> known = new ArrayList<>(knownSize);
					for (int i = 0; i < knownSize; i++) {
						known.add(buf.readResourceLocation());
					}
					int slotSize = buf.readVarInt();
					List<ResourceLocation> slots = new ArrayList<>(slotSize);
					for (int i = 0; i < slotSize; i++) {
						slots.add(buf.readBoolean() ? buf.readResourceLocation() : null);
					}
					int active = buf.readVarInt();
					int briefSize = buf.readVarInt();
					List<SkillBrief> briefs = new ArrayList<>(briefSize);
					for (int i = 0; i < briefSize; i++) {
						briefs.add(new SkillBrief(buf.readResourceLocation(), buf.readFloat(),
								buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt()));
					}
					return new LoadoutSyncPayload(known, slots, active, briefs);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端告知防御键的按下与松开。服务端只认这个意图，不接受"我在防御"的自述。 */
	public record GuardPayload(boolean active) implements CustomPacketPayload {
		public static final Type<GuardPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "guard"));

		public static final StreamCodec<RegistryFriendlyByteBuf, GuardPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeBoolean(payload.active()),
				buf -> new GuardPayload(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求施展一个技能。服务端只当作"意图"，能否起手由服务端裁定。 */
	public record SkillCastPayload(ResourceLocation skill) implements CustomPacketPayload {
		public static final Type<SkillCastPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_cast"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillCastPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeResourceLocation(payload.skill()),
				buf -> new SkillCastPayload(buf.readResourceLocation()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 开始一段技能动作。
	 *
	 * <p>{@code animation} 允许为 null —— 技能没有配动画时客户端只播原版挥臂，不会崩。
	 * {@code cooldownTicks} 是该技能从起手到冷却结束的总 tick，客户端据此画图标冷却遮罩。
	 */
	public record SkillStartPayload(int entityId, ResourceLocation skill, int totalTicks, int cooldownTicks,
			@Nullable ResourceLocation animation) implements CustomPacketPayload {
		public static final Type<SkillStartPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_start"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillStartPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeResourceLocation(payload.skill());
					buf.writeVarInt(payload.totalTicks());
					buf.writeVarInt(payload.cooldownTicks());
					boolean hasAnimation = payload.animation() != null;
					buf.writeBoolean(hasAnimation);
					if (hasAnimation) {
						buf.writeResourceLocation(payload.animation());
					}
				},
				buf -> new SkillStartPayload(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(),
						buf.readVarInt(), buf.readBoolean() ? buf.readResourceLocation() : null));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 结束一段技能动作；{@code interrupted} 决定客户端要不要直接切回待机姿态而不是播完收招。 */
	public record SkillEndPayload(int entityId, boolean interrupted) implements CustomPacketPayload {
		public static final Type<SkillEndPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_end"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillEndPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeBoolean(payload.interrupted());
				},
				buf -> new SkillEndPayload(buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端按下施法键，开始蓄力。 */
	public record ChargeStartPayload() implements CustomPacketPayload {
		public static final Type<ChargeStartPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "charge_start"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ChargeStartPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new ChargeStartPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端松开施法键，按蓄力档位出招。 */
	public record ChargeReleasePayload() implements CustomPacketPayload {
		public static final Type<ChargeReleasePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "charge_release"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ChargeReleasePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new ChargeReleasePayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端取消蓄力（打开界面等），不放技能。 */
	public record ChargeCancelPayload() implements CustomPacketPayload {
		public static final Type<ChargeCancelPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "charge_cancel"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ChargeCancelPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new ChargeCancelPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求给某一维加点。 */
	public record StatAllocatePayload(int stat, int points) implements CustomPacketPayload {
		public static final Type<StatAllocatePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "stat_allocate"));

		public static final StreamCodec<RegistryFriendlyByteBuf, StatAllocatePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.stat());
					buf.writeVarInt(payload.points());
				},
				buf -> new StatAllocatePayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 某实体的蓄力状态；客户端据此画蓄力条，并播放按本源区分的循环蓄力动作。 */
	public record ChargeStatePayload(int entityId, boolean charging, int maxTicks, String chargeAnimation)
			implements CustomPacketPayload {
		public static final Type<ChargeStatePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "charge_state"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ChargeStatePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeBoolean(payload.charging());
					buf.writeVarInt(payload.maxTicks());
					buf.writeUtf(payload.chargeAnimation(), 96);
				},
				buf -> new ChargeStatePayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
						buf.readUtf(96)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 某实体的防御姿态开关；客户端据此起停循环动作。 */
	public record GuardStatePayload(int entityId, boolean guarding) implements CustomPacketPayload {
		public static final Type<GuardStatePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "guard_state"));

		public static final StreamCodec<RegistryFriendlyByteBuf, GuardStatePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeBoolean(payload.guarding());
				},
				buf -> new GuardStatePayload(buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 觉醒选项：只含 id 与稀有度序号。 */
	public record AbilityOption(ResourceLocation id, int rarity) {
	}

	/** 服务端 → 客户端的可觉醒异能列表。 */
	public record AwakeningOptionsPayload(List<AbilityOption> options) implements CustomPacketPayload {
		public static final Type<AwakeningOptionsPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "awakening_options"));

		public static final StreamCodec<RegistryFriendlyByteBuf, AwakeningOptionsPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.options().size());
					for (AbilityOption option : payload.options()) {
						buf.writeResourceLocation(option.id());
						buf.writeVarInt(option.rarity());
					}
				},
				buf -> {
					int size = buf.readVarInt();
					List<AbilityOption> options = new ArrayList<>(size);
					for (int i = 0; i < size; i++) {
						options.add(new AbilityOption(buf.readResourceLocation(), buf.readVarInt()));
					}
					return new AwakeningOptionsPayload(options);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 服务端 → 客户端的异能状态：觉醒的 id、稀有度序号、个人评定，外加最近一次测定的登记等级。
	 *
	 * <p>登记等级单独传是因为它和个人评定不是一回事：个人评定是"你有多强"，登记等级是
	 * "管理局认为你有多强"。两者不同步才是这套制度有意思的地方，所以不能合并成一个字段。
	 */
	public record AbilitySyncPayload(@Nullable ResourceLocation ability, int rarity, int grade, int assessed)
			implements CustomPacketPayload {
		public static final Type<AbilitySyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "ability_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, AbilitySyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					boolean present = payload.ability() != null;
					buf.writeBoolean(present);
					if (present) {
						buf.writeResourceLocation(payload.ability());
					}
					buf.writeVarInt(payload.rarity());
					buf.writeVarInt(payload.grade());
					buf.writeVarInt(payload.assessed());
				},
				buf -> new AbilitySyncPayload(
						buf.readBoolean() ? buf.readResourceLocation() : null,
						buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 服务端 → 客户端：技能表现事件。
	 *
	 * <p>只说"哪里、朝哪、多大力气"，怎么画完全由客户端决定 —— 服务端不认识任何贴图和粒子。
	 * 四种事件：
	 * <ul>
	 *   <li>{@link #CAST}：起手。位置是施法者脚底，方向是视线；</li>
	 *   <li>{@link #STRIKE}：出手（命中段第一帧）。打空了也发，空挥照样推开空气；</li>
	 *   <li>{@link #BURST}：周身类技能的出手，{@code radius} 是作用半径；</li>
	 *   <li>{@link #HIT}：每一个被打到的目标各发一次，位置是目标胸口，方向是击退方向。</li>
	 * </ul>
	 *
	 * <p>{@code power} 是这一下的伤害量：出手事件带技能基础伤害，命中事件带实际结算值。
	 * 客户端用它决定特效的规模 —— 打得越重，动静越大。
	 *
	 * <p>{@code weapon} 是施法者主手的武器类序号（空手/利刃/钝器/长柄）：客户端据此换挥砍的刀光
	 * 与命中签名。判定放在服务端起手那一刻做，免得各客户端自己算、看到的还不一样。
	 *
	 * @param windup 起手段的 tick 数，客户端让蓄势表现正好在出手时收尾
	 */
	public record SkillFxPayload(int entityId, int kind, ResourceLocation skill, int style, int weapon,
			int windup, double x, double y, double z, float dx, float dy, float dz, float power, float radius)
			implements CustomPacketPayload {
		public static final int CAST = 0;
		public static final int STRIKE = 1;
		public static final int BURST = 2;
		public static final int HIT = 3;
		/** 破坏坑位：位置是坑心，{@code radius} 是坑半径。 */
		public static final int CRATER = 4;
		/** 瞬移两端：起点与落点各一条，客户端画残影。 */
		public static final int BLINK = 5;
		/** 时间停止：radius 是冻结半径，power 是持续 tick。 */
		public static final int STOP = 6;
		/** 持续力场：radius 是引力半径，power=1 是脉冲、0 是收尾爆发。 */
		public static final int FIELD = 7;
		/** 共振标记：power 是标记层数，position 是被标记目标的胸口。 */
		public static final int MARK = 8;
		/** 换位：position 是起点，dx/dy/dz 直接携带终点的绝对坐标。 */
		public static final int SWAP = 9;

		public static final Type<SkillFxPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_fx"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillFxPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeByte(payload.kind());
					buf.writeResourceLocation(payload.skill());
					buf.writeVarInt(payload.style());
					buf.writeByte(payload.weapon());
					buf.writeVarInt(payload.windup());
					buf.writeDouble(payload.x());
					buf.writeDouble(payload.y());
					buf.writeDouble(payload.z());
					buf.writeFloat(payload.dx());
					buf.writeFloat(payload.dy());
					buf.writeFloat(payload.dz());
					buf.writeFloat(payload.power());
					buf.writeFloat(payload.radius());
				},
				buf -> new SkillFxPayload(buf.readVarInt(), buf.readByte(), buf.readResourceLocation(),
						buf.readVarInt(), buf.readByte(), buf.readVarInt(),
						buf.readDouble(), buf.readDouble(), buf.readDouble(),
						buf.readFloat(), buf.readFloat(), buf.readFloat(),
						buf.readFloat(), buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：本地玩家的时感领域开关状态（驱动跑动残影）。 */
	public record TimeStatePayload(boolean active, boolean hasting, int flowPercent) implements CustomPacketPayload {
		public static final Type<TimeStatePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_state"));

		public static final StreamCodec<RegistryFriendlyByteBuf, TimeStatePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeBoolean(payload.active());
					buf.writeBoolean(payload.hasting());
					buf.writeVarInt(payload.flowPercent());
				},
				buf -> new TimeStatePayload(buf.readBoolean(), buf.readBoolean(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：极速者的「时感」个人设置（只改自己的那份）。 */
	public record TimeSettingsPayload(int flowPercent, boolean selfSlowed, int hastePercent)
			implements CustomPacketPayload {
		public static final Type<TimeSettingsPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_settings"));

		public static final StreamCodec<RegistryFriendlyByteBuf, TimeSettingsPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.flowPercent());
					buf.writeBoolean(payload.selfSlowed());
					buf.writeVarInt(payload.hastePercent());
				},
				buf -> new TimeSettingsPayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：只同步个人 hitstop 开关。停顿长度仍由服务端技能 JSON 决定。 */
	public record CombatFeedbackSettingsPayload(boolean hitStopEnabled) implements CustomPacketPayload {
		public static final Type<CombatFeedbackSettingsPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "combat_feedback_settings"));

		public static final StreamCodec<RegistryFriendlyByteBuf, CombatFeedbackSettingsPayload> CODEC =
				StreamCodec.of((buf, payload) -> buf.writeBoolean(payload.hitStopEnabled()),
						buf -> new CombatFeedbackSettingsPayload(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 服务端 → 客户端：给本地玩家一个速度冲量。
	 *
	 * <p>玩家的位置是客户端权威的：服务端直接改速度会被客户端的位置包盖回去。
	 * 冲刺/后空翻这类"自己的位移"必须让客户端自己把速度吃掉，服务端再跟着走。
	 */
	public record MotionPayload(float dx, float dy, float dz) implements CustomPacketPayload {
		public static final Type<MotionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "motion"));

		public static final StreamCodec<RegistryFriendlyByteBuf, MotionPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeFloat(payload.dx());
					buf.writeFloat(payload.dy());
					buf.writeFloat(payload.dz());
				},
				buf -> new MotionPayload(buf.readFloat(), buf.readFloat(), buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求觉醒某个异能。 */
	public record AwakenPayload(ResourceLocation ability) implements CustomPacketPayload {
		public static final Type<AwakenPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "awaken"));

		public static final StreamCodec<RegistryFriendlyByteBuf, AwakenPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeResourceLocation(payload.ability()),
				buf -> new AwakenPayload(buf.readResourceLocation()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求重新下发觉醒候选（点“稍后再说”后从面板重新打开）。 */
	public record RequestAwakeningPayload() implements CustomPacketPayload {
		public static final Type<RequestAwakeningPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "request_awakening"));

		public static final StreamCodec<RegistryFriendlyByteBuf, RequestAwakeningPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new RequestAwakeningPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端请求随机觉醒。 */
	public record AwakenRandomPayload() implements CustomPacketPayload {
		public static final Type<AwakenRandomPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "awaken_random"));

		public static final StreamCodec<RegistryFriendlyByteBuf, AwakenRandomPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
				},
				buf -> new AwakenRandomPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
	/** 一条目标的客户端视图：标签 + 当前/需求。 */
	public record QuestObjectiveView(String label, int current, int required) {
	}

	/** 一条委托的客户端视图。状态：available / active / claimable / completed / cooldown / locked。 */
	public record QuestView(String id, String title, String kind, String category, String description,
			String status, String giver, String turnIn, int remainingSeconds,
			java.util.List<QuestObjectiveView> objectives, java.util.List<String> rewards) {
	}

	/** 服务端 → 客户端：整张委托板。 */
	/**
	 * 一条试炼的客户端视图。
	 *
	 * @param kind     {@code TrialKind} 序号
	 * @param target   展示用目标分
	 * @param best     历史最好
	 * @param attempts 尝试次数
	 * @param active   这一轮是否正在进行
	 * @param score    进行中的即时分数
	 */
	public record TrialView(String id, String name, int kind, String unit, int target,
			int best, int attempts, boolean unlocked, boolean active, int score) {
	}

	/** 服务端 → 客户端：整张试炼板。 */
	public record TrialSyncPayload(java.util.List<TrialView> trials) implements CustomPacketPayload {
		public static final Type<TrialSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "trial_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, TrialSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.trials().size());
					for (TrialView view : payload.trials()) {
						buf.writeUtf(view.id());
						buf.writeUtf(view.name());
						buf.writeVarInt(view.kind());
						buf.writeUtf(view.unit());
						buf.writeVarInt(view.target());
						buf.writeVarInt(view.best());
						buf.writeVarInt(view.attempts());
						buf.writeBoolean(view.unlocked());
						buf.writeBoolean(view.active());
						buf.writeVarInt(view.score());
					}
				},
				buf -> {
					int count = buf.readVarInt();
					java.util.List<TrialView> trials = new java.util.ArrayList<>(count);
					for (int i = 0; i < count; i++) {
						trials.add(new TrialView(buf.readUtf(), buf.readUtf(), buf.readVarInt(),
								buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
								buf.readBoolean(), buf.readBoolean(), buf.readVarInt()));
					}
					return new TrialSyncPayload(trials);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 队伍成员的一行。离线成员只给名字前缀与 0 血量。 */
	public record PartyMemberView(String name, boolean online, boolean leader,
			float health, String dimension) {
	}

	/** 收到的一条邀请；{@code secondsLeft} 到 0 即失效。 */
	public record PartyInviteView(String fromName, int size, int secondsLeft) {
	}

	/** 队伍整板：成员、待处理邀请、自己是不是队长。 */
	public record PartyInfo(java.util.List<PartyMemberView> members,
			java.util.List<PartyInviteView> invites, boolean leader, int size, int maxSize) {
	}

	public record PartySyncPayload(PartyInfo info) implements CustomPacketPayload {
		public static final Type<PartySyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "party_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, PartySyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					PartyInfo info = payload.info();
					buf.writeVarInt(info.members().size());
					for (PartyMemberView member : info.members()) {
						buf.writeUtf(member.name());
						buf.writeBoolean(member.online());
						buf.writeBoolean(member.leader());
						buf.writeFloat(member.health());
						buf.writeUtf(member.dimension());
					}
					buf.writeVarInt(info.invites().size());
					for (PartyInviteView invite : info.invites()) {
						buf.writeUtf(invite.fromName());
						buf.writeVarInt(invite.size());
						buf.writeVarInt(invite.secondsLeft());
					}
					buf.writeBoolean(info.leader());
					buf.writeVarInt(info.size());
					buf.writeVarInt(info.maxSize());
				},
				buf -> {
					int memberCount = buf.readVarInt();
					java.util.List<PartyMemberView> members = new java.util.ArrayList<>(memberCount);
					for (int i = 0; i < memberCount; i++) {
						members.add(new PartyMemberView(buf.readUtf(), buf.readBoolean(),
								buf.readBoolean(), buf.readFloat(), buf.readUtf()));
					}
					int inviteCount = buf.readVarInt();
					java.util.List<PartyInviteView> invites = new java.util.ArrayList<>(inviteCount);
					for (int i = 0; i < inviteCount; i++) {
						invites.add(new PartyInviteView(buf.readUtf(), buf.readVarInt(),
								buf.readVarInt()));
					}
					return new PartySyncPayload(new PartyInfo(members, invites, buf.readBoolean(),
							buf.readVarInt(), buf.readVarInt()));
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：队伍操作。0 邀请附近、1 接受、2 拒绝、3 离开、4 解散。 */
	public record PartyActionPayload(int action, String target) implements CustomPacketPayload {
		public static final Type<PartyActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "party_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, PartyActionPayload> CODEC =
				StreamCodec.of(
						(buf, payload) -> {
							buf.writeVarInt(payload.action());
							buf.writeUtf(payload.target());
						},
						buf -> new PartyActionPayload(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record QuestSyncPayload(java.util.List<QuestView> quests) implements CustomPacketPayload {
		public static final Type<QuestSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "quest_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, QuestSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.quests().size());
					for (QuestView view : payload.quests()) {
						buf.writeUtf(view.id());
						buf.writeUtf(view.title());
						buf.writeUtf(view.kind());
						buf.writeUtf(view.category());
						buf.writeUtf(view.description());
						buf.writeUtf(view.status());
						buf.writeUtf(view.giver());
						buf.writeUtf(view.turnIn());
						buf.writeVarInt(view.remainingSeconds());
						buf.writeVarInt(view.objectives().size());
						for (QuestObjectiveView objective : view.objectives()) {
							buf.writeUtf(objective.label());
							buf.writeVarInt(objective.current());
							buf.writeVarInt(objective.required());
						}
						buf.writeVarInt(view.rewards().size());
						for (String reward : view.rewards()) {
							buf.writeUtf(reward);
						}
					}
				},
				buf -> {
					int count = buf.readVarInt();
					java.util.List<QuestView> quests = new java.util.ArrayList<>(count);
					for (int i = 0; i < count; i++) {
						String id = buf.readUtf();
						String title = buf.readUtf();
						String kind = buf.readUtf();
						String category = buf.readUtf();
						String description = buf.readUtf();
						String status = buf.readUtf();
						String giver = buf.readUtf();
						String turnIn = buf.readUtf();
						int remaining = buf.readVarInt();
						int objectives = buf.readVarInt();
						java.util.List<QuestObjectiveView> objectiveViews = new java.util.ArrayList<>(objectives);
						for (int j = 0; j < objectives; j++) {
							objectiveViews.add(new QuestObjectiveView(buf.readUtf(), buf.readVarInt(),
									buf.readVarInt()));
						}
						int rewards = buf.readVarInt();
						java.util.List<String> rewardViews = new java.util.ArrayList<>(rewards);
						for (int j = 0; j < rewards; j++) {
							rewardViews.add(buf.readUtf());
						}
						quests.add(new QuestView(id, title, kind, category, description, status, giver,
								turnIn, remaining, objectiveViews, rewardViews));
					}
					return new QuestSyncPayload(quests);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：接取/放弃/交付结果。 */
	public record QuestToastPayload(String message, boolean success) implements CustomPacketPayload {
		public static final Type<QuestToastPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "quest_toast"));

		public static final StreamCodec<RegistryFriendlyByteBuf, QuestToastPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeUtf(payload.message());
					buf.writeBoolean(payload.success());
				},
				buf -> new QuestToastPayload(buf.readUtf(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：任务操作。0=接取，1=放弃，2=交付。 */
	public record QuestActionPayload(int action, String questId) implements CustomPacketPayload {
		public static final Type<QuestActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "quest_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, QuestActionPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.action());
					buf.writeUtf(payload.questId());
				},
				buf -> new QuestActionPayload(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 对话选项的客户端视图。tone：0=普通，1=委托，2=危险。 */
	public record DialogueOptionView(String text, String hint, int tone) {
	}

	/**
	 * 服务端 → 客户端：当前对话节点。只发已经通过条件过滤的选项；
	 * 客户端回传的是下标，不是任务 id 或动作文本。
	 */
	public record DialogueOpenPayload(int entityId, String npcName, String role, String faction,
			String factionDisplay, String factionColor, String attitude, int reputation,
			String skin, boolean slim, String text, java.util.List<DialogueOptionView> options)
			implements CustomPacketPayload {
		public static final Type<DialogueOpenPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_open"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DialogueOpenPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeUtf(payload.npcName(), 128);
					buf.writeUtf(payload.role(), 32);
					buf.writeUtf(payload.faction(), 64);
					buf.writeUtf(payload.factionDisplay(), 128);
					buf.writeUtf(payload.factionColor(), 32);
					buf.writeUtf(payload.attitude(), 32);
					buf.writeVarInt(payload.reputation());
					buf.writeUtf(payload.skin(), 256);
					buf.writeBoolean(payload.slim());
					buf.writeUtf(payload.text(), 1024);
					buf.writeVarInt(payload.options().size());
					for (DialogueOptionView option : payload.options()) {
						buf.writeUtf(option.text(), 256);
						buf.writeUtf(option.hint(), 64);
						buf.writeVarInt(option.tone());
					}
				},
				buf -> {
					int entityId = buf.readVarInt();
					String npcName = buf.readUtf(128);
					String role = buf.readUtf(32);
					String faction = buf.readUtf(64);
					String factionDisplay = buf.readUtf(128);
					String factionColor = buf.readUtf(32);
					String attitude = buf.readUtf(32);
					int reputation = buf.readVarInt();
					String skin = buf.readUtf(256);
					boolean slim = buf.readBoolean();
					String text = buf.readUtf(1024);
					int size = buf.readVarInt();
					java.util.List<DialogueOptionView> options = new ArrayList<>(size);
					for (int i = 0; i < size; i++) {
						options.add(new DialogueOptionView(buf.readUtf(256), buf.readUtf(64), buf.readVarInt()));
					}
					return new DialogueOpenPayload(entityId, npcName, role, faction, factionDisplay,
							factionColor, attitude, reputation, skin, slim, text, options);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：选择第几项。 */
	public record DialogueChoosePayload(int entityId, int optionIndex) implements CustomPacketPayload {
		public static final Type<DialogueChoosePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_choose"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DialogueChoosePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeVarInt(payload.optionIndex());
				},
				buf -> new DialogueChoosePayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：关闭对话。 */
	public record DialogueClosePayload(int entityId) implements CustomPacketPayload {
		public static final Type<DialogueClosePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_close"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DialogueClosePayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeVarInt(payload.entityId()),
				buf -> new DialogueClosePayload(buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：玩家主动关闭/ESC。 */
	public record DialogueCloseRequestPayload(int entityId) implements CustomPacketPayload {
		public static final Type<DialogueCloseRequestPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_close_request"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DialogueCloseRequestPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeVarInt(payload.entityId()),
				buf -> new DialogueCloseRequestPayload(buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：打开商人货架。 */
	public static void sendShopOpen(ServerPlayer player, ShopOpenPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	/** 服务端 → 客户端：某个 NPC 的正版皮肤属性。 */
	public static void sendNpcSkin(ServerPlayer player, NpcSkinPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	/** 服务端 → 客户端：玩家阵营/声望快照。 */
	public static void sendFactionSync(ServerPlayer player, FactionSyncPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	/** 货架上的单种物品。 */
	public record ShopItemView(String item, int count) {
	}

	/** 一条货架：支付、获得、库存、锁定原因、是否享受声望折扣。 */
	public record ShopOfferView(java.util.List<ShopItemView> cost,
			java.util.List<ShopItemView> result, int stock, String locked, boolean discounted) {
	}

	/** 服务端 → 客户端：整张货架。notice 用于购买后的行内提示。 */
	public record ShopOpenPayload(int entityId, String title, String factionDisplay, String factionColor,
			String attitude, int reputation, java.util.List<ShopOfferView> offers, String notice,
			boolean noticeSuccess) implements CustomPacketPayload {
		public static final Type<ShopOpenPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shop_open"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ShopOpenPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeUtf(payload.title(), 128);
					buf.writeUtf(payload.factionDisplay(), 128);
					buf.writeUtf(payload.factionColor(), 32);
					buf.writeUtf(payload.attitude(), 32);
					buf.writeVarInt(payload.reputation());
					buf.writeVarInt(payload.offers().size());
					for (ShopOfferView offer : payload.offers()) {
						buf.writeVarInt(offer.cost().size());
						for (ShopItemView item : offer.cost()) {
							buf.writeUtf(item.item(), 128);
							buf.writeVarInt(item.count());
						}
						buf.writeVarInt(offer.result().size());
						for (ShopItemView item : offer.result()) {
							buf.writeUtf(item.item(), 128);
							buf.writeVarInt(item.count());
						}
						buf.writeVarInt(offer.stock());
						buf.writeUtf(offer.locked(), 128);
						buf.writeBoolean(offer.discounted());
					}
					buf.writeUtf(payload.notice(), 256);
					buf.writeBoolean(payload.noticeSuccess());
				},
				buf -> {
					int entityId = buf.readVarInt();
					String title = buf.readUtf(128);
					String factionDisplay = buf.readUtf(128);
					String factionColor = buf.readUtf(32);
					String attitude = buf.readUtf(32);
					int reputation = buf.readVarInt();
					int offerCount = buf.readVarInt();
					java.util.List<ShopOfferView> offers = new ArrayList<>(offerCount);
					for (int i = 0; i < offerCount; i++) {
						int costCount = buf.readVarInt();
						java.util.List<ShopItemView> costs = new ArrayList<>(costCount);
						for (int j = 0; j < costCount; j++) {
							costs.add(new ShopItemView(buf.readUtf(128), buf.readVarInt()));
						}
						int resultCount = buf.readVarInt();
						java.util.List<ShopItemView> results = new ArrayList<>(resultCount);
						for (int j = 0; j < resultCount; j++) {
							results.add(new ShopItemView(buf.readUtf(128), buf.readVarInt()));
						}
						offers.add(new ShopOfferView(costs, results, buf.readVarInt(), buf.readUtf(128),
								buf.readBoolean()));
					}
					String notice = buf.readUtf(256);
					boolean noticeSuccess = buf.readBoolean();
					return new ShopOpenPayload(entityId, title, factionDisplay, factionColor, attitude,
							reputation, offers, notice, noticeSuccess);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：购买第几条、买几个。 */
	public record ShopBuyPayload(int entityId, int offerIndex, int quantity) implements CustomPacketPayload {
		public static final Type<ShopBuyPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shop_buy"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ShopBuyPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeVarInt(payload.offerIndex());
					buf.writeVarInt(payload.quantity());
				},
				buf -> new ShopBuyPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * 服务端 → 客户端：正版皮肤属性。value/signature 由 Mojang profile 提供；
	 * 客户端 SkinManager 解码，服务端不传 PNG。
	 */
	public record NpcSkinPayload(int entityId, String value, String signature, boolean slim,
			String fallback) implements CustomPacketPayload {
		public static final Type<NpcSkinPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "npc_skin"));

		public static final StreamCodec<RegistryFriendlyByteBuf, NpcSkinPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeUtf(payload.value(), 4096);
					buf.writeUtf(payload.signature(), 4096);
					buf.writeBoolean(payload.slim());
					buf.writeUtf(payload.fallback(), 256);
				},
				buf -> new NpcSkinPayload(buf.readVarInt(), buf.readUtf(4096), buf.readUtf(4096),
						buf.readBoolean(), buf.readUtf(256)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端看到的单个阵营视图。 */
	public record FactionView(String id, String display, String color, boolean primary,
			int reputation, boolean wanted, boolean joinable) {
	}

	/** 服务端 → 客户端：玩家阵营/声望快照。 */
	public record FactionSyncPayload(String primaryFaction, java.util.List<String> memberships,
			java.util.List<FactionView> factions) implements CustomPacketPayload {
		public static final Type<FactionSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "faction_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, FactionSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeUtf(payload.primaryFaction(), 64);
					buf.writeVarInt(payload.memberships().size());
					for (String membership : payload.memberships()) {
						buf.writeUtf(membership, 64);
					}
					buf.writeVarInt(payload.factions().size());
					for (FactionView view : payload.factions()) {
						buf.writeUtf(view.id(), 64);
						buf.writeUtf(view.display(), 128);
						buf.writeUtf(view.color(), 32);
						buf.writeBoolean(view.primary());
						buf.writeVarInt(view.reputation());
						buf.writeBoolean(view.wanted());
						buf.writeBoolean(view.joinable());
					}
				},
				buf -> {
					String primary = buf.readUtf(64);
					int membershipCount = buf.readVarInt();
					java.util.List<String> memberships = new ArrayList<>(membershipCount);
					for (int i = 0; i < membershipCount; i++) {
						memberships.add(buf.readUtf(64));
					}
					int factionCount = buf.readVarInt();
					java.util.List<FactionView> factions = new ArrayList<>(factionCount);
					for (int i = 0; i < factionCount; i++) {
						factions.add(new FactionView(buf.readUtf(64), buf.readUtf(128), buf.readUtf(32),
								buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()));
					}
					return new FactionSyncPayload(primary, memberships, factions);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：对话中的短提示。 */
	public record DialogueNoticePayload(String message, boolean success) implements CustomPacketPayload {
		public static final Type<DialogueNoticePayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_notice"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DialogueNoticePayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeUtf(payload.message(), 256);
					buf.writeBoolean(payload.success());
				},
				buf -> new DialogueNoticePayload(buf.readUtf(256), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 服务端 → 客户端：能力开发快照（JSON，由 DevelopmentService 生成）。 */
	public record DevelopmentSyncPayload(String json) implements CustomPacketPayload {
		public static final Type<DevelopmentSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "development_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DevelopmentSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeUtf(payload.json(), 262144),
				buf -> new DevelopmentSyncPayload(buf.readUtf(262144)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** 客户端 → 服务端：action 0 = 学习节点，1 = 重置，2 = 请求快照。 */
	public record DevelopmentActionPayload(int action, String nodeId) implements CustomPacketPayload {
		public static final Type<DevelopmentActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "development_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, DevelopmentActionPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.action());
					buf.writeUtf(payload.nodeId(), 128);
				},
				buf -> new DevelopmentActionPayload(buf.readVarInt(), buf.readUtf(128)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}


	/** S2C: power node and grid snapshot. */
	public record PowerSyncPayload(String json, boolean open) implements CustomPacketPayload {
		public static final Type<PowerSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "power_sync"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PowerSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeUtf(payload.json(), 65536);
					buf.writeBoolean(payload.open());
				},
				buf -> new PowerSyncPayload(buf.readUtf(65536), buf.readBoolean()));
		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** C2S: action 0 = refresh, 1 = extract lab DP. */
	public record PowerActionPayload(int action, long pos) implements CustomPacketPayload {
		public static final Type<PowerActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "power_action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PowerActionPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.action());
					buf.writeLong(payload.pos());
				},
				buf -> new PowerActionPayload(buf.readVarInt(), buf.readLong()));
		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}


	/** S2C: city travel snapshot; open=true opens the commuter terminal screen. */
	public record CityTravelSyncPayload(String json, boolean open) implements CustomPacketPayload {
		public static final Type<CityTravelSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_travel_sync"));
		public static final StreamCodec<RegistryFriendlyByteBuf, CityTravelSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeUtf(payload.json(), 16384);
					buf.writeBoolean(payload.open());
				},
				buf -> new CityTravelSyncPayload(buf.readUtf(16384), buf.readBoolean()));
		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** C2S: 0 = enter city, 1 = return to saved point, 2 = return to world spawn, 3 = refresh. */
	public record CityTravelActionPayload(int action) implements CustomPacketPayload {
		public static final Type<CityTravelActionPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_travel_action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, CityTravelActionPayload> CODEC = StreamCodec.of(
				(buf, payload) -> buf.writeVarInt(payload.action()),
				buf -> new CityTravelActionPayload(buf.readVarInt()));
		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
