package com.dushiyineng.client.command;

import com.dushiyineng.client.menu.AbilityTreeScreen;
import com.dushiyineng.client.menu.CityMapScreen;
import com.dushiyineng.client.menu.DshScreen;
import com.dushiyineng.client.state.ClientDevelopment;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** 客户端验收命令：/dshdev open 直接打开能力开发界面（J 键的等价入口）。 */
public final class DevelopmentClientCommand {
	private DevelopmentClientCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
			dispatcher.register(ClientCommandManager.literal("dshdev")
					.then(ClientCommandManager.literal("open").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						if (client.player == null) {
							return 0;
						}
						if (ClientDevelopment.available()) {
							client.execute(() -> client.setScreen(new AbilityTreeScreen()));
						} else {
							ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(2, ""));
							context.getSource().sendFeedback(Component.literal("[dshdev] 已请求开发快照，请再输入一次"));
						}
						return 1;
					}))
					.then(ClientCommandManager.literal("panel").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						if (client.player != null) {
							client.execute(() -> client.setScreen(new DshScreen(0)));
							return 1;
						}
						return 0;
					}))
					.then(ClientCommandManager.literal("skills").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						if (client.player != null) {
							client.execute(() -> client.setScreen(new DshScreen(2)));
							return 1;
						}
						return 0;
					}))
					.then(ClientCommandManager.literal("power").executes(context -> {
						ClientPlayNetworking.send(new DshNetworking.PowerActionPayload(3, 0L));
						return 1;
					}))
					.then(ClientCommandManager.literal("powerdev").executes(context -> {
						ClientPlayNetworking.send(new DshNetworking.PowerActionPayload(4, 0L));
						return 1;
					}))
					.then(ClientCommandManager.literal("travel").executes(context -> {
						ClientPlayNetworking.send(new DshNetworking.CityTravelActionPayload(4));
						return 1;
					}))
					.then(ClientCommandManager.literal("map").executes(context -> {
						Minecraft client = Minecraft.getInstance();
						if (client.player != null) {
							client.execute(() -> client.setScreen(new CityMapScreen()));
							return 1;
						}
						return 0;
					})));
		});
	}
}
