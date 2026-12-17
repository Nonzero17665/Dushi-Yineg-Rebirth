package com.dushiyineng.client.power;

import com.dushiyineng.power.PowerBlockEntity;
import com.dushiyineng.power.PowerBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * 发电系统方块的 GeckoLib 方块实体渲染器。
 *
 * <p>GeoBlockRenderer 先把模型放到方块中心，再按 {@code FACING} 水平旋转：
 * 模型正面是 +Z（南），所以 facing=south 不转、east=+90°、north=180°、west=270°。
 * 这里显式覆写 rotateBlock，避免不同 GeckoLib 版本方向表差异导致朝向漂移。
 */
public final class PowerGeoRenderer extends GeoBlockRenderer<PowerBlockEntity> {
	public PowerGeoRenderer(BlockEntityRendererProvider.Context context) {
		super(new PowerGeoModel());
	}

	/**
	 * 全息设备自发光：保留 entityCutout（不透光、正确写深度，不会出现半透明排序穿帮），
	 * 只在渲染时把 packedLight 提到 full-bright（0xF000F0）。图集按“所见即所得”的
	 * 深蓝钢 + 冷青光显示；白天干净、夜晚依旧发光。
	 */
	@Override
	public void render(PowerBlockEntity blockEntity, float partialTick, PoseStack poseStack,
			MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		super.render(blockEntity, partialTick, poseStack, bufferSource, 0xF000F0, packedOverlay);
	}

	@Override
	protected Direction getFacing(PowerBlockEntity block) {
		return block.getBlockState().getValue(PowerBlock.FACING);
	}

	@Override
	protected void rotateBlock(Direction facing, PoseStack poseStack) {
		float degrees = switch (facing) {
			case EAST -> 90.0F;
			case NORTH -> 180.0F;
			case WEST -> 270.0F;
			default -> 0.0F; // SOUTH
		};
		poseStack.mulPose(Axis.YP.rotationDegrees(degrees));
	}
}
