package com.dushiyineng.net;

import com.dushiyineng.Dushiyineng;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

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

	/** 开始一段技能动作。 */
	public record SkillStartPayload(int entityId, ResourceLocation skill, int totalTicks) implements CustomPacketPayload {
		public static final Type<SkillStartPayload> TYPE =
				new Type<>(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_start"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SkillStartPayload> CODEC = StreamCodec.of(
				(buf, payload) -> {
					buf.writeVarInt(payload.entityId());
					buf.writeResourceLocation(payload.skill());
					buf.writeVarInt(payload.totalTicks());
				},
				buf -> new SkillStartPayload(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt()));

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
