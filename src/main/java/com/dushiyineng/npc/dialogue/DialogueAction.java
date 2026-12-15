package com.dushiyineng.npc.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;

/**
 * 对话动作。只在服务端执行；客户端永远只发“选了第几项”。
 *
 * <p>字段约定：
 * <ul>
 *   <li>{@code accept_quest} / {@code claim_quest}：quest</li>
 *   <li>{@code give_item}：item + amount</li>
 *   <li>{@code set_flag}：flag + value</li>
 *   <li>{@code rep_add}：faction + amount（可为负）</li>
 *   <li>{@code assess}：做一次能力测定（结果推到行动栏）</li>
 *   <li>{@code enter_realm}：进入秘境，{@code target} 是秘境模板 id</li>
 *   <li>{@code heal}：无字段</li>
 *   <li>{@code message}：message，用行动栏提示</li>
 * </ul>
 */
public record DialogueAction(
		String type,
		String quest,
		String flag,
		String faction,
		String item,
		int amount,
		boolean value,
		String message,
		String target
) {
	private static final Set<String> TYPES = Set.of(
			"accept_quest", "claim_quest", "give_item", "set_flag", "rep_add", "join_faction",
			"open_shop", "heal", "message", "assess", "enter_realm");

	public static final Codec<DialogueAction> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("type").forGetter(DialogueAction::type),
			Codec.STRING.optionalFieldOf("quest", "").forGetter(DialogueAction::quest),
			Codec.STRING.optionalFieldOf("flag", "").forGetter(DialogueAction::flag),
			Codec.STRING.optionalFieldOf("faction", "").forGetter(DialogueAction::faction),
			Codec.STRING.optionalFieldOf("item", "").forGetter(DialogueAction::item),
			Codec.intRange(-1_000_000, 1_000_000).optionalFieldOf("amount", 1)
					.forGetter(DialogueAction::amount),
			Codec.BOOL.optionalFieldOf("value", true).forGetter(DialogueAction::value),
			Codec.STRING.optionalFieldOf("message", "").forGetter(DialogueAction::message),
			Codec.STRING.optionalFieldOf("target", "").forGetter(DialogueAction::target)
	).apply(instance, DialogueAction::new));

	public DialogueAction {
		type = type == null ? "" : type.trim();
		if (!TYPES.contains(type)) {
			throw new IllegalArgumentException("未知对话动作类型：" + type);
		}
		quest = normalize(quest);
		flag = normalize(flag);
		faction = normalize(faction);
		item = normalize(item);
		message = normalize(message);
		target = normalize(target);
		switch (type) {
			case "accept_quest", "claim_quest" -> {
				if (quest.isBlank()) {
					throw new IllegalArgumentException(type + " 缺少 quest");
				}
			}
			case "give_item" -> {
				if (item.isBlank()) {
					throw new IllegalArgumentException("give_item 缺少 item");
				}
			}
			case "set_flag" -> {
				if (flag.isBlank()) {
					throw new IllegalArgumentException("set_flag 缺少 flag");
				}
			}
			case "rep_add", "join_faction" -> {
				if (faction.isBlank()) {
					throw new IllegalArgumentException(type + " 缺少 faction");
				}
			}
			case "message" -> {
				if (message.isBlank()) {
					throw new IllegalArgumentException("message 动作缺少 message");
				}
			}
			case "enter_realm" -> {
				if (target.isBlank()) {
					throw new IllegalArgumentException("enter_realm 缺少 target");
				}
			}
			default -> {
			}
		}
	}

	private static String normalize(String value) {
		return value == null ? "" : value.trim();
	}

	public static DialogueAction acceptQuest(String quest) {
		return new DialogueAction("accept_quest", quest, "", "", "", 1, true, "", "");
	}

	public static DialogueAction claimQuest(String quest) {
		return new DialogueAction("claim_quest", quest, "", "", "", 1, true, "", "");
	}

	public static DialogueAction giveItem(String item, int amount) {
		return new DialogueAction("give_item", "", "", "", item, amount, true, "", "");
	}

	public static DialogueAction setFlag(String flag, boolean value) {
		return new DialogueAction("set_flag", "", flag, "", "", 1, value, "", "");
	}

	public static DialogueAction repAdd(String faction, int amount) {
		return new DialogueAction("rep_add", "", "", faction, "", amount, true, "", "");
	}

	public static DialogueAction joinFaction(String faction) {
		return new DialogueAction("join_faction", "", "", faction, "", 1, true, "", "");
	}

	public static DialogueAction assess() {
		return new DialogueAction("assess", "", "", "", "", 1, true, "", "");
	}

	public static DialogueAction enterRealm(String template) {
		return new DialogueAction("enter_realm", "", "", "", "", 1, true, "", template);
	}
}
