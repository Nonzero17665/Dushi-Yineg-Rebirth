package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshArmorItem;
import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearStats;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.client.TrinketRenderer;
import dev.emi.trinkets.api.client.TrinketRendererRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * 把随身饰品真正画到玩家模型上：证件在胸前、腕带在右臂、耳机在耳侧、挂饰在腰侧。
 *
 * <p>Trinkets 只负责“放在哪个槽”；这个 renderer 负责“看起来戴在哪里”。
 * 使用物品的 32×32 像素图直接贴到模型局部平面，不引入额外模型前置。
 */
public final class GearAccessoryRenderer implements TrinketRenderer {
	private static final GearAccessoryRenderer INSTANCE = new GearAccessoryRenderer();

	private GearAccessoryRenderer() {
	}

	public static void init() {
		for (Item item : DshGear.trinkets()) {
			TrinketRendererRegistry.registerRenderer(item, INSTANCE);
		}
	}

	@Override
	public void render(ItemStack stack, SlotReference slot, EntityModel<? extends LivingEntity> model,
			PoseStack matrices, MultiBufferSource vertexConsumers, int light, LivingEntity entity,
			float limbAngle, float limbDistance, float tickDelta, float animationProgress,
			float headYaw, float headPitch) {
		if (!(model instanceof HumanoidModel<?> humanoid)) {
			return;
		}
		GearProfile profile = GearStats.of(stack);
		if (profile == null) {
			return;
		}
		ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (itemId == null) {
			return;
		}
		ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(itemId.getNamespace(),
				"textures/item/" + itemId.getPath() + ".png");
		VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityCutoutNoCull(texture));
		String group = slot.inventory().getSlotType().getGroup();

		// 饰品是固定偏移的平面。穿胸甲后如果仍用裸体偏移，卡片/腕带/腰挂会落进护甲体积里
		// （被胸甲/袖子整块盖住）。按套装把偏移推到护甲外表面之外。
		ItemStack chestStack = entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
		boolean armored = chestStack.getItem() instanceof DshArmorItem;
		String set = "";
		if (armored) {
			GearProfile chestProfile = GearStats.of(chestStack);
			if (chestProfile != null) {
				set = chestProfile.set();
			}
		}
		float chestZ = !armored ? -2.42F : "bureau".equals(set) ? -3.45F : "lab".equals(set) ? -3.02F : -3.00F;
		float handZ = !armored ? -2.20F : "bureau".equals(set) ? -3.02F : -2.85F;
		float legZ = !armored ? -2.38F : "lab".equals(set) ? -3.45F : -2.78F;

		matrices.pushPose();
		try {
			switch (group) {
				case "chest" -> {
					humanoid.body.translateAndRotate(matrices);
					matrices.translate(0.0F, -6.1F, chestZ);
					quad(matrices.last(), consumer, 1.65F, 2.35F, light);
				}
				case "hand" -> {
					humanoid.rightArm.translateAndRotate(matrices);
					matrices.translate(0.0F, -7.2F, handZ);
					quad(matrices.last(), consumer, 1.15F, 1.35F, light);
				}
				case "head" -> {
					humanoid.head.translateAndRotate(matrices);
					// 右侧耳部，稍微压入头部体积，避免像悬浮物。
					matrices.translate(4.02F, 4.2F, -0.20F);
					sideQuad(matrices.last(), consumer, 1.15F, 1.55F, light);
				}
				case "legs" -> {
					humanoid.body.translateAndRotate(matrices);
					matrices.translate(1.55F, -10.0F, legZ);
					quad(matrices.last(), consumer, 1.05F, 1.55F, light);
				}
				default -> {
					// Trinkets 新增槽位时仍把饰品的局部图标显示出来，不静默丢掉。
					humanoid.body.translateAndRotate(matrices);
					matrices.translate(0.0F, -6.0F, chestZ);
					quad(matrices.last(), consumer, 1.2F, 1.6F, light);
				}
			}
		} finally {
			matrices.popPose();
		}
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer consumer, float halfW, float halfH, int light) {
		Matrix4f matrix = pose.pose();
		consumer.addVertex(matrix, -halfW, -halfH, 0.0F).setUv(0.0F, 1.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, halfW, -halfH, 0.0F).setUv(1.0F, 1.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, halfW, halfH, 0.0F).setUv(1.0F, 0.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, -halfW, halfH, 0.0F).setUv(0.0F, 0.0F)
				.setColor(255, 255, 255, 255).setLight(light);
	}

	private static void sideQuad(PoseStack.Pose pose, VertexConsumer consumer, float halfY, float halfZ, int light) {
		Matrix4f matrix = pose.pose();
		consumer.addVertex(matrix, 0.0F, -halfY, -halfZ).setUv(0.0F, 1.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, 0.0F, -halfY, halfZ).setUv(1.0F, 1.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, 0.0F, halfY, halfZ).setUv(1.0F, 0.0F)
				.setColor(255, 255, 255, 255).setLight(light);
		consumer.addVertex(matrix, 0.0F, halfY, -halfZ).setUv(0.0F, 0.0F)
				.setColor(255, 255, 255, 255).setLight(light);
	}
}
