package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshWeaponItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * 武器 geo 渲染器。
 *
 * <p><b>GUI 图标不走 geo</b>：16×16 的格子里放一个 3D 模型，护手宽度只剩一两像素，
 * 看起来就是一根细板 —— 这正是用户看到的"倾斜的板"。物品栏回退到 JSON 平面图标，
 * 手持/掉落才用 geo 立体模型。原版武器也是这个分工：图标是贴图，手持才是模型。
 */
public class DshWeaponGeoItemRenderer extends GeoItemRenderer<DshWeaponItem> {
	public DshWeaponGeoItemRenderer() {
		super(new DshWeaponGeoModel());
	}

	@Override
	public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.FIXED) {
			Minecraft minecraft = Minecraft.getInstance();
			BakedModel model = minecraft.getItemRenderer().getModel(stack, null, null, 0);
			minecraft.getItemRenderer().render(stack, context, false, poseStack, bufferSource,
					packedLight, packedOverlay, model);
			return;
		}
		super.renderByItem(stack, context, poseStack, bufferSource, packedLight, packedOverlay);
	}
}
