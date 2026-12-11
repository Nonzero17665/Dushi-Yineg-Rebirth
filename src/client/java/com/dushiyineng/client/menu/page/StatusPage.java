package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import net.minecraft.client.gui.GuiGraphics;

/** 状态主页。数值全部来自服务端每 5 tick 推送的快照。 */
public class StatusPage implements Page {
	@Override
	public String tabLabel() {
		return "状态";
	}

	@Override
	public String hint() {
		return "状态主页：身体数据与能量。能量与防御共用同一条池子。";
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
				cursor = Content.barRow(graphics, x, cursor, width, "体魄",
						ClientProfile.physique() + " / 100", ClientProfile.physique() / 100.0F, Palette.CYAN);
				cursor = Content.barRow(graphics, x, cursor, width, "反应",
						ClientProfile.reaction() + " / 100", ClientProfile.reaction() / 100.0F, Palette.PAPER);
				cursor = Content.barRow(graphics, x, cursor, width, "负荷",
						ClientProfile.load() + " / 100", ClientProfile.load() / 100.0F, 0xFFFF6B7D);
				cursor = Content.row(graphics, x, cursor, width, "能量",
						String.format("%.0f / %.0f", ClientProfile.energy(), ClientProfile.max()), Palette.PAPER);
				Content.row(graphics, x, cursor, width, "防御",
						ClientProfile.guarding() ? "举盾中" : "放下", Palette.GRAY);
			}
			case 1 -> {
				Content.portrait(graphics, x, y, width, height, "未登记", "无 名", "NO.0000 / 第三区", "0000");
				int barY = y + height - 34;
				int plateW = (int) (width * 0.52F);
				// 能量块压在红带左缘，垫一层暗底才读得出来
				graphics.fill(x, barY - 26, x + plateW, barY + 10, 0xE007070A);
				String value = String.format("%d", (int) ClientProfile.energy());
				Txt.scaled(graphics, value, x + 3, barY - 24, 2.0F, Palette.PAPER);
				Txt.draw(graphics, String.format("/ %.0f", ClientProfile.max()),
						x + 5 + Txt.width(value) * 2, barY - 12, Palette.GRAY);
				Chrome.bar(graphics, x + 3, barY, plateW - 6, 5, ClientProfile.energyRatio(), Palette.BLOOD);
			}
			default -> {
				int cursor = y;
				cursor = Content.row(graphics, x, cursor, width, "当前槽位",
						String.format("%02d", ClientLoadout.active() + 1), Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "装填",
						ClientLoadout.filledCount() + " / 6", Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "交战时数", "—", Palette.DIM);
				cursor = Content.row(graphics, x, cursor, width, "格挡成功", "—", Palette.DIM);
				Content.row(graphics, x, cursor, width, "破防次数", "—", Palette.DIM);
			}
		}
	}
}
