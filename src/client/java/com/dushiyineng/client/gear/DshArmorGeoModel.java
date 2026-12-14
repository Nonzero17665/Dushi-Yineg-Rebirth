package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshArmorItem;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearStats;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 护甲 geo 模型。
 *
 * <p>每套制服都有独立骨骼（{@code geo/armor_<set>.geo.json}）——学生制服、
 * 运动服、防暴背心、研究服、隐蔽装、实验体战斗服的身形与造型件完全不同，
 * 共用一套骨骼等于六套只有一种造型。
 */
public final class DshArmorGeoModel extends GeoModel<DshArmorItem> {
	/** 已有专属骨骼的套装。 */
	private static final java.util.Set<String> CUSTOM = java.util.Set.of(
			"school", "sports", "bureau", "lab", "night", "prototype");

	@Override
	public ResourceLocation getModelResource(DshArmorItem item) {
		String set = setOf(item);
		String path = CUSTOM.contains(set) ? "geo/armor_" + set + ".geo.json" : "geo/gear_armor.geo.json";
		return ResourceLocation.fromNamespaceAndPath("dushiyineng", path);
	}

	@Override
	public ResourceLocation getTextureResource(DshArmorItem item) {
		return ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/models/armor/" + setOf(item) + "_layer_1.png");
	}

	@Override
	public ResourceLocation getAnimationResource(DshArmorItem item) {
		return null;
	}

	public static String setOf(DshArmorItem item) {
		GearProfile profile = GearStats.of(item);
		return profile == null ? "school" : profile.set();
	}
}
