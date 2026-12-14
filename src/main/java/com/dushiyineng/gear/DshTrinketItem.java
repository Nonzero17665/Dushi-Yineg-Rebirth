package com.dushiyineng.gear;

import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 随身饰品。槽位由 Trinkets 的 {@code chest/necklace}、{@code hand/ring}、
 * {@code head/face}、{@code legs/belt} 提供，不额外做一套自定义容器。
 */
public class DshTrinketItem extends TrinketItem {
	private final GearProfile profile;
	private final String slotLabel;

	public DshTrinketItem(GearProfile profile, String slotLabel) {
		super(new Item.Properties().stacksTo(1)
				.rarity(GearItemUtil.vanillaRarity(profile.rarity())));
		this.profile = profile;
		this.slotLabel = slotLabel;
		GearStats.register(this, profile);
	}

	public GearProfile profile() {
		return profile;
	}

	@Override
	public boolean canEquip(ItemStack stack, SlotReference slot, LivingEntity entity) {
		if (profile.slot() == null || profile.slot().isBlank()) {
			return true;
		}
		String[] parts = profile.slot().split("/");
		return parts.length == 2
				&& parts[0].equals(slot.inventory().getSlotType().getGroup())
				&& parts[1].equals(slot.inventory().getSlotType().getName());
	}

	@Override
	public boolean canEquipFromUse(ItemStack stack, LivingEntity entity) {
		return true;
	}

	@Override
	public void onEquip(ItemStack stack, SlotReference slot, LivingEntity entity) {
		if (entity instanceof ServerPlayer player) {
			GearService.refresh(player);
		}
	}

	@Override
	public void onUnequip(ItemStack stack, SlotReference slot, LivingEntity entity) {
		if (entity instanceof ServerPlayer player) {
			GearService.refresh(player);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
			TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		Component slot = Component.literal("随身槽 · " + slotLabel)
				.withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
		tooltip.add(slot);
		GearTooltips.append(profile, tooltip);
	}
}
