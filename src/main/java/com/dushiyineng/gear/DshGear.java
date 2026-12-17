package com.dushiyineng.gear;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityRarity;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;

/**
 * 装备内容表。
 *
 * <p>E～S 武器 17 把、6 套服装 24 件、随身饰品 21 件、材料 7 种。
 * 所有数值都在这里显式写出，避免再从 JSON 读一层导致“看物品看不出定位”。
 */
public final class DshGear {
	private static final List<Item> ALL = new ArrayList<>();
	private static final String NECKLACE = "chest/necklace";
	private static final String RING = "hand/ring";
	private static final String FACE = "head/face";
	private static final String BELT = "legs/belt";

	public static Item TRAINING_WOOD_SWORD;
	public static Item ALUMINUM_BAT;
	public static Item FOLDING_UMBRELLA;
	public static Item BAMBOO_SWORD;
	public static Item RIOT_BATON;
	public static Item LONG_UMBRELLA;
	public static Item CARBON_BATON;
	public static Item PIEZO_BLADE;
	public static Item MEMORY_POLE;
	public static Item REFLEX_BLADE;
	public static Item STUN_BATON;
	public static Item SUPPRESSOR_ROD;
	public static Item HIGHFREQ_BLADE;
	public static Item INERTIA_LANCE;
	public static Item GRAVITY_HAMMER;
	public static Item PHASE_BLADE;
	public static Item ZERO_LANCE;

	public static Item SCHOOL_BERET;
	public static Item SCHOOL_BLAZER;
	public static Item SCHOOL_TROUSERS;
	public static Item SCHOOL_LOAFERS;
	public static Item SPORTS_HEADBAND;
	public static Item SPORTS_JACKET;
	public static Item SPORTS_PANTS;
	public static Item SPORTS_SHOES;
	public static Item BUREAU_HELMET;
	public static Item BUREAU_VEST;
	public static Item BUREAU_PANTS;
	public static Item BUREAU_BOOTS;
	public static Item LAB_GOGGLES;
	public static Item LAB_COAT;
	public static Item LAB_PANTS;
	public static Item LAB_SHOES;
	public static Item NIGHT_MASK;
	public static Item NIGHT_JACKET;
	public static Item NIGHT_PANTS;
	public static Item NIGHT_BOOTS;
	public static Item PROTOTYPE_CIRCLET;
	public static Item PROTOTYPE_SUIT;
	public static Item PROTOTYPE_GREAVES;
	public static Item PROTOTYPE_BOOTS;

	public static Item STUDENT_ID;
	public static Item CLUB_CARD;
	public static Item BUREAU_TEMP_BADGE;
	public static Item BUREAU_BADGE;
	public static Item COUNCIL_BLACKCARD;
	public static Item SPORTS_BAND;
	public static Item ENERGY_BAND;
	public static Item PIEZO_BAND;
	public static Item SUPPRESSOR_CUFF;
	public static Item PHASE_ANCHOR;
	public static Item ZERO_CORE;
	public static Item NOISE_CANCEL;
	public static Item CLUB_HEADSET;
	public static Item TACTICAL_HEADSET;
	public static Item SONAR_STUD;
	public static Item OBSERVER_EARRING;
	public static Item OMAMORI;
	public static Item METAL_TAG;
	public static Item CRYSTAL_PENDANT;
	public static Item COUNTER_CHARM;
	public static Item DISTRICT_PASS;

	public static Item ESPER_CRYSTAL;
	public static Item CARBON_FIBER;
	public static Item MEMORY_ALLOY;
	public static Item PIEZO_CERAMIC;
	public static Item SUPPRESSOR_FIBER;
	public static Item PHASE_SHARD;
	public static Item BLACK_MARKET_MODULE;

	public static CreativeModeTab GEAR_TAB;

	private DshGear() {
	}

