package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 队伍页：可以拉别的玩家进队。
 *
 * <p>E3 只有骨架。真正的成员列表要等 E6 的队伍数据层（邀请、掉线、跨维度）。
 */
public class PartyPage implements Page {
	@Override
	public String tabLabel() {
		return "队伍";
	}

	@Override
	public String hint() {
		return "队伍：可邀请附近玩家同行，上限 4 人。不合并能量，也不共享本源。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "成员 · PARTY";
			case 1 -> "同行 · TOGETHER";
			default -> "详情 · DETAIL";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				Txt.draw(graphics, "你", x + 16, y, Palette.PAPER);
				Txt.draw(graphics, "在线", x + width - Txt.width("在线"), y, Palette.CYAN);
				graphics.fill(x, y + 1, x + 12, y + 9, 0xFF20202B);
				Chrome.rule(graphics, x, y + 11, width, Palette.LINE);
				Txt.draw(graphics, "邀请附近玩家", x, y + 24, Palette.DIM);
			}
			case 1 -> Content.portrait(graphics, x, y, width, height, "同行", "队 伍", "最多 4 人 / 无战力排名", "PARTY");
			default -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "人数", "1 / 4", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "本次同行", "—", Palette.DIM);
				cursor = Content.row(graphics, x, cursor, width, "最近协同", "—", Palette.DIM);
				Content.row(graphics, x, cursor, width, "队伍增益", "无", Palette.GRAY);
				Txt.draw(graphics, "组队只影响可见与通讯，", x, y + 120, 0xFF6C6C78);
				Txt.draw(graphics, "不产生任何数值加成。", x, y + 132, 0xFF6C6C78);
			}
		}
	}
}
