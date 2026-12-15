package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientTrials;
import com.dushiyineng.net.DshNetworking;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 试炼页：成绩只留在这里，不做排行、不发通知、不计入评定。
 *
 * <p>数据来自服务端 {@code trial_sync}；左栏选项目，右栏是记录与开始/停止按钮。
 * 按钮只发请求，能不能开仍由服务端裁决（未解锁、已有一轮在跑都会被拒）。
 */
public class TrialsPage implements Page {
	private static final int ROW_HEIGHT = 24;
	private static final int ACTION_HEIGHT = 22;

	private int listX = -1;
	private int listY = -1;
	private int listWidth;

	private int buttonX = -1;
	private int buttonY = -1;
	private int buttonWidth;

	@Override
	public String tabLabel() {
		return "试炼";
	}

	@Override
	public String hint() {
		return "试炼：成绩只留在本页，不计入评定，也不影响任何战斗数值。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "项目 · TRIAL";
			case 1 -> "训练 · DRILL";
			default -> "记录 · RECORD";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> renderList(graphics, x, y, width, height, mouseX, mouseY);
			case 1 -> Content.portrait(graphics, x, y, width, height, "训练", "试 炼",
					"不计入评级", "TRIAL");
			default -> renderRecord(graphics, x, y, width, height, mouseX, mouseY);
		}
	}

	private void renderList(GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		this.listX = x;
		this.listY = y;
		this.listWidth = width;
		List<DshNetworking.TrialView> trials = ClientTrials.trials();
		if (trials.isEmpty()) {
			Txt.draw(graphics, "试炼表为空。", x, y, Palette.GRAY);
			Txt.draw(graphics, "试炼表由服务端加载。", x, y + 14, Palette.DIM);
			return;
		}
		int cursor = y;
		for (int i = 0; i < trials.size(); i++) {
			DshNetworking.TrialView view = trials.get(i);
			boolean selected = view == ClientTrials.selected();
			boolean hover = mouseX >= x && mouseX <= x + width
					&& mouseY >= cursor && mouseY < cursor + ROW_HEIGHT;
			if (hover) {
				graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + ROW_HEIGHT - 2, 0x22F3EFE6);
				graphics.fill(x - 2, cursor - 1, x - 1, cursor + ROW_HEIGHT - 2, Palette.BLOOD);
			}
			if (selected) {
				graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + ROW_HEIGHT - 2, 0x18F3EFE6);
				Chrome.corner(graphics, x - 2, cursor - 1, Palette.BLOOD);
			}
			int dot = view.active() ? Palette.CYAN
					: (view.unlocked() ? Palette.PAPER : 0xFF4A4A55);
			graphics.fill(x, cursor + 3, x + 3, cursor + 12, dot);
			Txt.draw(graphics, Txt.clip(view.name(), width - 10), x + 8, cursor,
					view.unlocked() ? Palette.PAPER : Palette.DIM);
			String second = view.active()
					? "进行中 · " + view.score() + view.unit()
					: (view.unlocked() ? "最好 " + view.best() + view.unit() : "未解锁");
			Txt.draw(graphics, second, x + 8, cursor + 10,
					view.active() ? Palette.CYAN : 0xFF7C7780);
			Chrome.rule(graphics, x, cursor + ROW_HEIGHT - 2, width, Palette.LINE);
			cursor += ROW_HEIGHT;
			if (cursor + ROW_HEIGHT > y + height) {
				break;
			}
		}
	}

	private void renderRecord(GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		DshNetworking.TrialView view = ClientTrials.selected();
		if (view == null) {
			Txt.draw(graphics, "从左侧选一个项目。", x, y, Palette.GRAY);
			return;
		}
		Txt.scaled(graphics, Txt.clip(view.name(), (int) (width / 1.35F)), x, y, 1.35F, Palette.PAPER);
		Txt.draw(graphics, kindLabel(view.kind()), x, y + 20, Palette.BLOOD);

		int cursor = y + 38;
		cursor = Content.barRow(graphics, x, cursor, width, "最好",
				view.best() + " / " + view.target() + view.unit(),
				Math.min(1.0F, view.target() <= 0 ? 0.0F : (float) view.best() / view.target()),
				Palette.PAPER);

		cursor = Content.row(graphics, x, cursor, width, "本轮",
				view.active() ? view.score() + view.unit() : "—",
				view.active() ? Palette.CYAN : Palette.DIM);
		cursor = Content.row(graphics, x, cursor, width, "尝试", view.attempts() + " 次", Palette.GRAY);
		cursor = Content.row(graphics, x, cursor, width, "状态",
				view.active() ? "进行中" : (view.unlocked() ? "可开始" : "未解锁"),
				view.active() ? Palette.CYAN : (view.unlocked() ? Palette.PAPER : Palette.DIM));

		this.buttonX = x;
		this.buttonY = y + height - ACTION_HEIGHT;
		this.buttonWidth = width;
		boolean enabled = view.active() || view.unlocked();
		boolean hover = enabled && mouseX >= this.buttonX && mouseX <= this.buttonX + this.buttonWidth
				&& mouseY >= this.buttonY && mouseY <= this.buttonY + ACTION_HEIGHT;
		graphics.fill(this.buttonX, this.buttonY, this.buttonX + this.buttonWidth,
				this.buttonY + ACTION_HEIGHT, hover ? 0xFF3A0F16 : 0xFF1C1C25);
		graphics.fill(this.buttonX, this.buttonY, this.buttonX + this.buttonWidth, this.buttonY + 1,
				enabled ? Palette.BLOOD : 0xFF3A3A46);
		Txt.draw(graphics, enabled ? (view.active() ? "停止本轮" : "开始一轮")
						: "需要觉醒并提高评定",
				this.buttonX + 8, this.buttonY + 7, enabled ? Palette.PAPER : 0xFF5A5A66);
	}

	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return false;
		}
		if (this.listX >= 0 && mouseX >= this.listX && mouseX <= this.listX + this.listWidth
				&& mouseY >= this.listY && this.listY >= 0) {
			int row = (int) ((mouseY - this.listY) / ROW_HEIGHT);
			List<DshNetworking.TrialView> trials = ClientTrials.trials();
			if (row >= 0 && row < trials.size()) {
				ClientTrials.select(trials.get(row).id());
				return true;
			}
		}
		DshNetworking.TrialView view = ClientTrials.selected();
		if (view == null || this.buttonX < 0) {
			return false;
		}
		if (!(view.active() || view.unlocked())) {
			return false;
		}
		if (mouseX >= this.buttonX && mouseX <= this.buttonX + this.buttonWidth
				&& mouseY >= this.buttonY && mouseY <= this.buttonY + ACTION_HEIGHT) {
			if (ClientPlayNetworking.canSend(DshNetworking.TrialActionPayload.TYPE)) {
				ClientPlayNetworking.send(new DshNetworking.TrialActionPayload(
						view.active() ? 1 : 0, view.id()));
				return true;
			}
		}
		return false;
	}

	private static String kindLabel(int kind) {
		return switch (kind) {
			case 0 -> "八格靶 · 命中目标数";
			case 1 -> "连段 · 最长接续";
			case 2 -> "格挡 · 完美防御";
			default -> "对撞 · 存活时长";
		};
	}
}
