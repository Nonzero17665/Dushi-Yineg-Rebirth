package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.hud.SkillIcons;
import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.net.DshNetworking;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 技能页：左侧已拥有，右侧六个装填槽。
 *
 * <p>数据来自 {@code loadout_sync}，只包含已拥有的技能。没学过的技能在这里根本不存在 ——
 * 客户端拿不到完整技能表。
 *
 * <p>点击规则（和铁魔法一样是"选槽 → 装"两步）：点右侧槽位切当前槽，点左侧技能往当前槽装；
 * 点已装在当前槽的技能则卸下。
 */
public class SkillsPage implements Page {
	private int leftX = -1;
	private int leftY = -1;
	private int leftWidth;
	private int rightX = -1;
	private int rightY = -1;
	private int rightWidth;

	private static final int SLOT_PITCH = 28;
	private static final int ROW_PITCH = 14;
	private int hoverSlot = -1;
	private int hoverKnown = -1;

	@Override
	public String tabLabel() {
		return "技能";
	}

	@Override
	public String hint() {
		return "技能：点右侧槽位切换当前槽，点左侧技能装入；点已装技能卸下。";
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
				this.leftX = x;
				this.leftY = y;
				this.leftWidth = width;
				if (ClientLoadout.known().isEmpty()) {
					Txt.draw(graphics, "尚未觉醒。", x, y, Palette.GRAY);
					Txt.draw(graphics, "学会的技能才会出现在这里。", x, y + 14, Palette.DIM);
					return;
				}
				int cursor = y;
				int row = 0;
				this.hoverKnown = -1;
				for (ResourceLocation id : ClientLoadout.known()) {
					boolean equipped = isEquipped(id);
					boolean hover = mouseX >= x && mouseX <= x + width
							&& mouseY >= cursor && mouseY <= cursor + 12;
					if (hover) {
						this.hoverKnown = row;
						graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + 12, 0x1A52E6FF);
						graphics.fill(x - 2, cursor - 1, x - 1, cursor + 12, Palette.BLOOD);
					}
					SkillIcons.draw(graphics, id, x, cursor - 1, 12, 1.0F);
					Txt.draw(graphics, Txt.clip(ClientLoadout.name(id), width - 20), x + 16, cursor,
							equipped ? Palette.PAPER : Palette.GRAY);
					if (equipped) {
						Txt.draw(graphics, "·", x + width - 6, cursor, Palette.BLOOD);
					}
					Chrome.rule(graphics, x, cursor + 11, width, Palette.LINE);
					cursor += ROW_PITCH;
					row++;
				}
				Txt.draw(graphics, "点技能装入当前槽 · 再点卸下", x, y + height - 10, Palette.DIM);
			}
			case 1 -> {
				Content.portrait(graphics, x, y, width, height, "装填", "技 能", "同一技能只占一格", "SKILL");
				int plateW = (int) (width * 0.52F);
				Chrome.rounded(graphics, x, y + height - 28, plateW, 21, 4, Palette.alpha(Palette.CYAN, 0.30F));
				Chrome.rounded(graphics, x + 1, y + height - 27, plateW - 2, 19, 3, 0xE60A1828);
				Txt.draw(graphics, String.format("%.0f / %.0f", ClientProfile.energy(), ClientProfile.max()),
						x + 6, y + height - 21, Palette.PAPER);
			}
			default -> {
				this.rightX = x;
				this.rightY = y;
				this.rightWidth = width;
				int cursor = y;
				this.hoverSlot = -1;
				for (int i = 0; i < 6; i++) {
					boolean filled = ClientLoadout.slot(i) != null;
					boolean hover = mouseX >= x && mouseX <= x + width
							&& mouseY >= cursor && mouseY < cursor + 26;
					Content.slot(graphics, x, cursor, width, 26, i, ClientLoadout.slot(i),
							ClientLoadout.slotName(i), "", filled);
					if (hover) {
						this.hoverSlot = i;
						// 只描一圈，不盖住图标读数
						graphics.fill(x, cursor, x + width, cursor + 1, Palette.BLOOD);
						graphics.fill(x, cursor + 25, x + width, cursor + 26, Palette.BLOOD);
						graphics.fill(x, cursor, x + 1, cursor + 26, Palette.BLOOD);
						graphics.fill(x + width - 1, cursor, x + width, cursor + 26, Palette.BLOOD);
					}
					if (i == ClientLoadout.active()) {
						Chrome.rule(graphics, x, cursor + 26, width, Palette.BLOOD);
					}
					cursor += SLOT_PITCH;
				}
				String hint = ClientLoadout.slot(ClientLoadout.active()) == null
						? "当前槽为空 · 点左侧技能装入"
						: "左键选槽换技能 · 右键清空该槽";
				Txt.draw(graphics, hint, x, y + height - 10, Palette.DIM);
			}
		}
	}

	/**
	 * 右栏：左键选槽（空槽也能选，选中后才是装填落点），右键清空该槽。
	 * 左栏：左键把技能装进当前槽；当前槽里已经是它则卸下。
	 */
	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (this.rightX >= 0 && mouseX >= this.rightX && mouseX <= this.rightX + this.rightWidth
				&& mouseY >= this.rightY && mouseY < this.rightY + 6 * SLOT_PITCH) {
			int slot = (int) ((mouseY - this.rightY) / SLOT_PITCH);
			if (slot >= 0 && slot < 6) {
				if (button == 1) {
					if (ClientLoadout.slot(slot) != null) {
						ClientPlayNetworking.send(new DshNetworking.EquipPayload(
								slot, Optional.empty()));
					}
				} else if (button == 0) {
					ClientPlayNetworking.send(new DshNetworking.SelectSlotPayload(slot));
				}
				return true;
			}
		}

		if (button == 0 && this.leftX >= 0 && mouseX >= this.leftX
				&& mouseX <= this.leftX + this.leftWidth
				&& mouseY >= this.leftY && mouseY < this.leftY + ClientLoadout.known().size() * ROW_PITCH) {
			int row = (int) ((mouseY - this.leftY) / ROW_PITCH);
			if (row >= 0 && row < ClientLoadout.known().size()) {
				ResourceLocation id = ClientLoadout.known().get(row);
				int active = ClientLoadout.active();
				// 已装在这个槽上 → 卸下；否则装进去
				boolean alreadyHere = id.equals(ClientLoadout.slot(active));
				ClientPlayNetworking.send(new DshNetworking.EquipPayload(active,
						alreadyHere ? Optional.empty() : Optional.of(id)));
				return true;
			}
		}
		return false;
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
