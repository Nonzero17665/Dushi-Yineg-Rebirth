package com.dushiyineng.block;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.power.PowerBlock;
import com.dushiyineng.power.PowerKind;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 城市功能方块：传送门、电梯面板、公交站牌、广告牌与车辆展示。
 *
 * <p>道路、路缘、斑马线、井盖、霓虹、亮窗等建筑装饰不再由本模组注册；
 * 城市生成统一回归原版方块，避免自定义材质与城市建筑风格割裂。
 */
public final class DshBlocks {
	public static final Block CITY_PORTAL = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_portal"),
			new CityPortalBlock(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.lightLevel(state -> 15)
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block CITY_ELEVATOR = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_elevator"),
			new CityElevatorBlock(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.lightLevel(state -> 8)
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block CITY_TRANSIT = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_transit"),
			new CityTransitBlock(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.lightLevel(state -> 6)
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block CITY_BILLBOARD = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_billboard"),
			new CityBillboardBlock(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block CITY_BUS = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_bus"),
			new Block(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block CITY_TRAIN = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_train"),
			new Block(BlockBehaviour.Properties.of()
					.noCollission()
					.noOcclusion()
					.strength(-1.0F, 3_600_000.0F)
					.noLootTable()));

	public static final Block WIND_TURBINE = power(PowerKind.WIND);
	public static final Block SOLAR_ARRAY = power(PowerKind.SOLAR);
	public static final Block BATTERY_BANK = power(PowerKind.BATTERY);
	public static final Block GRID_RELAY = power(PowerKind.RELAY);
	public static final Block ABILITY_DEVELOPER = power(PowerKind.DEVELOPER);

	private static Block power(PowerKind kind) {
		return Registry.register(BuiltInRegistries.BLOCK,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, kind.id),
				new PowerBlock(kind, BlockBehaviour.Properties.of()
						.strength(3.0F, 6.0F)
						.sound(net.minecraft.world.level.block.SoundType.METAL)
						.lightLevel(state -> kind.light)));
	}

	private DshBlocks() {
	}

	public static void init() {
		// 类加载即注册。
	}
}
