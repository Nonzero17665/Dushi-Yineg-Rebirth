package com.dushiyineng.client.menu;

import com.dushiyineng.client.hud.SkillIcons;
import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.client.state.ClientDevelopment;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * 能力开发界面：参考 AcademyCraft-Reborn 的双页签课程图。
 *
 * <p>「能力专精」与「通用素养」分页；根节点在左、高等级在右；节点坐标由
 * {@link com.dushiyineng.core.DevelopmentTree} 给出，悬停时高亮完整前置链。
 * 点击节点只进入确认态，再次点击或按侧栏确认才真正扣 DP，避免误触。
 */
public final class AbilityTreeScreen extends Screen {
	private static final int UI_W = 520;
	private static final int UI_H = 300;
	private static final int TREE_LEFT = 14;
	private static final int TREE_TOP = 60;
	private static final int TREE_RIGHT = 340;
	private static final int TREE_BOTTOM = 266;
	private static final int SIDEBAR_X = 348;
	private static final int SIDEBAR_W = 160;
	private static final int TAB_Y = 42;
	private static final int TAB_H = 14;
	private static final float COL_W = 39.0F;
	private static final float ROW_H = 29.0F;
	private static final float NODE_ORIGIN_X = 51.0F;
	private static final float NODE_ORIGIN_Y = 158.0F;

