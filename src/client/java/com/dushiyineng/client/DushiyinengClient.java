package com.dushiyineng.client;

import com.dushiyineng.client.audio.CityAmbience;
import com.dushiyineng.client.config.DshClientConfig;
import com.dushiyineng.client.hud.HudRenderer;
import com.dushiyineng.client.hud.SkillWheelScreen;
import com.dushiyineng.client.menu.AwakeningScreen;
import com.dushiyineng.client.gear.DshArmorGeoRenderer;
import com.dushiyineng.client.gear.DshWeaponSpriteRenderer;
import com.dushiyineng.client.hud.SkillIcons;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import com.dushiyineng.client.menu.DshScreen;
import com.dushiyineng.client.menu.AbilityTreeScreen;
import com.dushiyineng.client.menu.PowerMonitorScreen;
import com.dushiyineng.client.menu.CommuterTerminalScreen;
import com.dushiyineng.client.particle.DshParticlesClient;
import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.client.state.ClientCastState;
import com.dushiyineng.client.state.ClientTimeState;
import com.dushiyineng.client.state.ClientChargeState;
import com.dushiyineng.client.state.ClientCooldowns;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientDevelopment;
import com.dushiyineng.client.state.ClientPower;
import com.dushiyineng.client.state.ClientTravel;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.client.state.ClientSkillAnim;
import com.dushiyineng.client.menu.dialogue.NpcDialogueScreen;
import com.dushiyineng.client.menu.shop.NpcShopScreen;
import com.dushiyineng.client.gear.GearAccessoryRenderer;
import com.dushiyineng.client.npc.DshGeoNpcRenderer;
import com.dushiyineng.client.npc.DshHostileNpcRenderer;
import com.dushiyineng.client.npc.DshNpcRenderer;
import com.dushiyineng.client.block.CityBillboardRenderer;
import com.dushiyineng.block.DshBlockEntities;
import com.dushiyineng.client.vfx.SkillFxEngine;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshEntities;
import com.dushiyineng.npc.DshGeoNpcEntity;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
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
	 * 档案面板。P 在常见模组组合里冲突较多，改用 K。
	 * V 已经是防御键、R 是施法键、G 是轮盘，也不能复用。
	 */
	private static final KeyMapping PANEL = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.panel",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_K,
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

	/** 能力开发：J 打开技能树（K 已经是档案面板）。 */
	private static final KeyMapping DEVELOPMENT = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.dushiyineng.development",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_J,
			"key.categories.dushiyineng"));

	private boolean guardHeld;
	private boolean castHeld;

	/** 候选列表到达时如果正开着别的界面，等当前界面关掉再弹觉醒。 */
	private java.util.List<DshNetworking.AbilityOption> pendingAwakening;
	private boolean pendingDevelopmentOpen;

	@Override
	public void onInitializeClient() {
		DshClientConfig.load();
		// 粒子工厂要先于资源重载注册：贴图集是按已注册的粒子类型去收集的。
		DshParticlesClient.init();
		SkillFxEngine.init();
		GearAccessoryRenderer.init();
		// 旧的 HumanoidModel 手搓护甲渲染器已停用：与 GeckoLib 的 GeoArmorRenderer 抢同一件装备。
		DshArmorGeoRenderer.init();
		DshWeaponSpriteRenderer.init();
		ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
				new SimpleSynchronousResourceReloadListener() {
					@Override
					public ResourceLocation getFabricId() {
						return ResourceLocation.fromNamespaceAndPath("dushiyineng", "skill_icon_sizes");
					}

					@Override
					public void onResourceManagerReload(ResourceManager manager) {
						SkillIcons.clearCache();
					}
				});
		// 武器不再用 GeoItemRenderer：builtin/entity 下不走物品 display 变换，
		// 第一人称会整块糊在镜头上。改回 block model（JSON 3D），display 自动继承。
		EntityRendererRegistry.register(DshEntities.NPC, DshNpcRenderer::new);
		EntityRendererRegistry.register(DshEntities.SPECIAL_NPC, DshGeoNpcRenderer::new);
		EntityRendererRegistry.register(DshEntities.HOSTILE_NPC, DshHostileNpcRenderer::new);
		net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
				DshBlockEntities.CITY_BILLBOARD, CityBillboardRenderer::new);
		// 发电系统：GeckoLib 方块模型（风机转子 / 光伏追踪 / 电池全息环 / 中继塔光珠 / 开发机舱）。
		net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
				DshBlockEntities.POWER_NODE, com.dushiyineng.client.power.PowerGeoRenderer::new);
		// 服务端推来的两份快照。网络线程只做解析，落地放到主线程，避免和渲染抢状态。
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.LoadoutSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientLoadout.apply(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.ProfileSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientProfile.apply(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.AbilitySyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					ClientAbility.apply(payload);
					if (ClientAbility.awakened() && context.client().screen instanceof AwakeningScreen screen) {
						screen.onClose();
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.DevelopmentSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					ClientDevelopment.apply(payload.json());
					if (this.pendingDevelopmentOpen && ClientDevelopment.available()
							&& context.client().screen == null) {
						this.pendingDevelopmentOpen = false;
						context.client().setScreen(new AbilityTreeScreen());
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.PowerSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					ClientPower.apply(payload.json());
					if (payload.open() && context.client().screen == null) {
						context.client().setScreen(new PowerMonitorScreen());
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.CityTravelSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					ClientTravel.apply(payload.json());
					if (payload.open()) {
						context.client().setScreen(new CommuterTerminalScreen());
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.AwakeningOptionsPayload.TYPE, (payload, context) ->
				context.client().execute(() -> this.pendingAwakening = payload.options()));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.GuardStatePayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					if (context.client().level != null
							&& context.client().level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
						ClientSkillAnim.setGuard(player, payload.guarding());
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.ChargeStatePayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					var local = context.client().player;
					if (local != null && payload.entityId() == local.getId()) {
						ClientChargeState.apply(payload.charging(), payload.maxTicks());
						HudRenderer.pulse();
					}
					if (context.client().level != null
							&& context.client().level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
						ClientSkillAnim.setCharging(player, payload.charging(), payload.chargeAnimation());
					}
				}));

		// 动作层：每个客户端玩家构造时挂一层，起手/结束时喂不同的动画。
		// 位移冲量：玩家自己的位置由客户端算，服务端只负责发"往哪推多少"
		// 委托板：整板快照 + 操作结果提示
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.QuestSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> com.dushiyineng.client.state.ClientQuests.set(payload.quests())));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.PartySyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> com.dushiyineng.client.state.ClientParty.set(payload.info())));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.TrialSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> com.dushiyineng.client.state.ClientTrials.set(payload.trials())));

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.QuestToastPayload.TYPE, (payload, context) ->
				context.client().execute(() ->
						com.dushiyineng.client.state.ClientQuests.toast(payload.message(), payload.success())));

		// NPC 对话：服务端发节点，客户端只发选项下标。
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.DialogueOpenPayload.TYPE, (payload, context) ->
				context.client().execute(() -> NpcDialogueScreen.show(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.DialogueNoticePayload.TYPE, (payload, context) ->
				context.client().execute(() -> NpcDialogueScreen.notice(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.DialogueClosePayload.TYPE, (payload, context) ->
				context.client().execute(() -> NpcDialogueScreen.closeIf(payload.entityId())));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.FactionSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> com.dushiyineng.client.state.ClientFactions.apply(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.NpcSkinPayload.TYPE, (payload, context) ->
				context.client().execute(() -> com.dushiyineng.client.npc.ClientNpcSkins.apply(payload)));
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.ShopOpenPayload.TYPE, (payload, context) ->
				context.client().execute(() -> NpcShopScreen.show(payload)));

		// 时感开关：服务端说了算，用来启停跑动残影
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.TimeStatePayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientTimeState.set(payload.active(), payload.hasting(), payload.flowPercent())));

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.MotionPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					if (context.player() != null) {
						context.player().setDeltaMovement(payload.dx(), payload.dy(), payload.dz());
					}
				}));

		ClientSkillAnim.registerFactory();

		// HUD：能量条 + 装填槽 + 轮盘。注册收在 client/hud 包里，
		// 这样 lint 的"HUD 只能在 hud 包内"规则才守得住。
		HudRenderer.register();
		// 表现验收命令：/dshvfx（客户端专用，不需要 OP）
		com.dushiyineng.client.command.VfxLabCommand.register();
		com.dushiyineng.client.command.DevelopmentClientCommand.register();

		// 进世界把「时感」设置同步给服务端（服务端以它为准，掉线也保留）
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			DshClientConfig.sendTimeSettings();
			DshClientConfig.sendCombatFeedbackSettings();
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientCooldowns.clear();
			ClientChargeState.clear();
			ClientSkillAnim.clearTracking();
			ClientCastState.set(false);
			ClientTimeState.clear();
			com.dushiyineng.client.state.ClientQuests.clear();
			com.dushiyineng.client.state.ClientFactions.clear();
			com.dushiyineng.client.npc.ClientNpcSkins.clear();
			NpcDialogueScreen.dismiss();
			this.castHeld = false;
			this.guardHeld = false;
		});

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.SkillStartPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					var local = context.client().player;
					if (local != null && payload.entityId() == local.getId()) {
						ClientCastState.set(true);
						ClientCooldowns.start(payload.skill(), payload.cooldownTicks());
					}
					if (context.client().level != null) {
						var entity = context.client().level.getEntity(payload.entityId());
						if (entity instanceof AbstractClientPlayer player) {
							ClientSkillAnim.play(player, payload.animation());
						} else if (entity instanceof DshGeoNpcEntity geo) {
							geo.playSkillAnimation();
						} else if (entity instanceof DshHostileNpcEntity enemy) {
							enemy.playSkillAnimation();
						}
					}
				}));

		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.SkillEndPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					var local = context.client().player;
					if (local != null && payload.entityId() == local.getId()) {
						ClientCastState.set(false);
					}
					if (context.client().level != null) {
						var entity = context.client().level.getEntity(payload.entityId());
						if (entity instanceof AbstractClientPlayer player) {
							ClientSkillAnim.stop(player);
						} else if (entity instanceof DshGeoNpcEntity geo) {
							geo.stopSkillAnimation();
						} else if (entity instanceof DshHostileNpcEntity enemy) {
							enemy.stopSkillAnimation();
						}
					}
				}));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			CityAmbience.tick(client);
			// 候选到达时可能正开着别的界面，等回到世界里再弹。
			if (this.pendingAwakening != null && client.screen == null && client.player != null) {
				var options = this.pendingAwakening;
				this.pendingAwakening = null;
				if (!options.isEmpty() && !ClientAbility.awakened()) {
					client.setScreen(new AwakeningScreen(options));
				}
			}

			// 一 tick 内完成的极短点按也要能出招；先记下点击，再看是否处于按住状态。
			boolean quickTap = false;
			while (CAST.consumeClick()) {
				quickTap = true;
			}
			boolean castDown = client.player != null && CAST.isDown();
			if (quickTap && !castDown && !castHeld && client.screen == null) {
				ClientPlayNetworking.send(new DshNetworking.ChargeStartPayload());
				ClientPlayNetworking.send(new DshNetworking.ChargeReleasePayload());
				HudRenderer.pulse();
			}

			// 按住施法键蓄力，松手出招。轻点 = 不蓄力，长按 = 提高档位。
			if (castDown && !castHeld && client.screen == null) {
				castHeld = true;
				ClientPlayNetworking.send(new DshNetworking.ChargeStartPayload());
				HudRenderer.pulse();
			}
			if (!castDown && castHeld) {
				castHeld = false;
				if (client.screen == null) {
					ClientPlayNetworking.send(new DshNetworking.ChargeReleasePayload());
				} else {
					ClientPlayNetworking.send(new DshNetworking.ChargeCancelPayload());
				}
				HudRenderer.pulse();
			}
			if (castHeld && client.screen != null) {
				// 蓄力中开界面：取消，不把这一下放出去
				castHeld = false;
				ClientPlayNetworking.send(new DshNetworking.ChargeCancelPayload());
			}

			// 轮盘：按住开一个真 Screen（这样鼠标被抓走、视角才不会继续转），松开确认。
			while (WHEEL.consumeClick()) {
				if (client.screen == null && client.player != null) {
					// 先在 screen 还是 null 时读按键状态：打开 Screen 后 KeyMapping 会释放，
					// 再读 isDown 就永远是 false，轮盘会被误判成“已松手”。
					boolean wheelTap = !WHEEL.isDown();
					client.setScreen(new SkillWheelScreen(WHEEL, wheelTap));
					HudRenderer.pulse();
				}
			}

			while (PANEL.consumeClick()) {
				// 战斗中锁面板：出招或举盾时不响应 K，否则可以靠开面板躲动作
				if (DshClientConfig.lockPanelInCombat()
						&& (ClientCastState.isCasting() || ClientProfile.guarding())) {
					continue;
				}
				if (client.player != null) {
					client.setScreen(new DshScreen());
				}
			}

			while (DEVELOPMENT.consumeClick()) {
				if (client.player != null && client.screen == null) {
					if (ClientDevelopment.available()) {
						client.setScreen(new AbilityTreeScreen());
					} else {
						this.pendingDevelopmentOpen = true;
						ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(2, ""));
					}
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
