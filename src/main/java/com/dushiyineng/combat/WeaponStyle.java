package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 手持武器分类。决定用哪一套动作、哪一种挥砍特效。
 *
 * <p>用物品标签判而不是 {@code instanceof}：以后加自定义武器只要把 id 写进
 * {@code data/dushiyineng/tags/item/*.json} 就生效，代码不动。
 *
 * <p>拿方块、食物这类"不是武器的东西"仍按空手算 —— 用拳头打，而不是给一块砖配一套挥砍。
 */
public enum WeaponStyle implements StringRepresentable {
	UNARMED("unarmed"),
	BLADE("blade"),
	BLUNT("blunt"),
	POLEARM("polearm");

	public static final Codec<WeaponStyle> CODEC = StringRepresentable.fromEnum(WeaponStyle::values);

	private static final TagKey<Item> BLADE_TAG = tag("blade");
	private static final TagKey<Item> BLUNT_TAG = tag("blunt");
	private static final TagKey<Item> POLEARM_TAG = tag("polearm");

	private final String id;

	WeaponStyle(String id) {
		this.id = id;
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	/**
	 * 按主手物品分类。
	 *
	 * <p>斧算利刃（挥砍手感更对），镐/锹/锄/锤算钝器，三叉戟算长柄。
	 */
	public static WeaponStyle of(ItemStack stack) {
		if (stack.isEmpty()) {
			return UNARMED;
		}
		if (stack.is(POLEARM_TAG) || stack.is(Items.TRIDENT)) {
			return POLEARM;
		}
		if (stack.is(BLADE_TAG) || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)) {
			return BLADE;
		}
		if (stack.is(BLUNT_TAG) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS)
				|| stack.is(ItemTags.HOES) || stack.is(ItemTags.MACE_ENCHANTABLE)) {
			return BLUNT;
		}
		return UNARMED;
	}

	/** 网络包按序号传，收端越界就退回空手，不因为一个坏字节崩掉渲染。 */
	public static WeaponStyle byOrdinal(int ordinal) {
		WeaponStyle[] values = values();
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : UNARMED;
	}

	private static TagKey<Item> tag(String path) {
		return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path));
	}
}
