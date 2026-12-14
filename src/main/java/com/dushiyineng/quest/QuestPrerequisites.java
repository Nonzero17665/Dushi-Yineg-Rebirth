package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * 接取条件。个人评定是硬门槛；ability 限定异能；level_zero 限定无能力者专线；
 * completed 是前置委托。
 * 与"完成条件"分开：有些委托允许先接，但要求先完成别的委托才计入进度。
 */
public record QuestPrerequisites(int minGrade, Optional<ResourceLocation> ability,
		List<ResourceLocation> completed, boolean levelZero) {
	public static final QuestPrerequisites EMPTY =
			new QuestPrerequisites(0, Optional.empty(), List.of(), false);

	public static final Codec<QuestPrerequisites> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 5).optionalFieldOf("min_grade", 0).forGetter(QuestPrerequisites::minGrade),
			ResourceLocation.CODEC.optionalFieldOf("ability").forGetter(QuestPrerequisites::ability),
			ResourceLocation.CODEC.listOf().optionalFieldOf("completed", List.of())
					.forGetter(QuestPrerequisites::completed),
			// Level 0 专线：只有被测定为无能力者才看得到这些委托。
			Codec.BOOL.optionalFieldOf("level_zero", false).forGetter(QuestPrerequisites::levelZero)
	).apply(instance, QuestPrerequisites::new));

	public QuestPrerequisites {
		completed = completed == null ? List.of() : List.copyOf(completed);
	}
}
