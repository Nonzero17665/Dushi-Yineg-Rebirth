package com.dushiyineng.npc.enemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 每只敌人的 AI 性格参数；全部可选，缺省时保持「按技能表顺序出招、不防御」。
 *
 * <p>不加 {@code ai} 字段的旧数据完全兼容。
 *
 * @param guard          面对玩家施法时是否自动普通防御（AI 防御不吃完美窗口）
 * @param evade          面对玩家施法时是否优先用自带无敌帧/位移的防御技能闪避
 * @param guardTicks     一次自动防御持续多少 tick
 * @param guardCooldown  两次自动防御之间至少间隔多少 tick
 * @param preferredDistance 与目标保持的距离（格）；0 = 不保持距离，照常近战接近
 * @param skillWeights   技能 id → 权重（1～100）；写了权重表才启用随机选招
 */
public record EnemyAiProfile(
		boolean guard,
		boolean evade,
		int guardTicks,
		int guardCooldown,
		double preferredDistance,
		Map<ResourceLocation, Integer> skillWeights
) {
	public static final EnemyAiProfile DEFAULT = new EnemyAiProfile(false, false, 20, 80, 0.0D, Map.of());

	public static final Codec<EnemyAiProfile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("guard", false).forGetter(EnemyAiProfile::guard),
			Codec.BOOL.optionalFieldOf("evade", false).forGetter(EnemyAiProfile::evade),
			Codec.intRange(5, 100).optionalFieldOf("guard_ticks", 20).forGetter(EnemyAiProfile::guardTicks),
			Codec.intRange(0, 1200).optionalFieldOf("guard_cooldown", 80)
					.forGetter(EnemyAiProfile::guardCooldown),
			Codec.doubleRange(0.0D, 32.0D).optionalFieldOf("preferred_distance", 0.0D)
					.forGetter(EnemyAiProfile::preferredDistance),
			Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(1, 100))
					.optionalFieldOf("skill_weights", Map.of())
					.forGetter(EnemyAiProfile::skillWeights)
	).apply(instance, EnemyAiProfile::new));

	public EnemyAiProfile {
		guardTicks = Math.max(5, guardTicks);
		guardCooldown = Math.max(0, guardCooldown);
		preferredDistance = Math.max(0.0D, preferredDistance);
		skillWeights = skillWeights == null ? Map.of() : Map.copyOf(skillWeights);
	}
}
