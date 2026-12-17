package com.dushiyineng.client.menu;

import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.core.AbilityRarity;
import com.dushiyineng.net.DshNetworking;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 开局觉醒界面。照参考模组的"选择术式"结构：两列候选 + 一个随机按钮。
 *
 * <p>候选按稀有度排序；一屏放不下时用滚轮翻看。只显示异能名与稀有度，不显示技能清单。
 * 选择或随机都只是<b>意图</b>，觉醒与否由服务端裁定。
 *
 * <p>不暂停游戏（{@link #isPauseScreen()} 返回 false），多人服务器里也不会卡世界。
 */
public class AwakeningScreen extends Screen {
	private static final int UI_W = 480;
	private static final int UI_H = 270;
	private static final int MAX_ROWS = 8;
	private static final int COLUMNS = 2;
	private static final int COL_GAP = 8;
	private static final int SCROLLBAR_W = 4;
	private static final int LIST_X = 30;
	private static final int LIST_W = 420;
	private static final int ROW_H = 18;
	private static final int ROW_GAP = 4;
	private static final int LIST_Y = 46;
	private static final int LIST_RIGHT = LIST_X + LIST_W;
	private static final int SCROLLBAR_X = LIST_RIGHT + 3;

	private final List<DshNetworking.AbilityOption> options;

	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private int hovered = -1;
	private boolean hoverRandom;
	private boolean hoverLater;
	private int listX;
	private int listY;
	private int listW;
	private int columnWidth;
	private int totalRows;
	private int scrollRow;
	private int maxScrollRow;

	public AwakeningScreen(List<DshNetworking.AbilityOption> options) {
		super(Component.literal("觉醒"));
		this.options = List.copyOf(options);
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.5F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
		this.columnWidth = (LIST_W - COL_GAP) / COLUMNS;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0x99000000);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);

		int uiMouseX = toUiX(mouseX);
		int uiMouseY = toUiY(mouseY);
		updateHover(uiMouseX, uiMouseY);

		Chrome.backdrop(graphics, UI_W, UI_H);
		Chrome.rounded(graphics, 12, 10, 3, 22, 1, Palette.CYAN);
		Txt.bold(graphics, "觉醒", 21, 10, Palette.PAPER);
		Txt.draw(graphics, "AWAKENING PROTOCOL · 选择你的异能，或交由命运决定", 21, 24, Palette.DIM);
		String count = "共 " + this.options.size() + " 项";
		int countW = Txt.width(count) + 14;
		Chrome.chip(graphics, UI_W - 12 - countW, 12, count, Palette.GRAY,
				Palette.alpha(Palette.CYAN, 0.12F));
		Chrome.rule(graphics, 12, 40, UI_W - 24, Palette.LINE);

		this.listX = LIST_X;
		this.listY = LIST_Y;
		this.listW = LIST_W;
		this.columnWidth = (LIST_W - COL_GAP) / COLUMNS;
		this.totalRows = (this.options.size() + COLUMNS - 1) / COLUMNS;
		this.maxScrollRow = Math.max(0, this.totalRows - MAX_ROWS);
		this.scrollRow = Mth.clamp(this.scrollRow, 0, this.maxScrollRow);

		if (this.options.isEmpty()) {
			Txt.draw(graphics, "尚未配置异能。", LIST_X, LIST_Y, Palette.GRAY);
			Txt.draw(graphics, "在 data/<命名空间>/ability/ 放入定义后重载。", LIST_X, LIST_Y + 14, Palette.DIM);
		} else {
			drawOptions(graphics);
		}

		drawFooter(graphics);
		graphics.pose().popPose();
	}

	private void drawOptions(GuiGraphics graphics) {
		for (int row = 0; row < MAX_ROWS; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				int index = (this.scrollRow + row) * COLUMNS + column;
				if (index >= this.options.size()) {
					continue;
				}
				int x = LIST_X + column * (this.columnWidth + COL_GAP);
				int y = LIST_Y + row * (ROW_H + ROW_GAP);
				drawOption(graphics, index, x, y, this.columnWidth);
			}
		}
		if (this.maxScrollRow > 0) {
			drawScrollbar(graphics);
			Txt.draw(graphics, "滚轮查看更多", LIST_X, LIST_Y + MAX_ROWS * (ROW_H + ROW_GAP) - 2,
					Palette.DIM);
		}
	}

	private void drawScrollbar(GuiGraphics graphics) {
		int barX = SCROLLBAR_X;
		int barY = LIST_Y;
		int barH = MAX_ROWS * (ROW_H + ROW_GAP) - ROW_GAP;
		Chrome.rounded(graphics, barX, barY, SCROLLBAR_W, barH, 2, Palette.LINE);
		float visible = MAX_ROWS / (float) this.totalRows;
		int thumbH = Math.max(10, Math.round(barH * visible));
		int thumbY = barY;
		if (this.maxScrollRow > 0) {
			thumbY += Math.round((barH - thumbH) * (this.scrollRow / (float) this.maxScrollRow));
		}
		Chrome.rounded(graphics, barX, thumbY, SCROLLBAR_W, thumbH, 2, Palette.CYAN);
	}

	private void drawOption(GuiGraphics graphics, int index, int x, int y, int width) {
		DshNetworking.AbilityOption option = this.options.get(index);
		AbilityRarity rarity = AbilityRarity.byOrdinal(option.rarity());
		boolean hover = index == this.hovered;

		int rarityColor = rarityColor(rarity);
		int border = hover ? Palette.CYAN : Palette.BORDER;
		int back = hover ? Palette.SURFACE_HI : Palette.SURFACE;
		Chrome.rounded(graphics, x, y, width, ROW_H, 5, border);
		Chrome.rounded(graphics, x + 1, y + 1, width - 2, ROW_H - 2, 4, back);
		// 稀有度徽标（小胶囊）
		int badgeW = 22;
		Chrome.rounded(graphics, x + 5, y + 3, badgeW, ROW_H - 6, 4, rarityColor);
		Txt.centered(graphics, rarity.getSerializedName().toUpperCase(), x + 5, badgeW, y + 6,
				rarity == AbilityRarity.S || rarity == AbilityRarity.A || rarity == AbilityRarity.C
						? Palette.INK : Palette.INK);
		Txt.draw(graphics, Txt.clip(ClientAbility.name(option.id()), width - 100), x + 34, y + 5,
				hover ? Palette.PAPER : Palette.PAPER);
		// 右侧：箭头 + 提示
		String hint = hover ? "觉醒 →" : "选择";
		Txt.right(graphics, hint, x + width - 9, y + 5, hover ? Palette.CYAN : Palette.DIM);
	}

	private void drawFooter(GuiGraphics graphics) {
		int y = 236;
		int randomW = 180;
		int laterW = 120;

		Chrome.button(graphics, LIST_X, y, randomW, 18, "随机觉醒", Palette.CYAN, this.hoverRandom, true, true);
		Chrome.button(graphics, LIST_X + LIST_W - laterW, y, laterW, 18, "稍后再说", Palette.CYAN,
				this.hoverLater, true, false);
		Txt.centered(graphics, "未觉醒前不会获得专属技能；觉醒后不可更改（开发命令可重置）。",
				LIST_X, LIST_W, y + 24, Palette.DIM);
	}

	private void updateHover(int mouseX, int mouseY) {
		this.hovered = -1;
		this.hoverRandom = mouseX >= LIST_X && mouseX <= LIST_X + 180 && mouseY >= 236 && mouseY <= 254;
		this.hoverLater = mouseX >= LIST_X + LIST_W - 120 && mouseX <= LIST_X + LIST_W
				&& mouseY >= 236 && mouseY <= 254;
		if (mouseY < LIST_Y || mouseY >= LIST_Y + MAX_ROWS * (ROW_H + ROW_GAP)
				|| mouseX < LIST_X || mouseX >= LIST_X + LIST_W) {
			return;
		}
		for (int row = 0; row < MAX_ROWS; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				int index = (this.scrollRow + row) * COLUMNS + column;
				if (index >= this.options.size()) {
					continue;
				}
				int x = LIST_X + column * (this.columnWidth + COL_GAP);
				int y = LIST_Y + row * (ROW_H + ROW_GAP);
				if (mouseX >= x && mouseX < x + this.columnWidth && mouseY >= y && mouseY < y + ROW_H) {
					this.hovered = index;
					return;
				}
			}
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			int uiMouseX = toUiX((int) mouseX);
			int uiMouseY = toUiY((int) mouseY);
			updateHover(uiMouseX, uiMouseY);

			if (this.hoverRandom) {
				ClientPlayNetworking.send(new DshNetworking.AwakenRandomPayload());
				onClose();
				return true;
			}
			if (this.hoverLater) {
				onClose();
				return true;
			}
			if (this.hovered >= 0) {
				ClientPlayNetworking.send(new DshNetworking.AwakenPayload(this.options.get(this.hovered).id()));
				onClose();
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int uiMouseX = toUiX((int) mouseX);
		int uiMouseY = toUiY((int) mouseY);
		if (scrollY != 0.0D && uiMouseX >= LIST_X && uiMouseX < LIST_X + LIST_W
				&& uiMouseY >= LIST_Y && uiMouseY < LIST_Y + MAX_ROWS * (ROW_H + ROW_GAP)
				&& this.maxScrollRow > 0) {
			int direction = scrollY > 0.0D ? -1 : 1;
			this.scrollRow = Mth.clamp(this.scrollRow + direction, 0, this.maxScrollRow);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private int toUiX(int mouseX) {
		return (int) ((mouseX - this.originX) / this.uiScale);
	}

	private int toUiY(int mouseY) {
		return (int) ((mouseY - this.originY) / this.uiScale);
	}

	private static int rarityColor(AbilityRarity rarity) {
		return switch (rarity) {
			case E -> 0xFF9AA8B6;
			case D -> 0xFF5ECF9A;
			case C -> Palette.CYAN;
			case B -> Palette.VIOLET;
			case A -> Palette.GOLD;
			case S -> Palette.BLOOD;
		};
	}
}
