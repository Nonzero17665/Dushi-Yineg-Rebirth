package com.dushiyineng.npc.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

/**
 * 一个可选项。{@code next} 指向下一个节点；{@code end} 为 true 时关闭对话；
 * 两者都没有时留在当前节点刷新。
 */
public record DialogueOption(
		String text,
		Optional<String> next,
		boolean end,
		List<DialogueCondition> conditions,
		List<DialogueAction> actions,
		int tone
) {
	public static final Codec<DialogueOption> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("text").forGetter(DialogueOption::text),
			Codec.STRING.optionalFieldOf("next").forGetter(DialogueOption::next),
			Codec.BOOL.optionalFieldOf("end", false).forGetter(DialogueOption::end),
			DialogueCondition.CODEC.listOf().optionalFieldOf("conditions", List.of())
					.forGetter(DialogueOption::conditions),
			DialogueAction.CODEC.listOf().optionalFieldOf("actions", List.of())
					.forGetter(DialogueOption::actions),
			Codec.intRange(0, 2).optionalFieldOf("tone", 0).forGetter(DialogueOption::tone)
	).apply(instance, DialogueOption::new));

	public DialogueOption {
		text = text == null ? "" : text.trim();
		if (text.isBlank()) {
			throw new IllegalArgumentException("对话选项不能为空");
		}
		next = next == null ? Optional.empty() : next.filter(value -> !value.isBlank());
		conditions = conditions == null ? List.of() : List.copyOf(conditions);
		actions = actions == null ? List.of() : List.copyOf(actions);
	}
}
