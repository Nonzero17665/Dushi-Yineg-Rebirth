package com.dushiyineng.client.vfx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * 屏幕闪光。重击命中或自己发力的一瞬间，全屏极短地亮一下。
 *
 * <p>不是提示、不带任何信息 —— 纯粹是"这一下很重"的身体感受，所以不进 HUD 的信息层级，
 * 由 HUD 渲染时铺在最底下。幅度刻意压得很低（最高不到三成不透明度），持续时间只有几 tick。
 */
public final class ScreenFlash {
	private static final float MAX_ALPHA = 0.30F;
	private static final int MAX_FLASHES = 4;
	private static final List<Flash> ACTIVE = new ArrayList<>();

	private static final class Flash {
		private final float r;
		private final float g;
		private final float b;
		private final float peak;
		private final int total;
		private float left;

		private Flash(float r, float g, float b, float peak, int total) {
			this.r = r;
			this.g = g;
			this.b = b;
			this.peak = peak;
			this.total = total;
			this.left = total;
		}
	}

	private ScreenFlash() {
	}

	public static void trigger(float[] rgb, float alpha, int ticks) {
		trigger(rgb[0], rgb[1], rgb[2], alpha, ticks);
	}

	/**
	 * 触发一次闪光。
	 *
	 * @param alpha 峰值不透明度，会被夹到 {@value #MAX_ALPHA}
	 */
	public static void trigger(float r, float g, float b, float alpha, int ticks) {
		if (alpha <= 0.0F || ticks <= 0) {
			return;
		}
		if (ACTIVE.size() >= MAX_FLASHES) {
			ACTIVE.remove(0);
		}
		ACTIVE.add(new Flash(r, g, b, Mth.clamp(alpha, 0.0F, MAX_ALPHA), ticks));
	}

	/** 当前帧应该铺满屏幕的颜色（ARGB）；没有闪光时返回 0。 */
	public static int color(float partialTick) {
		if (ACTIVE.isEmpty()) {
			return 0;
		}
		float r = 0.0F;
		float g = 0.0F;
		float b = 0.0F;
		float alpha = 0.0F;
		for (Flash flash : ACTIVE) {
			// 起手就最亮，然后线性退掉
			float fade = Mth.clamp((flash.left - partialTick) / flash.total, 0.0F, 1.0F);
			float a = flash.peak * fade;
			r += flash.r * a;
			g += flash.g * a;
			b += flash.b * a;
			alpha += a;
		}
		if (alpha <= 0.004F) {
			return 0;
		}
		// 多次闪光叠加：颜色按各自的权重平均，不透明度累加
		float scale = alpha > 1.0E-6F ? 1.0F / alpha : 0.0F;
		int ir = (int) (Mth.clamp(r * scale, 0.0F, 1.0F) * 255.0F);
		int ig = (int) (Mth.clamp(g * scale, 0.0F, 1.0F) * 255.0F);
		int ib = (int) (Mth.clamp(b * scale, 0.0F, 1.0F) * 255.0F);
		int ia = (int) (Mth.clamp(alpha, 0.0F, MAX_ALPHA) * 255.0F);
		return ia << 24 | ir << 16 | ig << 8 | ib;
	}

	static void tick() {
		ACTIVE.removeIf(flash -> --flash.left <= 0.0F);
	}

	static void clear() {
		ACTIVE.clear();
	}
}
