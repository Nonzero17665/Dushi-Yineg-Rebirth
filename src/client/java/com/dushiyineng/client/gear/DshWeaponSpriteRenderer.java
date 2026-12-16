package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.DshWeaponItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 高分辨率 2D 武器精灵渲染器。
 *
 * <p>参考项目的普通武器是 2D 精灵；Fabric 的 item/generated 管线会把
 * 高分辨率贴图按 16px 生成几何，导致 128px 精灵只显示一小块。这里用
 * builtin/entity + 一个 16x16 的 quad 渲染完整 128px 贴图，display 仍由
 * item model 的 display 表控制，物品类保持普通 SwordItem。
 */
public final class DshWeaponSpriteRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
	private final ResourceLocation texture;

	private DshWeaponSpriteRenderer(ResourceLocation texture) {
		this.texture = texture;
	}

	@Override
	public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices,
			MultiBufferSource buffers, int light, int overlay) {
		VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
		PoseStack.Pose pose = matrices.last();
		// BEWLR item space is in blocks here; the JSON display translations are
		// still in 1/16 units. One block keeps the sprite at a realistic scale.
		float z = 0.5F;
		vertex(vc, pose, 0, 0, z, 0, 1, light, overlay, 0, 0, 1);
		vertex(vc, pose, 1, 0, z, 1, 1, light, overlay, 0, 0, 1);
		vertex(vc, pose, 1, 1, z, 1, 0, light, overlay, 0, 0, 1);
		vertex(vc, pose, 0, 1, z, 0, 0, light, overlay, 0, 0, 1);
	}

	private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
			float u, float v, int light, int overlay, float nx, float ny, float nz) {
		vc.addVertex(pose.pose(), x, y, z)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(overlay)
				.setLight(light)
				.setNormal(nx, ny, nz);
	}

	public static void init() {
		for (Item item : DshGear.all()) {
			if (item instanceof DshWeaponItem) {
				ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
				ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
						"textures/item/" + id.getPath() + ".png");
				BuiltinItemRendererRegistry.INSTANCE.register(item, new DshWeaponSpriteRenderer(tex));
			}
		}
	}
}
