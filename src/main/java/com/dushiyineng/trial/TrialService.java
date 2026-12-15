package com.dushiyineng.trial;

import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 试炼的会话与记分。
 *
 * <p>试炼<b>不影响任何战斗数值</b>，也不参与个人评定 —— 它只是把「这一轮打了多少」
 * 记下来，让面板有真数据可看。
 *
 * <p>记分只读三件事：命中过几个不同目标、连续出手段数、完美防御次数、存活时长。
 * 这些都在既有代码路径上（{@code SkillCaster} / {@code GuardController}）挂一个回调，
 * 不需要额外的 tick 扫描。
 */
public final class TrialService {
	/** 两次起手间隔多少 tick 内算同一段连击。 */
	public static final int CHAIN_GAP_TICKS = 10;

	private static final Map<UUID, Run> RUNS = new HashMap<>();

	private TrialService() {
	}

	/** 一轮试炼的进行态。只在服务端内存里，不落盘。 */
	public static final class Run {
		private final ResourceLocation id;
		private final TrialDefinition definition;
		private final long startTick;
		private final java.util.Set<UUID> victims = new java.util.HashSet<>();
		private int streak;
		private int maxStreak;
		private int perfectGuards;
		private long lastSkillTick = Long.MIN_VALUE;

		private Run(ResourceLocation id, TrialDefinition definition, long startTick) {
			this.id = id;
			this.definition = definition;
			this.startTick = startTick;
		}

		public ResourceLocation id() {
			return id;
		}

		public TrialDefinition definition() {
			return definition;
		}
	}

	/** 分数：四种记分方式各自取一个可比较的非负整数。纯函数，自测直接用。 */
	public static int scoreFor(TrialKind kind, int distinctVictims, int maxStreak,
			int perfectGuards, int survivedTicks, boolean died) {
		return switch (kind) {
			case EIGHT_TARGET -> Math.max(0, distinctVictims);
			case COMBO_CHAIN -> Math.max(0, maxStreak);
			case PERFECT_GUARD -> Math.max(0, perfectGuards);
			case DUEL_SURVIVE -> died ? 0 : Math.max(0, survivedTicks);
		};
	}

	public static boolean unlocked(ServerPlayer player, TrialDefinition definition) {
		if (definition.unlockGrade() <= 0) {
			return true;
		}
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		return ability != null && ability.isAwakened() && ability.grade() >= definition.unlockGrade();
	}

	@Nullable
	public static Run runOf(UUID player) {
		return RUNS.get(player);
	}

	public static boolean start(ServerPlayer player, ResourceLocation id) {
		TrialDefinition definition = TrialTable.get().get(id);
		if (definition == null) {
			player.displayClientMessage(Component.literal("试炼不存在：" + id), true);
			return false;
		}
		if (!unlocked(player, definition)) {
			player.displayClientMessage(Component.literal(
					"尚未解锁：需要觉醒且评定达到 " + definition.unlockGrade() + " 级"), true);
			return false;
		}
		if (RUNS.containsKey(player.getUUID())) {
			player.displayClientMessage(Component.literal("已有一轮进行中，先停掉再开"), true);
			return false;
		}
		RUNS.put(player.getUUID(), new Run(id, definition,
				player.serverLevel().getGameTime()));
		player.displayClientMessage(Component.literal(
				"试炼开始：" + definition.name() + "（" + (definition.duration() / 20) + " 秒）"), false);
		sync(player);
		return true;
	}

	/** 手动结束；返回本轮分数。没有进行中的轮次返回 -1。 */
	public static int stop(ServerPlayer player) {
		Run run = RUNS.remove(player.getUUID());
		if (run == null) {
			return -1;
		}
		return finish(player, run, false);
	}

	private static int finish(ServerPlayer player, Run run, boolean died) {
		ServerLevel level = player.serverLevel();
		int survived = (int) Math.max(0L, level.getGameTime() - run.startTick);
		int score = scoreFor(run.definition.kind(), run.victims.size(), run.maxStreak,
				run.perfectGuards, survived, died);
		TrialRecords.Entry entry = TrialRecords.of(level).record(player.getUUID(),
				run.id.toString(), score, System.currentTimeMillis());
		boolean improved = score > 0 && score >= entry.best();
		player.displayClientMessage(Component.literal(
				"试炼结束：" + run.definition.name() + " 本轮 " + score + run.definition.unit()
						+ (improved ? "（新纪录）" : "　最好 " + entry.best() + run.definition.unit())), false);
		sync(player);
		return score;
	}

