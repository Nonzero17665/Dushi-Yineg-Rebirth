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
	/** 斜切高度（逻辑像素）。低于 6 就看不出来，高于 16 会吃掉内容空间。 */
	public static final int SLANT = 10;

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
	 * 斜向色块，用于中栏人像背景。
	 *
	 * <p>逐行起点右移，形成一条从顶部延伸到右下的斜边。
	 */
	public static void wedge(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		int slantWidth = width * 2 / 5;
		for (int row = 0; row < height; row++) {
			int shift = (int) (slantWidth * (row / (float) height));
			int left = x + slantWidth - shift;
			graphics.fill(left, y + row, x + width, y + row + 1, color);
		}
	}
}
