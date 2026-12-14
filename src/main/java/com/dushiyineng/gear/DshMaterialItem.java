package com.dushiyineng.gear;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 城市装备材料。没有战斗数值，只用于合成与交易。 */
public class DshMaterialItem extends Item {
	private final String tooltipKey;

	public DshMaterialItem(String tooltipKey) {
		super(new Item.Properties());
		this.tooltipKey = tooltipKey;
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
			TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable(tooltipKey)
				.withStyle(net.minecraft.ChatFormatting.GRAY));
	}
}
