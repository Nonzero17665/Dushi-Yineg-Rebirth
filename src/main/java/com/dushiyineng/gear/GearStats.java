package com.dushiyineng.gear;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 物品 → 装备数值。物品构造时注册，扫描时 O(1)。 */
public final class GearStats {
	private static final Map<Item, GearProfile> PROFILES = new HashMap<>();

	private GearStats() {
	}

	public static void register(Item item, GearProfile profile) {
		PROFILES.put(item, profile);
	}

	@Nullable
	public static GearProfile of(ItemStack stack) {
		return stack.isEmpty() ? null : PROFILES.get(stack.getItem());
	}

	@Nullable
	public static GearProfile of(Item item) {
		return PROFILES.get(item);
	}

	public static boolean isGear(ItemStack stack) {
		return of(stack) != null;
	}
}
