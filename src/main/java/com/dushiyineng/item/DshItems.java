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

/**
 * 物品与创造模式分类。
 *
 * <p>城市建筑装饰已全部回归原版方块；城市类只保留广告牌作为可放置物品。
 * 传送门/电梯/公交站牌/车辆展示是内部功能方块，不进入创造物品栏，也不再作为建筑方块出现。
 */
public final class DshItems {
	private static final Item.Properties BLOCK_PROPERTIES = new Item.Properties();

	public static final Item CITY_BILLBOARD = blockItem("city_billboard", DshBlocks.CITY_BILLBOARD);
	public static final Item COMMUTER_TERMINAL = Registry.register(
			BuiltInRegistries.ITEM,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "commuter_terminal"),
			new CommuterTerminalItem(new Item.Properties().stacksTo(1)));
	public static final Item WIND_TURBINE = blockItem("wind_turbine", DshBlocks.WIND_TURBINE);
	public static final Item SOLAR_ARRAY = blockItem("solar_array", DshBlocks.SOLAR_ARRAY);
	public static final Item BATTERY_BANK = blockItem("battery_bank", DshBlocks.BATTERY_BANK);
	public static final Item GRID_RELAY = blockItem("grid_relay", DshBlocks.GRID_RELAY);
	public static final Item ABILITY_DEVELOPER = blockItem("ability_developer", DshBlocks.ABILITY_DEVELOPER);

	public static final CreativeModeTab CITY_TAB = FabricItemGroup.builder()
			.title(Component.literal("都市异能：新生 · 城市广告与建材"))
			.icon(() -> new ItemStack(DshBlocks.CITY_BILLBOARD))
			.displayItems((parameters, output) -> {
				output.accept(CITY_BILLBOARD);
				output.accept(COMMUTER_TERMINAL);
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
			.title(Component.literal("都市异能：新生 · 城市电网"))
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