	private static final String PAGE_ABILITY = "ability";
	private static final String PAGE_COMMON = "common";

	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private String page = PAGE_ABILITY;
	private String hoveredId = "";
	private String pendingId = "";
	private boolean hoverRespec;
	private boolean hoverConfirm;
	private boolean hoverAbilityTab;
	private boolean hoverCommonTab;
	private int refreshTimer;
	private long tabChangedAt;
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
	public void tick() {
		super.tick();
		if (++refreshTimer >= 40) {
			refreshTimer = 0;
			ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(2, ""));
		}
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
		drawTabs(graphics, uiX, uiY);
		drawTree(graphics, uiX, uiY);
		drawSidebar(graphics, uiX, uiY);
		drawFooter(graphics);
		graphics.pose().popPose();
	}

	private void drawHeader(GuiGraphics graphics) {
		Chrome.panel(graphics, 8, 6, UI_W - 16, 32, Palette.LINE, 0xD9071420);
		graphics.fill(8, 6, 10, 38, Palette.CYAN);
		Txt.bold(graphics, "能力开发", 18, 11, Palette.PAPER);
		String sub = "ABILITY DEVELOPMENT // " + (ClientAbility.awakened() ? ClientAbility.name() : "未觉醒");
		Txt.draw(graphics, sub, 18, 23, Palette.GRAY);
		String grade = "GRADE " + (ClientAbility.awakened() ? ClientAbility.gradeName() : "—");
		Txt.draw(graphics, grade, UI_W - 18 - Txt.width(grade), 11, Palette.CYAN);
		String dp = String.format("DP %02d", ClientDevelopment.dp());
		Txt.bold(graphics, dp, UI_W - 18 - Txt.width(dp), 23, Palette.PAPER);
	}

	private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
		int x = 14;
		this.hoverAbilityTab = mouseX >= x && mouseX < x + 92 && mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
		drawTab(graphics, x, 92, "能力专精", PAGE_ABILITY.equals(page), hoverAbilityTab, Palette.CYAN);
		x += 96;
		this.hoverCommonTab = mouseX >= x && mouseX < x + 92 && mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
		drawTab(graphics, x, 92, "通用素养", PAGE_COMMON.equals(page), hoverCommonTab, Palette.GOLD);
		String info = PAGE_COMMON.equals(page) ? "全能力共享 · 重置专精时保留" : "当前能力的主动、专属被动与 Capstone";
		Txt.draw(graphics, info, 220, TAB_Y + 3, Palette.DIM);
	}

	private void drawTab(GuiGraphics graphics, int x, int w, String label, boolean active, boolean hover, int accent) {
		int bg = active ? accent : (hover ? 0xDD102838 : 0xCC081725);
		Chrome.shape(graphics, x, TAB_Y, w, TAB_H, active ? accent : Palette.LINE);
		Chrome.shape(graphics, x + 1, TAB_Y + 1, w - 2, TAB_H - 2, bg);
		Txt.centered(graphics, label, x, w, TAB_Y + 3, active ? Palette.INK : Palette.GRAY);
	}

	private void drawTree(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, TREE_LEFT, TREE_TOP, TREE_RIGHT - TREE_LEFT, TREE_BOTTOM - TREE_TOP,
				Palette.LINE, 0xC8071420);
		drawGrid(graphics);
		boolean common = PAGE_COMMON.equals(page);
		List<ClientDevelopment.Node> visible = visibleNodes(common);
		this.nodeRects.clear();
		this.hoveredId = "";
		for (ClientDevelopment.Node node : visible) {
			Rect rect = nodeRect(node);
			if (rect.contains(mouseX, mouseY)) {
				this.hoveredId = node.id();
			}
		}
		Set<String> highlighted = pathTo(this.hoveredId);
		// 先画边：高亮链最晚画，压在其它边上面。
		for (int pass = 0; pass < 2; pass++) {
			for (ClientDevelopment.Node node : visible) {
				Rect target = nodeRect(node);
				for (String requirement : node.requires()) {
					ClientDevelopment.Node parent = findNode(requirement);
					if (parent == null || parent.common() != node.common()) {
						continue;
					}
					boolean onPath = highlighted.contains(node.id()) && highlighted.contains(parent.id());
					if (pass == 0 && onPath) {
						continue;
					}
					if (pass == 1 && !onPath) {
						continue;
					}
					Rect source = nodeRect(parent);
					int color;
					if (onPath) {
						color = Palette.CYAN;
					} else if (node.learned() && parent.learned()) {
						color = 0xAA45E6FF;
					} else if (parent.learned()) {
						color = 0x997FB6C8;
					} else {
						color = 0x5536506A;
					}
					drawEdge(graphics, source, target, color, onPath ? 2 : 1);
				}
			}
		}
		for (ClientDevelopment.Node node : visible) {
			Rect rect = nodeRect(node);
			this.nodeRects.add(rect);
			drawNode(graphics, node, rect, highlighted.contains(node.id()));
		}
		// 底部横轴等级刻度：E → S。
		if (!common) {
			for (int grade = 0; grade <= 5; grade++) {
				int cx = Math.round(NODE_ORIGIN_X + grade * COL_W);
				Txt.centered(graphics, gradeLabel(grade), cx - 10, 20, TREE_BOTTOM - 12,
						grade <= ClientDevelopment.grade() ? Palette.CYAN : Palette.DIM);
			}
		} else {
			Txt.draw(graphics, "COMMON CURRICULUM // 通用训练路线", TREE_LEFT + 10, TREE_BOTTOM - 13, Palette.DIM);
		}
	}

	private void drawGrid(GuiGraphics graphics) {
		for (int x = TREE_LEFT + 8; x < TREE_RIGHT - 4; x += 24) {
			graphics.fill(x, TREE_TOP + 4, x + 1, TREE_BOTTOM - 4, 0x142C5A78);
		}
		for (int y = TREE_TOP + 8; y < TREE_BOTTOM - 4; y += 20) {
			graphics.fill(TREE_LEFT + 4, y, TREE_RIGHT - 4, y + 1, 0x142C5A78);
		}
	}

	private void drawNode(GuiGraphics graphics, ClientDevelopment.Node node, Rect rect, boolean onPath) {
		boolean available = ClientDevelopment.canLearn(node);
		boolean learned = node.learned();
		boolean pending = node.id().equals(pendingId);
		boolean hover = node.id().equals(hoveredId);
		int border = learned ? Palette.CYAN : available ? Palette.PAPER : 0xFF28465E;
		int fill = learned ? 0xE00B2531 : available ? 0xD9101E2B : 0xCC0B1824;
		if ("capstone".equals(node.kind())) {
			border = learned ? Palette.BLOOD : available ? Palette.VIOLET : 0xFF4B3B72;
			fill = learned ? 0xE02A1020 : 0xC8181020;
		}
		if (node.common() && !learned) {
			border = available ? Palette.GOLD : Palette.DIM;
		}
		if (hover || pending || onPath) {
			border = pending ? Palette.BLOOD : Palette.PAPER;
		}
		if (available && !pending) {
			long pulse = (Util.getMillis() / 420L) % 2L;
			border = pulse == 0 ? border : Palette.CYAN;
		}
		Chrome.shape(graphics, rect.x - 1, rect.y - 1, rect.w + 2, rect.h + 2, 0x33000000);
		Chrome.shape(graphics, rect.x, rect.y, rect.w, rect.h, border);
		Chrome.shape(graphics, rect.x + 2, rect.y + 2, rect.w - 4, rect.h - 4, fill);
		if (node.active()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				SkillIcons.draw(graphics, skill, rect.x + 5, rect.y + 5, rect.w - 10, learned ? 1.0F : 0.86F);
			}
		} else {
			String glyph = "capstone".equals(node.kind()) ? "★" : (node.common() ? "✦" : "◆");
			Txt.centered(graphics, glyph, rect.x, rect.w, rect.y + rect.h / 2 - 5,
					learned ? Palette.CYAN : available ? Palette.PAPER : Palette.DIM);
		}
		if (!learned && !node.free()) {
			String cost = Integer.toString(node.cost());
			Txt.draw(graphics, cost, rect.x + rect.w - 5 - Txt.width(cost), rect.y + 2,
					available ? Palette.CYAN : Palette.DIM);
		}
		if (learned) {
			graphics.fill(rect.x + 2, rect.y + rect.h - 3, rect.x + rect.w - 2, rect.y + rect.h - 1, Palette.CYAN);
			if (!node.free()) {
				Txt.draw(graphics, "✓", rect.x + 3, rect.y + rect.h - 11, Palette.GREEN);
			}
		}
		if (node.active() && !node.skill().isBlank()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				int rank = ClientDevelopment.rank(skill);
				if (rank > 0) {
					Txt.draw(graphics, "R" + rank, rect.x + rect.w - 8, rect.y + rect.h - 10, Palette.CYAN);
				}
			}
		}
	}

	private void drawSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, SIDEBAR_X, TREE_TOP, SIDEBAR_W, TREE_BOTTOM - TREE_TOP,
				Palette.LINE, 0xCC071420);
		String showId = !pendingId.isEmpty() ? pendingId : hoveredId;
		ClientDevelopment.Node node = showId.isEmpty() ? null : findNode(showId);
		if (node == null) {
			Txt.bold(graphics, "节点档案", SIDEBAR_X + 8, TREE_TOP + 8, Palette.PAPER);
			Txt.draw(graphics, "把鼠标移到节点上", SIDEBAR_X + 8, TREE_TOP + 24, Palette.GRAY);
			Txt.draw(graphics, "查看前置、花费与效果。", SIDEBAR_X + 8, TREE_TOP + 36, Palette.GRAY);
			Txt.draw(graphics, "点击选中，再点一次确认。", SIDEBAR_X + 8, TREE_TOP + 50, Palette.DIM);
			Txt.draw(graphics, "悬停会高亮整条前置链。", SIDEBAR_X + 8, TREE_TOP + 62, Palette.DIM);
			Txt.draw(graphics, "Capstone 二选一。", SIDEBAR_X + 8, TREE_TOP + 78, Palette.DIM);
			Txt.draw(graphics, "已用 DP " + ClientDevelopment.spent(), SIDEBAR_X + 8, TREE_TOP + 98, Palette.CYAN);
			drawRespecButton(graphics, mouseX, mouseY);
			return;
		}
		int x = SIDEBAR_X + 8;
		int y = TREE_TOP + 8;
		Txt.bold(graphics, Txt.clip(node.displayName(), SIDEBAR_W - 16), x, y, Palette.PAPER);
		y += 15;
		Txt.draw(graphics, kindName(node), x, y, node.common() ? Palette.GOLD : Palette.CYAN);
		y += 13;
		Txt.draw(graphics, "层级 " + tierLabel(node.tier()), x, y, Palette.GRAY);
		y += 12;
		Txt.draw(graphics, node.free() ? "免费起始节点" : (node.learned() ? "已学习 · " : "花费 ") + node.cost() + " DP",
				x, y, node.free() ? Palette.GREEN : (node.learned() ? Palette.CYAN : Palette.PAPER));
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
				ClientDevelopment.Node parent = findNode(requirement);
				String label = parent == null ? requirement : parent.displayName();
				Txt.draw(graphics, (parent != null && parent.learned() ? "✓ " : "· ") + Txt.clip(label, 125),
						x, y, parent != null && parent.learned() ? Palette.CYAN : Palette.DIM);
				y += 10;
			}
		}
		boolean pending = node.id().equals(pendingId);
		this.hoverConfirm = false;
		this.hoverRespec = false;
		if (pending && ClientDevelopment.canLearn(node)) {
			int by = TREE_BOTTOM - 24;
			this.hoverConfirm = mouseX >= SIDEBAR_X + 8 && mouseX < SIDEBAR_X + SIDEBAR_W - 8
					&& mouseY >= by && mouseY < by + 16;
			int bg = this.hoverConfirm ? Palette.BLOOD : 0xFF3A1424;
			Chrome.shape(graphics, SIDEBAR_X + 8, by, SIDEBAR_W - 16, 16, Palette.BLOOD);
			Chrome.shape(graphics, SIDEBAR_X + 9, by + 1, SIDEBAR_W - 18, 14, bg);
			Txt.centered(graphics, "确认学习 · " + node.cost() + " DP", SIDEBAR_X + 8, SIDEBAR_W - 16,
					by + 4, Palette.PAPER);
		} else {
			String action;
			int color;
			if (node.learned()) {
				action = "已学习";
				color = Palette.CYAN;
			} else if (ClientDevelopment.canLearn(node)) {
				action = "点击选中 · 再点确认";
				color = Palette.BLOOD;
			} else {
				action = reason(node);
				color = Palette.DIM;
			}
			Txt.centered(graphics, action, SIDEBAR_X + 4, SIDEBAR_W - 8, TREE_BOTTOM - 34, color);
			drawRespecButton(graphics, mouseX, mouseY);
		}
	}

	private void drawRespecButton(GuiGraphics graphics, int mouseX, int mouseY) {
		int y = TREE_BOTTOM - 22;
		this.hoverRespec = mouseX >= SIDEBAR_X + 8 && mouseX < SIDEBAR_X + SIDEBAR_W - 8
				&& mouseY >= y && mouseY < y + 14;
		int color = this.hoverRespec ? Palette.BLOOD : Palette.DIM;
		Chrome.shape(graphics, SIDEBAR_X + 8, y, SIDEBAR_W - 16, 14, color);
		Txt.centered(graphics, "重置专精 · 返还 DP", SIDEBAR_X + 8, SIDEBAR_W - 16, y + 4,
				this.hoverRespec ? Palette.PAPER : Palette.GRAY);
	}

	private void drawFooter(GuiGraphics graphics) {
		Chrome.rule(graphics, 10, UI_H - 24, UI_W - 20, Palette.LINE);
		Txt.draw(graphics, "两页签：能力专精 / 通用素养；悬停高亮前置链；通用被动跨能力保留。", 12, UI_H - 18, Palette.GRAY);
		Txt.draw(graphics, "ESC / J 关闭", UI_W - 12 - Txt.width("ESC / J 关闭"), UI_H - 18, Palette.DIM);
	}

	private List<ClientDevelopment.Node> visibleNodes(boolean common) {
		List<ClientDevelopment.Node> result = new ArrayList<>();
		for (ClientDevelopment.Node node : ClientDevelopment.nodes()) {
			if (node.common() == common) {
				result.add(node);
			}
		}
		return result;
	}

	@Nullable
	private static ClientDevelopment.Node findNode(String id) {
		if (id == null || id.isEmpty()) {
			return null;
		}
		return ClientDevelopment.node(id);
	}

	/** 当前悬停节点到根的完整前置闭包。 */
	private Set<String> pathTo(String id) {
		Set<String> result = new HashSet<>();
		addPath(id, result);
		return result;
	}

	private void addPath(String id, Set<String> result) {
		if (id == null || id.isEmpty() || !result.add(id)) {
			return;
		}
		ClientDevelopment.Node node = findNode(id);
		if (node == null) {
			return;
		}
		for (String requirement : node.requires()) {
			addPath(requirement, result);
		}
	}

	private Rect nodeRect(ClientDevelopment.Node node) {
		int size = "capstone".equals(node.kind()) ? 30 : 24;
		int cx = Math.round(NODE_ORIGIN_X + node.x() * COL_W);
		int cy = Math.round(NODE_ORIGIN_Y + node.y() * ROW_H);
		return new Rect(node.id(), cx - size / 2, cy - size / 2, size, size);
	}

	private static void drawEdge(GuiGraphics graphics, Rect from, Rect to, int color, int width) {
		int x0 = from.x + from.w;
		int y0 = from.y + from.h / 2;
		int x1 = to.x;
		int y1 = to.y + to.h / 2;
		if (x1 < x0 + 2) {
			y0 = to.y + to.h / 2;
			x0 = from.x + from.w / 2;
			x1 = to.x + to.w / 2;
		}
		int steps = Math.max(12, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / 3);
		int prevX = x0;
		int prevY = y0;
		float mid = (x0 + x1) / 2.0F;
		for (int i = 1; i <= steps; i++) {
			float t = i / (float) steps;
			float it = 1.0F - t;
			int nx;
			int ny;
			if (Math.abs(x1 - x0) > 18) {
				// 水平 S 曲线：从父节点右边出发，从子节点左边进入。
				nx = Math.round(it * it * it * x0 + 3 * it * it * t * mid + 3 * it * t * t * mid + t * t * t * x1);
				ny = Math.round(it * it * it * y0 + 3 * it * it * t * y0 + 3 * it * t * t * y1 + t * t * t * y1);
			} else {
				nx = Math.round(x0 + (x1 - x0) * t);
				ny = Math.round(y0 + (y1 - y0) * t);
			}
			graphics.fill(Math.min(prevX, nx), Math.min(prevY, ny), Math.max(prevX, nx) + width,
					Math.max(prevY, ny) + width, color);
			prevX = nx;
			prevY = ny;
		}
	}

	private static String kindName(ClientDevelopment.Node node) {
		if (node.common()) {
			return "通用被动 · COMMON";
		}
		return switch (node.kind()) {
			case "active" -> "主动技能";
			case "passive" -> "能力被动";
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

	private static String gradeLabel(int grade) {
		return switch (Math.max(0, Math.min(5, grade))) {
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

	private void sendLearn(@Nullable ClientDevelopment.Node node) {
		if (node == null || !ClientDevelopment.canLearn(node)) {
			return;
		}
		ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(0, node.id()));
		this.pendingId = "";
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		double uiX = (mouseX - originX) / uiScale;
		double uiY = (mouseY - originY) / uiScale;
		if (button == 0) {
			if (uiY >= TAB_Y && uiY < TAB_Y + TAB_H) {
				if (uiX >= 14 && uiX < 106) {
					switchPage(PAGE_ABILITY);
					return true;
				}
				if (uiX >= 110 && uiX < 202) {
					switchPage(PAGE_COMMON);
					return true;
				}
			}
			if (this.hoverConfirm) {
				sendLearn(findNode(this.pendingId));
				return true;
			}
			for (Rect rect : this.nodeRects) {
				if (rect.contains(uiX, uiY)) {
					ClientDevelopment.Node node = findNode(rect.id());
					if (node == null) {
						return true;
					}
					if (ClientDevelopment.canLearn(node)) {
						if (rect.id().equals(this.pendingId)) {
							sendLearn(node);
						} else {
							this.pendingId = rect.id();
						}
					} else {
						this.pendingId = "";
					}
					return true;
				}
			}
			if (this.hoverRespec && uiX >= SIDEBAR_X + 8 && uiX < SIDEBAR_X + SIDEBAR_W - 8
					&& uiY >= TREE_BOTTOM - 22 && uiY < TREE_BOTTOM - 8) {
				ClientPlayNetworking.send(new DshNetworking.DevelopmentActionPayload(1, ""));
				this.pendingId = "";
				return true;
			}
			this.pendingId = "";
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private void switchPage(String next) {
		if (!next.equals(this.page)) {
			this.page = next;
			this.pendingId = "";
			this.hoveredId = "";
			this.tabChangedAt = Util.getMillis();
		}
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
