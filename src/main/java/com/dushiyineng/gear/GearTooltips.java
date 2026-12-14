package com.dushiyineng.gear;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** 装备提示的统一格式。数值只显示真正存在的项，避免每件装备都拖一长串 +0%。 */
public final class GearTooltips {
	private GearTooltips() {
	}

	public static void append(GearProfile profile, List<Component> tooltip) {
		ChatFormatting rarityColor = switch (profile.rarity()) {
			case E -> ChatFormatting.GRAY;
			case D -> ChatFormatting.GREEN;
			case C -> ChatFormatting.AQUA;
			case B -> ChatFormatting.LIGHT_PURPLE;
			case A -> ChatFormatting.GOLD;
			case S -> ChatFormatting.RED;
		};
		tooltip.add(Component.literal(profile.rarity().getSerializedName().toUpperCase() + " 级")
				.withStyle(rarityColor));
		if (profile.kind() == GearKind.ARMOR && profile.hasSet()) {
			GearSets.SetInfo set = GearSets.get(profile.set());
			if (set != null) {
				tooltip.add(Component.literal("套装 · " + set.display()).withStyle(ChatFormatting.DARK_AQUA));
				tooltip.add(Component.literal("  2 件：" + set.twoPiece()).withStyle(ChatFormatting.GRAY));
				tooltip.add(Component.literal("  4 件：" + set.fourPiece()).withStyle(ChatFormatting.GRAY));
			}
		}
		if (profile.skillPower() != 0.0F) {
			tooltip.add(stat("技能伤害", profile.skillPower(), false));
		}
		if (profile.costReduction() != 0.0F) {
			tooltip.add(stat("技能能耗", -profile.costReduction(), true));
		}
		if (profile.cooldownReduction() != 0.0F) {
			tooltip.add(stat("技能冷却", -profile.cooldownReduction(), true));
		}
		if (profile.energyMax() != 0.0F) {
			tooltip.add(stat("能量上限", profile.energyMax(), false));
		}
		if (profile.energyRegen() != 0.0F) {
			tooltip.add(stat("能量回复", profile.energyRegen(), false));
		}
		if (profile.guardCostReduction() != 0.0F) {
			tooltip.add(stat("格挡体力消耗", -profile.guardCostReduction(), true));
		}
		if (profile.guardWindow() != 0) {
			tooltip.add(Component.literal("完美防御窗口 +" + profile.guardWindow() + " tick")
					.withStyle(ChatFormatting.GOLD));
		}
		if (profile.dodge() != 0.0F) {
			tooltip.add(Component.literal("闪避距离 +" + trim(profile.dodge()) + " 格")
					.withStyle(ChatFormatting.GOLD));
		}
		if (profile.damageReduction() != 0.0F) {
			tooltip.add(stat("受到伤害", -profile.damageReduction(), true));
		}
		if (profile.movement() != 0.0F) {
			tooltip.add(stat("移动速度", profile.movement(), false));
		}
		if (profile.reputation() != 0.0F) {
			tooltip.add(stat("声望获取", profile.reputation(), false));
		}
		if (profile.hasPassive()) {
			tooltip.add(Component.translatable(profile.passiveKey()).withStyle(ChatFormatting.YELLOW));
		}
	}

	private static Component stat(String label, float value, boolean reduction) {
		return Component.literal(label + " " + (value > 0 ? "+" : "") + Math.round(value * 100) + "%")
				.withStyle(reduction ? ChatFormatting.GREEN : ChatFormatting.AQUA);
	}

	private static String trim(float value) {
		return value == Math.round(value) ? String.valueOf((int) value) : String.valueOf(value);
	}
}
