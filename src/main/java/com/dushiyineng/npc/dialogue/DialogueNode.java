package com.dushiyineng.npc.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 一个对话节点。{@code actions} 在进入节点时执行一次；{@code quests} 为 true 时，
 * 该节点会在静态选项后自动追加“可接/可交”的本 NPC 委托。
 */
public record DialogueNode(
		String text,
		List<DialogueOption> options,
		List<DialogueCondition> conditions,
		List<DialogueAction> actions,
		boolean quests
) {
	public static final Codec<DialogueNode> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("text", "").forGetter(DialogueNode::text),
			DialogueOption.CODEC.listOf().optionalFieldOf("options", List.of())
					.forGetter(DialogueNode::options),
			DialogueCondition.CODEC.listOf().optionalFieldOf("conditions", List.of())
					.forGetter(DialogueNode::conditions),
			DialogueAction.CODEC.listOf().optionalFieldOf("actions", List.of())
					.forGetter(DialogueNode::actions),
			Codec.BOOL.optionalFieldOf("quests", false).forGetter(DialogueNode::quests)
	).apply(instance, DialogueNode::new));

	public DialogueNode {
		text = text == null ? "" : text.trim();
		options = options == null ? List.of() : List.copyOf(options);
		conditions = conditions == null ? List.of() : List.copyOf(conditions);
		actions = actions == null ? List.of() : List.copyOf(actions);
	}
}
