package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.client.state.ClientFactions;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** 状态主页。数值全部来自服务端每 5 tick 推送的快照。 */
public class StatusPage implements Page {
	private int statX = -1;
	private int statWidth;
	private final int[] statRowY = new int[4];
	private int awakenX = -1;
	private int awakenY = -1;
	private int awakenWidth;

	@Override
	public String tabLabel() {
		return "状态";
	}

	@Override
	public String hint() {
		return "状态主页：四维以基础 20 起算、条上显示已投入点数；点击 + 消耗自由点（剩余 "
				+ ClientProfile.freePoints() + "）。";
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
				this.statX = x;
				this.statWidth = width;
				int cursor = y;
				// 四维的 20 点是“零加成基线”，不是已投入的点数；
				// 这里明确写出基线，并把条与数字都改成“已投入 / 可投入”，避免 20/40 像半管已加点。
				Txt.draw(graphics, "基础 " + ProfileState.BASE + " · 以下为已投点数", x, cursor, Palette.DIM);
				cursor += 11;
				int free = ClientProfile.freePoints();
				if (free > 0) {
					Txt.draw(graphics, "自由点 " + free + " · 点击 + 加点", x, cursor, Palette.CYAN);
				} else {
					Txt.draw(graphics, "自由点 0", x, cursor, Palette.DIM);
				}
				cursor += 11;
				int cap = Math.max(ProfileState.BASE + 1, ClientProfile.statCap());
				statRowY[0] = cursor;
				cursor = statBar(graphics, x, cursor, width, "体魄",
						ClientProfile.physique(), cap, Palette.CYAN, mouseX, mouseY);
				statRowY[1] = cursor;
				cursor = statBar(graphics, x, cursor, width, "反应",
						ClientProfile.reaction(), cap, Palette.PAPER, mouseX, mouseY);
				statRowY[2] = cursor;
				cursor = statBar(graphics, x, cursor, width, "负荷",
						ClientProfile.load(), cap, Palette.BLOOD, mouseX, mouseY);
				statRowY[3] = cursor;
				cursor = statBar(graphics, x, cursor, width, "威力",
						ClientProfile.potency(), cap, Palette.GOLD, mouseX, mouseY);
				var player = Minecraft.getInstance().player;
				cursor = Content.row(graphics, x, cursor, width, "生命",
						player == null ? "—" : String.format("%.0f / %.0f", player.getHealth(), player.getMaxHealth()),
						Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "能量",
						String.format("%.0f / %.0f", ClientProfile.energy(), ClientProfile.max()), Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "防御",
						ClientProfile.guarding() ? "举盾中" : "放下", Palette.GRAY);
				cursor = Content.row(graphics, x, cursor, width, "异能", ClientAbility.name(), Palette.PAPER);
				cursor = Content.row(graphics, x, cursor, width, "稀有度",
						ClientAbility.awakened() ? ClientAbility.rarityName() : "—", Palette.GRAY);
				cursor = Content.row(graphics, x, cursor, width, "评定",
						ClientAbility.awakened() ? ClientAbility.gradeName() : "—", Palette.GRAY);
				// 登记等级 = 管理局认为你有多强。和个人评定分开显示：两者不一致才是这套制度的意思。
				Content.row(graphics, x, cursor, width, "登记",
						ClientAbility.assessedName(), Palette.GRAY);
			}
			case 1 -> {
				Content.playerPortrait(graphics, x, y, width, height, mouseX, mouseY,
						"未登记", "无 名", "NO.0000 / 第三区", "0000");
				int barY = y + height - 34;
				int plateW = (int) (width * 0.52F);
				// 能量胶囊：圆角玻璃底板 + 青色条
				Chrome.rounded(graphics, x, barY - 28, plateW, 40, 5, Palette.alpha(Palette.CYAN, 0.30F));
				Chrome.rounded(graphics, x + 1, barY - 27, plateW - 2, 38, 4, 0xE60A1828);
				String value = String.format("%d", (int) ClientProfile.energy());
				Txt.scaled(graphics, value, x + 6, barY - 24, 2.0F, Palette.PAPER);
				Txt.draw(graphics, String.format("/ %.0f", ClientProfile.max()),
						x + 8 + Txt.width(value) * 2, barY - 12, Palette.GRAY);
				Txt.right(graphics, "能量", x + plateW - 6, barY - 22, Palette.DIM);
				Chrome.bar(graphics, x + 4, barY, plateW - 8, 5, ClientProfile.energyRatio(), Palette.CYAN);
			}
				default -> {
					int cursor = y;
					cursor = Content.row(graphics, x, cursor, width, "当前槽位",
							String.format("%02d", ClientLoadout.active() + 1), Palette.PAPER);
					cursor = Content.row(graphics, x, cursor, width, "装填",
							ClientLoadout.filledCount() + " / 6", Palette.PAPER);
					cursor = Content.row(graphics, x, cursor, width, "交战时数", "—", Palette.DIM);
					cursor = Content.row(graphics, x, cursor, width, "格挡成功", "—", Palette.DIM);
					cursor = Content.row(graphics, x, cursor, width, "破防次数", "—", Palette.DIM);
					this.awakenX = -1;
					this.awakenY = -1;
					if (!ClientAbility.awakened()) {
						// 点过“稍后再说”后，这里要能重新打开觉醒候选
						int by = cursor + 12;
						boolean hover = mouseX >= x && mouseX <= x + width
								&& mouseY >= by && mouseY <= by + 16;
						Chrome.button(graphics, x, by, width, 16, "尚未觉醒 · 点击选择异能",
								Palette.CYAN, hover, true, true);
						this.awakenX = x;
						this.awakenY = by;
						this.awakenWidth = width;
					}
				}
		}
	}

	/**
	 * 一维属性：名字、当前/上限、条、右侧“+”按钮。
	 * 条宽让出 14px 给按钮，否则数值和加号会叠在一起。
	 */
	private int statBar(GuiGraphics graphics, int x, int y, int width, String label,
			int value, int cap, int color, int mouseX, int mouseY) {
		int barW = width - 14;
		int invested = Math.max(0, value - ProfileState.BASE);
		int investable = Math.max(1, cap - ProfileState.BASE);
		Txt.draw(graphics, label, x, y, Palette.GRAY);
		String valueText = invested + " / " + investable;
		Txt.draw(graphics, valueText, x + barW - Txt.width(valueText), y, Palette.PAPER);
		Chrome.bar(graphics, x, y + 10, barW, 4, invested / (float) investable, color);

		boolean canAdd = ClientProfile.freePoints() > 0 && value < cap;
		if (canAdd) {
			int px = x + width - 10;
			boolean hover = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + 18;
			Chrome.rounded(graphics, px, y + 1, 9, 9, 2, hover ? Palette.CYAN : Palette.BORDER_HI);
			Txt.centered(graphics, "+", px, 9, y + 2, hover ? Palette.INK : Palette.PAPER);
		}
		Chrome.rule(graphics, x, y + 16, width, Palette.LINE);
		return y + 17;
	}

	/** 点属性条 = 花 1 自由点。服务端还会再校验上限与剩余点数。 */
	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return false;
		}
		if (this.awakenX >= 0 && mouseX >= this.awakenX && mouseX <= this.awakenX + this.awakenWidth
				&& mouseY >= this.awakenY && mouseY <= this.awakenY + 16) {
			ClientPlayNetworking.send(new DshNetworking.RequestAwakeningPayload());
			return true;
		}
		if (this.statX < 0 || ClientProfile.freePoints() <= 0) {
			return false;
		}
		if (mouseX < this.statX || mouseX > this.statX + this.statWidth) {
			return false;
		}
		for (int i = 0; i < statRowY.length; i++) {
			if (mouseY >= statRowY[i] && mouseY <= statRowY[i] + 18) {
				if (statValue(i) >= ClientProfile.statCap()) {
					return false;
				}
				ClientPlayNetworking.send(new DshNetworking.StatAllocatePayload(i, 1));
				return true;
			}
		}
		return false;
	}

	private static int statValue(int index) {
		return switch (index) {
			case 0 -> ClientProfile.physique();
			case 1 -> ClientProfile.reaction();
			case 2 -> ClientProfile.load();
			default -> ClientProfile.potency();
		};
	}
}
