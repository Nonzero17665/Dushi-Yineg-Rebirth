package com.dushiyineng.npc.enemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** 一条敌人掉落。chance 用 0～1 的小数。 */
public record EnemyDrop(ResourceLocation item, int min, int max, double chance) {
	public static final Codec<EnemyDrop> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.fieldOf("item").forGetter(EnemyDrop::item),
			Codec.intRange(1, 9999).optionalFieldOf("min", 1).forGetter(EnemyDrop::min),
			Codec.intRange(1, 9999).optionalFieldOf("max", 1).forGetter(EnemyDrop::max),
			Codec.doubleRange(0.0, 1.0).optionalFieldOf("chance", 1.0).forGetter(EnemyDrop::chance)
	).apply(instance, EnemyDrop::new));

	public EnemyDrop {
		if (max < min) {
			max = min;
		}
	}
}
