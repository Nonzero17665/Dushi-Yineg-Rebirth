package com.dushiyineng;

import com.dushiyineng.block.DshBlockEntities;
import com.dushiyineng.item.DshItems;
import com.dushiyineng.block.DshBlocks;
import com.dushiyineng.city.CityLayoutTable;
import com.dushiyineng.city.CityService;
import com.dushiyineng.city.DshWorldgen;
import com.dushiyineng.combat.ChargeController;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.Craters;
import com.dushiyineng.combat.TimeDomain;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.command.DshCommands;
import com.dushiyineng.core.AbilityTable;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DevelopmentService;
import com.dushiyineng.power.PowerGridService;
import com.dushiyineng.city.CityTravelService;
import com.dushiyineng.core.DshParticles;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.GearService;
import com.dushiyineng.core.LoadoutService;
import com.dushiyineng.core.ProfileService;
import com.dushiyineng.core.ProfileStat;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshEntities;
import com.dushiyineng.npc.NpcTable;
import com.dushiyineng.npc.dialogue.DialogueService;
import com.dushiyineng.npc.dialogue.DialogueTable;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.npc.merchant.MerchantService;
import com.dushiyineng.npc.merchant.TradeTable;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.enemy.EnemyTable;
import com.dushiyineng.npc.skin.SkinResolver;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模组主入口。
 *
 * <p>只负责装配，不承载规则：世界规则住在 {@code core} 包的注册表与状态机里。
 */
public final class Dushiyineng implements ModInitializer {
	public static final String MOD_ID = "dushiyineng";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final java.util.Set<java.util.UUID> HIT_STOP_DISABLED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** 由玩家客户端配置包同步的 hitstop 偏好；未收到时默认启用。 */
	public static boolean hitStopEnabled(net.minecraft.server.level.ServerPlayer player) {
		return !HIT_STOP_DISABLED.contains(player.getUUID());
	}

	public static void setHitStopEnabled(net.minecraft.server.level.ServerPlayer player, boolean enabled) {
		if (enabled) {
			HIT_STOP_DISABLED.remove(player.getUUID());
		} else {
			HIT_STOP_DISABLED.add(player.getUUID());
		}
	}

