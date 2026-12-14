package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshArmorItem;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearStats;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 护甲 geo 模型：六套制服共用一份骨骼（{@code geo/gear_armor.geo.json}），
 * 贴图按套装切 layer_1（头/身/臂）与 layer_2（腿/靴）。
 */
public final class DshArmorGeoModel extends GeoModel<DshArmorItem> {
	@Override
	public ResourceLocation getModelResource(DshArmorItem item) {
		return ResourceLocation.fromNamespaceAndPath("dushiyineng", "geo/gear_armor.geo.json");
	}

	@Override
	public ResourceLocation getTextureResource(DshArmorItem item) {
		GearProfile profile = GearStats.of(item);
		String set = profile == null ? "school" : profile.set();
		return ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/models/armor/" + set + "_layer_1.png");
	}

	@Override
	public ResourceLocation getAnimationResource(DshArmorItem item) {
		return null;
	}
}
