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
 * 能力开发界面：双页签横向课程图。
 *
 * <p>左页签「能力专精」= 当前能力的主动技能、专属被动与 Capstone；右页签「通用素养」
 * = 全能力共享的 8 个被动。节点坐标由服务端下发的 x/y 决定：根节点在左、高等级在右。
 * 悬停节点会高亮完整前置闭包；点击节点进入确认态，再次点击或按侧栏确认按钮才扣 DP。
 */
public final class AbilityTreeScreen extends Screen {
	private static final int UI_W = 520;
	private static final int UI_H = 300;
	private static final int TREE_LEFT = 14;
	private static final int TREE_TOP = 66;
	private static final int TREE_RIGHT = 340;
	private static final int TREE_BOTTOM = 266;
	private static final int SIDEBAR_X = 348;
	private static final int SIDEBAR_W = 160;
	private static final int TAB_Y = 42;
	private static final int TAB_H = 20;
	private static final int TAB_W = 96;
	private static final float COL_W = 39.0F;
	private static final float ROW_H = 28.0F;
	private static final float NODE_ORIGIN_X = 51.0F;
	private static final float NODE_ORIGIN_Y = 154.0F;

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

	// ------------------------------------------------------------------
	// 顶栏
	// ------------------------------------------------------------------

	private void drawHeader(GuiGraphics graphics) {
		Chrome.rounded(graphics, 10, 8, 3, 24, 1, Palette.CYAN);
		Txt.bold(graphics, "能力开发", 19, 8, Palette.PAPER);
		String sub = "ABILITY DEVELOPMENT · " + (ClientAbility.awakened() ? ClientAbility.name() : "未觉醒");
		Txt.draw(graphics, sub, 19, 21, Palette.DIM);

		// 右侧：评定 + DP 胶囊
		String dp = String.format("DP %02d", ClientDevelopment.dp());
		int dpW = Txt.width(dp) + 20;
		int dpX = UI_W - 14 - dpW;
		Chrome.rounded(graphics, dpX, 9, dpW, 16, 8, Palette.alpha(Palette.CYAN, 0.55F));
		Chrome.rounded(graphics, dpX + 1, 10, dpW - 2, 14, 7, Palette.alpha(Palette.CYAN, 0.14F));
		Txt.centered(graphics, dp, dpX, dpW, 13, Palette.CYAN);
		String grade = "评定 " + (ClientAbility.awakened() ? ClientAbility.gradeName() : "—");
		Txt.right(graphics, grade, dpX - 10, 13, Palette.GRAY);
		Chrome.rule(graphics, 8, 40, UI_W - 16, Palette.LINE);
	}