	@Override
	public void onInitialize() {
		DshAttachments.init();
		DshBlocks.init();
		DshBlockEntities.init();
		DshItems.init();
		DshGear.init();
		GearService.init();
		DshWorldgen.init();
		DshNetworking.init();
		DshEntities.init();
		SkillTable.register();
		AbilityTable.register();
		com.dushiyineng.quest.QuestTable.register();
		com.dushiyineng.trial.TrialTable.register();
		NpcTable.register();
		DialogueTable.register();
		FactionTable.register();
		FactionService.init();
		CityLayoutTable.register();
		com.dushiyineng.city.CityZoneTable.register();
		com.dushiyineng.realm.RealmTable.register();
		com.dushiyineng.buffer.BufferTable.register();
		TradeTable.register();
		EnemyTable.register();
		EnemyService.init();
		SkinResolver.init();
		DshParticles.init();
		DshSounds.init();
		Craters.init();
		com.dushiyineng.combat.HitStop.init();
		com.dushiyineng.core.WantedService.init();
		com.dushiyineng.realm.RealmService.init();
		com.dushiyineng.buffer.BufferService.init();
		TimeDomain.init();
		com.dushiyineng.combat.SpeedsterDodge.init();
		com.dushiyineng.combat.GradeDefense.init();
		com.dushiyineng.combat.VectorFieldService.init();
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
				server -> com.dushiyineng.combat.PlasmaStrike.clear());
		com.dushiyineng.quest.QuestService.init();
		DialogueService.init();
		CityService.init();
		DshCommands.register();

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.SkillCastPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			// 网络线程不碰世界状态，切回主线程再起手。
			server.execute(() -> SkillCaster.cast(player.serverLevel(), player, payload.skill()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.GuardPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				if (payload.active()) {
					GuardController.start(player.serverLevel(), player);
				} else {
					GuardController.stop(player);
				}
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.EquipPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				LoadoutService.equip(player, payload.slot(), payload.skill().orElse(null));
				LoadoutService.sync(player);
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.SelectSlotPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				LoadoutService.select(player, payload.slot());
				LoadoutService.sync(player);
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.DevelopmentActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				if (payload.action() == 0) {
					DevelopmentService.learn(player, payload.nodeId());
					LoadoutService.sync(player);
					DevelopmentService.sync(player);
				} else if (payload.action() == 1) {
					DevelopmentService.respec(player);
					LoadoutService.sync(player);
					DevelopmentService.sync(player);
				} else if (payload.action() == 2) {
					DevelopmentService.sync(player);
				}
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.PowerActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> PowerGridService.handleAction(player, payload.action(), payload.pos()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.CityTravelActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> CityTravelService.handleAction(player, payload.action()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.CastActivePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> SkillCaster.castActive(player.serverLevel(), player));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.TimeSettingsPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			// 只改自己的那份设置：同样有极速者的别的玩家不受影响
			server.execute(() -> TimeDomain.setSettings(player, payload.flowPercent(), payload.selfSlowed(), payload.hastePercent()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.CombatFeedbackSettingsPayload.TYPE,
				(payload, context) -> {
					ServerPlayer player = context.player();
					MinecraftServer server = player.getServer();
					if (server != null) {
						server.execute(() -> setHitStopEnabled(player, payload.hitStopEnabled()));
					}
				});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.QuestActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				net.minecraft.resources.ResourceLocation id =
						net.minecraft.resources.ResourceLocation.tryParse(payload.questId());
				com.dushiyineng.quest.QuestService.Result result;
				if (id == null) {
					result = com.dushiyineng.quest.QuestService.Result.UNKNOWN;
				} else {
					result = switch (payload.action()) {
						case 0 -> com.dushiyineng.quest.QuestService.accept(player, id);
						case 1 -> com.dushiyineng.quest.QuestService.abandon(player, id);
						case 2 -> com.dushiyineng.quest.QuestService.claim(player, id);
						default -> com.dushiyineng.quest.QuestService.Result.UNKNOWN;
					};
				}
				DshNetworking.sendQuestToast(player, result.message(),
						result == com.dushiyineng.quest.QuestService.Result.OK);
				com.dushiyineng.quest.QuestService.sync(player);
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.ShopBuyPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> MerchantService.buy(player, payload.entityId(),
					payload.offerIndex(), payload.quantity()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.DialogueChoosePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> DialogueService.choose(player, payload.entityId(), payload.optionIndex()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.DialogueCloseRequestPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> DialogueService.requestClose(player, payload.entityId()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.PartyActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				switch (payload.action()) {
					case 0 -> com.dushiyineng.party.PartyService.inviteNearest(player);
					case 1 -> com.dushiyineng.party.PartyService.accept(player);
					case 2 -> com.dushiyineng.party.PartyService.decline(player);
					case 3 -> com.dushiyineng.party.PartyService.leave(player);
					case 4 -> com.dushiyineng.party.PartyService.disband(player);
					default -> {
					}
				}
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.ChargeStartPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> ChargeController.start(player.serverLevel(), player));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.TrialActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> {
				net.minecraft.resources.ResourceLocation id =
						net.minecraft.resources.ResourceLocation.tryParse(payload.trialId());
				if (id == null) {
					return;
				}
				if (payload.action() == 0) {
					com.dushiyineng.trial.TrialService.start(player, id);
				} else {
					com.dushiyineng.trial.TrialService.stop(player);
				}
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.ChargeReleasePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> ChargeController.release(player.serverLevel(), player));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.ChargeCancelPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> ChargeController.cancel(player.serverLevel(), player));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.StatAllocatePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> ProfileService.allocate(player, ProfileStat.byOrdinal(payload.stat()), payload.points()));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.AwakenPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> AwakeningService.awaken(player, payload.ability(), false));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.RequestAwakeningPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> AwakeningService.sendOptions(player));
		});

