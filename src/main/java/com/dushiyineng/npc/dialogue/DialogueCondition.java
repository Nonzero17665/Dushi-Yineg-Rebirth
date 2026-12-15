package com.dushiyineng.npc.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;

/**
 * 对话条件。用一套通用字段而不是每个条件一个子类 —— 条件都是“短判断”，
 * 通用字段足够表达；真正需要复杂逻辑时再拆多态类型。
 *
 * <p>字段约定：
 * <ul>
 *   <li>{@code quest_state}：quest + state（available/active/claimable/completed/cooldown/locked）</li>
 *   <li>{@code grade_min} / {@code grade_max}：grade（0=E，5=S）</li>
 *   <li>{@code flag}：flag + value</li>
 *   <li>{@code rep_min}：faction + amount</li>
 *   <li>{@code item}：item + amount</li>
 *   <li>{@code permission}：permission（1=管理员，2=OP）</li>
 *   <li>{@code time}：state 为 day 或 night</li>
 *   <li>{@code assessed}：是否已经做过能力测定（value）</li>
 *   <li>{@code level_zero}：是否被制度认定为无能力者（value）</li>
 *   <li>{@code wanted_value}：通缉值下限（amount）</li>
 *   <li>{@code assessed_min} / {@code assessed_max}：登记等级（grade，0=E…5=S）</li>
 * </ul>
 */
public record DialogueCondition(
		String type,
		String quest,
		String state,
		String flag,
		String faction,
		String item,
		int grade,
		int amount,
		boolean value,
		int permission
) {
	private static final Set<String> TYPES = Set.of(
			"quest_state", "grade_min", "grade_max", "flag", "rep_min", "item", "permission", "time",
			"player_faction", "npc_attitude", "wanted", "assessed", "level_zero", "wanted_value",
			"assessed_min", "assessed_max");

	public static final Codec<DialogueCondition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("type").forGetter(DialogueCondition::type),
			Codec.STRING.optionalFieldOf("quest", "").forGetter(DialogueCondition::quest),
			Codec.STRING.optionalFieldOf("state", "").forGetter(DialogueCondition::state),
			Codec.STRING.optionalFieldOf("flag", "").forGetter(DialogueCondition::flag),
			Codec.STRING.optionalFieldOf("faction", "").forGetter(DialogueCondition::faction),
			Codec.STRING.optionalFieldOf("item", "").forGetter(DialogueCondition::item),
			Codec.intRange(0, 5).optionalFieldOf("grade", 0).forGetter(DialogueCondition::grade),
			Codec.intRange(0, 1_000_000).optionalFieldOf("amount", 1).forGetter(DialogueCondition::amount),
			Codec.BOOL.optionalFieldOf("value", true).forGetter(DialogueCondition::value),
			Codec.intRange(0, 4).optionalFieldOf("permission", 0).forGetter(DialogueCondition::permission)
	).apply(instance, DialogueCondition::new));

	public DialogueCondition {
		type = type == null ? "" : type.trim();
		if (!TYPES.contains(type)) {
			throw new IllegalArgumentException("未知对话条件类型：" + type);
		}
		quest = normalize(quest);
		state = normalize(state);
		flag = normalize(flag);
		faction = normalize(faction);
		item = normalize(item);
		switch (type) {
			case "quest_state" -> {
				if (quest.isBlank()) {
					throw new IllegalArgumentException("quest_state 缺少 quest");
				}
				if (!Set.of("available", "active", "claimable", "completed", "cooldown", "locked",
						"not_started").contains(state)) {
					throw new IllegalArgumentException("quest_state 的 state 非法：" + state);
				}
			}
			case "flag" -> {
				if (flag.isBlank()) {
					throw new IllegalArgumentException("flag 条件缺少 flag");
				}
			}
			case "rep_min" -> {
				if (faction.isBlank()) {
					throw new IllegalArgumentException("rep_min 缺少 faction");
				}
			}
			case "item" -> {
				if (item.isBlank()) {
					throw new IllegalArgumentException("item 条件缺少 item");
				}
			}
			case "time" -> {
				if (!"day".equals(state) && !"night".equals(state)) {
					throw new IllegalArgumentException("time 的 state 只能是 day/night");
				}
			}
			case "player_faction" -> {
				if (faction.isBlank()) {
					throw new IllegalArgumentException("player_faction 缺少 faction");
				}
			}
			case "npc_attitude" -> {
				if (!"friendly".equals(state) && !"neutral".equals(state) && !"hostile".equals(state)) {
					throw new IllegalArgumentException("npc_attitude 的 state 只能是 friendly/neutral/hostile");
				}
			}
			case "wanted" -> {
				if (faction.isBlank()) {
					throw new IllegalArgumentException("wanted 缺少 faction");
				}
			}
			default -> {
			}
		}
	}

	private static String normalize(String value) {
		return value == null ? "" : value.trim();
	}

	public static DialogueCondition quest(String quest, String state) {
		return new DialogueCondition("quest_state", quest, state, "", "", "", 0, 1, true, 0);
	}

	public static DialogueCondition gradeMin(int grade) {
		return new DialogueCondition("grade_min", "", "", "", "", "", grade, 1, true, 0);
	}

	public static DialogueCondition flag(String flag, boolean value) {
		return new DialogueCondition("flag", "", "", flag, "", "", 0, 1, value, 0);
	}

	public static DialogueCondition item(String item, int amount) {
		return new DialogueCondition("item", "", "", "", "", item, 0, amount, true, 0);
	}

	public static DialogueCondition time(String state) {
		return new DialogueCondition("time", "", state, "", "", "", 0, 1, true, 0);
	}

	public static DialogueCondition assessed(boolean value) {
		return new DialogueCondition("assessed", "", "", "", "", "", 0, 1, value, 0);
	}

	public static DialogueCondition levelZero(boolean value) {
		return new DialogueCondition("level_zero", "", "", "", "", "", 0, 1, value, 0);
	}

	public static DialogueCondition wantedAtLeast(int amount) {
		return new DialogueCondition("wanted_value", "", "", "", "", "", 0,
				Math.max(0, amount), true, 0);
	}

	public static DialogueCondition assessedAtLeast(int grade) {
		return new DialogueCondition("assessed_min", "", "", "", "", "", Math.max(0, Math.min(5, grade)),
				1, true, 0);
	}

	public static DialogueCondition assessedAtMost(int grade) {
		return new DialogueCondition("assessed_max", "", "", "", "", "", Math.max(0, Math.min(5, grade)),
				1, true, 0);
	}
}
