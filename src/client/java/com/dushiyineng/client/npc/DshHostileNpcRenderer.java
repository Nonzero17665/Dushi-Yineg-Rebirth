package com.dushiyineng.client.npc;

import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** E～S 敌人渲染器，与特殊 NPC 共用模型类。 */
public class DshHostileNpcRenderer extends GeoEntityRenderer<DshHostileNpcEntity> {
	public DshHostileNpcRenderer(EntityRendererProvider.Context context) {
		super(context, new DshGeoModel<>());
		this.renderLayers.addLayer(new GeoNameTagLayer<>(this));
	}

	@Override
	public void render(DshHostileNpcEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
			MultiBufferSource buffer, int packedLight) {
		this.scaleWidth = (float) entity.geoScale();
		this.scaleHeight = (float) entity.geoScale();
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}
}
