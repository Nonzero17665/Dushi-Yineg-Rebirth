package com.dushiyineng.combat;

/**
 * 时间减速的相位推进算法（客户端/服务端共用）。
 *
 * <p>为什么不用"每 N tick 放行一次"：N 只能取整，30% 会变成 33%、60% 以上直接失效，
 * 而且跑一次停两次看起来是一跳一跳的。这里给每个对象一个相位，每 tick 前进 flow，
 * 相位每跨过一次整数就真正跑一次 —— 任何百分比都精确，客户端也能按同一节奏插值。
 *
 * <p>算法照搬自作者自己的 1.20.1「时间零」，那一版已经验证过手感。
 */
public final class TimePacing {
	private TimePacing() {
	}

	/** 这个对象这一 tick 要不要跑。 */
	public static boolean shouldTick(long gameTime, int seed, double flow) {
		if (flow >= 0.999D) {
			return true;
		}
		if (flow <= 0.0D) {
			return false;
		}
		return Math.floor(phase(gameTime, seed, flow)) != Math.floor(phase(gameTime - 1L, seed, flow));
	}

	/** 同一坐标/实体永远得到同一个相位偏移，别让整片东西一起动一起停。 */
	public static int seed(int x, int y, int z) {
		return (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xFFFF;
	}

	public static int seed(net.minecraft.world.entity.Entity entity) {
		return seed(entity.getId(), entity.getBlockY(), entity.getBlockZ());
	}

	/** 暂停一次计划刻之后隔多久回来问一次。 */
	public static int retryDelay(double flow) {
		if (flow <= 0.0D) {
			return 20;
		}
		return Math.max(1, Math.min(60, (int) Math.round(1.0D / flow)));
	}

	private static double phase(long gameTime, int seed, double flow) {
		return ((double) gameTime + (double) seed) * flow;
	}
}
