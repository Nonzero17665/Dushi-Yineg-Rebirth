package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshWeaponItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 武器 geo 模型路径解析。
 *
 * <p>geo 文件按物品 id 命名（{@code geo/<id>.geo.json}），贴图复用现有的
 * 64x64 材质图集（{@code textures/item/<id>_model.png}）。不需要动画文件时返回 null。
 */
public final class DshWeaponGeoModel extends GeoModel<DshWeaponItem> {
	@Override
	public ResourceLocation getModelResource(DshWeaponItem item) {
		return ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"geo/" + itemId(item) + ".geo.json");
	}

	@Override
	public ResourceLocation getTextureResource(DshWeaponItem item) {
		return ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/item/" + itemId(item) + "_model.png");
	}

	@Override
	public ResourceLocation getAnimationResource(DshWeaponItem item) {
		return null;
	}

	private static String itemId(DshWeaponItem item) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
	}
}
