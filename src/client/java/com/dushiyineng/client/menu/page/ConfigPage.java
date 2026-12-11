package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.config.DshClientConfig;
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
	private int colX = -1;
	private int colY = -1;
	private int colWidth;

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
				this.colX = x;
				this.colY = y;
				this.colWidth = width;
				// 只有真正接上线的开关才做成可点的。其余三个对应的功能还没写，
				// 画成可点的假开关比不画更糟。
				Content.toggle(graphics, x, y, width, "战斗中锁面板", DshClientConfig.lockPanelInCombat());
				Txt.draw(graphics, "格挡火花", x, y + 26, 0xFF5A5A66);
				Txt.draw(graphics, "待接入", x + width - Txt.width("待接入"), y + 26, 0xFF3F3F4A);
				Txt.draw(graphics, "命中顿帧", x, y + 44, 0xFF5A5A66);
				Txt.draw(graphics, "待接入", x + width - Txt.width("待接入"), y + 44, 0xFF3F3F4A);
				Txt.draw(graphics, "屏幕晃动", x, y + 62, 0xFF5A5A66);
				Txt.draw(graphics, "待接入", x + width - Txt.width("待接入"), y + 62, 0xFF3F3F4A);
			}
		}
	}

	/** 只有"战斗中锁面板"这一行可点；其余行是待接入，点了不响应。 */
	@Override
	public boolean clicked(double mouseX, double mouseY) {
		if (this.colX < 0 || this.colY < 0) {
			return false;
		}
		if (mouseX < this.colX || mouseX > this.colX + this.colWidth) {
			return false;
		}
		if (mouseY < this.colY || mouseY >= this.colY + 24) {
			return false;
		}
		DshClientConfig.toggleLockPanel();
		return true;
	}
}
