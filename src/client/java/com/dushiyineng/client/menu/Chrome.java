package com.dushiyineng.client.menu;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 全系图形基元：干净的全息玻璃面板、圆角卡片、下划线页签与胶囊按钮。
 *
 * <p>设计原则：
 * <ul>
 *   <li>少即是多 —— 面板只保留 1px 描边、顶部细高光与一层轻投影，不再叠扫描线/角标；</li>
 *   <li>层次靠明度，不靠边框堆叠：底 → 卡片 → 悬浮/选中 三级蓝灰；</li>
 *   <li>强调色只给状态：青=可操作，品红=警示/选中，金=通用，绿=成功。</li>
 * </ul>
 *
 * <p>MC 没有矢量绘制，圆角与斜边都用逐行收缩的矩形拼出来；所有坐标按逻辑像素。
 */
public final class Chrome {
	/** 兼容旧调用：小尺寸切角保留这个常量。 */
	public static final int SLANT = 5;
	/** 卡片圆角半径。 */
	public static final int RADIUS = 4;

	private Chrome() {
	}

	// ------------------------------------------------------------------
	// 基础形状
	// ------------------------------------------------------------------

	/** 兼容旧调用：实心圆角块（原斜切块已统一为近似圆角）。 */
	public static void shape(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		rounded(graphics, x, y, width, height, Math.min(RADIUS, Math.min(width, height) / 2), color);
	}

	/** 圆角矩形：逐行收缩四角，半径最多取宽高的一半。 */
	public static void rounded(GuiGraphics graphics, int x, int y, int width, int height, int radius, int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int r = Math.min(radius, Math.min(width, height) / 2);
		if (r <= 0) {
			graphics.fill(x, y, x + width, y + height, color);
			return;
		}
		// 上圆角
		for (int i = 0; i < r; i++) {
			int inset = r - i;
			graphics.fill(x + inset, y + i, x + width - inset, y + i + 1, color);
		}
		// 中段
		graphics.fill(x, y + r, x + width, y + height - r, color);
		// 下圆角
		for (int i = 0; i < r; i++) {
			int inset = i + 1;
			graphics.fill(x + inset, y + height - r + i, x + width - inset, y + height - r + i + 1, color);
		}
	}

	/** 全屏底板：深色渐变 + 稀疏点阵 + 顶部冷光。不再画密集网格与四角括号。 */
	public static void backdrop(GuiGraphics graphics, int width, int height) {
		graphics.fill(0, 0, width, height, Palette.INK);
		// 顶部冷光渐隐
		for (int i = 0; i < 10; i++) {
			int alpha = Math.max(0, 24 - i * 3);
			graphics.fill(0, i * 9, width, i * 9 + 9, (alpha << 24) | 0x1E5E8C);
		}
		// 底部暗角
		for (int i = 0; i < 5; i++) {
			int alpha = 8 + i * 4;
			graphics.fill(0, height - (5 - i) * 8, width, height - (4 - i) * 8, (alpha << 24) | 0x000000);
		}
		// 稀疏点阵：每 24 像素一个小点，低对比，只提供空间感
		for (int gx = 16; gx < width; gx += 24) {
			for (int gy = 16; gy < height; gy += 24) {
				graphics.fill(gx, gy, gx + 1, gy + 1, 0x2A4A7C98);
			}
		}
		// 顶部一条极细的青色数据线
		graphics.fill(0, 0, width, 1, Palette.alpha(Palette.CYAN, 0.35F));
	}

	/** 面板：轻投影 + 1px 描边 + 顶部细高光 + 填充。极为克制，所有屏幕共用。 */
	public static void panel(GuiGraphics graphics, int x, int y, int width, int height, int border, int fill) {
		if (width <= 0 || height <= 0) {
			return;
		}
		// 软阴影（右下 2px）
		rounded(graphics, x + 2, y + 2, width, height, RADIUS, 0x30000000);
		// 描边
		rounded(graphics, x, y, width, height, RADIUS, border);
		// 填充
		rounded(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(1, RADIUS - 1), fill);
		// 顶部细高光
		graphics.fill(x + 6, y + 1, x + width - 6, y + 2, 0x18FFFFFF);
	}

	/** 带左侧色条的面板：用于需要“主强调”的卡片（通用页、Capstone 侧栏等）。 */
	public static void accentPanel(GuiGraphics graphics, int x, int y, int width, int height,
			int border, int fill, int accent) {
		panel(graphics, x, y, width, height, border, fill);
		rounded(graphics, x + 1, y + 8, 2, height - 16, 1, accent);
	}

	/** 左上角的两笔勾角；保留给旧页面做轻微装饰。 */
	public static void corner(GuiGraphics graphics, int x, int y, int color) {
		graphics.fill(x, y, x + 7, y + 1, color);
		graphics.fill(x, y, x + 1, y + 7, color);
	}

	/** 右下角勾角。 */
	public static void corner(GuiGraphics graphics, int x, int y, int color, boolean bottomRight) {
		if (!bottomRight) {
			corner(graphics, x, y, color);
			return;
		}
		graphics.fill(x + 1, y + 6, x + 8, y + 7, color);
		graphics.fill(x + 7, y, x + 8, y + 7, color);
	}

	// ------------------------------------------------------------------
	// 导航与控件
	// ------------------------------------------------------------------

