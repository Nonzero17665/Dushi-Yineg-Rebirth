package com.dushiyineng.client.menu;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 图形基元。
 *
 * <p>MC 没有 clip-path，也没有三角形绘制接口。斜切靠**逐行收缩的横条**拼出来 ——
 * 一行一个 fill，斜边自然形成阶梯，在 GUI Scale 2 下看起来是干脆的斜线。
 * 这样不需要任何贴图资源。
 */
public final class Chrome {
	/** 斜切高度（逻辑像素）。低于 6 就看不出来，高于 18 会吃掉内容空间。 */
	public static final int SLANT = 14;

	private Chrome() {
	}

	/** 带斜切右下角的实心块。 */
	public static void shape(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int slant = Math.min(SLANT, height / 3);
		int body = height - slant;
		graphics.fill(x, y, x + width, y + body, color);
		for (int i = 0; i < slant; i++) {
			int inset = slant - i;
			graphics.fill(x, y + body + i, x + width - inset, y + body + i + 1, color);
		}
	}

	/** 面板：外描边 + 内填充。 */
	public static void panel(GuiGraphics graphics, int x, int y, int width, int height, int border, int fill) {
		shape(graphics, x, y, width, height, border);
		shape(graphics, x + 1, y + 1, width - 2, height - 2, fill);
	}

	/** 左上角的两笔勾角，替代完整描边，省一层绘制。 */
	public static void corner(GuiGraphics graphics, int x, int y, int color) {
		graphics.fill(x, y, x + 9, y + 1, color);
		graphics.fill(x, y, x + 1, y + 9, color);
	}

	/** 页签。选中态反色，这是整套界面里唯一的强对比。 */
	public static void tab(GuiGraphics graphics, int x, int y, int width, int height, String label, boolean active) {
		int bg = active ? Palette.PAPER : Palette.INK;
		int fg = active ? Palette.INK : Palette.GRAY;
		shape(graphics, x, y, width, height, bg);
		int textY = y + (height - 8) / 2;
		Txt.centered(graphics, label, x, width - 6, textY, fg);
		if (active) {
			graphics.fill(x, y + height - 2, x + width - 4, y + height, Palette.BLOOD);
		}
	}

	/** 一条横向细线。 */
	public static void rule(GuiGraphics graphics, int x, int y, int width, int color) {
		graphics.fill(x, y, x + width, y + 1, color);
	}

	/** 进度条：底槽 + 斜切填充。 */
	public static void bar(GuiGraphics graphics, int x, int y, int width, int height, float ratio, int color) {
		graphics.fill(x, y, x + width, y + height, Palette.LINE);
		int filled = Math.max(0, Math.min(width, Math.round(width * ratio)));
		if (filled > 0) {
			shape(graphics, x, y, filled, height, color);
		}
	}

	/**
	 * 斜向红色带。**顶宽底窄**，贴着人像的右半边。
	 *
	 * <p>上一版把方向写反了（上窄下宽），还铺满半栏，进游戏后像一块红布。
	 * 现在只占右半，且宽度随行递减，才是"斜切色块"该有的样子。
	 */
	public static void band(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		float topRatio = 0.52F;
		float shrink = 0.14F;
		for (int row = 0; row < height; row++) {
			float t = row / (float) Math.max(1, height - 1);
			int left = x + (int) (width * (topRatio - shrink * t));
			graphics.fill(left, y + row, x + width, y + row + 1, color);
		}
		// 右缘一条深色收边，避免大色块直接怼到面板边界
		graphics.fill(x + width - 2, y, x + width, y + height, 0xFFB0101E);
	}

	/**
	 * 人形剪影。用矩形拼出来 —— MC 没有矢量绘制，像素块反而更贴这套界面的气质。
	 *
	 * <p>所有尺寸按传入高度等比，换栏宽也不会变形。
	 */
	public static void figure(GuiGraphics graphics, int centerX, int top, int height, int color) {
		float unit = height / 190.0F;
		int head = Math.round(20 * unit);
		int shoulderW = Math.round(52 * unit);
		int torsoW = Math.round(40 * unit);
		int legW = Math.round(14 * unit);
		int gap = Math.round(8 * unit);

		// 头
		graphics.fill(centerX - head / 2, top, centerX + head / 2, top + head, color);
		// 颈
		graphics.fill(centerX - Math.round(5 * unit), top + head, centerX + Math.round(5 * unit),
				top + head + Math.round(6 * unit), color);
		// 肩
		graphics.fill(centerX - shoulderW / 2, top + head + Math.round(6 * unit),
				centerX + shoulderW / 2, top + head + Math.round(18 * unit), color);
		// 躯干
		int torsoTop = top + head + Math.round(18 * unit);
		int torsoBottom = torsoTop + Math.round(64 * unit);
		graphics.fill(centerX - torsoW / 2, torsoTop, centerX + torsoW / 2, torsoBottom, color);
		// 双腿
		int legsBottom = Math.min(top + height, torsoBottom + Math.round(70 * unit));
		graphics.fill(centerX - torsoW / 2, torsoBottom, centerX - torsoW / 2 + legW, legsBottom, color);
		graphics.fill(centerX + torsoW / 2 - legW, torsoBottom, centerX + torsoW / 2, legsBottom, color);
	}
}
