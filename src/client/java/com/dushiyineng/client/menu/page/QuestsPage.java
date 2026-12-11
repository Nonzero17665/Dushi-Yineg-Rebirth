package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 任务页。
 *
 * <p>条目只陈列"我知道什么"，不给坐标、不给路线、不做自动追踪。
 */
public class QuestsPage implements Page {
	private static final String[] TITLES = {"北区停电的第七夜", "旧公寓的租客名单", "把东西送到三号门", "我为什么没死"};
	private static final String[] KINDS = {"线索 · 未解", "线索 · 进行", "委托 · 待确认", "自述 · 长期"};

	@Override
	public String tabLabel() {
		return "任务";
	}

	@Override
	public String hint() {
		return "任务：没有自动追踪，也没有弹窗。线索只能自己去摸。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "分类 · KIND";
			case 1 -> "进行 · ACTIVE";
			default -> "条目 · ENTRIES";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "线索", "7", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "委托", "2", Palette.PAPER);
				Content.row(graphics, x, cursor, width, "自述", "1", Palette.PAPER);
				Txt.draw(graphics, "任务不弹提示、不指引坐标。", x, y + 74, 0xFF6C6C78);
				Txt.draw(graphics, "线索只从人、地点、物件里读出来。", x, y + 86, 0xFF6C6C78);
			}
			case 1 -> Content.portrait(graphics, x, y, width, height, "进行中", "任 务", "3 条 / 无自动追踪", "TASK");
			default -> {
				int cursor = y;
				for (int i = 0; i < TITLES.length; i++) {
					Txt.draw(graphics, Txt.clip(TITLES[i], width - 8), x, cursor, 0xFFC8C3B9);
					Txt.draw(graphics, KINDS[i], x, cursor + 10, i == 0 ? Palette.BLOOD : Palette.DIM);
					Chrome.rule(graphics, x, cursor + 20, width, Palette.LINE);
					cursor += 26;
				}
			}
		}
	}
}
