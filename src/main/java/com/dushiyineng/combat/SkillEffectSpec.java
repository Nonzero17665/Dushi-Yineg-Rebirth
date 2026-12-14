package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/**
 * 一条技能附带的原版状态效果。时长单位 tick，amplifier 0 = I 级。
 *
 * <p>复用原版效果：抗性、伤害吸收、缓慢、灼烧都有现成的同步与图标，
 * 不需要再造一套状态系统；等异能需要"层数/自定义资源"时再扩展。
 */
public record SkillEffectSpec(ResourceLocation id, int duration, int amplifier) {
	public static final Codec<SkillEffectSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.fieldOf("id").forGetter(SkillEffectSpec::id),
			Codec.intRange(1, 1200).fieldOf("duration").forGetter(SkillEffectSpec::duration),
			Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(SkillEffectSpec::amplifier)
	).apply(instance, SkillEffectSpec::new));
}
