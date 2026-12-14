package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientQuests;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/**
 * 委托板。左栏列委托，中栏是详情，右栏是目标/奖励与操作按钮。
 *
 * <p>数据全部来自 {@code quest_sync}；按钮只是"发请求"，接取/交付仍由服务端裁决。
 * 进度用条状显示 —— 不弹窗、不自动追踪，符合这套界面"只陈列情报"的调性。
 */
public class QuestsPage implements Page {
	private static final int ROW_HEIGHT = 24;
	private static final int ACTION_HEIGHT = 22;

	private int listX = -1;
	private int listY = -1;
	private int listWidth;
	private int hoverRow = -1;

	private int buttonX = -1;
	private int buttonY = -1;
	private int buttonWidth;
	private boolean hoverButton;

	@Override
	public String tabLabel() {
		return "任务";
	}

	@Override
	public String hint() {
		return "委托：接取、推进、交付都在这里；进度由服务端记录，不做自动追踪。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "委托 · CONTRACTS";
			case 1 -> "详情 · FILE";
			default -> "目标 · TERMS";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> renderList(graphics, x, y, width, height, mouseX, mouseY);
			case 1 -> renderDetail(graphics, x, y, width, height);
			default -> renderTerms(graphics, x, y, width, height, mouseX, mouseY);
		}
	}

	private void renderList(GuiGraphics graphics, int x, int y, int width, int height, int mouseX, int mouseY) {
		this.listX = x;
		this.listY = y;
		this.listWidth = width;
		List<DshNetworking.QuestView> quests = ClientQuests.quests();
		if (quests.isEmpty()) {
			Txt.draw(graphics, "暂时没有可接的委托。", x, y, Palette.GRAY);
			Txt.draw(graphics, "委托表由服务端加载。", x, y + 14, Palette.DIM);
			return;
		}
		int cursor = y;
		this.hoverRow = -1;
		for (int i = 0; i < quests.size(); i++) {
			DshNetworking.QuestView view = quests.get(i);
			boolean selected = view == ClientQuests.selected();
			boolean hover = mouseX >= x && mouseX <= x + width && mouseY >= cursor && mouseY < cursor + ROW_HEIGHT;
			if (hover) {
				this.hoverRow = i;
				graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + ROW_HEIGHT - 2, 0x22F3EFE6);
				graphics.fill(x - 2, cursor - 1, x - 1, cursor + ROW_HEIGHT - 2, Palette.BLOOD);
			}
			if (selected) {
				graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + ROW_HEIGHT - 2, 0x18F3EFE6);
				Chrome.corner(graphics, x - 2, cursor - 1, Palette.BLOOD);
			}
			int dot = statusColor(view.status());
			graphics.fill(x, cursor + 3, x + 3, cursor + 12, dot);
			Txt.draw(graphics, Txt.clip(view.title(), width - 10), x + 8, cursor, Palette.PAPER);
			Txt.draw(graphics, kindLabel(view.kind()) + " · " + statusLabel(view.status()) + " · "
					+ view.objectives().size() + " 目标", x + 8, cursor + 10, 0xFF7C7780);
			Chrome.rule(graphics, x, cursor + ROW_HEIGHT - 2, width, Palette.LINE);
			cursor += ROW_HEIGHT;
			if (cursor + ROW_HEIGHT > y + height) {
				break;
			}
		}
	}

	private void renderDetail(GuiGraphics graphics, int x, int y, int width, int height) {
		DshNetworking.QuestView view = ClientQuests.selected();
		if (view == null) {
			Txt.draw(graphics, "从左侧选一条委托。", x, y, Palette.GRAY);
			return;
		}
		Txt.scaled(graphics, Txt.clip(view.title(), (int) (width / 1.35F)), x, y, 1.35F, Palette.PAPER);
		Txt.draw(graphics, kindLabel(view.kind()) + "  ·  " + categoryLabel(view.category()), x, y + 20,
				Palette.BLOOD);
		Txt.draw(graphics, "发布 " + issuerLabel(view.giver()) + "    交付 " + issuerLabel(view.turnIn()),
				x, y + 32, 0xFF8C8780);

		int cursor = y + 48;
		for (String line : wrap(view.description(), width, 5)) {
			Txt.draw(graphics, line, x, cursor, 0xFFC8C3B9);
			cursor += 11;
		}

		cursor = Math.max(cursor + 4, y + height - 54);
		Txt.draw(graphics, "状态 " + statusLabel(view.status()), x, cursor,
				statusColor(view.status()));
		if (view.remainingSeconds() >= 0) {
			Txt.draw(graphics, "剩余 " + formatTime(view.remainingSeconds()), x, cursor + 12, Palette.GRAY);
		}
		if (!ClientQuests.message().isEmpty()) {
			Txt.draw(graphics, Txt.clip(ClientQuests.message(), width), x, y + height - 12,
					ClientQuests.success() ? Palette.PAPER : Palette.BLOOD);
		}
	}

	private void renderTerms(GuiGraphics graphics, int x, int y, int width, int height, int mouseX, int mouseY) {
		DshNetworking.QuestView view = ClientQuests.selected();
		if (view == null) {
			Txt.draw(graphics, "未选择委托。", x, y, Palette.GRAY);
			return;
		}
		int cursor = y;
		boolean anyObjective = !view.objectives().isEmpty();
		if (anyObjective) {
			for (DshNetworking.QuestObjectiveView objective : view.objectives()) {
				float ratio = objective.required() <= 0 ? 0.0F
						: Math.min(1.0F, objective.current() / (float) objective.required());
				Content.barRow(graphics, x, cursor, width,
						Txt.clip(objective.label(), width - 26),
						objective.current() + "/" + objective.required(), ratio,
						ratio >= 1.0F ? Palette.BLOOD : Palette.CYAN);
				cursor += 19;
				if (cursor > y + height - 80) {
					break;
				}
			}
		}

		cursor = Math.max(cursor, y + 62);
		Txt.draw(graphics, "奖励", x, cursor, Palette.GRAY);
		cursor += 12;
		for (String reward : view.rewards()) {
			Txt.draw(graphics, "· " + Txt.clip(reward, width - 4), x, cursor, 0xFFA8A39A);
			cursor += 11;
			if (cursor > y + height - 32) {
				break;
			}
		}

		this.buttonX = x;
		this.buttonY = y + height - ACTION_HEIGHT - 2;
		this.buttonWidth = width;
		String label = actionLabel(view.status());
		boolean enabled = actionFor(view.status()) >= 0;
		this.hoverButton = mouseX >= x && mouseX <= x + width
				&& mouseY >= this.buttonY && mouseY <= this.buttonY + ACTION_HEIGHT;
		int fill = !enabled ? 0xFF1A1A24 : (this.hoverButton ? Palette.PAPER : 0xFFC8C3B9);
		int text = !enabled ? Palette.DIM : Palette.INK;
		if (view.status().equals("active") && enabled) {
			fill = this.hoverButton ? Palette.BLOOD : 0xFF5A2028;
			text = Palette.PAPER;
		}
		Chrome.shape(graphics, x, this.buttonY, width, ACTION_HEIGHT, fill);
		Txt.centered(graphics, label, x, width, this.buttonY + (ACTION_HEIGHT - 8) / 2, text);
	}

	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return false;
		}
		if (this.listX >= 0 && mouseX >= this.listX && mouseX <= this.listX + this.listWidth
				&& mouseY >= this.listY && this.listY >= 0) {
			int row = (int) ((mouseY - this.listY) / ROW_HEIGHT);
			List<DshNetworking.QuestView> quests = ClientQuests.quests();
			if (row >= 0 && row < quests.size()) {
				ClientQuests.select(quests.get(row).id());
				return true;
			}
		}
		DshNetworking.QuestView view = ClientQuests.selected();
		if (view == null || this.buttonX < 0) {
			return false;
		}
		if (mouseX >= this.buttonX && mouseX <= this.buttonX + this.buttonWidth
				&& mouseY >= this.buttonY && mouseY <= this.buttonY + ACTION_HEIGHT) {
			int action = actionFor(view.status());
			if (action >= 0 && ClientPlayNetworking.canSend(DshNetworking.QuestActionPayload.TYPE)) {
				ClientPlayNetworking.send(new DshNetworking.QuestActionPayload(action, view.id()));
				return true;
			}
		}
		return false;
	}

	private static int actionFor(String status) {
		return switch (status) {
			case "available" -> 0;
			case "active" -> 1;
			case "claimable" -> 2;
			default -> -1;
		};
	}

	private static String actionLabel(String status) {
		return switch (status) {
			case "available" -> "接取委托";
			case "active" -> "放弃委托";
			case "claimable" -> "领取奖励";
			case "completed" -> "已完成";
			case "cooldown" -> "冷却中";
			default -> "未解锁";
		};
	}

	private static String statusLabel(String status) {
		return switch (status) {
			case "available" -> "可接取";
			case "active" -> "进行中";
			case "claimable" -> "可交付";
			case "completed" -> "已完成";
			case "cooldown" -> "冷却中";
			default -> "未解锁";
		};
	}

	private static int statusColor(String status) {
		return switch (status) {
			case "available" -> 0xFFB8C8B8;
			case "active" -> Palette.CYAN;
			case "claimable" -> Palette.BLOOD;
			case "completed" -> 0xFF6C6C78;
			case "cooldown" -> 0xFF8C6C6C;
			default -> 0xFF4D4D59;
		};
	}

	private static String kindLabel(String kind) {
		return switch (kind) {
			case "story" -> "主线";
			case "daily" -> "每日";
			case "event" -> "活动";
			default -> "支线";
		};
	}

	private static String categoryLabel(String category) {
		return switch (category == null ? "" : category) {
			case "combat" -> "战斗";
			case "training" -> "训练";
			case "patrol" -> "巡逻";
			case "collection" -> "收集";
			case "investigation" -> "调查";
			case "misc" -> "其他";
			default -> category == null || category.isBlank() ? "其他" : category;
		};
	}

	private static String issuerLabel(String issuer) {
		return switch (issuer == null ? "" : issuer) {
			case "bureau" -> "异能局";
			case "black_market" -> "黑市";
			case "school" -> "学院";
			default -> issuer == null || issuer.isBlank() ? "—" : issuer;
		};
	}

	private static String formatTime(int seconds) {
		int minutes = seconds / 60;
		int rest = seconds % 60;
		return minutes > 0 ? minutes + " 分 " + rest + " 秒" : rest + " 秒";
	}

	/** 逐字换行；中文没有空格，只能按像素宽度断。 */
	private static List<String> wrap(String text, int width, int maxLines) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isBlank()) {
			return lines;
		}
		StringBuilder line = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (c == '\n' || Txt.width(line.toString() + c) > width) {
				if (!line.isEmpty()) {
					lines.add(line.toString());
					line.setLength(0);
					if (lines.size() >= maxLines) {
						break;
					}
				}
				if (Character.isWhitespace(c)) {
					continue;
				}
			}
			line.append(c);
		}
		if (!line.isEmpty() && lines.size() < maxLines) {
			lines.add(line.toString());
		}
		if (lines.size() == maxLines) {
			String last = lines.get(maxLines - 1);
			if (Txt.width(last + "…") <= width) {
				lines.set(maxLines - 1, last + "…");
			}
		}
		return lines;
	}
}
