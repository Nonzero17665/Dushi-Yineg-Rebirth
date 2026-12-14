package com.dushiyineng.client.npc;

import com.dushiyineng.npc.GeoVisual;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

/**
 * 一个模型类同时服务特殊 NPC 和 E～S 敌人；具体路径从实体同步数据读取。
 * 这样新增一个敌人只需要换纹理/动画文件，不需要再写一个 renderer。
 */
public class DshGeoModel<T extends Entity & GeoAnimatable & GeoVisual> extends GeoModel<T> {
	private static final ResourceLocation DEFAULT_MODEL = ResourceLocation.fromNamespaceAndPath(
			"dushiyineng", "geo/humanoid.geo.json");
	private static final ResourceLocation DEFAULT_ANIMATION = ResourceLocation.fromNamespaceAndPath(
			"dushiyineng", "animations/humanoid.animation.json");
	private static final ResourceLocation DEFAULT_TEXTURE = ResourceLocation.fromNamespaceAndPath(
			"dushiyineng", "textures/npc/geo/default.png");

	@Override
	public ResourceLocation getModelResource(T animatable) {
		return modelPath(animatable.geoModelPath(), DEFAULT_MODEL);
	}

	@Override
	public ResourceLocation getTextureResource(T animatable) {
		return path(animatable.geoTexturePath(), DEFAULT_TEXTURE);
	}

	@Override
	public ResourceLocation getAnimationResource(T animatable) {
		return animationPath(animatable.geoAnimationPath(), DEFAULT_ANIMATION);
	}

	private static ResourceLocation path(String raw, ResourceLocation fallback) {
		ResourceLocation parsed = raw == null ? null : ResourceLocation.tryParse(raw);
		return parsed == null ? fallback : parsed;
	}

	/** GeckoLib 的缓存 key 带扩展名；数据里只写 geo/humanoid 时补全后缀。 */
	private static ResourceLocation modelPath(String raw, ResourceLocation fallback) {
		ResourceLocation parsed = path(raw, fallback);
		return parsed.getPath().endsWith(".json") ? parsed : ResourceLocation.fromNamespaceAndPath(
				parsed.getNamespace(), parsed.getPath() + ".geo.json");
	}

	private static ResourceLocation animationPath(String raw, ResourceLocation fallback) {
		ResourceLocation parsed = path(raw, fallback);
		return parsed.getPath().endsWith(".json") ? parsed : ResourceLocation.fromNamespaceAndPath(
				parsed.getNamespace(), parsed.getPath() + ".animation.json");
	}
}
