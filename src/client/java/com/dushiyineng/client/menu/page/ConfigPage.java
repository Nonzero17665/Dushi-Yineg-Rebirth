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
	/** 一行开关的高度，和 {@link Content#toggle} 的分隔线对齐。 */
	private static final int ROW_HEIGHT = 14;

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
				// 只有真正接上线的开关才做成可点的。其余两个对应的功能还没写，
				// 画成可点的假开关比不画更糟。
				Content.toggle(graphics, x, y, width, "战斗中锁面板", DshClientConfig.lockPanelInCombat());
				Content.toggle(graphics, x, y + ROW_HEIGHT, width, "屏幕晃动", DshClientConfig.screenShake());
				Content.row(graphics, x, y + ROW_HEIGHT * 2, width, "时缓流速",
						DshClientConfig.effectiveFlowPercent() + "%", Palette.PAPER);
				Content.toggle(graphics, x, y + ROW_HEIGHT * 3, width, "自己也减速",
						DshClientConfig.timeSelfSlowed());
				Content.row(graphics, x, y + ROW_HEIGHT * 4, width, "加速倍率",
						DshClientConfig.timeHastePercent() + "%", Palette.PAPER);
				int pending = y + ROW_HEIGHT * 5 + 6;
				Txt.draw(graphics, "格挡火花", x, pending, 0xFF5A5A66);
				Txt.draw(graphics, "待接入", x + width - Txt.width("待接入"), pending, 0xFF3F3F4A);
				Txt.draw(graphics, "命中顿帧", x, pending + 18, 0xFF5A5A66);
				Txt.draw(graphics, "待接入", x + width - Txt.width("待接入"), pending + 18, 0xFF3F3F4A);
			}
		}
	}

	/** 前两行是真开关（锁面板、屏幕晃动）；中间是极速者的流速/公平模式/加速倍率；最后两行待接入。 */
	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (button != 0 || this.colX < 0 || this.colY < 0) {
			return false;
		}
		if (mouseX < this.colX || mouseX > this.colX + this.colWidth) {
			return false;
		}
		int row = (int) ((mouseY - this.colY) / ROW_HEIGHT);
		if (mouseY < this.colY || row < 0 || row >= 5) {
			return false;
		}
		switch (row) {
			case 0 -> DshClientConfig.toggleLockPanel();
			case 1 -> DshClientConfig.toggleScreenShake();
			case 2 -> DshClientConfig.cycleTimeFlow();
			case 3 -> DshClientConfig.toggleTimeSelfSlowed();
			case 4 -> DshClientConfig.cycleTimeHaste();
			default -> {
			}
		}
		return true;
	}
}
