package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 状态主页。
 *
 * <p>E3 阶段只画骨架：数值全部是占位，等 E4 接上 {@code EnergyPool} 与身体属性。
 */
public class StatusPage implements Page {
	@Override
	public String tabLabel() {
		return "状态";
	}

	@Override
	public String hint() {
		return "状态主页：身体数据与能量。切页时三栏按方向进出。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "身体 · BODY";
			case 1 -> "本人 · SELF";
			default -> "概要 · SUMMARY";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				int cursor = y;
				cursor = Content.barRow(graphics, x, cursor, width, "体魄", "42 / 100", 0.42F, Palette.CYAN);
				cursor = Content.barRow(graphics, x, cursor, width, "反应", "56 / 100", 0.56F, Palette.PAPER);
				cursor = Content.barRow(graphics, x, cursor, width, "负荷", "31 / 100", 0.31F, 0xFFFF6B7D);
				cursor = Content.row(graphics, x, cursor, width, "能量回复", "0.5 / t", Palette.GRAY);
				Content.row(graphics, x, cursor, width, "防御窗口", "20 t", Palette.GRAY);
			}
			case 1 -> {
				Content.portrait(graphics, x, y, width, height, "未登记", "无 名", "NO.0000 / 第三区", "0000");
				int barY = y + height - 34;
				Txt.scaled(graphics, "92", x + 2, barY - 20, 2.0F, Palette.PAPER);
				Txt.draw(graphics, "/ 100 EN", x + 30, barY - 9, Palette.GRAY);
				Chrome.bar(graphics, x + 2, barY, width - 20, 5, 0.92F, Palette.BLOOD);
			}
			default -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "当前槽位", "01", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "装填", "3 / 6", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "交战时数", "—", Palette.DIM);
				cursor = Content.row(graphics, x, cursor, width, "格挡成功", "—", Palette.DIM);
				Content.row(graphics, x, cursor, width, "破防次数", "—", Palette.DIM);
			}
		}
	}
}
