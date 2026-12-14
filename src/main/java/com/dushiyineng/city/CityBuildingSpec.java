package com.dushiyineng.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * 城市建筑表的一行：模板 id + 所在 32×32 地块坐标。
 * 模板尺寸由 NBT 自己决定；footprint 是占用多少 32×32 地块（1 或 2）。
 * base_y 允许地铁等建筑向下延伸到地下；普通建筑保持 64。
 */
public record CityBuildingSpec(ResourceLocation template, int cellX, int cellZ, int footprint,
		int baseY) {
	public static final Codec<CityBuildingSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.fieldOf("template").forGetter(CityBuildingSpec::template),
			Codec.intRange(-64, 64).fieldOf("cell_x").forGetter(CityBuildingSpec::cellX),
			Codec.intRange(-64, 64).fieldOf("cell_z").forGetter(CityBuildingSpec::cellZ),
			Codec.intRange(1, 2).optionalFieldOf("footprint", 1).forGetter(CityBuildingSpec::footprint),
			Codec.intRange(0, 255).optionalFieldOf("base_y", CityGridFeature.BASE_Y)
					.forGetter(CityBuildingSpec::baseY)
	).apply(instance, CityBuildingSpec::new));

	public CityBuildingSpec(ResourceLocation template, int cellX, int cellZ) {
		this(template, cellX, cellZ, 1, CityGridFeature.BASE_Y);
	}

	public CityBuildingSpec(ResourceLocation template, int cellX, int cellZ, int footprint) {
		this(template, cellX, cellZ, footprint, CityGridFeature.BASE_Y);
	}
}