	/** 下划线页签：未选中为灰字，选中为青字 + 2px 高光下划线。 */
	public static void tab(GuiGraphics graphics, int x, int y, int width, int height, String label, boolean active) {
		int fg = active ? Palette.CYAN : Palette.GRAY;
		Txt.centered(graphics, label, x, width, y + (height - 8) / 2, fg);
		if (active) {
			int lineW = Math.min(width, Math.max(16, Txt.width(label) + 8));
			int lx = x + (width - lineW) / 2;
			graphics.fill(lx, y + height - 1, lx + lineW, y + height + 1, Palette.CYAN);
			graphics.fill(lx, y + height + 1, lx + lineW, y + height + 2, 0x334FDFFF);
		} else {
			graphics.fill(x + (width - 12) / 2, y + height - 1, x + (width + 12) / 2, y + height, Palette.LINE);
		}
	}

	/** 胶囊按钮：hover/选中由外部传入。primary 强调按钮以强调色填充反白字。 */
	public static void button(GuiGraphics graphics, int x, int y, int width, int height, String label,
			int accent, boolean hover, boolean enabled, boolean primary) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int radius = Math.min(5, height / 2);
		if (!enabled) {
			rounded(graphics, x, y, width, height, radius, Palette.LINE);
			rounded(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(1, radius - 1), 0xCC081320);
			Txt.centered(graphics, label, x, width, y + (height - 8) / 2, Palette.DIM);
			return;
		}
		if (primary) {
			int fill = hover ? Palette.mix(accent, Palette.PAPER, 0.22F) : accent;
			rounded(graphics, x, y, width, height, radius, fill);
			graphics.fill(x + 6, y + 1, x + width - 6, y + 2, 0x55FFFFFF);
			Txt.centered(graphics, label, x, width, y + (height - 8) / 2, Palette.INK);
		} else {
			int border = hover ? accent : Palette.BORDER_HI;
			int fill = hover ? Palette.SURFACE_HI : Palette.SURFACE;
			rounded(graphics, x, y, width, height, radius, border);
			rounded(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(1, radius - 1), fill);
			Txt.centered(graphics, label, x, width, y + (height - 8) / 2, hover ? Palette.PAPER : Palette.GRAY);
		}
	}

	/** 小标签：圆角胶囊底 + 文字。返回占用宽度。 */
	public static int chip(GuiGraphics graphics, int x, int y, String text, int fg, int bg) {
		int w = Txt.width(text) + 10;
		rounded(graphics, x, y, w, 11, 5, bg);
		Txt.draw(graphics, text, x + 5, y + 2, fg);
		return w;
	}

	/** 状态点：实心小圆点（3×3 近似）。 */
	public static void dot(GuiGraphics graphics, int x, int y, int color) {
		graphics.fill(x + 1, y, x + 3, y + 4, color);
		graphics.fill(x, y + 1, x + 4, y + 3, color);
	}

	/** 键盘提示小键帽：返回占用宽度。 */
	public static int keycap(GuiGraphics graphics, int x, int y, String label, boolean active) {
		int w = Math.max(11, Txt.width(label) + 8);
		int border = active ? Palette.CYAN : Palette.BORDER_HI;
		int fill = active ? Palette.SURFACE_HI : Palette.SURFACE;
		rounded(graphics, x, y, w, 11, 3, border);
		rounded(graphics, x + 1, y + 1, w - 2, 9, 2, fill);
		Txt.centered(graphics, label, x, w, y + 2, active ? Palette.PAPER : Palette.GRAY);
		return w;
	}

	// ------------------------------------------------------------------
	// 线与条形
	// ------------------------------------------------------------------

	/** 一条横向细线。 */
	public static void rule(GuiGraphics graphics, int x, int y, int width, int color) {
		graphics.fill(x, y, x + width, y + 1, color);
	}

	/** 进度条：圆角底槽 + 圆角填充 + 顶部高光。 */
	public static void bar(GuiGraphics graphics, int x, int y, int width, int height, float ratio, int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int radius = Math.max(1, height / 2);
		rounded(graphics, x, y, width, height, radius, 0xFF12263A);
		int clamped = Math.round(width * Math.max(0.0F, Math.min(1.0F, ratio)));
		int filled = clamped <= 0 ? 0 : Math.max(height, clamped);
		if (filled > 0) {
			rounded(graphics, x, y, filled, height, radius, color);
			graphics.fill(x + Math.min(filled, radius), y + 1, x + filled - Math.min(filled, radius), y + 2,
					0x66FFFFFF);
		}
	}

	// ------------------------------------------------------------------
	// 人物/装饰
	// ------------------------------------------------------------------

	/**
	 * 头像区背景：极淡的冷暖全息光晕（不再使用大块红色斜带）。
	 * 原参数 {@code color} 作为光晕色保留。
	 */
	public static void band(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		int rgb = color & 0xFFFFFF;
		int cx = x + (int) (width * 0.62F);
		for (int row = 0; row < height; row++) {
			float t = row / (float) Math.max(1, height - 1);
			float fall = 1.0F - (float) Math.pow(Math.abs(t - 0.55F) / 0.55F, 2.0D);
			if (fall <= 0.0F) {
				continue;
			}
			int alpha = (int) (18.0F * fall);
			int half = (int) (width * 0.34F * (0.45F + 0.55F * fall));
			graphics.fill(cx - half, y + row, cx + half, y + row + 1, (alpha << 24) | rgb);
		}
		// 右侧 3 条很淡的纵向数据线，给人物一点“全息投影”的空间感
		for (int i = 0; i < 3; i++) {
			int lx = x + width - 12 - i * 8;
			graphics.fill(lx, y + 10, lx + 1, y + height - 10, 0x222F8FC4);
		}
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
