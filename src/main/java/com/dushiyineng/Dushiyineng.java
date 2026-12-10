package com.dushiyineng;

import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.command.DshCommands;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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

	@Override
	public void onInitialize() {
		DshAttachments.init();
		DshNetworking.init();
		SkillTable.register();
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

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerLevel level : server.getAllLevels()) {
				SkillCaster.tickLevel(level);
				EnergyPool.tickLevel(level);
			}
		});

		LOGGER.info("[{}] 世界规则装载", MOD_ID);
	}
}
