package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 能力开发的持久状态：开发点、已点亮的技能树节点、重置记录。
 *
 * <p>它只记录“玩家买了什么”，不复制技能数值；所有被动与技能公式仍由服务端现有系统结算。
 * 独立成一个 attachment，旧存档首次进入时由 {@link DevelopmentService#ensureInitialized} 迁移。
 */
public final class DevelopmentState {
	public static final Codec<DevelopmentState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("initialized", false).forGetter(s -> s.initialized),
			Codec.INT.optionalFieldOf("dp", 0).forGetter(s -> s.dp),
			Codec.INT.optionalFieldOf("spent", 0).forGetter(s -> s.spent),
			Codec.STRING.listOf().optionalFieldOf("learned", List.of()).forGetter(s -> List.copyOf(s.learned)),
			Codec.INT.optionalFieldOf("mastery_bonus", 0).forGetter(s -> s.masteryBonus),
			Codec.INT.optionalFieldOf("respec_count", 0).forGetter(s -> s.respecCount),
			Codec.LONG.optionalFieldOf("last_respec_at", 0L).forGetter(s -> s.lastRespecAt),
			Codec.STRING.listOf().optionalFieldOf("mastery_awarded", List.of())
					.forGetter(s -> List.copyOf(s.masteryAwarded)),
			Codec.INT.optionalFieldOf("lab_dp_count", 0).forGetter(s -> s.labDpCount)
	).apply(instance, DevelopmentState::fromCodec));

	private boolean initialized;
	private int dp;
	private int spent;
	private final Set<String> learned = new LinkedHashSet<>();
	private int masteryBonus;
	private int respecCount;
	private long lastRespecAt;
	private final Set<String> masteryAwarded = new LinkedHashSet<>();
	private int labDpCount;

	public DevelopmentState() {
	}

	private static DevelopmentState fromCodec(boolean initialized, int dp, int spent, List<String> learned,
			int masteryBonus, int respecCount, long lastRespecAt, List<String> masteryAwarded,
			int labDpCount) {
		DevelopmentState state = new DevelopmentState();
		state.initialized = initialized;
		state.dp = Math.max(0, dp);
		state.spent = Math.max(0, spent);
		state.learned.addAll(learned);
		state.masteryBonus = Math.max(0, Math.min(4, masteryBonus));
		state.respecCount = Math.max(0, respecCount);
		state.lastRespecAt = Math.max(0L, lastRespecAt);
		state.masteryAwarded.addAll(masteryAwarded);
		state.labDpCount = Math.max(0, labDpCount);
		return state;
	}

	public boolean initialized() {
		return initialized;
	}

	public void setInitialized(boolean initialized) {
		this.initialized = initialized;
	}

	public int dp() {
		return dp;
	}

	public void setDp(int dp) {
		this.dp = Math.max(0, dp);
	}

	public void addDp(int amount) {
		if (amount > 0) {
			this.dp += amount;
		}
	}

	public int spent() {
		return spent;
	}

	public void setSpent(int spent) {
		this.spent = Math.max(0, spent);
	}

	public Set<String> learned() {
		return java.util.Collections.unmodifiableSet(learned);
	}

	/** 旧版迁移：直接标记为已学，不计花费。 */
	public void grantLegacy(String nodeId) {
		learned.add(nodeId);
	}

	public boolean knows(String nodeId) {
		return learned.contains(nodeId);
	}

	/** 返回是否为新学会。 */
	public boolean learn(String nodeId) {
		return learned.add(nodeId);
	}

	public boolean forget(String nodeId) {
		return learned.remove(nodeId);
	}

	public int masteryBonus() {
		return masteryBonus;
	}

	public int respecCount() {
		return respecCount;
	}

	public void setRespecCount(int value) {
		this.respecCount = Math.max(0, value);
	}

	public long lastRespecAt() {
		return lastRespecAt;
	}

	public void setLastRespecAt(long value) {
		this.lastRespecAt = Math.max(0L, value);
	}

	public Set<String> masteryAwarded() {
		return java.util.Collections.unmodifiableSet(masteryAwarded);
	}

	/** 首次把某技能掌握度练满时记一次；返回是否应当发放奖励。 */
	public boolean awardMastery(String skillId) {
		if (!masteryAwarded.add(skillId)) {
			return false;
		}
		if (masteryBonus >= 4) {
			return false;
		}
		masteryBonus++;
		return true;
	}

	public int labDpCount() {
		return labDpCount;
	}

	public void setLabDpCount(int value) {
		this.labDpCount = Math.max(0, value);
	}
}
