package com.dushiyineng.client.command;

import com.dushiyineng.client.vfx.SkillFxEngine;
import com.dushiyineng.client.vfx.VfxLab;
import com.dushiyineng.combat.SkillFx;
import com.dushiyineng.combat.WeaponStyle;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端表现验收命令。只在客户端注册，不需要 OP、不改服务端状态。
 *
 * <pre>
 * /dshvfx slow 6                        特效慢放 6 倍（逐帧看）
 * /dshvfx slow 1                        恢复正常速度
 * /dshvfx weapon blade|blunt|polearm    覆盖出图用的武器分类
 * /dshvfx weapon auto                   按实际手持
 * /dshvfx play basic_strike             在面前放一遍"出手 → 命中"
 * /dshvfx play heavy_strike brute       第二参数是音色家族（speed/brute/...）
 * /dshvfx clear                         清空场上特效
 * </pre>
 */
public final class VfxLabCommand {
	private VfxLabCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("dshvfx")
						.then(ClientCommandManager.literal("slow")
								.then(ClientCommandManager.argument("factor", IntegerArgumentType.integer(1, 20))
										.executes(context -> {
											int factor = IntegerArgumentType.getInteger(context, "factor");
											SkillFxEngine.setSlowMotion(factor);
										context.getSource().sendFeedback(Component.literal(
													factor <= 1 ? "[dshvfx] 恢复正常速度（世界时间照常）"
															: "[dshvfx] 特效慢放 " + factor + " 倍（只慢特效）"));
											return 1;
										})))
						.then(ClientCommandManager.literal("weapon")
								.then(ClientCommandManager.literal("auto").executes(context -> {
									VfxLab.clearWeapon();
									context.getSource().sendFeedback(Component.literal("[dshvfx] 武器分类：按实际手持"));
									return 1;
								}))
								.then(ClientCommandManager.literal("blade").executes(context -> {
									VfxLab.setWeapon(WeaponStyle.BLADE.ordinal());
									context.getSource().sendFeedback(Component.literal("[dshvfx] 武器分类：刃"));
									return 1;
								}))
								.then(ClientCommandManager.literal("blunt").executes(context -> {
									VfxLab.setWeapon(WeaponStyle.BLUNT.ordinal());
									context.getSource().sendFeedback(Component.literal("[dshvfx] 武器分类：钝器"));
									return 1;
								}))
								.then(ClientCommandManager.literal("polearm").executes(context -> {
									VfxLab.setWeapon(WeaponStyle.POLEARM.ordinal());
									context.getSource().sendFeedback(Component.literal("[dshvfx] 武器分类：长柄"));
									return 1;
								}))
								.then(ClientCommandManager.literal("fist").executes(context -> {
									VfxLab.setWeapon(WeaponStyle.UNARMED.ordinal());
									context.getSource().sendFeedback(Component.literal("[dshvfx] 武器分类：空手"));
									return 1;
								})))
						.then(ClientCommandManager.literal("play")
								.then(ClientCommandManager.argument("skill", StringArgumentType.word())
										.executes(context -> play(context.getSource(),
												StringArgumentType.getString(context, "skill"), "speed"))
										.then(ClientCommandManager.argument("style", StringArgumentType.word())
												.executes(context -> play(context.getSource(),
														StringArgumentType.getString(context, "skill"),
														StringArgumentType.getString(context, "style"))))))
						.then(ClientCommandManager.literal("clear").executes(context -> {
							SkillFxEngine.clear();
							context.getSource().sendFeedback(Component.literal("[dshvfx] 已清空"));
							return 1;
						}))));
	}

	private static int play(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source,
			String skillRaw, String styleRaw) {
		ResourceLocation id = skillRaw.contains(":")
				? ResourceLocation.tryParse(skillRaw)
				: ResourceLocation.fromNamespaceAndPath("dushiyineng", skillRaw);
		if (id == null) {
			source.sendFeedback(Component.literal("[dshvfx] 技能 id 不合法：" + skillRaw));
			return 0;
		}
		SkillFx style = SkillFx.NONE;
		for (SkillFx candidate : SkillFx.values()) {
			if (candidate.getSerializedName().equalsIgnoreCase(styleRaw)) {
				style = candidate;
				break;
			}
		}
		VfxLab.preview(source.getPlayer(), id, style.ordinal(), 2);
		source.sendFeedback(Component.literal("[dshvfx] 播放 " + id + " · " + style.getSerializedName()
				+ " · " + VfxLab.weaponOverrideName()));
		return 1;
	}
}
