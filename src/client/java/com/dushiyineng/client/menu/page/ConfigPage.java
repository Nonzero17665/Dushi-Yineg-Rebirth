package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 设置页：只有开关，没有数值。
 *
 * <p>E3 只画状态。落盘与真正的开关逻辑在 E5。
 */
public class ConfigPage implements Page {
	@Override
	public String tabLabel() {
		return "设置";
	}

	@Override
	public String hint() {
		return "设置：只有开关，没有数值。键位沿原版设置界面。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "分组 · GROUP";
			case 1 -> "系统 · SYSTEM";
			default -> "选项 · OPTIONS";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "操作", "3", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "界面", "2", Palette.PAPER);
				Content.row(graphics, x, cursor, width, "提示", "1", Palette.PAPER);
				Txt.draw(graphics, "这里只放开关，不放数值。", x, y + 74, 0xFF6C6C78);
			}
			case 1 -> Content.portrait(graphics, x, y, width, height, "设置", "系 统", "本模组", "SYSTEM");
			default -> {
				int cursor = y;
				Content.toggle(graphics, x, cursor, width, "格挡火花", true);
				cursor += 18;
				Content.toggle(graphics, x, cursor, width, "命中顿帧", true);
				cursor += 18;
				Content.toggle(graphics, x, cursor, width, "屏幕晃动", false);
				cursor += 18;
				Content.toggle(graphics, x, cursor, width, "战斗中锁面板", true);
			}
		}
	}
}
