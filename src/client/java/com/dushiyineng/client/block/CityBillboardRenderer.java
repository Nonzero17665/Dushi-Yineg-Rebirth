package com.dushiyineng.client.block;

import com.dushiyineng.block.CityBillboardBlock;
import com.dushiyineng.block.CityBillboardBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;

/** 广告牌渲染：固定 3×2 大面板，图片由 BE 的 ad 序号选择，远景也可读。 */
public final class CityBillboardRenderer implements BlockEntityRenderer<CityBillboardBlockEntity> {
	private static final ResourceLocation[] ADS = {
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/block/ads/ad_0.png"),
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/block/ads/ad_1.png"),
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/block/ads/ad_2.png"),
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/block/ads/ad_3.png")};

	public CityBillboardRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public void render(CityBillboardBlockEntity billboard, float tickDelta, PoseStack pose,
			MultiBufferSource buffers, int packedLight, int packedOverlay) {
		ResourceLocation texture = ADS[Math.floorMod(billboard.ad(), ADS.length)];
		Direction facing = billboard.getBlockState().getValue(CityBillboardBlock.FACING);
		float yaw = switch (facing) {
			case NORTH -> 180.0F;
			case EAST -> 90.0F;
			case WEST -> -90.0F;
			default -> 0.0F;
		};
		VertexConsumer vertex = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
		pose.pushPose();
		pose.translate(0.5, 0.0, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(yaw));
		Matrix4f matrix = pose.last().pose();
		float halfWidth = 1.5F;
		float height = 2.0F;
		float z = 0.502F;
		vertex.addVertex(matrix, -halfWidth, 0.0F, z).setColor(255, 255, 255, 255)
				.setUv(0.0F, 1.0F).setOverlay(packedOverlay)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
		vertex.addVertex(matrix, halfWidth, 0.0F, z).setColor(255, 255, 255, 255)
				.setUv(1.0F, 1.0F).setOverlay(packedOverlay)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
		vertex.addVertex(matrix, halfWidth, height, z).setColor(255, 255, 255, 255)
				.setUv(1.0F, 0.0F).setOverlay(packedOverlay)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
		vertex.addVertex(matrix, -halfWidth, height, z).setColor(255, 255, 255, 255)
				.setUv(0.0F, 0.0F).setOverlay(packedOverlay)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 0.0F, 1.0F);
		pose.popPose();
	}
}
