package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 矢量操作 v4 重做的存档迁移。
 *
 * <p>v3 的 7 个矢量技能（{@code vector_impact} 等）在 v4 被替换成一批更贴近
 * AcademyCraft 原作的新技能（{@code vector_blast} 等）。旧存档里已经点亮的主动节点、
 * 已学会的技能、装填槽与掌握度如果不搬家，玩家上线时会被 {@code pruneUnknown} 当成
 * 悬空 id 清掉 —— 等于重做一次就把老玩家的进度抹了。
 *
 * <p>映射按「同档位一一对应」：E→E、D→D … S→S。旧技能 id 与节点 id 都是纯文本，
 * 直接改名即可；新树每个档位的节点成本与旧树一致，所以已花 DP 不会被扭曲。
 * 迁移是幂等的：对已经是新 id 的存档什么都不做。
 */
public final class VectorLegacyMigration {
	/** 旧技能路径 → 新技能路径（同档位一一对应）。 */
	private static final String[][] LEGACY = {
			{"vector_impact", "vector_blast"},          // E  → E  矢量冲击
			{"vector_repel", "vector_accel"},           // D  → D  矢量加速
			{"vector_charge", "dir_strike"},            // C  → C  导向踏击
			{"vector_field", "vector_deviation"},       // B  → B  矢量偏移
			{"vector_deflect", "vector_reflection"},    // A  → A  矢量反射
			{"vector_overdrive", "black_wing"},         // S  → S  黑翼
			{"vector_collapse", "plasma_generation"},   // S  → S  等离子体
	};

	private VectorLegacyMigration() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}

	/** 玩家上线、{@code LoadoutService.sync} 清理悬空 id 之前调用。 */
	public static void migrate(ServerPlayer player) {
		LoadoutState loadout = player.getAttached(DshAttachments.LOADOUT);
		DevelopmentState development = player.getAttached(DshAttachments.DEVELOPMENT);
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		boolean changed = false;
		for (String[] pair : LEGACY) {
			String oldPath = pair[0];
			String newPath = pair[1];
			ResourceLocation oldSkill = id(oldPath);
			ResourceLocation newSkill = id(newPath);
			if (loadout != null) {
				boolean knew = loadout.knows(oldSkill);
				boolean slotHad = false;
				for (int i = 0; i < LoadoutState.SLOTS; i++) {
					if (oldSkill.equals(loadout.slot(i))) {
						loadout.put(i, newSkill);
						slotHad = true;
					}
				}
				if (knew || slotHad) {
					loadout.learn(newSkill);
					loadout.forget(oldSkill);
					changed = true;
				}
			}
			if (development != null) {
				String oldNode = "active:" + oldPath;
				String newNode = "active:" + newPath;
				if (development.knows(oldNode)) {
					development.learn(newNode);
					development.forget(oldNode);
					changed = true;
				}
			}
			if (ability != null) {
				ability.renameMastery(oldSkill, newSkill);
			}
		}
		if (changed) {
			Dushiyineng.LOGGER.info("[vector] {} 的矢量操作旧技能已迁移到 v4（{}）",
					player.getGameProfile().getName(), LEGACY.length);
		}
	}
}
