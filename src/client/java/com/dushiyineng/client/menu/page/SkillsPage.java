package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 技能页：左侧已拥有，右侧六个装填槽。
 *
 * <p>E3 只做排版，槽位内容写死在页面里。E4 接 {@code LoadoutSync} 后改为读客户端缓存。
 */
public class SkillsPage implements Page {
	private static final String[] KNOWN = {"轻击", "重击", "终结", "侧步", "定身"};
	private static final String[] SLOT_NAMES = {"轻击", "重击", "终结", null, null, null};
	private static final String[] SLOT_COSTS = {"−8", "−14", "−22", "", "", ""};

	@Override
	public String tabLabel() {
		return "技能";
	}

	@Override
	public String hint() {
		return "技能：左侧已拥有，右侧六个槽位。选中槽位后点技能装入，双击卸载。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "已拥有 · KNOWN";
			case 1 -> "本人 · SELF";
			default -> "槽位 · SLOTS";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> {
				int cursor = y;
				for (String name : KNOWN) {
					Txt.draw(graphics, name, x, cursor, Palette.PAPER);
					Txt.draw(graphics, "·", x + width - 6, cursor, Palette.BLOOD);
					Chrome.rule(graphics, x, cursor + 11, width, Palette.LINE);
					cursor += 14;
				}
			}
			case 1 -> {
				Content.portrait(graphics, x, y, width, height, "装填", "技 能", "同一技能只占一格", "SKILL");
				Txt.draw(graphics, "能量 92 / 100", x + 2, y + height - 30, Palette.GRAY);
			}
			default -> {
				int cursor = y;
				for (int i = 0; i < SLOT_NAMES.length; i++) {
					boolean filled = SLOT_NAMES[i] != null;
					Content.slot(graphics, x, cursor, width, 26, i,
							filled ? SLOT_NAMES[i] : "空槽", SLOT_COSTS[i], filled);
					cursor += 28;
				}
			}
		}
	}
}
