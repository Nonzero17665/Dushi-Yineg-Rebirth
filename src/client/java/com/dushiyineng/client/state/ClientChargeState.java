package com.dushiyineng.client.state;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * 本地玩家的蓄力进度。服务端只发开始/结束与最大时长，客户端按世界时间自己推进进度条。
 */
public final class ClientChargeState {
	private static boolean charging;
	private static int maxTicks = 40;
	private static long startTick;

	private ClientChargeState() {
	}

	public static void apply(boolean active, int max) {
		if (!active) {
			charging = false;
			return;
		}
		charging = true;
		maxTicks = Math.max(1, max);
		Minecraft client = Minecraft.getInstance();
		startTick = client.level == null ? 0L : client.level.getGameTime();
	}

	public static void clear() {
		charging = false;
	}

	public static boolean charging() {
		return charging;
	}

	/** 0 = 刚按下，1 = 满蓄力。 */
	public static float ratio() {
		if (!charging) {
			return 0.0F;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return 0.0F;
		}
		long elapsed = client.level.getGameTime() - startTick;
		return Mth.clamp(elapsed / (float) maxTicks, 0.0F, 1.0F);
	}
}
