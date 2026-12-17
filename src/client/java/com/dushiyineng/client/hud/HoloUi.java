package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 第一人称 HUD 的全息绘制基元。
 *
 * <p>参考 AcademyCraft-Reborn 的 HUD 语言：以透明深色平面 + 细白线 + 少量语义色（青 / 琥珀 / 品红）
 * 构成“贴在视野边缘的约束型仪表”，而不是一堆圆角卡片。这里只使用方形 / 小切角、
 * 1px 细线与明确的端点，不依赖贴图，保证任意 GUI Scale 下都保持锐利。
 */
final class HoloUi {
	private HoloUi() {
	}

	/** 四角切角的矩形面：扫描线行填充，切角大小用逻辑像素。 */
	static void chamfer(GuiGraphics g, int x, int y, int w, int h, int cut, int color) {
		if (w <= 0 || h <= 0) {
			return;
		}
		cut = Math.max(0, Math.min(cut, Math.min(w, h) / 2));
		for (int row = 0; row < h; row++) {
			int inset = 0;
			if (row < cut) {
				inset = cut - row;
			}
			if (row >= h - cut) {
				inset = Math.max(inset, cut - (h - 1 - row));
			}
			int x0 = x + inset;
			int x1 = x + w - inset;
			if (x1 > x0) {
				g.fill(x0, y + row, x1, y + row + 1, color);
			}
		}
	}

	/** 外描边 + 内填色的切角面板。 */
	static void plate(GuiGraphics g, int x, int y, int w, int h, int cut, int border, int fill) {
		if (w <= 0 || h <= 0) {
			return;
		}
		chamfer(g, x, y, w, h, cut, border);
		if (w > 2 && h > 2) {
			chamfer(g, x + 1, y + 1, w - 2, h - 2, Math.max(1, cut - 1), fill);
		}
	}

	static void diamond(GuiGraphics g, int cx, int cy, int radius, int color) {
		for (int dy = -radius; dy <= radius; dy++) {
			int half = radius - Math.abs(dy);
			if (half < 0) {
				continue;
			}
			g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
		}
	}

	/** 只在左/右端画一条竖线，用于括号与刻度。 */
	static void vTick(GuiGraphics g, int x, int y0, int y1, int thickness, int color) {
		int x1 = x + Math.max(1, thickness);
		int a = Math.min(y0, y1);
		int b = Math.max(y0, y1);
		if (b > a) {
			g.fill(x, a, x1, b, color);
		}
	}

	static void hTick(GuiGraphics g, int x0, int x1, int y, int thickness, int color) {
		int a = Math.min(x0, x1);
		int b = Math.max(x0, x1);
		int y1 = y + Math.max(1, thickness);
		if (b > a) {
			g.fill(a, y, b, y1, color);
		}
	}

	/** 屏幕 / 面板四角的 L 形括号。quadrant: 0=TL 1=TR 2=BL 3=BR。 */
	static void corner(GuiGraphics g, int x, int y, int size, int thickness, int color, int quadrant) {
		int t = Math.max(1, thickness);
		int s = Math.max(t, size);
		boolean right = quadrant == 1 || quadrant == 3;
		boolean bottom = quadrant == 2 || quadrant == 3;
		int hx = right ? x - s + 1 : x;
		int vy = bottom ? y - s + 1 : y;
		g.fill(hx, y, hx + s, y + t, color);
		g.fill(right ? x - t + 1 : x, vy, right ? x + 1 : x + t, vy + s, color);
	}

	static int width(String text, float scale) {
		return (int) Math.ceil(Txt.width(text) * scale);
	}

	static void text(GuiGraphics g, String text, int x, int y, float scale, int color) {
		Txt.scaled(g, text, x, y, scale, color);
	}

	/** 直接落在世界上的小字：带一点偏移阴影，雪地 / 天空上也读得出来。 */
	static void textShadow(GuiGraphics g, String text, int x, int y, float scale, int color) {
		Txt.scaled(g, text, x + 1, y + 1, scale, 0x99000000);
		Txt.scaled(g, text, x, y, scale, color);
	}

	static void textCentered(GuiGraphics g, String text, int centerX, int y, float scale, int color,
			boolean shadow) {
		int x = centerX - width(text, scale) / 2;
		if (shadow) {
			textShadow(g, text, x, y, scale, color);
		} else {
			text(g, text, x, y, scale, color);
		}
	}

	static void textRight(GuiGraphics g, String text, int rightX, int y, float scale, int color,
			boolean shadow) {
		int x = rightX - width(text, scale);
		if (shadow) {
			textShadow(g, text, x, y, scale, color);
		} else {
			text(g, text, x, y, scale, color);
		}
	}

	static String clip(String text, int maxPixelWidth, float scale) {
		if (maxPixelWidth <= 0) {
			return "";
		}
		if (width(text, scale) <= maxPixelWidth) {
			return text;
		}
		return Txt.clip(text, (int) Math.floor(maxPixelWidth / Math.max(0.01F, scale)));
	}

	/** 单色加 alpha：用于把已带 alpha 的 token 再乘一层 HUD 淡出。 */
	static int mul(int color, float alpha) {
		int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, alpha)));
		return (a << 24) | (color & 0xFFFFFF);
	}
}
