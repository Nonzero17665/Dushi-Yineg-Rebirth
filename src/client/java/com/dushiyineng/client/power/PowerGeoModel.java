package com.dushiyineng.client.power;

import com.dushiyineng.power.PowerBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 五台电力设施共用同一个模型类：按 {@link PowerBlockEntity#kind()} 选各自的 geo / 图集 / 动画。
 *
 * <p>资源命名与 {@code PowerKind.id} 一致：
 * <ul>
 *   <li>{@code geo/power/<id>.geo.json}</li>
 *   <li>{@code textures/block/<id>.png}（256×256 box-UV 图集）</li>
 *   <li>{@code animations/power/<id>.animation.json}（idle）</li>
 * </ul>
 */
public final class PowerGeoModel extends GeoModel<PowerBlockEntity> {
	private static final String NS = "dushiyineng";

	@Override
	public ResourceLocation getModelResource(PowerBlockEntity animatable) {
		return id("geo/power/" + animatable.kind().id + ".geo.json");
	}

	@Override
	public ResourceLocation getTextureResource(PowerBlockEntity animatable) {
		return id("textures/block/" + animatable.kind().id + ".png");
	}

	@Override
	public ResourceLocation getAnimationResource(PowerBlockEntity animatable) {
		return id("animations/power/" + animatable.kind().id + ".animation.json");
	}

	/**
	 * 用完全不透明的 entitySolid + 正确的背面剔除/深度写入，杜绝 translucency 排序
	 * 或 cutout 造成的“能透过底座看到下方方块”；亮度由渲染器里的 full-bright 负责。
	 */
	@Override
	public RenderType getRenderType(PowerBlockEntity animatable, ResourceLocation texture) {
		return RenderType.entitySolid(texture);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(NS, path);
	}
}
