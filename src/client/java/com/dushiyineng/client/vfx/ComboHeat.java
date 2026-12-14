package com.dushiyineng.client.vfx;

import net.minecraft.util.Mth;

/**
 * 连击热度。连续打中时，特效一层层往上加：刀光更粗更亮、火星更多、镜头更狠。
 *
 * <p>为什么按"打中"而不是按"出招"计数：出招可以空挥，空挥不该涨热度 ——
 * 这样热度的涨落才等于"这一段真的打到了人"，连招的爽感才有依据。
 *
 * <p>窗口 40 tick（2 秒）：三段连招每段之间约 12～30 tick，打得出来就续得上；
 * 站着不打 2 秒自然清空。
 */
public final class ComboHeat {
	private static final long WINDOW = 40L;
	private static final int MAX_HITS = 4;

	private static long lastAt = Long.MIN_VALUE;
	private static int hits;

	private ComboHeat() {
	}

	/** 本地玩家打中了一次。 */
	public static void pulse(long gameTime) {
		if (gameTime - lastAt <= WINDOW) {
			hits = Math.min(MAX_HITS, hits + 1);
		} else {
			hits = 1;
		}
		lastAt = gameTime;
	}

	static void tick(long gameTime) {
		if (hits > 0 && gameTime - lastAt > WINDOW) {
			hits = 0;
		}
	}

	/** 0～1 的热度。第一下为 0，第四下封顶。 */
	public static float heat() {
		return Mth.clamp((hits - 1) / (float) (MAX_HITS - 1), 0.0F, 1.0F);
	}

	/** 连到第几下（0 表示冷却中）。 */
	public static int hits() {
		return hits;
	}

	static void clear() {
		hits = 0;
		lastAt = Long.MIN_VALUE;
	}
}
