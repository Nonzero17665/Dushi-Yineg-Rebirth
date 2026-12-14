package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshArmorItem;
import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearStats;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/**
 * 护甲 geo 渲染器与接线。
 *
 * <p>头/身/臂取 layer_1，腿/靴取 layer_2 ——原版就是这么分两张图的；
 * 共用一张会让腿部采到不存在的 UV 区域（"只有人一半高"的成因之一）。
 *
 * <p>每件护甲一个独立 renderer：GeckoLib 的 renderer 持有 currentSlot / currentEntity，
 * 多玩家同屏共用会串台。
 */
public class DshArmorGeoRenderer extends GeoArmorRenderer<DshArmorItem> {
	public DshArmorGeoRenderer() {
		super(new DshArmorGeoModel());
	}

	@Override
	public ResourceLocation getTextureLocation(DshArmorItem item) {
		GearProfile profile = GearStats.of(item);
		String set = profile == null ? "school" : profile.set();
		EquipmentSlot slot = this.currentSlot;
		boolean legs = slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
		return ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/models/armor/" + set + "_layer_" + (legs ? "2" : "1") + ".png");
	}

	public static void init() {
		for (Item item : DshGear.all()) {
			if (item instanceof DshArmorItem armor) {
				armor.setRenderProvider(new Provider());
			}
		}
	}

	/** 具名 Provider：GeoRenderProvider 的护甲方法带泛型，匿名类实现会报"不覆盖"。 */
	private static final class Provider implements GeoRenderProvider {
		private GeoArmorRenderer<DshArmorItem> renderer;

		@Override
		public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(T livingEntity,
				ItemStack itemStack, EquipmentSlot equipmentSlot, HumanoidModel<T> original) {
			if (renderer == null) {
				renderer = new DshArmorGeoRenderer();
			}
			return renderer;
		}
	}
}
