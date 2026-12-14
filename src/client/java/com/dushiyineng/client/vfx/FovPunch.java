package com.dushiyineng.client.vfx;

import net.minecraft.util.Mth;

/**
 * 命中镜头推拉（FOV punch）。
 *
 * <p>原版镜头震动只改位置和朝向，改不了视场角 —— 而"一拳打上去镜头猛地一缩"
 * 是打击感里最便宜、最见效的一笔。这里只维护一个衰减量，真正的乘法在
 * {@code GameRendererMixin} 里对 {@code getFov} 的返回值做。
 *
 * <p>幅度刻意压得小：满力度约 −6% 视场角，打起来像"顶了一下"，
 * 而不是镜头拉近看脸。持续 3～4 tick，不挡住连招的视线。
 */
public final class FovPunch {
	private static final float MAX_KICK = 0.060F;

	private static float amount;
	private static int ticks;
	private static int total;

	private FovPunch() {
	}

	/**
	 * 推一次镜头。
	 *
	 * @param strength 0～1.5，越大缩得越狠
	 * @param durationTicks 持续 tick，建议 3～5
	 */
	public static void kick(float strength, int durationTicks) {
		if (strength <= 0.0F || durationTicks <= 0) {
			return;
		}
		int duration = Mth.clamp(durationTicks, 1, 8);
		total = Math.max(total, duration);
		ticks = total;
		amount = Math.max(amount, Mth.clamp(strength, 0.0F, 1.5F));
	}

	/** 当前帧的视场角倍率（1.0 是不动）。 */
	public static float factor(float partialTick) {
		if (ticks <= 0 || total <= 0 || amount <= 0.0F) {
			return 1.0F;
		}
		float phase = Mth.clamp((ticks + partialTick) / total, 0.0F, 1.0F);
		// 平方衰减：第一帧最狠，剩下的交给惯性
		float kick = amount * phase * phase * MAX_KICK;
		return 1.0F - kick;
	}

	static void tick() {
		if (ticks > 0) {
			ticks--;
		} else {
			amount = 0.0F;
			total = 0;
		}
	}

	static void clear() {
		amount = 0.0F;
		ticks = 0;
		total = 0;
	}
}
