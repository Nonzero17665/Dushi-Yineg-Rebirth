package com.dushiyineng.gear;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;

/**
 * 自定义近战武器。挥砍/钝击/长柄由 {@code WeaponStyle} 的物品标签决定，不靠类名。
 *
 * <p>Geo 渲染走 {@link GeoItem#getRenderProvider()}：签名返回 {@code Object}，
 * 客户端初始化时塞入 GeoItemRenderer。**不要实现 DeferredGeoRenderProvider** ——
 * GeckoLib 4.9.6 那个接口的 {@code @Nullable} 类型注解与 Loom 重映射冲突，javac 直接报错。
 */
public class DshWeaponItem extends SwordItem implements GeoItem {
	private final GearProfile profile;

	/** 客户端初始化时填入；服务端恒为 null（服务端不会调用 getRenderProvider）。 */
	private Object renderProvider;

	public DshWeaponItem(Tier tier, int damage, float speed, GearProfile profile) {
		super(tier, new Item.Properties()
				.stacksTo(1)
				.rarity(GearItemUtil.vanillaRarity(profile.rarity()))
				.attributes(SwordItem.createAttributes(tier,
						Math.max(1, damage - Math.round(tier.getAttackDamageBonus())), speed)));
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
