package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 试炼页：训练成绩只留在这里，不做排行、不发通知。
 */
public class TrialsPage implements Page {
	@Override
	public String tabLabel() {
		return "试炼";
	}

	@Override
	public String hint() {
		return "试炼：成绩只留在本页，不做排行、不发通知。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "项目 · TRIAL";
			case 1 -> "训练 · DRILL";
			default -> "记录 · RECORD";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "八格靶", "已解锁", Palette.CYAN);
				cursor = Content.row(graphics, x, cursor, width, "连段", "已解锁", Palette.CYAN);
				cursor = Content.row(graphics, x, cursor, width, "格挡", "已解锁", Palette.CYAN);
				Content.row(graphics, x, cursor, width, "对撞", "未解锁", Palette.DIM);
			}
			case 1 -> Content.portrait(graphics, x, y, width, height, "训练", "试 炼", "不计入评级", "TRIAL");
			default -> {
				int cursor = y;
				cursor = Content.barRow(graphics, x, cursor, width, "八格靶 · 命中", "8 / 10", 0.8F, Palette.CYAN);
				cursor = Content.barRow(graphics, x, cursor, width, "连段 · 接续", "3 / 3", 1.0F, Palette.PAPER);
				cursor = Content.barRow(graphics, x, cursor, width, "格挡 · 完美", "2 / 5", 0.4F, Palette.BLOOD);
				Txt.draw(graphics, "成绩只用于自检，", x, cursor + 6, 0xFF6C6C78);
				Txt.draw(graphics, "不影响任何战斗数值。", x, cursor + 18, 0xFF6C6C78);
			}
		}
	}
}
