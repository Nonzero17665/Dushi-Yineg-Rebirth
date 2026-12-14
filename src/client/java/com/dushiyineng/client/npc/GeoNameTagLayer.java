package com.dushiyineng.client.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * GeckoLib renderer 不像 LivingEntityRenderer 那样自动画名字牌；
 * 这里用一个 3D billboard 层补上，保持特殊 NPC/敌人仍然能在头顶显示名字。
 */
public class GeoNameTagLayer<T extends Entity & GeoAnimatable> extends GeoRenderLayer<T> {
	public GeoNameTagLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel,
			net.minecraft.client.renderer.RenderType renderType, MultiBufferSource bufferSource,
			com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick, int packedLight,
			int packedOverlay) {
		if (!(animatable instanceof Entity entity) || !entity.hasCustomName()
				|| !entity.isCustomNameVisible()) {
			return;
		}
		Component name = entity.getDisplayName();
		Minecraft minecraft = Minecraft.getInstance();
		poseStack.pushPose();
		poseStack.translate(0.0F, entity.getBbHeight() + 0.55F, 0.0F);
		poseStack.mulPose(minecraft.gameRenderer.getMainCamera().rotation());
		poseStack.scale(-0.025F, -0.025F, 0.025F);
		Matrix4f matrix = poseStack.last().pose();
		float x = -minecraft.font.width(name) / 2.0F;
		minecraft.font.drawInBatch(name, x, 0.0F, 0xFFFFFFFF, false, matrix, bufferSource,
				Font.DisplayMode.SEE_THROUGH, 0x55000000, packedLight);
		poseStack.popPose();
	}
}