		ServerPlayNetworking.registerGlobalReceiver(DshNetworking.AwakenRandomPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.getServer();
			if (server == null) {
				return;
			}
			server.execute(() -> AwakeningService.awaken(player, null, true));
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				server.execute(() -> {
					SkillCaster.clearStaleState(handler.getPlayer());
					com.dushiyineng.core.VectorLegacyMigration.migrate(handler.getPlayer());
					LoadoutService.sync(handler.getPlayer());
					AwakeningService.onJoin(handler.getPlayer());
					DevelopmentService.onJoin(handler.getPlayer());
					CityTravelService.onJoin(handler.getPlayer());
					ProfileService.onJoin(handler.getPlayer());
					com.dushiyineng.quest.QuestService.sync(handler.getPlayer());
					FactionService.sync(handler.getPlayer());
					com.dushiyineng.trial.TrialService.onJoin(handler.getPlayer());
					com.dushiyineng.party.PartyService.onJoin(handler.getPlayer());
				}));

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			HIT_STOP_DISABLED.remove(handler.getPlayer().getUUID());
			ChargeController.forget(handler.getPlayer());
			com.dushiyineng.combat.SpeedsterDodge.forget(handler.getPlayer());
			com.dushiyineng.combat.GravityField.forget(handler.getPlayer());
			com.dushiyineng.combat.ShadowField.forget(handler.getPlayer());
			com.dushiyineng.combat.SpatialField.forget(handler.getPlayer());
			com.dushiyineng.combat.VectorFieldService.forget(handler.getPlayer());
			com.dushiyineng.trial.TrialService.onDisconnect(handler.getPlayer());
			com.dushiyineng.party.PartyService.onDisconnect(handler.getPlayer());
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			SkillCaster.clearStaleState(newPlayer);
			CityTravelService.ensureTerminal(newPlayer);
			StageStats.apply(newPlayer, true);
			// 重生瞬间 attachments（评定/体魄）可能还没完全复制到位；
			// 下一 tick 再落一次，保证最大生命/能量不会掉回基础值。
			if (newPlayer.getServer() != null) {
				newPlayer.getServer().execute(() -> {
					if (!newPlayer.isRemoved() && newPlayer.isAlive()) {
						StageStats.apply(newPlayer, true);
					}
				});
			}
				DshNetworking.sendProfile(newPlayer);
				com.dushiyineng.quest.QuestService.sync(newPlayer);
				FactionService.sync(newPlayer);
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			PowerGridService.tickAll(server);
			for (ServerLevel level : server.getAllLevels()) {
				SkillCaster.tickLevel(level);
				TimeDomain.tickLevel(level);
				com.dushiyineng.combat.GravityField.tickLevel(level);
				com.dushiyineng.combat.ResonanceMark.tickLevel(level);
				com.dushiyineng.combat.ShadowField.tickLevel(level);
				com.dushiyineng.combat.SpatialField.tickLevel(level);
				com.dushiyineng.combat.VectorFieldService.tickLevel(level);
				com.dushiyineng.combat.PlasmaStrike.tickLevel(level);
			com.dushiyineng.quest.QuestService.tickLevel(level);
			com.dushiyineng.trial.TrialService.tick(level);
			com.dushiyineng.party.PartyService.tick(level);
			DialogueService.tickLevel(level);
				EnergyPool.tickLevel(level);
			}
			// 每 5 tick 推一份身体数据。能量连续变化，不做增量，省下的复杂度不值得。
			if (server.getTickCount() % 5 == 0) {
				for (ServerLevel level : server.getAllLevels()) {
					for (ServerPlayer player : level.players()) {
						DshNetworking.sendProfile(player);
					}
				}
			}
			// 每 20 tick 自检阶段属性：重生/维度切换/其他模组改属性后自动修复
			if (server.getTickCount() % 20 == 0) {
				for (ServerLevel level : server.getAllLevels()) {
					for (ServerPlayer player : level.players()) {
						StageStats.ensureApplied(player);
					}
				}
			}
		});

		LOGGER.info("[{}] 世界规则装载", MOD_ID);
	}
}
