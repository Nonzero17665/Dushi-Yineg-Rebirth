package com.dushiyineng.client.menu;

import com.dushiyineng.client.hud.SkillIcons;
import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.client.state.ClientDevelopment;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * 能力开发界面：左侧技能树，右侧节点档案，底部开发点与重置。
 *
 * <p>坐标全部在 520×300 的逻辑空间里；命中测试与绘制共用同一套 nodeRect，
 * 避免“鼠标位置看起来偏了”这类两套坐标各写一遍的问题。
 */
public final class AbilityTreeScreen extends Screen {
	private static final int UI_W = 520;
	private static final int UI_H = 300;
	private static final int TREE_LEFT = 14;
	private static final int TREE_TOP = 48;
	private static final int TREE_RIGHT = 342;
	private static final int TREE_BOTTOM = 266;
	private static final int SIDEBAR_X = 350;
	private static final int SIDEBAR_W = 156;
	private static final float NODE_SCALE_X = 34.0F;
	private static final float NODE_SCALE_Y = 28.0F;

	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private int hovered = -1;
	private boolean hoverRespec;
	private int panX;
	private int panY;
	private final List<Rect> nodeRects = new ArrayList<>();

	private record Rect(String id, int x, int y, int w, int h) {
		boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	public AbilityTreeScreen() {
		super(Component.literal("能力开发"));
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.2F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xE8050A12);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);
		int uiX = toUiX(mouseX);
		int uiY = toUiY(mouseY);
		Chrome.backdrop(graphics, UI_W, UI_H);
		drawHeader(graphics);
		drawTree(graphics, uiX, uiY);
		drawSidebar(graphics, uiX, uiY);
		drawRespec(graphics, uiX, uiY);
		drawFooter(graphics);
		graphics.pose().popPose();
	}

	private void drawHeader(GuiGraphics graphics) {
		Chrome.panel(graphics, 8, 7, UI_W - 16, 32, Palette.LINE, 0xD9071420);
		graphics.fill(8, 7, 10, 39, Palette.CYAN);
		Txt.bold(graphics, "能力开发", 18, 13, Palette.PAPER);
		Txt.draw(graphics, "ABILITY DEVELOPMENT // " + (ClientAbility.awakened() ? ClientAbility.name() : "未觉醒"),
				18, 26, Palette.GRAY);
		String grade = "GRADE " + (ClientAbility.awakened() ? ClientAbility.gradeName() : "—");
		Txt.draw(graphics, grade, UI_W - 18 - Txt.width(grade), 13, Palette.CYAN);
		String dp = String.format("DP %02d", ClientDevelopment.dp());
		Txt.bold(graphics, dp, UI_W - 18 - Txt.width(dp), 24, Palette.PAPER);
	}

	private void drawTree(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, TREE_LEFT, TREE_TOP, TREE_RIGHT - TREE_LEFT, TREE_BOTTOM - TREE_TOP,
				Palette.LINE, 0xC8071420);
		drawGrid(graphics);
		this.nodeRects.clear();
		List<ClientDevelopment.Node> nodes = ClientDevelopment.nodes();
		// 连线先画，节点压在上面。
		for (ClientDevelopment.Node node : nodes) {
			Rect target = nodeRect(node);
			for (String requirement : node.requires()) {
				ClientDevelopment.Node parent = ClientDevelopment.node(requirement);
				if (parent == null) {
					continue;
				}
				Rect source = nodeRect(parent);
				int color = node.learned() && parent.learned() ? Palette.CYAN : Palette.LINE;
				line(graphics, source.x + source.w / 2, source.y + source.h / 2,
						target.x + target.w / 2, target.y + target.h / 2, color);
			}
		}
		this.hovered = -1;
		for (int i = 0; i < nodes.size(); i++) {
			ClientDevelopment.Node node = nodes.get(i);
			Rect rect = nodeRect(node);
			this.nodeRects.add(rect);
			boolean hover = rect.contains(mouseX, mouseY);
			if (hover) {
				this.hovered = i;
			}
			drawNode(graphics, node, rect, hover);
		}
		// 左侧评定刻度：把 E～S 的层级视觉化。
		for (int tier = 0; tier <= 5; tier++) {
			int y = tierY(tier);
			graphics.fill(TREE_LEFT + 4, y, TREE_LEFT + 10, y + 1, tier <= ClientDevelopment.grade()
					? Palette.CYAN : Palette.LINE);
			Txt.draw(graphics, tier == 0 ? "E" : tier == 1 ? "D" : tier == 2 ? "C" : tier == 3 ? "B"
					: tier == 4 ? "A" : "S", TREE_LEFT + 12, y - 4,
					tier <= ClientDevelopment.grade() ? Palette.CYAN : Palette.DIM);
		}
	}

	private void drawNode(GuiGraphics graphics, ClientDevelopment.Node node, Rect rect, boolean hover) {
		boolean available = ClientDevelopment.canLearn(node);
		boolean learned = node.learned();
		int border = learned ? Palette.CYAN : available ? Palette.PAPER : Palette.LINE;
		int fill = learned ? 0xE00B2531 : available ? 0xD9101E2B : 0xB8071018;
		if ("capstone".equals(node.kind())) {
			border = learned ? Palette.BLOOD : available ? Palette.VIOLET : Palette.DIM;
			fill = learned ? 0xE02A1020 : 0xB8181020;
		}
		if (hover) {
			border = Palette.BLOOD;
		}
		Chrome.shape(graphics, rect.x, rect.y, rect.w, rect.h, border);
		Chrome.shape(graphics, rect.x + 2, rect.y + 2, rect.w - 4, rect.h - 4, fill);
		if (node.active()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				SkillIcons.draw(graphics, skill, rect.x + 5, rect.y + 5, rect.w - 10, learned ? 1.0F : 0.72F);
			}
		} else {
			String glyph = "capstone".equals(node.kind()) ? "★" : "◆";
			Txt.centered(graphics, glyph, rect.x, rect.w, rect.y + rect.h / 2 - 5,
					learned ? Palette.CYAN : available ? Palette.PAPER : Palette.DIM);
		}
		if (!learned && !node.free()) {
			String cost = Integer.toString(node.cost());
			Txt.draw(graphics, cost, rect.x + rect.w - 6 - Txt.width(cost), rect.y + 3,
					available ? Palette.CYAN : Palette.DIM);
		}
		if (learned) {
			graphics.fill(rect.x + 2, rect.y + rect.h - 3, rect.x + rect.w - 2, rect.y + rect.h - 1,
					Palette.CYAN);
		}
		if (ClientDevelopment.node(node.id()) != null && node.active()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null && ClientDevelopment.rank(skill) > 0) {
				Txt.draw(graphics, "R" + ClientDevelopment.rank(skill), rect.x + 4, rect.y + rect.h - 10,
						Palette.CYAN);
			}
		}
	}

	private void drawSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, SIDEBAR_X, TREE_TOP, SIDEBAR_W, TREE_BOTTOM - TREE_TOP,
				Palette.LINE, 0xCC071420);
		ClientDevelopment.Node node = this.hovered >= 0 ? ClientDevelopment.nodes().get(this.hovered) : null;
		if (node == null) {
			Txt.bold(graphics, "节点档案", SIDEBAR_X + 8, TREE_TOP + 8, Palette.PAPER);
			Txt.draw(graphics, "把鼠标移到节点上", SIDEBAR_X + 8, TREE_TOP + 24, Palette.GRAY);
			Txt.draw(graphics, "查看前置、花费与效果。", SIDEBAR_X + 8, TREE_TOP + 36, Palette.GRAY);
			Txt.draw(graphics, "点击可学习；Capstone 二选一。", SIDEBAR_X + 8, TREE_TOP + 50, Palette.DIM);
			Txt.draw(graphics, "已用 DP " + ClientDevelopment.spent(), SIDEBAR_X + 8, TREE_TOP + 70,
					Palette.CYAN);
			return;
		}
		int x = SIDEBAR_X + 8;
		int y = TREE_TOP + 8;
		Txt.bold(graphics, Txt.clip(node.displayName(), SIDEBAR_W - 16), x, y, Palette.PAPER);
		y += 15;
		Txt.draw(graphics, kindName(node), x, y, Palette.CYAN);
		y += 13;
		Txt.draw(graphics, "层级 " + tierLabel(node.tier()), x, y, Palette.GRAY);
		y += 12;
		Txt.draw(graphics, node.free() ? "免费起始节点"
				: (node.learned() ? "已学习 · " : "花费 ") + node.cost() + " DP", x, y,
				node.free() ? Palette.GREEN : (node.learned() ? Palette.CYAN : Palette.PAPER));
		y += 14;
		if (node.active() && !node.skill().isBlank()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				Txt.draw(graphics, String.format("掌握 %3.0f / 100 · R%d", ClientDevelopment.mastery(skill),
						ClientDevelopment.rank(skill)), x, y, Palette.CYAN);
				y += 13;
			}
		}
		if (!node.desc().isBlank()) {
			y += 3;
			for (String line : wrap(node.desc(), SIDEBAR_W - 16)) {
				Txt.draw(graphics, line, x, y, Palette.GRAY);
				y += 11;
			}
		}
		if (!node.requires().isEmpty()) {
			y += 3;
			Txt.draw(graphics, "前置", x, y, Palette.DIM);
			y += 11;
			for (String requirement : node.requires()) {
				ClientDevelopment.Node parent = ClientDevelopment.node(requirement);
				String label = parent == null ? requirement : parent.displayName();
				Txt.draw(graphics, (parent != null && parent.learned() ? "✓ " : "· ") + Txt.clip(label, 125),
						x, y, parent != null && parent.learned() ? Palette.CYAN : Palette.DIM);
				y += 10;
			}
		}
		int bottom = TREE_BOTTOM - 34;
		String action;
		int color;
		if (node.learned()) {
			action = "已学习";
			color = Palette.CYAN;
		} else if (ClientDevelopment.canLearn(node)) {
			action = "点击学习 · " + (node.free() ? "FREE" : node.cost() + " DP");
			color = Palette.BLOOD;
		} else {
			action = reason(node);
			color = Palette.DIM;
		}
		Txt.centered(graphics, action, SIDEBAR_X + 4, SIDEBAR_W - 8, bottom, color);
	}

	private void drawRespec(GuiGraphics graphics, int mouseX, int mouseY) {
		this.hoverRespec = mouseX >= SIDEBAR_X + 8 && mouseX < SIDEBAR_X + SIDEBAR_W - 8
				&& mouseY >= TREE_BOTTOM - 22 && mouseY < TREE_BOTTOM - 8;
		int color = this.hoverRespec ? Palette.BLOOD : Palette.DIM;
		Chrome.shape(graphics, SIDEBAR_X + 8, TREE_BOTTOM - 22, SIDEBAR_W - 16, 14, color);
		Txt.centered(graphics, "重置开发 · 返还 DP", SIDEBAR_X + 8, SIDEBAR_W - 16,
				TREE_BOTTOM - 18, this.hoverRespec ? Palette.PAPER : Palette.GRAY);
	}

	private void drawFooter(GuiGraphics graphics) {
		Chrome.rule(graphics, 10, UI_H - 24, UI_W - 20, Palette.LINE);
		Txt.draw(graphics, "开发点来自评定升级与首次练满技能；被动常驻，不占技能槽。", 12, UI_H - 18, Palette.GRAY);
		String close = "ESC / J 关闭";
		Txt.draw(graphics, close, UI_W - 12 - Txt.width(close), UI_H - 18, Palette.DIM);
	}

	private Rect nodeRect(ClientDevelopment.Node node) {
		int w = "capstone".equals(node.kind()) ? 30 : 24;
		int h = "capstone".equals(node.kind()) ? 30 : 24;
		int cx = TREE_LEFT + 28 + Math.round((node.x() + 3.0F) * NODE_SCALE_X) + panX;
		int cy = TREE_BOTTOM - 22 - Math.round(node.y() * NODE_SCALE_Y) + panY;
		return new Rect(node.id(), cx - w / 2, cy - h / 2, w, h);
	}

	private int tierY(int tier) {
		return TREE_BOTTOM - 22 - Math.round(tier * 1.15F * NODE_SCALE_Y);
	}

	private void drawGrid(GuiGraphics graphics) {
		for (int x = TREE_LEFT + 8; x < TREE_RIGHT - 4; x += 24) {
			graphics.fill(x, TREE_TOP + 4, x + 1, TREE_BOTTOM - 4, 0x142C5A78);
		}
		for (int y = TREE_TOP + 8; y < TREE_BOTTOM - 4; y += 20) {
			graphics.fill(TREE_LEFT + 4, y, TREE_RIGHT - 4, y + 1, 0x142C5A78);
		}
	}

	private static void line(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
		int dx = Math.abs(x1 - x0);
		int dy = Math.abs(y1 - y0);
		int steps = Math.max(dx, dy);
		if (steps == 0) {
			return;
		}
		for (int i = 0; i <= steps; i += 2) {
			float t = i / (float) steps;
			int x = Math.round(x0 + (x1 - x0) * t);
			int y = Math.round(y0 + (y1 - y0) * t);
			graphics.fill(x, y, x + 1, y + 1, color);
		}
	}

	private static String kindName(ClientDevelopment.Node node) {
		return switch (node.kind()) {
			case "active" -> "主动技能";
			case "passive" -> "被动技能";
			case "capstone" -> "终极 · CAPSTONE";
			default -> node.kind();
		};
	}

	private static String tierLabel(int tier) {
		return switch (Math.max(0, Math.min(5, tier))) {
			case 0 -> "E";
			case 1 -> "D";
			case 2 -> "C";
			case 3 -> "B";
			case 4 -> "A";
			default -> "S";
		};
	}

	private static String reason(ClientDevelopment.Node node) {
		if (ClientDevelopment.grade() < node.tier()) {
			return "需要更高评定";
		}
		if (ClientDevelopment.dp() < node.cost()) {
			return "开发点不足";
		}
		for (String requirement : node.requires()) {
			if (!ClientDevelopment.learned(requirement)) {
				return "前置未点亮";
			}
		}
		if (!node.group().isBlank()) {
			return "已选择同组终极";
		}
		return "条件未满足";
	}

	private static List<String> wrap(String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (Txt.width(current.toString() + c) > width) {
				lines.add(current.toString());
				current.setLength(0);
			}
			current.append(c);
		}
		if (current.length() > 0) {
			lines.add(current.toString());
		}
		return lines;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		double uiX = (mouseX - originX) / uiScale;
		double uiY = (mouseY - originY) / uiScale;
		if (button == 0) {
			for (Rect rect : this.nodeRects) {
				if (rect.contains(uiX, uiY)) {
					ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(0, rect.id()));
					return true;
				}
			}
			if (this.hoverRespec || (uiX >= SIDEBAR_X + 8 && uiX < SIDEBAR_X + SIDEBAR_W - 8
					&& uiY >= TREE_BOTTOM - 22 && uiY < TREE_BOTTOM - 8)) {
				ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(1, ""));
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == 256 || keyCode == 74) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private int toUiX(int mouseX) {
		return Math.round((mouseX - originX) / uiScale);
	}

	private int toUiY(int mouseY) {
		return Math.round((mouseY - originY) / uiScale);
	}
}
