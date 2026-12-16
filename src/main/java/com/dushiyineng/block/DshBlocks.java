package com.dushiyineng.block;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.power.PowerBlock;
import com.dushiyineng.power.PowerKind;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** 城市传送门方块。城市维度入口/返回点都用它。 */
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

	public static final Block CITY_ASPHALT = road("city_asphalt");
	public static final Block CITY_CURB = road("city_curb");
	public static final Block CITY_CROSSWALK = road("city_crosswalk");
	public static final Block CITY_MANHOLE = road("city_manhole");
	public static final Block CITY_NEON_CYAN = neon("city_neon_cyan");
	public static final Block CITY_NEON_MAGENTA = neon("city_neon_magenta");
	public static final Block CITY_NEON_YELLOW = neon("city_neon_yellow");
	public static final Block CITY_NEON_RED = neon("city_neon_red");

	/**
	 * 夜间亮着的窗格。城市生成时把部分朝外的玻璃换成它：
	 * 既不引入光影依赖，又能在夜里形成「整栋楼有灯亮着」的观感。
	 */
	public static final Block CITY_LIT_WINDOW = Registry.register(
			BuiltInRegistries.BLOCK,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_lit_window"),
			new Block(BlockBehaviour.Properties.of()
					.noOcclusion()
					.lightLevel(state -> 11)
					.strength(1.5F, 6.0F)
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

	private static Block road(String path) {
		return Registry.register(BuiltInRegistries.BLOCK,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path),
				new Block(BlockBehaviour.Properties.of().strength(1.5F, 6.0F).noLootTable()));
	}

	private static Block neon(String path) {
		return Registry.register(BuiltInRegistries.BLOCK,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path),
				new Block(BlockBehaviour.Properties.of()
						.noCollission()
						.noOcclusion()
						.lightLevel(state -> 15)
						.strength(0.8F, 3.0F)
						.noLootTable()));
	}

	private DshBlocks() {
	}

	public static void init() {
		// 类加载即注册。
	}
}