	public static void init() {
		GearMaterials.init();
		registerWeapons();
		registerArmor();
		registerTrinkets();
		registerMaterials();
		GEAR_TAB = FabricItemGroup.builder()
				.title(Component.literal("都市异能：新生 · 装备"))
				.icon(() -> new ItemStack(PHASE_BLADE))
				.displayItems((parameters, output) -> {
					for (Item item : ALL) {
						output.accept(item);
					}
				})
				.build();
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "gear"), GEAR_TAB);
	}

	private static void registerWeapons() {
		TRAINING_WOOD_SWORD = weapon("training_wood_sword", Tiers.WOOD, 4, -2.2F,
				p(GearKind.WEAPON, AbilityRarity.E).costReduction(0.02F).build());
		ALUMINUM_BAT = weapon("aluminum_bat", Tiers.STONE, 5, -2.6F,
				p(GearKind.WEAPON, AbilityRarity.E).skillPower(0.01F).build());
		FOLDING_UMBRELLA = weapon("folding_umbrella", Tiers.WOOD, 4, -2.0F,
				p(GearKind.WEAPON, AbilityRarity.E).guardCostReduction(0.03F).build());
		BAMBOO_SWORD = weapon("bamboo_sword", Tiers.IRON, 6, -2.2F,
				p(GearKind.WEAPON, AbilityRarity.D).costReduction(0.03F).cooldownReduction(0.02F).build());
		RIOT_BATON = weapon("riot_baton", Tiers.IRON, 5, -2.0F,
				p(GearKind.WEAPON, AbilityRarity.D).guardCostReduction(0.04F).guardWindow(1).build());
		LONG_UMBRELLA = weapon("long_umbrella", Tiers.IRON, 5, -2.5F,
				p(GearKind.WEAPON, AbilityRarity.D).skillPower(0.02F).build());
		CARBON_BATON = weapon("carbon_baton", Tiers.IRON, 6, -1.8F,
				p(GearKind.WEAPON, AbilityRarity.C).cooldownReduction(0.03F).costReduction(0.02F).build());
		PIEZO_BLADE = weapon("piezo_blade", Tiers.IRON, 7, -2.2F,
				p(GearKind.WEAPON, AbilityRarity.C).skillPower(0.05F).build());
		MEMORY_POLE = weapon("memory_pole", Tiers.IRON, 7, -2.4F,
				p(GearKind.WEAPON, AbilityRarity.C).guardCostReduction(0.05F).guardWindow(1).build());
		REFLEX_BLADE = weapon("reflex_blade", Tiers.DIAMOND, 8, -2.0F,
				p(GearKind.WEAPON, AbilityRarity.B).skillPower(0.07F).reputation(-0.05F).build());
		STUN_BATON = weapon("stun_baton", Tiers.DIAMOND, 7, -1.8F,
				p(GearKind.WEAPON, AbilityRarity.B).guardWindow(2).guardCostReduction(0.06F).build());
		SUPPRESSOR_ROD = weapon("suppressor_rod", Tiers.DIAMOND, 7, -2.1F,
				p(GearKind.WEAPON, AbilityRarity.B).skillPower(0.06F)
						.passive("gear.passive.suppressor").build());
		HIGHFREQ_BLADE = weapon("highfreq_blade", Tiers.NETHERITE, 9, -2.0F,
				p(GearKind.WEAPON, AbilityRarity.A).skillPower(0.11F).build());
		INERTIA_LANCE = weapon("inertia_lance", Tiers.NETHERITE, 8, -2.6F,
				p(GearKind.WEAPON, AbilityRarity.A).skillPower(0.08F).movement(-0.02F).build());
		GRAVITY_HAMMER = weapon("gravity_hammer", Tiers.NETHERITE, 10, -2.8F,
				p(GearKind.WEAPON, AbilityRarity.A).skillPower(0.09F).movement(-0.03F).build());
		PHASE_BLADE = weapon("phase_blade", Tiers.NETHERITE, 11, -1.9F,
				p(GearKind.WEAPON, AbilityRarity.S).skillPower(0.12F).cooldownReduction(0.03F).build());
		ZERO_LANCE = weapon("zero_lance", Tiers.NETHERITE, 12, -2.5F,
				p(GearKind.WEAPON, AbilityRarity.S).skillPower(0.14F).movement(0.02F).build());
	}

	private static void registerArmor() {
		SCHOOL_BERET = armor("school_beret", GearMaterials.SCHOOL, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.E).set("school").energyRegen(0.01F).build());
		SCHOOL_BLAZER = armor("school_blazer", GearMaterials.SCHOOL, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.D).set("school").energyMax(0.01F).energyRegen(0.01F).build());
		SCHOOL_TROUSERS = armor("school_trousers", GearMaterials.SCHOOL, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.D).set("school").skillPower(0.01F).build());
		SCHOOL_LOAFERS = armor("school_loafers", GearMaterials.SCHOOL, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.E).set("school").movement(0.01F).build());

		SPORTS_HEADBAND = armor("sports_headband", GearMaterials.SPORTS, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.D).set("sports").movement(0.01F).build());
		SPORTS_JACKET = armor("sports_jacket", GearMaterials.SPORTS, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.C).set("sports").energyRegen(0.01F).build());
		SPORTS_PANTS = armor("sports_pants", GearMaterials.SPORTS, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.C).set("sports").dodge(0.2F).build());
		SPORTS_SHOES = armor("sports_shoes", GearMaterials.SPORTS, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.D).set("sports").movement(0.02F).build());

		BUREAU_HELMET = armor("bureau_helmet", GearMaterials.BUREAU, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.B).set("bureau").guardCostReduction(0.01F).build());
		BUREAU_VEST = armor("bureau_vest", GearMaterials.BUREAU, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.B).set("bureau").damageReduction(0.01F).guardWindow(1).build());
		BUREAU_PANTS = armor("bureau_pants", GearMaterials.BUREAU, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.B).set("bureau").energyMax(0.01F).build());
		BUREAU_BOOTS = armor("bureau_boots", GearMaterials.BUREAU, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.B).set("bureau").guardCostReduction(0.01F).build());

		LAB_GOGGLES = armor("lab_goggles", GearMaterials.LAB, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.B).set("lab").skillPower(0.02F).build());
		LAB_COAT = armor("lab_coat", GearMaterials.LAB, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.A).set("lab").skillPower(0.03F).energyMax(0.02F).build());
		LAB_PANTS = armor("lab_pants", GearMaterials.LAB, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.B).set("lab").energyRegen(0.02F).build());
		LAB_SHOES = armor("lab_shoes", GearMaterials.LAB, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.B).set("lab").costReduction(0.02F).build());

		NIGHT_MASK = armor("night_mask", GearMaterials.NIGHT, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.B).set("night").cooldownReduction(0.01F).build());
		NIGHT_JACKET = armor("night_jacket", GearMaterials.NIGHT, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.B).set("night").skillPower(0.02F).reputation(-0.02F).build());
		NIGHT_PANTS = armor("night_pants", GearMaterials.NIGHT, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.B).set("night").costReduction(0.02F).build());
		NIGHT_BOOTS = armor("night_boots", GearMaterials.NIGHT, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.B).set("night").movement(0.01F).build());

		PROTOTYPE_CIRCLET = armor("prototype_circlet", GearMaterials.PROTOTYPE, ArmorItem.Type.HELMET,
				p(GearKind.ARMOR, AbilityRarity.S).set("prototype").energyMax(0.02F).build());
		PROTOTYPE_SUIT = armor("prototype_suit", GearMaterials.PROTOTYPE, ArmorItem.Type.CHESTPLATE,
				p(GearKind.ARMOR, AbilityRarity.S).set("prototype").damageReduction(0.02F).skillPower(0.03F).build());
		PROTOTYPE_GREAVES = armor("prototype_greaves", GearMaterials.PROTOTYPE, ArmorItem.Type.LEGGINGS,
				p(GearKind.ARMOR, AbilityRarity.S).set("prototype").damageReduction(0.01F).energyRegen(0.02F).build());
		PROTOTYPE_BOOTS = armor("prototype_boots", GearMaterials.PROTOTYPE, ArmorItem.Type.BOOTS,
				p(GearKind.ARMOR, AbilityRarity.S).set("prototype").movement(0.02F).dodge(0.25F).build());
	}

	private static void registerTrinkets() {
		STUDENT_ID = trinket("student_id", NECKLACE, "证件",
				p(GearKind.TRINKET, AbilityRarity.E).set("school").reputation(0.05F).build());
		CLUB_CARD = trinket("club_card", NECKLACE, "证件",
				p(GearKind.TRINKET, AbilityRarity.D).set("school").energyRegen(0.02F).reputation(0.02F).build());
		BUREAU_TEMP_BADGE = trinket("bureau_temp_badge", NECKLACE, "证件",
				p(GearKind.TRINKET, AbilityRarity.C).set("bureau").reputation(0.03F).guardCostReduction(0.02F).build());
		BUREAU_BADGE = trinket("bureau_badge", NECKLACE, "证件",
				p(GearKind.TRINKET, AbilityRarity.B).set("bureau").reputation(0.08F).guardCostReduction(0.03F)
						.energyMax(0.02F).build());
		COUNCIL_BLACKCARD = trinket("council_blackcard", NECKLACE, "证件",
				p(GearKind.TRINKET, AbilityRarity.S).reputation(0.15F).costReduction(0.03F).build());

		SPORTS_BAND = trinket("sports_band", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.E).set("sports").movement(0.02F).build());
		ENERGY_BAND = trinket("energy_band", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.D).energyMax(0.03F).energyRegen(0.02F).build());
		PIEZO_BAND = trinket("piezo_band", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.C).costReduction(0.03F).skillPower(0.02F).build());
		SUPPRESSOR_CUFF = trinket("suppressor_cuff", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.B).set("bureau").damageReduction(0.03F).energyRegen(-0.02F).build());
		PHASE_ANCHOR = trinket("phase_anchor", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.A).dodge(0.5F).cooldownReduction(0.02F).build());
		ZERO_CORE = trinket("zero_core", RING, "腕带",
				p(GearKind.TRINKET, AbilityRarity.S).set("prototype").energyMax(0.05F).costReduction(0.04F)
						.energyRegen(0.03F).build());

		NOISE_CANCEL = trinket("noise_cancel", FACE, "耳机",
				p(GearKind.TRINKET, AbilityRarity.E).damageReduction(0.01F).build());
		CLUB_HEADSET = trinket("club_headset", FACE, "耳机",
				p(GearKind.TRINKET, AbilityRarity.D).set("school").cooldownReduction(0.02F).build());
		TACTICAL_HEADSET = trinket("tactical_headset", FACE, "耳机",
				p(GearKind.TRINKET, AbilityRarity.C).set("bureau").cooldownReduction(0.03F).energyRegen(0.01F).build());
		SONAR_STUD = trinket("sonar_stud", FACE, "耳机",
				p(GearKind.TRINKET, AbilityRarity.B).skillPower(0.02F).cooldownReduction(0.02F).build());
		OBSERVER_EARRING = trinket("observer_earring", FACE, "耳机",
				p(GearKind.TRINKET, AbilityRarity.S).cooldownReduction(0.04F).energyMax(0.03F).build());

		OMAMORI = trinket("omamori", BELT, "挂饰",
				p(GearKind.TRINKET, AbilityRarity.E).damageReduction(0.02F).build());
		METAL_TAG = trinket("metal_tag", BELT, "挂饰",
				p(GearKind.TRINKET, AbilityRarity.D).energyMax(0.02F).build());
		CRYSTAL_PENDANT = trinket("crystal_pendant", BELT, "挂饰",
				p(GearKind.TRINKET, AbilityRarity.C).skillPower(0.03F).build());
		COUNTER_CHARM = trinket("counter_charm", BELT, "挂饰",
				p(GearKind.TRINKET, AbilityRarity.A).set("bureau").damageReduction(0.04F).build());
		DISTRICT_PASS = trinket("district_pass", BELT, "挂饰",
				p(GearKind.TRINKET, AbilityRarity.S).reputation(0.10F).energyMax(0.03F).movement(0.02F).build());
	}

	private static void registerMaterials() {
		ESPER_CRYSTAL = material("esper_crystal", "gear.material.desc.esper_crystal");
		CARBON_FIBER = material("carbon_fiber", "gear.material.desc.carbon_fiber");
		MEMORY_ALLOY = material("memory_alloy", "gear.material.desc.memory_alloy");
		PIEZO_CERAMIC = material("piezo_ceramic", "gear.material.desc.piezo_ceramic");
		SUPPRESSOR_FIBER = material("suppressor_fiber", "gear.material.desc.suppressor_fiber");
		PHASE_SHARD = material("phase_shard", "gear.material.desc.phase_shard");
		BLACK_MARKET_MODULE = material("black_market_module", "gear.material.desc.black_market_module");
	}

	private static GearProfile.Builder p(GearKind kind, AbilityRarity rarity) {
		return GearProfile.builder(kind, rarity);
	}

	private static Item weapon(String id, net.minecraft.world.item.Tier tier, int damage, float speed,
			GearProfile profile) {
		DshWeaponItem item = new DshWeaponItem(tier, damage, speed, profile);
		register(id, item);
		return item;
	}

	private static Item armor(String id, net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> material,
			ArmorItem.Type type, GearProfile profile) {
		DshArmorItem item = new DshArmorItem(material, type, profile);
		register(id, item);
		return item;
	}

	private static Item trinket(String id, String slot, String slotLabel, GearProfile profile) {
		DshTrinketItem item = new DshTrinketItem(profile.withSlot(slot), slotLabel);
		register(id, item);
		return item;
	}

	private static Item material(String id, String tooltipKey) {
		DshMaterialItem item = new DshMaterialItem(tooltipKey);
		register(id, item);
		return item;
	}

	/** 全部装备，按注册顺序。客户端给武器绑 geo 渲染器时用。 */
	public static List<Item> all() {
		return List.copyOf(ALL);
	}

	public static List<Item> armorItems() {
		List<Item> result = new ArrayList<>();
		for (Item item : ALL) {
			GearProfile profile = GearStats.of(item);
			if (profile != null && profile.kind() == GearKind.ARMOR) {
				result.add(item);
			}
		}
		return result;
	}

	public static List<Item> trinkets() {
		List<Item> result = new ArrayList<>();
		for (Item item : ALL) {
			GearProfile profile = GearStats.of(item);
			if (profile != null && profile.kind() == GearKind.TRINKET) {
				result.add(item);
			}
		}
		return result;
	}

	private static void register(String id, Item item) {
		Registry.register(BuiltInRegistries.ITEM,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, id), item);
		ALL.add(item);
	}
}
