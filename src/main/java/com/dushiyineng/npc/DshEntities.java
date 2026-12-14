package com.dushiyineng.npc;

import com.dushiyineng.Dushiyineng;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/**
 * 本模组自己的实体注册。当前只有服务 NPC 一种；
 * 敌对 NPC / GeckoLib 特殊角色以后注册成独立实体类型，不混进玩家模型这一条渲染线。
 */
public final class DshEntities {
	public static final EntityType<DshNpcEntity> NPC = net.minecraft.core.Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "npc"),
			EntityType.Builder.of(DshNpcEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.8F)
					.eyeHeight(1.62F)
					.clientTrackingRange(10)
					.updateInterval(3)
					.build());

	public static final EntityType<DshGeoNpcEntity> SPECIAL_NPC = net.minecraft.core.Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "special_npc"),
			EntityType.Builder.of(DshGeoNpcEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.8F)
					.eyeHeight(1.62F)
					.clientTrackingRange(10)
					.updateInterval(3)
					.build());

	public static final EntityType<com.dushiyineng.npc.enemy.DshHostileNpcEntity> HOSTILE_NPC =
			net.minecraft.core.Registry.register(
					BuiltInRegistries.ENTITY_TYPE,
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "hostile_npc"),
					EntityType.Builder.of(com.dushiyineng.npc.enemy.DshHostileNpcEntity::new,
									MobCategory.MONSTER)
							.sized(0.6F, 1.8F)
							.eyeHeight(1.62F)
							.clientTrackingRange(10)
							.updateInterval(3)
							.build());

	private DshEntities() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(NPC, DshNpcEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SPECIAL_NPC, DshNpcEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HOSTILE_NPC,
				com.dushiyineng.npc.enemy.DshHostileNpcEntity.createAttributes());
	}
}
