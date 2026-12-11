package com.dushiyineng.client;

import com.dushiyineng.client.config.DshClientConfig;
import com.dushiyineng.client.hud.HudRenderer;
import com.dushiyineng.client.hud.SkillWheelScreen;
import com.dushiyineng.client.menu.DshScreen;
import com.dushiyineng.client.state.ClientCastState;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.client.state.ClientSkillAnim;
import com.dushiyineng.net.DshNetworking;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端入口。
 *
 * <p>客户端只发"我想放这个技能"，不发命中、不发伤害。能不能放、打没打中，全由服务端说了算。
 * 也不注册任何信息面板 —— 技能的代价与冷却只能从动作、音色、受击表现里读出来。
 */
public final class DushiyinengClient implements ClientModInitializer {
	/**
	 * S1 的临时绑定：一个键对应一个技能。S2 换成技能槽位后这里只剩发送逻辑，
	 * 按钮本身保留。
	 */
	private static final KeyMapping CAST = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.cast",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_R,
			"key.categories.dushiyineng"));

	/**
	 * 防御键。按住生效。
	 *
	 * <p>没有做成"空手右键"：空手右键在服务端不产生持续的使用状态，服务器无从判断何时松手，
	 * 完美防御的 20 tick 窗口就无从计算；而且会跟放方块、其他模组的右键交互打架。
	 */
	private static final KeyMapping GUARD = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.guard",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_V,
			"key.categories.dushiyineng"));

	/**
	 * 档案面板。用 P 而不是参考项目的 V —— V 已经是防御键，
	 * 两个功能抢同一个键只会让玩家分不清按下后会发生什么。
	 */
	private static final KeyMapping PANEL = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.panel",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_P,
			"key.categories.dushiyineng"));

	/**
	 * 技能轮盘。按住开、松手确认 —— 照铁魔法（Iron's Spells）的交互。
	 * 用 G 而不是 R：R 是施法键，一个键不能既开轮盘又施法。
	 */
	private static final KeyMapping WHEEL = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.wheel",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_G,
			"key.categories.dushiyineng"));

	private boolean guardHeld;

	@Override
	public void onInitializeClient() {
		DshClientConfig.load();
		// 服务端推来的两份快照。网络线程只做解析，落地放到主线程，避免和渲染抢状态。
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.LoadoutSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientLoadout.apply(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.ProfileSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientProfile.apply(payload)));

		// 动作层：每个客户端玩家构造时挂一层，起手/结束时喂不同的动画。
		ClientSkillAnim.registerFactory();

		// HUD：能量条 + 装填槽 + 轮盘。注册收在 client/hud 包里，
		// 这样 lint 的"HUD 只能在 hud 包内"规则才守得住。
		HudRenderer.register();

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.SkillStartPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					var local = context.client().player;
					if (local != null && payload.entityId() == local.getId()) {
						ClientCastState.set(true);
					}
					if (context.client().level != null
							&& context.client().level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
						ClientSkillAnim.play(player, payload.animation());
					}
				}));

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.SkillEndPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					var local = context.client().player;
					if (local != null && payload.entityId() == local.getId()) {
						ClientCastState.set(false);
					}
					if (context.client().level != null
							&& context.client().level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
						ClientSkillAnim.stop(player);
					}
				}));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (CAST.consumeClick()) {
				if (client.player != null) {
					// 只发"放当前槽"，不发技能 id —— 装的是什么由服务端说了算。
					ClientPlayNetworking.send(new DshNetworking.CastActivePayload());
					HudRenderer.pulse();
				}
			}

			// 轮盘：按住开一个真 Screen（这样鼠标被抓走、视角才不会继续转），松开确认。
			while (WHEEL.consumeClick()) {
				if (client.screen == null && client.player != null) {
					client.setScreen(new SkillWheelScreen(WHEEL));
					HudRenderer.pulse();
				}
			}

			while (PANEL.consumeClick()) {
				// 战斗中锁面板：正在出招时不响应 P，否则可以靠开面板打断动作
				if (DshClientConfig.lockPanelInCombat() && ClientCastState.isCasting()) {
					continue;
				}
				if (client.player != null) {
					client.setScreen(new DshScreen());
				}
			}

			boolean held = client.player != null && GUARD.isDown();
			if (held != guardHeld) {
				guardHeld = held;
				ClientPlayNetworking.send(new DshNetworking.GuardPayload(held));
			}
		});
	}
}
