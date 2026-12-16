package com.dushiyineng.item;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.block.DshBlocks;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** 城市方块物品与创造模式分类。没有 BlockItem 的方块无法用创造模式中键拾取。 */
public final class DshItems {
	private static final Item.Properties BLOCK_PROPERTIES = new Item.Properties();

	public static final Item CITY_PORTAL = blockItem("city_portal", DshBlocks.CITY_PORTAL);
	public static final Item CITY_ELEVATOR = blockItem("city_elevator", DshBlocks.CITY_ELEVATOR);
	public static final Item CITY_TRANSIT = blockItem("city_transit", DshBlocks.CITY_TRANSIT);
	public static final Item CITY_BILLBOARD = blockItem("city_billboard", DshBlocks.CITY_BILLBOARD);
	public static final Item CITY_ASPHALT = blockItem("city_asphalt", DshBlocks.CITY_ASPHALT);
	public static final Item CITY_CURB = blockItem("city_curb", DshBlocks.CITY_CURB);
	public static final Item CITY_CROSSWALK = blockItem("city_crosswalk", DshBlocks.CITY_CROSSWALK);
	public static final Item CITY_MANHOLE = blockItem("city_manhole", DshBlocks.CITY_MANHOLE);
	public static final Item CITY_NEON_CYAN = blockItem("city_neon_cyan", DshBlocks.CITY_NEON_CYAN);
	public static final Item CITY_NEON_MAGENTA = blockItem("city_neon_magenta", DshBlocks.CITY_NEON_MAGENTA);
	public static final Item CITY_NEON_YELLOW = blockItem("city_neon_yellow", DshBlocks.CITY_NEON_YELLOW);
	public static final Item CITY_NEON_RED = blockItem("city_neon_red", DshBlocks.CITY_NEON_RED);
	public static final Item CITY_LIT_WINDOW = blockItem("city_lit_window", DshBlocks.CITY_LIT_WINDOW);
	public static final Item WIND_TURBINE = blockItem("wind_turbine", DshBlocks.WIND_TURBINE);
	public static final Item SOLAR_ARRAY = blockItem("solar_array", DshBlocks.SOLAR_ARRAY);
	public static final Item BATTERY_BANK = blockItem("battery_bank", DshBlocks.BATTERY_BANK);
	public static final Item GRID_RELAY = blockItem("grid_relay", DshBlocks.GRID_RELAY);
	public static final Item ABILITY_DEVELOPER = blockItem("ability_developer", DshBlocks.ABILITY_DEVELOPER);

	public static final CreativeModeTab CITY_TAB = FabricItemGroup.builder()
			.title(Component.literal("都市异能 · 城市方块"))
			.icon(() -> new ItemStack(DshBlocks.CITY_NEON_CYAN))
			.displayItems((parameters, output) -> {
				output.accept(CITY_ASPHALT);
				output.accept(CITY_CURB);
				output.accept(CITY_CROSSWALK);
				output.accept(CITY_MANHOLE);
				output.accept(CITY_NEON_CYAN);
				output.accept(CITY_NEON_MAGENTA);
				output.accept(CITY_NEON_YELLOW);
			output.accept(CITY_NEON_RED);
			output.accept(CITY_LIT_WINDOW);
				output.accept(CITY_BILLBOARD);
				output.accept(CITY_ELEVATOR);
				output.accept(CITY_TRANSIT);
				output.accept(CITY_PORTAL);
				// 常用现代建筑调色板：中键拾取不到的常用方块也集中在这里。
				output.accept(Items.WHITE_CONCRETE);
				output.accept(Items.LIGHT_GRAY_CONCRETE);
				output.accept(Items.GRAY_CONCRETE);
				output.accept(Items.BLACK_CONCRETE);
				output.accept(Items.SMOOTH_STONE);
				output.accept(Items.SMOOTH_QUARTZ);
				output.accept(Items.QUARTZ_BLOCK);
				output.accept(Items.POLISHED_DIORITE);
				output.accept(Items.POLISHED_DEEPSLATE);
				output.accept(Items.DEEPSLATE_TILES);
				output.accept(Items.GLASS);
				output.accept(Items.TINTED_GLASS);
				output.accept(Items.WHITE_STAINED_GLASS);
				output.accept(Items.LIGHT_BLUE_STAINED_GLASS);
				output.accept(Items.SEA_LANTERN);
				output.accept(Items.IRON_BARS);
				output.accept(Items.SMOOTH_QUARTZ_SLAB);
				output.accept(Items.SMOOTH_QUARTZ_STAIRS);
				output.accept(Items.POLISHED_ANDESITE_STAIRS);
				output.accept(Items.OAK_PLANKS);
				output.accept(Items.BIRCH_PLANKS);
				output.accept(Items.BOOKSHELF);
				output.accept(Items.BARREL);
				output.accept(Items.CHEST);
				output.accept(Items.OAK_SIGN);
				output.accept(Items.WHITE_BED);
				output.accept(Items.WHITE_CARPET);
				output.accept(Items.OAK_LEAVES);
				output.accept(Items.FLOWER_POT);
			})
			.build();

	public static final CreativeModeTab POWER_TAB = FabricItemGroup.builder()
			.title(Component.literal("都市异能 · 城市电网"))
			.icon(() -> new ItemStack(DshItems.GRID_RELAY))
			.displayItems((parameters, output) -> {
				output.accept(WIND_TURBINE);
				output.accept(SOLAR_ARRAY);
				output.accept(BATTERY_BANK);
				output.accept(GRID_RELAY);
				output.accept(ABILITY_DEVELOPER);
			})
			.build();

	private DshItems() {
	}

	private static Item blockItem(String path, Block block) {
		return Registry.register(BuiltInRegistries.ITEM,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path),
				new BlockItem(block, BLOCK_PROPERTIES));
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_blocks"), CITY_TAB);
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "power_grid"), POWER_TAB);
	}
}
