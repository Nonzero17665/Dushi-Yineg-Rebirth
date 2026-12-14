package com.dushiyineng.gear;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;

/** 自定义近战武器。挥砍/钝击/长柄由 {@code WeaponStyle} 的物品标签决定，不靠类名。 */
public class DshWeaponItem extends SwordItem {
	private final GearProfile profile;

	public DshWeaponItem(Tier tier, int damage, float speed, GearProfile profile) {
		super(tier, new Item.Properties()
				.stacksTo(1)
				.rarity(GearItemUtil.vanillaRarity(profile.rarity()))
				.attributes(SwordItem.createAttributes(tier,
						Math.max(1, damage - Math.round(tier.getAttackDamageBonus())), speed)));
		this.profile = profile;
		GearStats.register(this, profile);
	}

	public GearProfile profile() {
		return profile;
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
			TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		GearTooltips.append(profile, tooltip);
	}
}
