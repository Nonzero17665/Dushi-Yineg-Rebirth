package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 社会通缉值。
 *
 * <p>和 {@code FactionService} 的 {@code isWanted} 布尔标记分工：
 * 那个是"某个阵营已经把你列为通缉对象"的最终状态，这个是"距离被列进去还有多远"的过程量。
 * 没有过程量，"在城里放个大招社会会怎么反应"就没有可玩性 —— 只能靠命令一刀切开。
 *
 * <p>数值 0～100，三条规则：
 * <ul>
 *   <li>在城区使用有杀伤的技能会累积，评定额越高的能力者被看得越重；</li>
 *   <li>每 200 tick 自然衰减 1 点（约 10 秒），不会一犯事就永久挂红名；</li>
 *   <li>跨过阈值触发一次事件，同一个阈值不重复触发（回落后再涨才会再触发）。</li>
 * </ul>
 */
public final class WantedState {
	public static final int MAX = 100;
	/** 越过这些值各触发一次。 */
	public static final int FLAG_AT = 30;
	public static final int PURSUIT_AT = 60;
	public static final int MANHUNT_AT = 90;

	private static final int DECAY_INTERVAL = 200;

	public static final Codec<WantedState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, MAX).optionalFieldOf("value", 0).forGetter(s -> s.value),
			Codec.BOOL.optionalFieldOf("flagged", false).forGetter(s -> s.flagged),
			Codec.BOOL.optionalFieldOf("pursued", false).forGetter(s -> s.pursued),
			Codec.BOOL.optionalFieldOf("manhunted", false).forGetter(s -> s.manhunted),
			Codec.BOOL.optionalFieldOf("decay_ready", true).forGetter(s -> s.decayReady)
	).apply(instance, (value, flagged, pursued, manhunted, decayReady) -> {
		WantedState state = new WantedState();
		state.value = Math.max(0, Math.min(MAX, value));
		state.flagged = flagged;
		state.pursued = pursued;
		state.manhunted = manhunted;
		state.decayReady = decayReady;
		return state;
	}));

	private int value;
	/** 三个阈值各自只触发一次；回落到阈值以下时复位，允许下一轮再触发。 */
	private boolean flagged;
	private boolean pursued;
	private boolean manhunted;
	/** 末两 tick 是否攒够了一次衰减。用布尔而不是计时器，省一个落盘字段。 */
	private boolean decayReady = true;

	public int value() {
		return value;
	}

	public boolean flagged() {
		return flagged;
	}

	public boolean pursued() {
		return pursued;
	}

	public boolean manhunted() {
		return manhunted;
	}

	/**
	 * 加通缉。
	 *
	 * @return 本次跨过的阈值里最高的那个；没跨过返回 {@link #NONE}
	 */
	public int add(int amount) {
		if (amount <= 0) {
			return NONE;
		}
		int before = value;
		value = Math.min(MAX, value + amount);
		return crossed(before, value);
	}

	/** 强制设置（命令/存档修复用）。 */
	public void set(int amount) {
		value = Math.max(0, Math.min(MAX, amount));
		resetThresholdsAbove(value);
	}

	/** 每 tick 调一次；攒够间隔就减 1。 */
	public boolean decayTick() {
		if (value <= 0) {
			decayReady = true;
			return false;
		}
		if (!decayReady) {
			decayReady = true;
			return false;
		}
		decayReady = false;
		value--;
		resetThresholdsAbove(value);
		return true;
	}

	public void clear() {
		value = 0;
		flagged = false;
		pursued = false;
		manhunted = false;
		decayReady = true;
	}

	/** 回落到某个阈值以下时，把该阈值重新变成"可再次触发"。 */
	private void resetThresholdsAbove(int current) {
		if (current < FLAG_AT) {
			flagged = false;
		}
		if (current < PURSUIT_AT) {
			pursued = false;
		}
		if (current < MANHUNT_AT) {
			manhunted = false;
		}
	}

	private int crossed(int before, int after) {
		if (after >= MANHUNT_AT && !manhunted) {
			manhunted = true;
			pursued = true;
			flagged = true;
			return MANHUNT_AT;
		}
		if (after >= PURSUIT_AT && !pursued) {
			pursued = true;
			flagged = true;
			return PURSUIT_AT;
		}
		if (after >= FLAG_AT && !flagged) {
			flagged = true;
			return FLAG_AT;
		}
		return NONE;
	}

	public static final int NONE = -1;

	/** 衰减间隔（tick）。对外暴露给自测用，避免测试里写死 200。 */
	public static int decayInterval() {
		return DECAY_INTERVAL;
	}
}
