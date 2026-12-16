package com.dushiyineng.quest;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.npc.NpcTable;
import com.dushiyineng.npc.faction.FactionTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 委托的引用检查。
 *
 * <p>编解码只能保证「字段形状对」，保证不了「引用的 id 真的存在」。一个拼错的技能 id
 * 会让玩家拿到永远做不完的委托，而这种错误不会在加载期报出来 —— 只能在这里拦。
 */
public final class QuestReferenceCheck {
	private QuestReferenceCheck() {
	}

	public static int run(ResourceLocation id, QuestDefinition quest) {
		return run(id, quest, true);
	}

	/** @param verbose false 时只数错误、不写日志（负向对照用） */
	public static int run(ResourceLocation id, QuestDefinition quest, boolean verbose) {
		int errors = 0;
		if (quest.giver().isPresent() && FactionTable.get().get(quest.giver().get()) == null) {
			errors++;
			Dushiyineng.LOGGER.error("[questtest] {} 的发布阵营不存在：{}", id, quest.giver().get());
		}
		if (quest.turnIn().isPresent() && FactionTable.get().get(quest.turnIn().get()) == null) {
			errors++;
			Dushiyineng.LOGGER.error("[questtest] {} 的交付阵营不存在：{}", id, quest.turnIn().get());
		}
		for (QuestObjective objective : quest.objectives()) {
			errors += checkObjective(id, objective, verbose);
		}
		for (QuestReward reward : quest.rewards()) {
			errors += checkReward(id, reward, verbose);
		}
		return errors;
	}

	private static int checkObjective(ResourceLocation id, QuestObjective objective, boolean verbose) {
		String target = objective.target();
		switch (objective.type()) {
			case SKILL -> {
				ResourceLocation parsed = parse(target);
				if (parsed == null || SkillTable.get().get(parsed) == null) {
					return fail(verbose, id, "技能目标", target);
				}
			}
			case ITEM -> {
				ResourceLocation parsed = parse(target);
				if (parsed == null || !BuiltInRegistries.ITEM.containsKey(parsed)) {
					return fail(verbose, id, "物品目标", target);
				}
			}
			case KILL -> {
				ResourceLocation parsed = parse(target);
				if (!"*".equals(target)
						&& (parsed == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(parsed))) {
					return fail(verbose, id, "击杀目标", target);
				}
			}
			case INTERACT -> {
				ResourceLocation parsed = parse(target);
				if (parsed == null || !BuiltInRegistries.BLOCK.containsKey(parsed)) {
					return fail(verbose, id, "交互方块", target);
				}
			}
			case TALK_TO -> {
				ResourceLocation parsed = parse(target);
				if (target.startsWith("tag:")) {
					if (FactionTable.get().get(target.substring(4)) == null) {
						return fail(verbose, id, "对话阵营标签", target);
					}
				} else if (parsed == null || NpcTable.get().get(parsed) == null) {
					return fail(verbose, id, "对话 NPC", target);
				}
			}
			case COORDS -> {
				String[] parts = target.split(",");
				if (parts.length != 3) {
					return fail(verbose, id, "坐标格式", target);
				}
				for (String part : parts) {
					try {
						Double.parseDouble(part.trim());
					} catch (NumberFormatException exception) {
						return fail(verbose, id, "坐标数字", target);
					}
				}
			}
			default -> {
			}
		}
		return 0;
	}

	/** 解析 id；非法格式返回 null，不抛异常 —— 坐标串也会走到这里之外的检查。 */
	private static ResourceLocation parse(String raw) {
		try {
			return raw.contains(":") ? ResourceLocation.tryParse(raw)
					: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, raw);
		} catch (RuntimeException exception) {
			return null;
		}
	}

	private static int checkReward(ResourceLocation id, QuestReward reward, boolean verbose) {
		switch (reward.type()) {
			case SKILL -> {
				ResourceLocation skill = ResourceLocation.tryParse(reward.value());
				if (skill == null || SkillTable.get().get(skill) == null) {
					return fail(verbose, id, "技能奖励", reward.value());
				}
			}
			case REPUTATION -> {
				if (FactionTable.get().get(reward.value()) == null) {
					return fail(verbose, id, "声望奖励阵营", reward.value());
				}
			}
			default -> {
			}
		}
		return 0;
	}

	private static int fail(boolean verbose, ResourceLocation id, String what, String value) {
		if (verbose) {
			Dushiyineng.LOGGER.error("[questtest] {} 的{}不存在：{}", id, what, value);
		}
		return 1;
	}
}
