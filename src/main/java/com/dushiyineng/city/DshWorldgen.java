package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** 城市 feature 的注册入口。 */
public final class DshWorldgen {
	public static final Feature<NoneFeatureConfiguration> CITY_GRID = Registry.register(
			BuiltInRegistries.FEATURE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_grid"),
			new CityGridFeature(NoneFeatureConfiguration.CODEC));

	private DshWorldgen() {
	}

	public static void init() {
		// 类加载即注册。
	}
}
