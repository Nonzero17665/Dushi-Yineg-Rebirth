package com.dushiyineng.client.menu;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 页面里反复出现的几种小块。抽出来是为了让六个页面看起来是同一套界面，
 * 而不是六个人各画各的。
 */
public final class Content {
	private Content() {
	}

	/** 一行键值，下面带一条细线。 */
	public static int row(GuiGraphics graphics, int x, int y, int width, String key, String value, int valueColor) {
		Txt.draw(graphics, key, x, y, 0xFFA8A39A);
		Txt.draw(graphics, value, x + width - Txt.width(value), y, valueColor);
		Chrome.rule(graphics, x, y + 11, width, Palette.LINE);
		return y + 14;
	}

	/** 一行键值 + 进度条。 */
	public static int barRow(GuiGraphics graphics, int x, int y, int width, String key, String value,
			float ratio, int color) {
		Txt.draw(graphics, key, x, y, 0xFFA8A39A);
		Txt.draw(graphics, value, x + width - Txt.width(value), y, Palette.PAPER);
		Chrome.bar(graphics, x, y + 11, width, 4, ratio, color);
		return y + 19;
	}

	/**
	 * 中栏人像区。所有页面共用同一套构图，换页时中栏不会跳。
	 *
	 * @param watermark 背景大字，低透明度
	 */
	public static void portrait(GuiGraphics graphics, int x, int y, int width, int height,
			String tag, String name, String sub, String watermark) {
		Chrome.wedge(graphics, x + width / 2, y, width / 2, height, Palette.BLOOD);

		// 大字压在右侧斜块上，不占底部的能量条位置
		float wmScale = 2.4F;
		int wmWidth = (int) (Txt.width(watermark) * wmScale);
		Txt.scaled(graphics, watermark, x + width - wmWidth - 4, y + 24, wmScale, 0x22F3EFE6);

		int tagWidth = Txt.width(tag) + 8;
		Chrome.shape(graphics, x + 7, y + 7, tagWidth, 11, Palette.PAPER);
		Txt.draw(graphics, tag, x + 11, y + 8, Palette.INK);

		Txt.scaled(graphics, name, x + 7, y + 24, 2.0F, Palette.PAPER);
		Txt.draw(graphics, sub, x + 8, y + 46, Palette.GRAY);
	}

	/** 装填槽。空槽只画底，实槽反色。 */
	public static void slot(GuiGraphics graphics, int x, int y, int width, int height,
			int index, String name, String cost, boolean filled) {
		Chrome.shape(graphics, x, y, width, height, filled ? Palette.PAPER : 0xFF13131A);
		Txt.draw(graphics, String.format("%02d", index + 1), x + 6, y + (height - 8) / 2,
				filled ? 0x44FFFFFF : Palette.DIM);
		Txt.draw(graphics, Txt.clip(name, width - 42), x + 24, y + (height - 8) / 2,
				filled ? Palette.INK : 0xFF4D4D59);
		if (filled) {
			Txt.draw(graphics, cost, x + width - 24, y + (height - 8) / 2, 0x66000000);
		}
	}

	/** 开关。状态只画，不点击。 */
	public static void toggle(GuiGraphics graphics, int x, int y, int width, String label, boolean on) {
		Txt.draw(graphics, label, x, y, 0xFFB8B3A9);
		int sw = 16;
		int sx = x + width - sw;
		graphics.fill(sx, y - 1, sx + sw, y + 7, on ? 0xFF2A1015 : 0xFF1C1C25);
		graphics.fill(sx, y - 1, sx + sw, y, on ? Palette.BLOOD : 0xFF2A2A35);
		graphics.fill(sx + (on ? 9 : 1), y, sx + (on ? 15 : 7), y + 6, on ? Palette.BLOOD : 0xFF5A5A66);
		Chrome.rule(graphics, x, y + 12, width, Palette.LINE);
	}
}
