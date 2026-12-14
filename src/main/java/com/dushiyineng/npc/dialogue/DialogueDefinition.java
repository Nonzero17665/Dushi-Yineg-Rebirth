package com.dushiyineng.npc.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * 一份对话树。节点用字符串 id 索引，允许回环（回到 root 是常见写法）。
 *
 * <p>构造时检查 start 与所有 {@code next} 引用，坏链在数据重载阶段就被拒绝，
 * 不会等到玩家点选项时才空指针。
 */
public record DialogueDefinition(String start, Map<String, DialogueNode> nodes) {
	public static final Codec<DialogueDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("start").forGetter(DialogueDefinition::start),
			Codec.unboundedMap(Codec.STRING, DialogueNode.CODEC).fieldOf("nodes")
					.forGetter(DialogueDefinition::nodes)
	).apply(instance, DialogueDefinition::new));

	public DialogueDefinition {
		start = start == null ? "" : start.trim();
		nodes = nodes == null ? Map.of() : Map.copyOf(nodes);
		if (start.isBlank()) {
			throw new IllegalArgumentException("对话缺少 start");
		}
		if (!nodes.containsKey(start)) {
			throw new IllegalArgumentException("对话 start 节点不存在：" + start);
		}
		for (Map.Entry<String, DialogueNode> entry : nodes.entrySet()) {
			for (DialogueOption option : entry.getValue().options()) {
				if (option.next().isPresent() && !nodes.containsKey(option.next().get())) {
					throw new IllegalArgumentException(
							"节点 " + entry.getKey() + " 指向不存在的节点：" + option.next().get());
				}
			}
		}
	}

	@Nullable
	public DialogueNode node(String id) {
		return nodes.get(id);
	}
}
