package com.dushiyineng.client.npc;

import com.dushiyineng.npc.DshGeoNpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** 特殊 NPC / 阵营领袖的 GeckoLib 渲染器。 */
public class DshGeoNpcRenderer extends GeoEntityRenderer<DshGeoNpcEntity> {
	public DshGeoNpcRenderer(EntityRendererProvider.Context context) {
		super(context, new DshGeoModel<>());
		this.renderLayers.addLayer(new GeoNameTagLayer<>(this));
	}

	@Override
	public void render(DshGeoNpcEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
			MultiBufferSource buffer, int packedLight) {
		this.scaleWidth = (float) entity.geoScale();
		this.scaleHeight = (float) entity.geoScale();
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}
}
