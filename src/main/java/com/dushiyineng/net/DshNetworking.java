package com.dushiyineng.net;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileState;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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
		PayloadTypeRegistry.playS2C().register(LoadoutSyncPayload.TYPE, LoadoutSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ProfileSyncPayload.TYPE, ProfileSyncPayload.CODEC);
	}

	/** 把整份装载状态推给客户端。面板与轮盘只读这一份。 */
	public static void sendLoadout(ServerPlayer player, LoadoutState state) {
		ServerPlayNetworking.send(player,
				new LoadoutSyncPayload(new ArrayList<>(state.known()), state.slotList(), state.active()));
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
		ServerPlayNetworking.send(player, new ProfileSyncPayload(
				energy.current(), energy.max(),
				profile.physique(), profile.reaction(), profile.load(),
				GuardController.isGuarding(player)));
	}

	/** 服务端 → 客户端的身体数据。 */
	public record ProfileSyncPayload(float energy, float max, int physique, int reaction, int load,
			boolean guarding) implements CustomPacketPayload {
		public static final Type<ProfileSyncPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "profile_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ProfileSyncPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeFloat(payload.energy());
					buf.writeFloat(payload.max());
					buf.writeVarInt(payload.physique());
					buf.writeVarInt(payload.reaction());
					buf.writeVarInt(payload.load());
					buf.writeBoolean(payload.guarding());
				},
				buf -> new ProfileSyncPayload(buf.readFloat(), buf.readFloat(),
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
	 * 服务端 → 客户端的装载状态。
	 *
	 * <p>只含<b>已拥有</b>的技能 —— 未拥有的技能客户端根本不知道存在，
	 * 技能表不进客户端这条线守住，"情报要自己摸"才不会变成图鉴。
	 */
	public record LoadoutSyncPayload(List<ResourceLocation> known, List<ResourceLocation> slots, int active)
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
					return new LoadoutSyncPayload(known, slots, buf.readVarInt());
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
	 */
	public record SkillStartPayload(int entityId, ResourceLocation skill, int totalTicks,
			@Nullable ResourceLocation animation) implements CustomPacketPayload {
		public static final Type<SkillStartPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_start"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillStartPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeResourceLocation(payload.skill());
					buf.writeVarInt(payload.totalTicks());
					boolean hasAnimation = payload.animation() != null;
					buf.writeBoolean(hasAnimation);
					if (hasAnimation) {
						buf.writeResourceLocation(payload.animation());
					}
				},
				buf -> new SkillStartPayload(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(),
						buf.readBoolean() ? buf.readResourceLocation() : null));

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
}