	/** 每 tick：到点收卷，或死亡判 0。 */
	public static void tick(ServerLevel level) {
		if (RUNS.isEmpty()) {
			return;
		}
		var server = level.getServer();
		List<UUID> finished = new ArrayList<>(2);
		for (Map.Entry<UUID, Run> entry : RUNS.entrySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || player.level() != level) {
				continue;
			}
			Run run = entry.getValue();
			if (!player.isAlive()) {
				player.displayClientMessage(Component.literal("试炼中断：倒下了，本轮记 0"), false);
				finish(player, run, true);
				finished.add(entry.getKey());
				continue;
			}
			if (level.getGameTime() - run.startTick >= run.definition.duration()) {
				finish(player, run, false);
				finished.add(entry.getKey());
			}
		}
		for (UUID uuid : finished) {
			RUNS.remove(uuid);
		}
	}

	// ---- 记分回调：只在该玩家有进行中的轮次时才做事 ----

	/** 每次起手（含链式接续）调一次。 */
	public static void onSkillStart(LivingEntity caster) {
		Run run = RUNS.get(caster.getUUID());
		if (run == null) {
			return;
		}
		long now = caster.level().getGameTime();
		if (run.lastSkillTick != Long.MIN_VALUE && now - run.lastSkillTick <= CHAIN_GAP_TICKS) {
			run.streak++;
		} else {
			run.streak = 1;
		}
		run.maxStreak = Math.max(run.maxStreak, run.streak);
		run.lastSkillTick = now;
	}

	/** 一次技能命中（伤害已入账）调一次。 */
	public static void onHit(LivingEntity caster, LivingEntity victim) {
		Run run = RUNS.get(caster.getUUID());
		if (run != null) {
			run.victims.add(victim.getUUID());
		}
	}

	/** 完美防御成功调一次。 */
	public static void onPerfectGuard(LivingEntity target) {
		Run run = RUNS.get(target.getUUID());
		if (run != null) {
			run.perfectGuards++;
		}
	}

	// ---- 同步 ----

	public static void onJoin(ServerPlayer player) {
		sync(player);
	}

	public static void onDisconnect(ServerPlayer player) {
		RUNS.remove(player.getUUID());
	}

	public static void sync(ServerPlayer player) {
		player.serverLevel().getServer().execute(() -> DshNetworking.sendTrialSync(player, views(player)));
	}

	private static List<DshNetworking.TrialView> views(ServerPlayer player) {
		TrialRecords records = TrialRecords.of(player.serverLevel());
		Run run = RUNS.get(player.getUUID());
		List<DshNetworking.TrialView> views = new ArrayList<>();
		for (Map.Entry<ResourceLocation, TrialDefinition> entry : TrialTable.get().snapshot().entrySet()) {
			TrialDefinition definition = entry.getValue();
			TrialRecords.Entry record = records.entry(player.getUUID(), entry.getKey().toString());
			int current = 0;
			boolean active = false;
			if (run != null && run.id.equals(entry.getKey())) {
				active = true;
				current = currentScore(run);
			}
			views.add(new DshNetworking.TrialView(entry.getKey().toString(), definition.name(),
					definition.kind().ordinal(), definition.unit(), definition.target(),
					record.best(), record.attempts(), unlocked(player, definition), active, current));
		}
		return views;
	}

	/** 进行中的即时分数，用于面板显示。 */
	private static int currentScore(Run run) {
		return switch (run.definition.kind()) {
			case EIGHT_TARGET -> Math.min(run.definition.target(), run.victims.size());
			case COMBO_CHAIN -> run.maxStreak;
			case PERFECT_GUARD -> run.perfectGuards;
			case DUEL_SURVIVE -> 0;
		};
	}
}
