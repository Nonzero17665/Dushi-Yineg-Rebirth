package com.dushiyineng.gear;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;

/**
 * 服装/护甲。走 GeckoLib 的 GeoArmorRenderer：六套制服共用一份人形骨骼，
 * 贴图按套装分 layer_1（头/身/臂）与 layer_2（腿/靴）。
 */
public class DshArmorItem extends ArmorItem implements GeoItem {
	private final GearProfile profile;

	/** 客户端初始化时填入；服务端恒为 null。 */
	private Object renderProvider;

	public DshArmorItem(Holder<ArmorMaterial> material, Type type, GearProfile profile) {
		super(material, type, new Item.Properties()
				.stacksTo(1)
				.rarity(GearItemUtil.vanillaRarity(profile.rarity())));
		this.profile = profile;
		GearStats.register(this, profile);
		GeoItem.registerSyncedAnimatable(this);
	}

	private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public Object getRenderProvider() {
		return renderProvider;
	}

	public void setRenderProvider(Object provider) {
		this.renderProvider = provider;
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
