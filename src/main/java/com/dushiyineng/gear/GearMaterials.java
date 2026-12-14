package com.dushiyineng.gear;

import com.dushiyineng.Dushiyineng;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** 六套服装的护甲材质。护甲层贴图走 {@code textures/models/armor/<id>_layer_1.png}。 */
public final class GearMaterials {
	public static Holder<ArmorMaterial> SCHOOL;
	public static Holder<ArmorMaterial> SPORTS;
	public static Holder<ArmorMaterial> BUREAU;
	public static Holder<ArmorMaterial> LAB;
	public static Holder<ArmorMaterial> NIGHT;
	public static Holder<ArmorMaterial> PROTOTYPE;

	private GearMaterials() {
	}

	public static void init() {
		SCHOOL = register("school", 5, Map.of(
				ArmorItem.Type.HELMET, 1,
				ArmorItem.Type.CHESTPLATE, 3,
				ArmorItem.Type.LEGGINGS, 2,
				ArmorItem.Type.BOOTS, 1), 0.0F, 0.0F, Items.LEATHER);
		SPORTS = register("sports", 4, Map.of(
				ArmorItem.Type.HELMET, 1,
				ArmorItem.Type.CHESTPLATE, 3,
				ArmorItem.Type.LEGGINGS, 2,
				ArmorItem.Type.BOOTS, 1), 0.0F, 0.0F, Items.LEATHER);
		BUREAU = register("bureau", 18, Map.of(
				ArmorItem.Type.HELMET, 2,
				ArmorItem.Type.CHESTPLATE, 6,
				ArmorItem.Type.LEGGINGS, 5,
				ArmorItem.Type.BOOTS, 2), 1.0F, 0.05F, Items.IRON_INGOT);
		LAB = register("lab", 6, Map.of(
				ArmorItem.Type.HELMET, 1,
				ArmorItem.Type.CHESTPLATE, 3,
				ArmorItem.Type.LEGGINGS, 2,
				ArmorItem.Type.BOOTS, 1), 0.0F, 0.0F, Items.PAPER);
		NIGHT = register("night", 12, Map.of(
				ArmorItem.Type.HELMET, 2,
				ArmorItem.Type.CHESTPLATE, 4,
				ArmorItem.Type.LEGGINGS, 3,
				ArmorItem.Type.BOOTS, 1), 0.5F, 0.0F, Items.LEATHER);
		PROTOTYPE = register("prototype", 37, Map.of(
				ArmorItem.Type.HELMET, 3,
				ArmorItem.Type.CHESTPLATE, 8,
				ArmorItem.Type.LEGGINGS, 6,
				ArmorItem.Type.BOOTS, 3), 3.0F, 0.15F, Items.NETHERITE_INGOT);
	}

	private static Holder<ArmorMaterial> register(String name, int durability,
			Map<ArmorItem.Type, Integer> defense, float toughness, float knockback,
			Item repair) {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, name);
		ResourceKey<ArmorMaterial> key = ResourceKey.create(Registries.ARMOR_MATERIAL, id);
		Supplier<Ingredient> repairIngredient = () -> Ingredient.of(repair);
		ArmorMaterial material = new ArmorMaterial(defense, durability,
				SoundEvents.ARMOR_EQUIP_LEATHER, repairIngredient,
				List.of(new ArmorMaterial.Layer(id)), toughness, knockback);
		Registry.register(BuiltInRegistries.ARMOR_MATERIAL, key, material);
		return BuiltInRegistries.ARMOR_MATERIAL.getHolderOrThrow(key);
	}
}
