package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 能力测定。
 *
 * <p>这是"学园都市"那层制度的核心动作：<b>社会每隔一段时间重新确认一次你值多少</b>。
 * 它不给你战力，只给你一个位置 —— 位置决定谁能接什么委托、哪个 NPC 用什么语气跟你说话、
 * 你能不能进某个区域。
 *
 * <p>三条设计约束：
 * <ol>
 *   <li><b>测定 ≠ 升级</b>。个人评定的成长仍然靠实战（{@link AwakeningService#onSkillUsed}），
 *       测定只是把它"登记在案"。所以重复测定不会刷分。</li>
 *   <li><b>未觉醒就是 Level 0</b>。不是"还没玩到"，而是一种被制度承认的身份 ——
 *       你仍能走武道路线，但登记表上写的是"无能力者"。</li>
 *   <li><b>有冷却</b>。测定结果要沉淀，不能站在柜台前一秒一次。</li>
 * </ol>
 */
public final class AssessmentService {
	/** 两次测定之间的间隔。现实里是"每月一次"，这里是 10 分钟。 */
	public static final int COOLDOWN_TICKS = 20 * 60 * 10;

	public enum Outcome {
		/** 已登记，等级与上次相同。 */
		UNCHANGED,
		/** 已登记，等级比上次高。 */
		UPGRADED,
		/** 已登记，等级比上次低（退化只会发生在被通缉/掉级时）。 */
		DOWNGRADED,
		/** 未觉醒：登记为 Level 0（无能力者）。 */
		UNPOWERED,
		/** 还在冷却里。 */
		COOLDOWN,
		/** 没觉醒但已登记过 Level 0，且这次仍然没觉醒。 */
		STILL_UNPOWERED
	}

	public record Result(Outcome outcome, int grade, int previousGrade, long nextAllowedAt) {
		public String describe() {
			String label = label(grade);
			return switch (outcome) {
				case UNPOWERED -> "测定结果：Level 0（无能力者）。登记在案。";
				case STILL_UNPOWERED -> "测定结果：仍是 Level 0。没有变化。";
				case UPGRADED -> "测定结果：" + label + "（上次 " + label(previousGrade) + "）。";
				case DOWNGRADED -> "测定结果：" + label + "（上次 " + label(previousGrade) + "，下调）。";
				case UNCHANGED -> "测定结果：" + label + "（与上次一致）。";
				case COOLDOWN -> "本月已经测过了。";
			};
		}
	}

	private AssessmentService() {
	}

	/** 个人评定 0～5 的公开名称。Level 0 是特例：它不占个人评定，而是"没有评定"。 */
	public static String label(int grade) {
		return switch (grade) {
			case 0 -> "E 级";
			case 1 -> "D 级";
			case 2 -> "C 级";
			case 3 -> "B 级";
			case 4 -> "A 级";
			default -> "S 级";
		};
	}

	/** 还没测过 / 冷却是否已过。 */
	public static boolean ready(ServerPlayer player, long gameTime) {
		AbilityState state = player.getAttachedOrCreate(DshAttachments.ABILITY);
		return gameTime >= state.nextAssessAt();
	}

	public static long cooldownLeft(ServerPlayer player, long gameTime) {
		long left = player.getAttachedOrCreate(DshAttachments.ABILITY).nextAssessAt() - gameTime;
		return Math.max(0L, left);
	}

	/**
	 * 做一次测定。
	 *
	 * <p>冷却中返回 {@link Outcome#COOLDOWN} 且不改任何状态 —— 调用方据此决定要不要提示玩家。
	 */
	public static Result assess(ServerPlayer player, boolean ignoreCooldown) {
		AbilityState state = player.getAttachedOrCreate(DshAttachments.ABILITY);
		long now = player.level().getGameTime();
		if (!ignoreCooldown && !ready(player, now)) {
			return new Result(Outcome.COOLDOWN, state.assessedGrade(), state.assessedGrade(),
					state.nextAssessAt());
		}

		int previous = state.assessedGrade();

		if (!state.isAwakened()) {
			// 未觉醒 → Level 0。第一次登记与"再次确认为 Level 0"分开，方便对话写不同台词。
			state.markAssessed(-1, now + COOLDOWN_TICKS);
			Outcome outcome = previous == AbilityState.UNASSESSED
					? Outcome.UNPOWERED : Outcome.STILL_UNPOWERED;
			push(player, state);
			Dushiyineng.LOGGER.info("[assess] {} → Level 0", player.getGameProfile().getName());
			return new Result(outcome, -1, previous, state.nextAssessAt());
		}

		int grade = state.grade();
		state.markAssessed(grade, now + COOLDOWN_TICKS);
		Outcome outcome = previous == AbilityState.UNASSESSED ? Outcome.UNCHANGED
				: grade > previous ? Outcome.UPGRADED
				: grade < previous ? Outcome.DOWNGRADED
				: Outcome.UNCHANGED;
		push(player, state);
		Dushiyineng.LOGGER.info("[assess] {} → {}（上次 {}）", player.getGameProfile().getName(),
				label(grade), previous < 0 ? "Level 0" : label(previous));
		return new Result(outcome, grade, previous, state.nextAssessAt());
	}

	/**
	 * 测定的申报材料。给面板/命令展示"你现在评的是哪一档、依据是什么"。
	 *
	 * <p>刻意只输出玩家已经知道的东西（评定、异能稀有度、已学技能数），不吐数值权重 ——
	 * 面板可以给情报，但不能变成攻略表。
	 */
	public static List<String> report(ServerPlayer player) {
		AbilityState state = player.getAttachedOrCreate(DshAttachments.ABILITY);
		String assessed = state.assessedGrade() == AbilityState.UNASSESSED ? "未测定"
				: state.assessedGrade() < 0 ? "Level 0（无能力者）"
				: label(state.assessedGrade());
		AbilityType type = state.isAwakened() ? AbilityTable.get().get(state.abilityId()) : null;
		String ability = type == null ? "未觉醒"
				: type.rarity().getSerializedName().toUpperCase() + " 级异能";
		int known = LoadoutService.of(player).known().size();
		return List.of(
				"登记等级：" + assessed,
				"异能：" + ability,
				"实战评定：" + (state.isAwakened() ? label(state.grade()) : "—"),
				"已掌握技能：" + known + " 项");
	}

	private static void push(ServerPlayer player, AbilityState state) {
		DshNetworking.sendAbility(player, state);
	}

	/** 对话动作的入口：跑一次测定并把结果推到行动栏。 */
	public static Result assessAndNotify(ServerPlayer player) {
		Result result = assess(player, false);
		player.displayClientMessage(Component.literal(result.describe()), false);
		if (result.outcome() == Outcome.UPGRADED || result.outcome() == Outcome.DOWNGRADED) {
			player.sendSystemMessage(Component.literal("【测定】" + result.describe()));
		}
		return result;
	}

	/** 判定玩家是否属于"被制度认定的无能力者"。对话条件与任务前置都读这一条。 */
	public static boolean isLevelZero(ServerPlayer player) {
		AbilityState state = player.getAttachedOrCreate(DshAttachments.ABILITY);
		return state.assessedGrade() < 0 || !state.isAwakened();
	}

	/** 是否做过测定（不论结论）。 */
	public static boolean assessedOrNot(ServerPlayer player) {
		return player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade() != AbilityState.UNASSESSED;
	}

	/** 清掉登记（开发者重置觉醒时一并清）。 */
	public static void forget(ServerPlayer player) {
		player.getAttachedOrCreate(DshAttachments.ABILITY).forgetAssessment();
	}

	/** 允许省略命名空间的 id 解析，和对话系统保持一致。 */
	static ResourceLocation softId(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		return value.contains(":") ? ResourceLocation.tryParse(value)
				: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, value);
	}
}
