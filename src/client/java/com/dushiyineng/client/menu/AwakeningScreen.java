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
		Chrome.rule(graphics, 8, 6, UI_W - 16, Palette.LINE);
		Txt.bold(graphics, "觉醒", 12, 12, Palette.PAPER);
		Txt.draw(graphics, "AWAKENING PROTOCOL // 选择你的异能，或交由命运决定", 12, 28, Palette.CYAN);
		Txt.draw(graphics, "共 " + this.options.size() + " 项", LIST_X + LIST_W - 48, 28, Palette.DIM);
		Chrome.rule(graphics, LIST_X, 40, LIST_W, Palette.LINE);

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
		graphics.fill(barX, barY, barX + SCROLLBAR_W, barY + barH, Palette.LINE);
		float visible = MAX_ROWS / (float) this.totalRows;
		int thumbH = Math.max(10, Math.round(barH * visible));
		int thumbY = barY;
		if (this.maxScrollRow > 0) {
			thumbY += Math.round((barH - thumbH) * (this.scrollRow / (float) this.maxScrollRow));
		}
		graphics.fill(barX, thumbY, barX + SCROLLBAR_W, thumbY + thumbH, Palette.GRAY);
	}

	private void drawOption(GuiGraphics graphics, int index, int x, int y, int width) {
		DshNetworking.AbilityOption option = this.options.get(index);
		AbilityRarity rarity = AbilityRarity.byOrdinal(option.rarity());
		boolean hover = index == this.hovered;

		int back = hover ? Palette.BLOOD : 0xCC0A1825;
		Chrome.shape(graphics, x, y, width, ROW_H, back);
		graphics.fill(x, y, x + 34, y + ROW_H, rarityColor(rarity));
		Txt.draw(graphics, rarity.getSerializedName().toUpperCase(), x + 8, y + 5,
				rarity == AbilityRarity.S || rarity == AbilityRarity.A ? 0xFF1A0A0A : 0xFF16161C);
		Txt.draw(graphics, Txt.clip(ClientAbility.name(option.id()), width - 120), x + 44, y + 5,
				hover ? 0xFFFFFFFF : Palette.PAPER);
		Txt.draw(graphics, "点击觉醒", x + width - 64, y + 5, hover ? 0xFFD8D2C6 : Palette.DIM);
	}

	private void drawFooter(GuiGraphics graphics) {
		int y = 236;
		int randomW = 180;
		int laterW = 120;

		Chrome.shape(graphics, LIST_X, y, randomW, 18,
				this.hoverRandom ? Palette.BLOOD : 0xFF15151C);
		Txt.centered(graphics, "随机觉醒", LIST_X, randomW, y + 5,
				this.hoverRandom ? 0xFFFFFFFF : Palette.PAPER);

		Chrome.shape(graphics, LIST_X + LIST_W - laterW, y, laterW, 18,
				this.hoverLater ? 0xFF25252E : 0xFF15151C);
		Txt.centered(graphics, "稍后再说", LIST_X + LIST_W - laterW, laterW, y + 5,
				this.hoverLater ? Palette.PAPER : Palette.DIM);

		Txt.draw(graphics, "未觉醒前不会获得专属技能；觉醒后不可更改（开发命令可重置）。",
				LIST_X, y + 22, Palette.DIM);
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
			case E -> 0xFF7A7A82;
			case D -> 0xFF6FAF6F;
			case C -> Palette.CYAN;
			case B -> 0xFF8E7BC8;
			case A -> 0xFFD08A4A;
			case S -> Palette.BLOOD;
		};
	}
}
