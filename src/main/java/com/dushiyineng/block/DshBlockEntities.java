package com.dushiyineng.block;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.power.PowerBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** 城市方块实体注册。 */
public final class DshBlockEntities {
	public static final BlockEntityType<CityBillboardBlockEntity> CITY_BILLBOARD = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_billboard"),
			BlockEntityType.Builder.of(CityBillboardBlockEntity::new, DshBlocks.CITY_BILLBOARD)
					.build(null));

	public static final BlockEntityType<PowerBlockEntity> POWER_NODE = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "power_node"),
			BlockEntityType.Builder.of(PowerBlockEntity::new,
					DshBlocks.WIND_TURBINE, DshBlocks.SOLAR_ARRAY, DshBlocks.BATTERY_BANK,
					DshBlocks.GRID_RELAY, DshBlocks.ABILITY_DEVELOPER).build(null));

	private DshBlockEntities() {
	}

	public static void init() {
		// 类加载即注册。
	}
}
