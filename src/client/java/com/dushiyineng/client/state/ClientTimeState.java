package com.dushiyineng.client.state;

/**
 * 本地玩家的极速者状态：时缓领域与加速分别是否开着（都由服务端同步）。
 *
 * <p>残影只给真正开着能力的人：没开的人就算冲刺也不该拖一串影子，
 * 所以客户端必须有这个开关，不能只靠"动得快不快"猜。
 */
public final class ClientTimeState {
	private static boolean active;
	private static boolean hasting;
	private static int flowPercent = 50;
	/** 极速技能自带的短暂"残影余韵"：放完疾冲/连打后，即使开关没开也留一小段影子。 */
	private static int pulseTicks;

	private ClientTimeState() {
	}

	public static void set(boolean active, boolean hasting, int flowPercent) {
		ClientTimeState.active = active;
		ClientTimeState.hasting = hasting;
		ClientTimeState.flowPercent = flowPercent;
	}

	/** 时缓领域开着。 */
	public static boolean active() {
		return active;
	}

	/** 加速开着。 */
	public static boolean hasting() {
		return hasting;
	}

	/** 放技能时给残影续一小段时间。 */
	public static void pulse(int ticks) {
		pulseTicks = Math.max(pulseTicks, ticks);
	}

	public static void tickPulse() {
		if (pulseTicks > 0) {
			pulseTicks--;
		}
	}

	/** 任一极速者状态开着 —— 残影的启用条件。 */
	public static boolean any() {
		return active || hasting || pulseTicks > 0;
	}

	public static int flowPercent() {
		return flowPercent;
	}

	public static void clear() {
		active = false;
		hasting = false;
		pulseTicks = 0;
	}
}
