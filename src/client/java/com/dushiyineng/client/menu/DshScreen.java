package com.dushiyineng.client.menu;

import com.dushiyineng.client.menu.page.ConfigPage;
import com.dushiyineng.client.menu.page.GearPage;
import com.dushiyineng.client.menu.page.PartyPage;
import com.dushiyineng.client.menu.page.QuestsPage;
import com.dushiyineng.client.menu.page.SkillsPage;
import com.dushiyineng.client.menu.page.StatusPage;
import com.dushiyineng.client.menu.page.TrialsPage;
import com.dushiyineng.client.state.ClientProfile;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 档案面板的渲染基座。
 *
 * <p>三件事：把 480×270 的逻辑坐标缩放到当前窗口、分发输入、管页面切换。
 * 页面本身不知道屏幕多大 —— 版式与分辨率解耦，是这套界面能维持一致观感的前提。
 *
 * <p>不暂停游戏（{@link #isPauseScreen()} 返回 false）。开着面板世界继续跑，
 * 否则战斗中可以靠开面板躲伤害。
 */
public class DshScreen extends Screen {
	public static final int UI_W = 480;
	public static final int UI_H = 270;

	private static final int PAGE_Y = 26;
	private static final int PAGE_H = 222;
	/** 三栏：左 4..145 / 中 149..327 / 右 331..472。 */
	private static final int[][] COLUMNS = {{4, 141}, {149, 178}, {331, 141}};

	private static final int TAB_W = 32;
	private static final int TAB_GAP = 2;
	private static final int TAB_H = 12;
	private static final int TAB_Y = 6;
	private static final int TABS_X = 198;

	private static final float SWITCH_MS = 180.0F;
	private static final int SWITCH_DISTANCE = 120;

	private final List<Page> pages = List.of(
			new StatusPage(), new PartyPage(), new SkillsPage(),
			new QuestsPage(), new TrialsPage(), new ConfigPage());

	private int index;
	private long switchedAt = Util.getMillis();
	private float uiScale = 1.0F;
	private int originX;
	private int originY;

	public DshScreen() {
		super(Component.literal("档案"));
	}

	/** 开发/验收入口：直接落在某一页（0 状态，2 技能）。 */
	public DshScreen(int initialPage) {
		this();
		this.index = Math.max(0, Math.min(5, initialPage));
		this.switchedAt = Util.getMillis() - (long) SWITCH_MS;
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.5F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
		this.switchedAt = Util.getMillis();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(graphics, mouseX, mouseY, partialTick);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);

		int uiMouseX = toUiX(mouseX);
		int uiMouseY = toUiY(mouseY);

		Chrome.backdrop(graphics, UI_W, UI_H);
		drawHeader(graphics, uiMouseX, uiMouseY);
		drawColumns(graphics, uiMouseX, uiMouseY);
		drawFooter(graphics);

		graphics.pose().popPose();
	}

	private void drawHeader(GuiGraphics graphics, int mouseX, int mouseY) {
		Txt.bold(graphics, "档案", 8, 7, Palette.PAPER);
		Txt.draw(graphics, "// ANOMALY ARCHIVE", 8 + Txt.width("档案") + 6, 9, Palette.CYAN);
		Txt.draw(graphics, "CITY SECURITY NETWORK · LIVE", UI_W - 180, 9, Palette.DIM);

		Chrome.rule(graphics, 4, 21, UI_W - 8, Palette.LINE);
		Chrome.rule(graphics, 4, 21, 58, Palette.BLOOD);

		for (int i = 0; i < this.pages.size(); i++) {
			int x = TABS_X + i * (TAB_W + TAB_GAP);
			boolean active = i == this.index;
			Chrome.tab(graphics, x, TAB_Y, TAB_W, TAB_H, this.pages.get(i).tabLabel(), active);
		}

		// 防御态来自服务端快照，不是本地推测
		boolean guarding = ClientProfile.guarding();
		Txt.draw(graphics, guarding ? "防御中" : "脱战", UI_W - 32, 8, guarding ? Palette.BLOOD : Palette.DIM);
	}

	private void drawColumns(GuiGraphics graphics, int mouseX, int mouseY) {
		float progress = Mth.clamp((Util.getMillis() - this.switchedAt) / SWITCH_MS, 0.0F, 1.0F);
		float eased = 1.0F - (float) Math.pow(1.0F - progress, 3);
		Page page = this.pages.get(this.index);

		for (int i = 0; i < COLUMNS.length; i++) {
			int offset = 0;
			if (i == 0) {
				offset = Math.round(-SWITCH_DISTANCE * (1.0F - eased));
			} else if (i == 2) {
				offset = Math.round(SWITCH_DISTANCE * (1.0F - eased));
				}
			graphics.pose().pushPose();
			graphics.pose().translate(offset, 0.0F, 0.0F);

			int x = COLUMNS[i][0];
			int w = COLUMNS[i][1];
			Chrome.panel(graphics, x, PAGE_Y, w, PAGE_H, Palette.LINE, Palette.PANEL);
			Chrome.corner(graphics, x, PAGE_Y, Palette.BLOOD);
			Txt.draw(graphics, page.columnTitle(i), x + 9, PAGE_Y + 7, Palette.GRAY);

			page.renderColumn(i, graphics, x + 6, PAGE_Y + 18, w - 12, PAGE_H - 24,
					mouseX - offset, mouseY);

			graphics.pose().popPose();
		}
	}

	private void drawFooter(GuiGraphics graphics) {
		Chrome.rule(graphics, 4, 250, UI_W - 8, Palette.LINE);
		graphics.fill(5, 253, 8, 256, Palette.CYAN);
		Txt.draw(graphics, this.pages.get(this.index).hint(), 12, 252, Palette.GRAY);
		Txt.draw(graphics, "实时", UI_W - 24, 252, Palette.DIM);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		// 页切换动画期间列在横向滑动；先把列落位，再做命中测试，
		// 否则鼠标看到的是滑动后的位置，点击却按最终位置判定，表现为“点偏了”。
		this.switchedAt = Util.getMillis() - (long) SWITCH_MS;
		double uiX = (mouseX - this.originX) / this.uiScale;
		double uiY = (mouseY - this.originY) / this.uiScale;

		for (int i = 0; i < this.pages.size(); i++) {
			int x = TABS_X + i * (TAB_W + TAB_GAP);
			if (uiX >= x && uiX < x + TAB_W && uiY >= TAB_Y && uiY < TAB_Y + TAB_H) {
				if (i != this.index) {
					this.index = i;
					this.switchedAt = Util.getMillis();
				}
				return true;
			}
		}
		return this.pages.get(this.index).clicked(uiX, uiY, button) || super.mouseClicked(mouseX, mouseY, button);
	}

	private int toUiX(int mouseX) {
		return Math.round((mouseX - this.originX) / this.uiScale);
	}

	private int toUiY(int mouseY) {
		return Math.round((mouseY - this.originY) / this.uiScale);
	}
}
