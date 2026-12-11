package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 技能页：左侧已拥有，右侧六个装填槽。
 *
 * <p>数据来自 {@code loadout_sync}，只包含已拥有的技能。没学过的技能在这里根本不存在 ——
 * 客户端拿不到完整技能表。
 */
public class SkillsPage implements Page {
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
				if (ClientLoadout.known().isEmpty()) {
					Txt.draw(graphics, "尚未觉醒。", x, y, Palette.GRAY);
					Txt.draw(graphics, "学会的技能才会出现在这里。", x, y + 14, Palette.DIM);
					return;
				}
				int cursor = y;
				for (ResourceLocation id : ClientLoadout.known()) {
					boolean equipped = isEquipped(id);
					Txt.draw(graphics, ClientLoadout.name(id), x, cursor,
							equipped ? Palette.PAPER : 0xFFA8A39A);
					if (equipped) {
						Txt.draw(graphics, "·", x + width - 6, cursor, Palette.BLOOD);
					}
					Chrome.rule(graphics, x, cursor + 11, width, Palette.LINE);
					cursor += 14;
				}
			}
			case 1 -> {
				Content.portrait(graphics, x, y, width, height, "装填", "技 能", "同一技能只占一格", "SKILL");
				int plateW = (int) (width * 0.52F);
				graphics.fill(x, y + height - 28, x + plateW, y + height - 6, 0xE007070A);
				Txt.draw(graphics, String.format("%.0f / %.0f", ClientProfile.energy(), ClientProfile.max()),
						x + 3, y + height - 20, Palette.GRAY);
			}
			default -> {
				int cursor = y;
				for (int i = 0; i < 6; i++) {
					boolean filled = ClientLoadout.slot(i) != null;
					Content.slot(graphics, x, cursor, width, 26, i, ClientLoadout.slotName(i), "", filled);
					if (i == ClientLoadout.active() && filled) {
						Chrome.rule(graphics, x, cursor + 26, width, Palette.BLOOD);
					}
					cursor += 28;
				}
			}
		}
	}

	private static boolean isEquipped(ResourceLocation id) {
		for (int i = 0; i < 6; i++) {
			if (id.equals(ClientLoadout.slot(i))) {
				return true;
			}
		}
		return false;
	}
}
