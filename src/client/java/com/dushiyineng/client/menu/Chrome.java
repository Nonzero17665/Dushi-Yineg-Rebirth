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
	public static final int SLANT = 5;

	private Chrome() {
	}

	/** 全屏科技底板：深海军蓝、透视网格、扫描线、角落定位标记。 */
	public static void backdrop(GuiGraphics graphics, int width, int height) {
		graphics.fill(0, 0, width, height, Palette.INK);
		// 顶部与底部冷色渐层
		for (int y = 0; y < height; y += 2) {
			int alpha = (int) (18 * (1.0F - y / (float) Math.max(1, height)));
			graphics.fill(0, y, width, y + 2, (alpha << 24) | 0x0A2A40);
		}
		for (int x = 0; x < width; x += 24) {
			graphics.fill(x, 0, x + 1, height, 0x141C4A66);
		}
		for (int y = 0; y < height; y += 24) {
			graphics.fill(0, y, width, y + 1, 0x141C4A66);
		}
		for (int y = 0; y < height; y += 3) {
			graphics.fill(0, y, width, y + 1, 0x0A45E6FF);
		}
		// 屏幕四角的定位括号
		for (int i = 0; i < 10; i++) {
			graphics.fill(i, 0, i + 1, 14, 0x8845E6FF);
			graphics.fill(0, i, 14, i + 1, 0x8845E6FF);
			graphics.fill(width - i - 1, height - 14, width - i, height, 0x8845E6FF);
			graphics.fill(width - 14, height - i - 1, width, height - i, 0x8845E6FF);
		}
		// 右上角状态点
		for (int i = 0; i < 3; i++) {
			graphics.fill(width - 42 + i * 9, 8, width - 38 + i * 9, 12, i == 0 ? Palette.BLOOD : Palette.CYAN);
		}
	}

	/** 八边形切角实心块：左上/右下切角，是这套高科技面板的基本轮廓。 */
	public static void shape(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int cut = Math.min(SLANT, Math.min(width / 3, height / 3));
		for (int row = 0; row < height; row++) {
			int left = row < cut ? cut - row : 0;
			int right = row >= height - cut ? cut - (height - row - 1) : 0;
			graphics.fill(x + left, y + row, x + width - right, y + row + 1, color);
		}
	}

	/** 面板：外描边 + 内填充。 */
	public static void panel(GuiGraphics graphics, int x, int y, int width, int height, int border, int fill) {
		shape(graphics, x, y, width, height, border);
		shape(graphics, x + 1, y + 1, width - 2, height - 2, fill);
		// 顶部数据条 + 左侧状态条
		graphics.fill(x + 8, y + 1, x + width - 8, y + 2, 0xAA45E6FF);
		graphics.fill(x + 1, y + 8, x + 2, y + height - 8, 0x6645E6FF);
		// 极细的扫描线，让大块留白不像纯色贴图
		for (int row = y + 4; row < y + height - 4; row += 4) {
			graphics.fill(x + 2, row, x + width - 2, row + 1, 0x0C45E6FF);
		}
		corner(graphics, x + 1, y + 1, Palette.CYAN);
		corner(graphics, x + width - 10, y + height - 10, 0x66FF3D6E, true);
	}

	/** 左上角的两笔勾角，替代完整描边，省一层绘制。 */
	public static void corner(GuiGraphics graphics, int x, int y, int color) {
		graphics.fill(x, y, x + 9, y + 1, color);
		graphics.fill(x, y, x + 1, y + 9, color);
	}

	/** 右下角勾角。 */
	public static void corner(GuiGraphics graphics, int x, int y, int color, boolean bottomRight) {
		if (!bottomRight) {
			corner(graphics, x, y, color);
			return;
		}
		graphics.fill(x + 1, y + 8, x + 10, y + 9, color);
		graphics.fill(x + 9, y, x + 10, y + 9, color);
	}

	/** 页签。选中态反色，这是整套界面里唯一的强对比。 */
	public static void tab(GuiGraphics graphics, int x, int y, int width, int height, String label, boolean active) {
		int bg = active ? Palette.CYAN : 0xCC081725;
		int fg = active ? Palette.INK : Palette.GRAY;
		shape(graphics, x, y, width, height, bg);
		int textY = y + (height - 8) / 2;
		Txt.centered(graphics, label, x, width - 4, textY, fg);
		if (active) {
			graphics.fill(x + 3, y + height - 2, x + width - 6, y + height, Palette.BLOOD);
			graphics.fill(x + 4, y + 1, x + 7, y + 2, Palette.PAPER);
		} else {
			graphics.fill(x + 4, y + height - 1, x + width - 6, y + height, Palette.LINE);
		}
	}

	/** 一条横向细线。 */
	public static void rule(GuiGraphics graphics, int x, int y, int width, int color) {
		graphics.fill(x, y, x + width, y + 1, color);
	}

	/** 进度条：底槽 + 斜切填充。 */
	public static void bar(GuiGraphics graphics, int x, int y, int width, int height, float ratio, int color) {
		graphics.fill(x, y, x + width, y + height, 0xAA0A1B28);
		int filled = Math.max(0, Math.min(width, Math.round(width * ratio)));
		if (filled > 0) {
			shape(graphics, x, y, filled, height, color);
			graphics.fill(x, y, x + filled, y + 1, 0xAAFFFFFF);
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
			graphics.fill(left, y + row, x + width, y + row + 1, 0x66081725);
			if ((row / 5) % 2 == 0) {
				graphics.fill(left + 4, y + row, x + width - 4, y + row + 1, (color & 0x00FFFFFF) | 0x55000000);
			}
		}
		// 斜向全息带：品红主色 + 青色数据线
		for (int row = 0; row < height; row += 7) {
			int left = x + (int) (width * (0.56F - 0.10F * (row / (float) height)));
			graphics.fill(left + (row * 3) % 28, y + row, x + width - 2, y + row + 1,
					(row / 7) % 3 == 0 ? 0x8845E6FF : 0x66FF3D6E);
		}
		graphics.fill(x + width - 2, y, x + width, y + height, Palette.CYAN);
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
