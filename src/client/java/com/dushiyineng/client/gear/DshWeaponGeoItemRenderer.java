package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshWeaponItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * 武器 geo 渲染器：GUI 画 2D 图标，手持画 3D geo 模型。
 *
 * <p><b>GUI 分支绝不能回调 {@code ItemRenderer.render}</b> ——
 * 模型是 {@code builtin/entity} 时它会立刻调回本方法，StackOverflow 崩游戏。
 * 这里直接用顶点缓冲画一张 16×16 的平面图标。
 */
public class DshWeaponGeoItemRenderer extends GeoItemRenderer<DshWeaponItem> {
	public DshWeaponGeoItemRenderer() {
		super(new DshWeaponGeoModel());
	}

	@Override
	public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.FIXED) {
			drawFlatIcon(stack, context, poseStack, bufferSource, packedLight, packedOverlay);
			return;
		}
		super.renderByItem(stack, context, poseStack, bufferSource, packedLight, packedOverlay);
	}

	/** 在 GUI 里画平面图标：物品模型空间是 0..1，v 轴朝上。 */
	private void drawFlatIcon(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/item/" + id + ".png");
		VertexConsumer consumer = bufferSource.getBuffer(RenderType.text(texture));

		poseStack.pushPose();
		if (context == ItemDisplayContext.FIXED) {
			poseStack.translate(0.5F, 0.5F, 0.5F);
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
			poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
			poseStack.translate(-0.5F, -0.5F, -0.5F);
		}
		Matrix4f matrix = poseStack.last().pose();
		float z = 0.5F;
		consumer.addVertex(matrix, 0.0F, 0.0F, z).setColor(255, 255, 255, 255)
				.setUv(0.0F, 1.0F).setOverlay(packedOverlay).setLight(packedLight)
				.setNormal(0.0F, 0.0F, 1.0F);
		consumer.addVertex(matrix, 1.0F, 0.0F, z).setColor(255, 255, 255, 255)
				.setUv(1.0F, 1.0F).setOverlay(packedOverlay).setLight(packedLight)
				.setNormal(0.0F, 0.0F, 1.0F);
		consumer.addVertex(matrix, 1.0F, 1.0F, z).setColor(255, 255, 255, 255)
				.setUv(1.0F, 0.0F).setOverlay(packedOverlay).setLight(packedLight)
				.setNormal(0.0F, 0.0F, 1.0F);
		consumer.addVertex(matrix, 0.0F, 1.0F, z).setColor(255, 255, 255, 255)
				.setUv(0.0F, 0.0F).setOverlay(packedOverlay).setLight(packedLight)
				.setNormal(0.0F, 0.0F, 1.0F);
		poseStack.popPose();
	}
}
