package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * NPC 的基础属性。任务发布者默认是“打不死但也不强”的模板；
 * 敌对/守卫 NPC 在数据里单独抬高。
 */
public record NpcStats(float health, float armor, float damage, float speed, float followRange) {
	public static final NpcStats DEFAULT = new NpcStats(40.0F, 4.0F, 3.0F, 0.28F, 16.0F);

	public static final Codec<NpcStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.floatRange(1.0F, 2048.0F).optionalFieldOf("health", 40.0F)
					.forGetter(NpcStats::health),
			Codec.floatRange(0.0F, 100.0F).optionalFieldOf("armor", 4.0F)
					.forGetter(NpcStats::armor),
			Codec.floatRange(0.0F, 2048.0F).optionalFieldOf("damage", 3.0F)
					.forGetter(NpcStats::damage),
			Codec.floatRange(0.01F, 2.0F).optionalFieldOf("speed", 0.28F)
					.forGetter(NpcStats::speed),
			Codec.floatRange(1.0F, 128.0F).optionalFieldOf("follow_range", 16.0F)
					.forGetter(NpcStats::followRange)
	).apply(instance, NpcStats::new));
}
