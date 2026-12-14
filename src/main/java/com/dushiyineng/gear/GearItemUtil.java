package com.dushiyineng.gear;

import com.dushiyineng.core.AbilityRarity;
import net.minecraft.world.item.Rarity;

/** 物品名颜色与原版稀有度映射。自定义等级仍由 tooltip 和数值说明。 */
public final class GearItemUtil {
	private GearItemUtil() {
	}

	public static Rarity vanillaRarity(AbilityRarity rarity) {
		return switch (rarity) {
			case E, D -> Rarity.COMMON;
			case C -> Rarity.UNCOMMON;
			case B -> Rarity.RARE;
			case A, S -> Rarity.EPIC;
		};
	}
}
