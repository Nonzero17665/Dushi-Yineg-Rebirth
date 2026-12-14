package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import org.jetbrains.annotations.Nullable;

/** 技能的两类状态效果：起手挂给自己，命中挂给目标。 */
public record SkillEffectPack(@Nullable SkillEffectSpec self, @Nullable SkillEffectSpec hit) {
	public static final SkillEffectPack EMPTY = new SkillEffectPack(null, null);

	public static final Codec<SkillEffectPack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SkillEffectSpec.CODEC.optionalFieldOf("self")
					.forGetter(s -> Optional.ofNullable(s.self())),
			SkillEffectSpec.CODEC.optionalFieldOf("hit")
					.forGetter(s -> Optional.ofNullable(s.hit()))
	).apply(instance, (self, hit) -> new SkillEffectPack(self.orElse(null), hit.orElse(null))));
}
