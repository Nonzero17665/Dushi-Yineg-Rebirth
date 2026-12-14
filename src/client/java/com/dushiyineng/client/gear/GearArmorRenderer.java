package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshArmorItem;
import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 三套重点制服的立体护甲壳。用的是原版 HumanoidModel 网格，因此肩宽、手臂、
 * 腿部都和玩家骨骼自然贴合；贴图走独立的 64×64 装备皮，不覆盖皮肤 UV。
 */
public final class GearArmorRenderer implements ArmorRenderer {
	/** 六套制服全部走立体护甲壳，不是只有三套"重点"装备。 */
	private static final Set<String> GEO_SETS = Set.of(
			"school", "sports", "bureau", "lab", "night", "prototype");
	private static final HumanoidModel<LivingEntity> MODEL = createModel();

	private GearArmorRenderer() {
	}

	public static void init() {
		List<Item> items = new ArrayList<>();
		for (Item item : DshGear.armorItems()) {
			GearProfile profile = GearStats.of(item);
			if (profile != null && GEO_SETS.contains(profile.set())) {
				items.add(item);
			}
		}
		if (!items.isEmpty()) {
			ArmorRenderer.register(new GearArmorRenderer(), items.toArray(Item[]::new));
		}
	}

	private static HumanoidModel<LivingEntity> createModel() {
		MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.28F), 0.0F);
		// 原版护甲层贴图是 64x32，不是玩家皮肤的 64x64 —— 按错尺寸会让 UV 采到画面外
		ModelPart root = LayerDefinition.create(mesh, 64, 32).bakeRoot();
		HumanoidModel<LivingEntity> model = new HumanoidModel<>(root);
		model.hat.visible = false;
		model.setAllVisible(false);
		return model;
	}

	@Override
	public void render(com.mojang.blaze3d.vertex.PoseStack matrices,
			net.minecraft.client.renderer.MultiBufferSource vertexConsumers, ItemStack stack,
			LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<LivingEntity> contextModel) {
		GearProfile profile = GearStats.of(stack);
		if (profile == null || !GEO_SETS.contains(profile.set())) {
			return;
		}
		copyPose(contextModel);
		MODEL.setAllVisible(false);
		MODEL.hat.visible = false;
		switch (slot) {
			case HEAD -> MODEL.head.visible = true;
			case CHEST -> {
				MODEL.body.visible = true;
				MODEL.rightArm.visible = true;
				MODEL.leftArm.visible = true;
			}
			case LEGS -> {
				MODEL.body.visible = true;
				MODEL.rightLeg.visible = true;
				MODEL.leftLeg.visible = true;
			}
			case FEET -> {
				MODEL.rightLeg.visible = true;
				MODEL.leftLeg.visible = true;
			}
			default -> {
			}
		}
		// 上层（头/胸/臂）与下层（腿/靴）是两张不同的 64x32 贴图，不能共用一张
		String layer = (slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET) ? "2" : "1";
		ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("dushiyineng",
				"textures/models/armor/" + profile.set() + "_layer_" + layer + ".png");
		ArmorRenderer.renderPart(matrices, vertexConsumers, light, stack, MODEL, texture);
	}

	private static void copyPose(HumanoidModel<LivingEntity> source) {
		MODEL.head.copyFrom(source.head);
		MODEL.body.copyFrom(source.body);
		MODEL.rightArm.copyFrom(source.rightArm);
		MODEL.leftArm.copyFrom(source.leftArm);
		MODEL.rightLeg.copyFrom(source.rightLeg);
		MODEL.leftLeg.copyFrom(source.leftLeg);
	}
}