	private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
		// 分段控件底槽
		Chrome.rounded(graphics, 14, TAB_Y, TAB_W * 2 + 4, TAB_H, 10, Palette.BORDER);
		Chrome.rounded(graphics, 15, TAB_Y + 1, TAB_W * 2 + 2, TAB_H - 2, 9, Palette.SURFACE);
		this.hoverAbilityTab = mouseX >= 16 && mouseX < 16 + TAB_W && mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
		this.hoverCommonTab = mouseX >= 18 + TAB_W && mouseX < 18 + TAB_W * 2
				&& mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
		drawTab(graphics, 16, "能力专精", PAGE_ABILITY.equals(page), hoverAbilityTab, Palette.CYAN);
		drawTab(graphics, 18 + TAB_W, "通用素养", PAGE_COMMON.equals(page), hoverCommonTab, Palette.GOLD);
		String info = PAGE_COMMON.equals(page) ? "全能力共享 · 重置专精时保留" : "主动技能 · 专属被动 · Capstone 二选一";
		Txt.draw(graphics, info, 226, TAB_Y + 6, Palette.DIM);
	}

	private void drawTab(GuiGraphics graphics, int x, String label, boolean active, boolean hover, int accent) {
		int y = TAB_Y + 2;
		int h = TAB_H - 4;
		if (active) {
			Chrome.rounded(graphics, x, y, TAB_W, h, 8, accent);
			Chrome.rounded(graphics, x + 1, y, TAB_W - 2, h - 1, 8, Palette.mix(accent, Palette.PAPER, 0.18F));
			Txt.centered(graphics, label, x, TAB_W, y + (h - 8) / 2, Palette.INK);
		} else if (hover) {
			Chrome.rounded(graphics, x, y, TAB_W, h, 8, Palette.SURFACE_HI);
			Txt.centered(graphics, label, x, TAB_W, y + (h - 8) / 2, Palette.PAPER);
		} else {
			Txt.centered(graphics, label, x, TAB_W, y + (h - 8) / 2, Palette.GRAY);
		}
	}

	// ------------------------------------------------------------------
	// 树画布
	// ------------------------------------------------------------------

	private void drawTree(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, TREE_LEFT, TREE_TOP, TREE_RIGHT - TREE_LEFT, TREE_BOTTOM - TREE_TOP,
				Palette.BORDER, 0xD90A1624);
		drawDotGrid(graphics);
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
		// 两遍画边：普通边先画，高亮链后画压在上面。
		for (int pass = 0; pass < 2; pass++) {
			for (ClientDevelopment.Node node : visible) {
				Rect target = nodeRect(node);
				for (String requirement : node.requires()) {
					ClientDevelopment.Node parent = findNode(requirement);
					if (parent == null || parent.common() != node.common()) {
						continue;
					}
					boolean onPath = highlighted.contains(node.id()) && highlighted.contains(parent.id());
					if ((pass == 0) == onPath) {
						continue;
					}
					Rect source = nodeRect(parent);
					int color;
					if (onPath) {
						color = Palette.CYAN;
					} else if (node.learned() && parent.learned()) {
						color = Palette.alpha(Palette.CYAN, 0.62F);
					} else if (parent.learned()) {
						color = Palette.alpha(Palette.CYAN, 0.34F);
					} else {
						color = 0x55304A60;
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
		// 底部等级刻度
		if (!common) {
			for (int grade = 0; grade <= 5; grade++) {
				int cx = Math.round(NODE_ORIGIN_X + grade * COL_W);
				boolean reached = grade <= ClientDevelopment.grade();
				Txt.centered(graphics, gradeLabel(grade), cx - 10, 20, TREE_BOTTOM - 12,
						reached ? Palette.CYAN : Palette.DIM);
				if (reached) {
					graphics.fill(cx, TREE_BOTTOM - 20, cx + 1, TREE_BOTTOM - 15, Palette.alpha(Palette.CYAN, 0.6F));
				}
			}
		} else {
			Txt.draw(graphics, "COMMON CURRICULUM · 通用训练路线", TREE_LEFT + 12, TREE_BOTTOM - 13, Palette.DIM);
		}
	}

	private void drawDotGrid(GuiGraphics graphics) {
		for (int x = TREE_LEFT + 14; x < TREE_RIGHT - 6; x += 20) {
			for (int y = TREE_TOP + 14; y < TREE_BOTTOM - 8; y += 20) {
				graphics.fill(x, y, x + 1, y + 1, 0x30527C98);
			}
		}
	}

	private void drawNode(GuiGraphics graphics, ClientDevelopment.Node node, Rect rect, boolean onPath) {
		boolean available = ClientDevelopment.canLearn(node);
		boolean learned = node.learned();
		boolean pending = node.id().equals(pendingId);
		boolean hover = node.id().equals(hoveredId);
		boolean capstone = "capstone".equals(node.kind());
		int accent = capstone ? Palette.VIOLET : (node.common() ? Palette.GOLD : Palette.CYAN);

		int border;
		int fill;
		if (learned) {
			border = accent;
			fill = Palette.mix(0xFF0A1A28, accent, 0.16F);
		} else if (available) {
			border = Palette.mix(accent, Palette.PAPER, 0.45F);
			fill = 0xE00E2132;
		} else {
			border = Palette.mix(Palette.BORDER, accent, 0.34F);
			fill = 0xCC0B1826;
		}
		if (available && !pending) {
			long pulse = (Util.getMillis() / 480L) % 2L;
			border = pulse == 0 ? border : accent;
		}
		if (hover || pending || onPath) {
			border = pending ? Palette.BLOOD : Palette.PAPER;
		}
		int radius = capstone ? 9 : 7;
		// 投影 + 外发光
		Chrome.rounded(graphics, rect.x, rect.y + 2, rect.w, rect.h, radius, 0x45000000);
		if (hover || pending || onPath) {
			int glow = pending ? Palette.BLOOD : (hover ? Palette.PAPER : accent);
			Chrome.rounded(graphics, rect.x - 3, rect.y - 3, rect.w + 6, rect.h + 6, radius + 2,
					Palette.alpha(glow, 0.22F));
		}
		Chrome.rounded(graphics, rect.x, rect.y, rect.w, rect.h, radius, border);
		Chrome.rounded(graphics, rect.x + 2, rect.y + 2, rect.w - 4, rect.h - 4, Math.max(2, radius - 2), fill);
		graphics.fill(rect.x + 5, rect.y + 2, rect.x + rect.w - 5, rect.y + 3, 0x18FFFFFF);

		if (node.active()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				float iconAlpha = learned ? 1.0F : (available || hover ? 0.96F : 0.68F);
				SkillIcons.draw(graphics, skill, rect.x + 5, rect.y + 5, rect.w - 10, iconAlpha);
			}
		} else {
			String glyph = capstone ? "★" : (node.common() ? "✦" : "◆");
			int glyphColor = learned ? accent : (available ? Palette.PAPER : Palette.mix(Palette.DIM, accent, 0.55F));
			Txt.centered(graphics, glyph, rect.x, rect.w, rect.y + rect.h / 2 - 5, glyphColor);
		}

		// 花费角标：右下角小胶囊；已学/免费不显示
		if (!learned && !node.free()) {
			String cost = Integer.toString(node.cost());
			int cw = Math.max(11, Txt.width(cost) + 6);
			int cx = rect.x + rect.w - cw + 2;
			int cy = rect.y + rect.h - 8;
			Chrome.rounded(graphics, cx, cy, cw, 9, 4, available ? accent : Palette.BORDER);
			Chrome.rounded(graphics, cx + 1, cy + 1, cw - 2, 7, 3, available ? Palette.INK : Palette.PANEL);
			Txt.centered(graphics, cost, cx, cw, cy + 1, available ? Palette.PAPER : Palette.DIM);
		}
		if (learned) {
			Chrome.dot(graphics, rect.x + 4, rect.y + 4, Palette.GREEN);
			if (node.active() && !node.skill().isBlank()) {
				ResourceLocation skill = ResourceLocation.tryParse(node.skill());
				if (skill != null) {
					int rank = ClientDevelopment.rank(skill);
					if (rank > 0) {
						Txt.centered(graphics, "R" + rank, rect.x, rect.w, rect.y + rect.h - 11, Palette.CYAN);
					}
				}
			}
		}
	}

	// ------------------------------------------------------------------
	// 右侧节点档案
	// ------------------------------------------------------------------

	private void drawSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, SIDEBAR_X, TREE_TOP, SIDEBAR_W, TREE_BOTTOM - TREE_TOP,
				Palette.BORDER, 0xD90A1624);
		Txt.draw(graphics, "节点档案", SIDEBAR_X + 12, TREE_TOP + 9, Palette.DIM);
		Chrome.rule(graphics, SIDEBAR_X + 12, TREE_TOP + 21, SIDEBAR_W - 24, Palette.LINE);

		String showId = !pendingId.isEmpty() ? pendingId : hoveredId;
		ClientDevelopment.Node node = showId.isEmpty() ? null : findNode(showId);
		if (node == null) {
			drawEmptySidebar(graphics, mouseX, mouseY);
			return;
		}
		int x = SIDEBAR_X + 12;
		int y = TREE_TOP + 30;
		int innerW = SIDEBAR_W - 24;
		Txt.bold(graphics, Txt.clip(node.displayName(), innerW), x, y, Palette.PAPER);
		y += 15;
		int accent = node.common() ? Palette.GOLD : ("capstone".equals(node.kind()) ? Palette.VIOLET : Palette.CYAN);
		Txt.draw(graphics, kindName(node), x, y, accent);
		y += 15;

		y = sidebarRow(graphics, x, y, innerW, "层级", tierLabel(node.tier()), Palette.GRAY);
		String costText = node.free() ? "免费" : (node.learned() ? "已投入" : node.cost() + " DP");
		y = sidebarRow(graphics, x, y, innerW, "花费", costText, node.free() ? Palette.GREEN : Palette.PAPER);

		if (node.active() && !node.skill().isBlank()) {
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null) {
				y = sidebarRow(graphics, x, y, innerW, "掌握",
						String.format(java.util.Locale.ROOT, "%.0f / 100 · R%d", ClientDevelopment.mastery(skill),
								ClientDevelopment.rank(skill)), Palette.CYAN);
				Chrome.bar(graphics, x, y - 6, innerW, 3, (float) (ClientDevelopment.mastery(skill) / 100.0D),
						Palette.CYAN);
				y += 6;
			}
		}
		if (!node.desc().isBlank()) {
			Chrome.rule(graphics, x, y, innerW, Palette.LINE);
			y += 7;
			for (String line : wrap(node.desc(), innerW)) {
				if (y > TREE_BOTTOM - 70) {
					break;
				}
				Txt.draw(graphics, line, x, y, Palette.GRAY);
				y += 11;
			}
		}
		if (!node.requires().isEmpty()) {
			y += 5;
			Txt.draw(graphics, "前置条件", x, y, Palette.DIM);
			y += 12;
			for (String requirement : node.requires()) {
				if (y > TREE_BOTTOM - 56) {
					break;
				}
				ClientDevelopment.Node parent = findNode(requirement);
				boolean ok = parent != null && parent.learned();
				String label = parent == null ? requirement : parent.displayName();
				Chrome.dot(graphics, x, y + 1, ok ? Palette.GREEN : Palette.DIM);
				Txt.draw(graphics, Txt.clip(label, innerW - 12), x + 9, y, ok ? Palette.GRAY : Palette.DIM);
				y += 11;
			}
		}

		boolean pending = node.id().equals(pendingId);
		this.hoverConfirm = false;
		int confirmY = TREE_BOTTOM - 48;
		if (pending && ClientDevelopment.canLearn(node)) {
			this.hoverConfirm = mouseX >= x && mouseX < x + innerW && mouseY >= confirmY && mouseY < confirmY + 18;
			Chrome.button(graphics, x, confirmY, innerW, 18, "确认学习 · " + node.cost() + " DP", Palette.BLOOD,
					this.hoverConfirm, true, true);
		} else {
			String action;
			int color;
			if (node.learned()) {
				action = "已学习";
				color = Palette.GREEN;
			} else if (ClientDevelopment.canLearn(node)) {
				action = "点击选中 · 再点确认";
				color = accent;
			} else {
				action = reason(node);
				color = Palette.DIM;
			}
			Txt.centered(graphics, action, x, innerW, confirmY + 5, color);
		}
		drawRespecButton(graphics, mouseX, mouseY);
	}

	private void drawEmptySidebar(GuiGraphics graphics, int mouseX, int mouseY) {
		int x = SIDEBAR_X + 12;
		int y = TREE_TOP + 32;
		Txt.draw(graphics, "悬停节点查看详情", x, y, Palette.GRAY);
		y += 14;
		Txt.draw(graphics, "悬停会高亮整条前置链；", x, y, Palette.DIM);
		y += 12;
		Txt.draw(graphics, "点击选中，再点一次确认。", x, y, Palette.DIM);
		y += 12;
		Txt.draw(graphics, "Capstone 二选一。", x, y, Palette.DIM);
		y += 18;
		Txt.draw(graphics, "通用被动全能力共享，", x, y, Palette.DIM);
		y += 12;
		Txt.draw(graphics, "重置专精时保留。", x, y, Palette.DIM);
		y += 18;
		Chrome.rule(graphics, x, y, SIDEBAR_W - 24, Palette.LINE);
		y += 7;
		Txt.draw(graphics, "已用 DP", x, y, Palette.GRAY);
		Txt.right(graphics, Integer.toString(ClientDevelopment.spent()), x + SIDEBAR_W - 24, y, Palette.CYAN);
		drawRespecButton(graphics, mouseX, mouseY);
	}

	/** 一行 key/value，返回下一行起始 y。 */
	private int sidebarRow(GuiGraphics graphics, int x, int y, int width, String key, String value, int color) {
		Txt.draw(graphics, key, x, y, Palette.GRAY);
		Txt.right(graphics, value, x + width, y, color);
		return y + 12;
	}

	private void drawRespecButton(GuiGraphics graphics, int mouseX, int mouseY) {
		int x = SIDEBAR_X + 12;
		int y = TREE_BOTTOM - 25;
		int w = SIDEBAR_W - 24;
		this.hoverRespec = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
		Chrome.button(graphics, x, y, w, 16, "重置专精 · 返还 DP", Palette.CYAN, this.hoverRespec, true, false);
	}

	private void drawFooter(GuiGraphics graphics) {
		Chrome.rule(graphics, 10, UI_H - 24, UI_W - 20, Palette.LINE);
		Txt.draw(graphics, "悬停节点高亮前置链 · 点击选中，再点一次确认 · 通用被动跨能力保留", 12, UI_H - 18, Palette.DIM);
		int w = Chrome.keycap(graphics, UI_W - 68, UI_H - 22, "ESC", false);
		Txt.draw(graphics, "关闭", UI_W - 68 + w + 4, UI_H - 19, Palette.DIM);
	}

	// ------------------------------------------------------------------
	// 几何与工具
	// ------------------------------------------------------------------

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
		int size = "capstone".equals(node.kind()) ? 32 : 26;
		int cx = Math.round(NODE_ORIGIN_X + node.x() * COL_W);
		int cy = Math.round(NODE_ORIGIN_Y + node.y() * ROW_H);
		return new Rect(node.id(), cx - size / 2, cy - size / 2, size, size);
	}

	/** 从父节点右缘到子节点左缘的 S 曲线。 */
	private static void drawEdge(GuiGraphics graphics, Rect from, Rect to, int color, int width) {
		int x0 = from.x + from.w;
		int y0 = from.y + from.h / 2;
		int x1 = to.x;
		int y1 = to.y + to.h / 2;
		if (x1 < x0 + 2) {
			x0 = from.x + from.w / 2;
			y0 = from.y + from.h;
			x1 = to.x + to.w / 2;
			y1 = to.y;
		}
		int steps = Math.max(14, (Math.abs(x1 - x0) + Math.abs(y1 - y0)) / 3);
		float mid = (x0 + x1) / 2.0F;
		int prevX = x0;
		int prevY = y0;
		for (int i = 1; i <= steps; i++) {
			float t = i / (float) steps;
			float it = 1.0F - t;
			int nx;
			int ny;
			if (Math.abs(x1 - x0) > 18) {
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
		return gradeLabel(tier);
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
				if (uiX >= 16 && uiX < 16 + TAB_W) {
					switchPage(PAGE_ABILITY);
					return true;
				}
				if (uiX >= 18 + TAB_W && uiX < 18 + TAB_W * 2) {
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
			if (this.hoverRespec && uiX >= SIDEBAR_X + 12 && uiX < SIDEBAR_X + SIDEBAR_W - 12
					&& uiY >= TREE_BOTTOM - 25 && uiY < TREE_BOTTOM - 9) {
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
