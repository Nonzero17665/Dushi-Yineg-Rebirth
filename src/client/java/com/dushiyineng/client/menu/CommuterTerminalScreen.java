package com.dushiyineng.client.menu;

import com.dushiyineng.client.state.ClientTravel;
import com.dushiyineng.net.DshNetworking;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 城市通勤终端：右键通勤终端物品打开。
 * 进入城市、返回上次主世界位置、返回世界出生点都在服务端校验后执行。
 */
public final class CommuterTerminalScreen extends Screen {
	private static final int UI_W = 440;
	private static final int UI_H = 250;
	private static final int BTN_X = 24;
	private static final int BTN_W = 392;
	private static final int BTN_H = 24;
	private static final int PRIMARY_Y = 166;
	private static final int SECONDARY_Y = 198;

	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private int refreshTimer;
	private boolean hoverPrimary;
	private boolean hoverSecondary;

	public CommuterTerminalScreen() {
		super(Component.literal("城市通勤终端"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.2F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
	}

	@Override
	public void tick() {
		super.tick();
		if (++refreshTimer >= 20) {
			refreshTimer = 0;
			ClientPlayNetworking.send(new DshNetworking.CityTravelActionPayload(3));
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xE8050A12);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);
		int uiX = Math.round((mouseX - this.originX) / this.uiScale);
		int uiY = Math.round((mouseY - this.originY) / this.uiScale);
		Chrome.backdrop(graphics, UI_W, UI_H);
		if (!ClientTravel.available()) {
			Txt.centered(graphics, "等待通勤服务响应…", 0, UI_W, UI_H / 2, Palette.GRAY);
			graphics.pose().popPose();
			return;
		}
		drawHeader(graphics);
		drawStatus(graphics);
		drawButtons(graphics, uiX, uiY);
		drawFooter(graphics);
		graphics.pose().popPose();
	}

	private void drawHeader(GuiGraphics graphics) {
		Chrome.rounded(graphics, 9, 8, 3, 24, 1, Palette.CYAN);
		Txt.bold(graphics, "城市通勤终端", 18, 8, Palette.PAPER);
		Txt.draw(graphics, "CITY COMMUTER TERMINAL", 18, 21, Palette.DIM);
		// 右上状态胶囊：当前维度
		boolean inCity = ClientTravel.inCity();
		String state = inCity ? "学园都市" : "主世界";
		int stateW = Txt.width(state) + 18;
		int stateX = UI_W - 14 - stateW;
		Chrome.rounded(graphics, stateX, 9, stateW, 14, 7, Palette.alpha(inCity ? Palette.GOLD : Palette.GREEN, 0.24F));
		Chrome.dot(graphics, stateX + 7, 14, inCity ? Palette.GOLD : Palette.GREEN);
		Txt.draw(graphics, state, stateX + 14, 12, inCity ? Palette.GOLD : Palette.GREEN);
		// 冷却
		long cd = ClientTravel.cooldown();
		String cdText = cd > 0L ? String.format(Locale.ROOT, "冷却 %.1fs", cd / 20.0D) : "通勤就绪";
		Txt.right(graphics, cdText, UI_W - 16, 30, cd > 0L ? Palette.BLOOD : Palette.DIM);
		Chrome.rule(graphics, 8, 42, UI_W - 16, Palette.LINE);
	}

	private void drawStatus(GuiGraphics graphics) {
		int x = 14;
		int y = 50;
		int w = UI_W - 28;
		Chrome.panel(graphics, x, y, w, 104, Palette.BORDER, Palette.SURFACE);
		Chrome.dot(graphics, x + 10, y + 11, Palette.CYAN);
		Txt.draw(graphics, "返程记录 · RETURN ANCHOR", x + 17, y + 8, Palette.CYAN);
		if (ClientTravel.hasReturn()) {
			String dim = ClientTravel.returnDimension();
			String shortDim = dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
			Chrome.chip(graphics, x + 10, y + 23, shortDim, Palette.GRAY, 0x331C3A50);
			String coords = String.format(Locale.ROOT, "X %.1f   Y %.1f   Z %.1f",
					ClientTravel.returnX(), ClientTravel.returnY(), ClientTravel.returnZ());
			Txt.bold(graphics, coords, x + 10, y + 40, Palette.PAPER);
			Txt.draw(graphics, "进入城市前的位置会被记住；返回时优先落在原地表的安全点。", x + 10, y + 57, Palette.DIM);
		} else {
			Txt.draw(graphics, "尚未记录主世界返程点", x + 10, y + 26, Palette.GRAY);
			Txt.draw(graphics, "首次进入城市时会自动记录当前主世界位置；", x + 10, y + 42, Palette.DIM);
			Txt.draw(graphics, "之后也可以随时返回世界出生点。", x + 10, y + 54, Palette.DIM);
		}
		Chrome.rule(graphics, x + 10, y + 74, w - 20, Palette.LINE);
		Txt.draw(graphics, "通勤方式：随身终端 · 无需实体传送门", x + 10, y + 81, Palette.GRAY);
		Txt.draw(graphics, "自动记录返程点 · 死亡不掉落 · 60 tick 冷却", x + 10, y + 92, Palette.DIM);
	}

	private void drawButtons(GuiGraphics graphics, int mouseX, int mouseY) {
		long cd = ClientTravel.cooldown();
		if (ClientTravel.inCity()) {
			boolean enabled = ClientTravel.canLeave() && cd <= 0L;
			this.hoverPrimary = enabled && mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= PRIMARY_Y && mouseY < PRIMARY_Y + BTN_H;
			this.hoverSecondary = enabled && mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= SECONDARY_Y && mouseY < SECONDARY_Y + BTN_H;
			String primary = ClientTravel.hasReturn() ? "返回主世界 · 上次位置" : "返回主世界 · 世界出生点";
			Chrome.button(graphics, BTN_X, PRIMARY_Y, BTN_W, BTN_H, primary, Palette.BLOOD, this.hoverPrimary,
					enabled, true);
			Chrome.button(graphics, BTN_X, SECONDARY_Y, BTN_W, BTN_H, "返回主世界出生点", Palette.CYAN,
					this.hoverSecondary, enabled, false);
		} else {
			boolean enabled = ClientTravel.canEnter() && cd <= 0L;
			this.hoverPrimary = enabled && mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= PRIMARY_Y && mouseY < PRIMARY_Y + BTN_H;
			this.hoverSecondary = false;
			Chrome.button(graphics, BTN_X, PRIMARY_Y, BTN_W, BTN_H, "进入学园都市", Palette.CYAN, this.hoverPrimary,
					enabled, true);
			boolean cancelHover = mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= SECONDARY_Y && mouseY < SECONDARY_Y + BTN_H;
			Chrome.button(graphics, BTN_X, SECONDARY_Y, BTN_W, BTN_H, "取消", Palette.CYAN, cancelHover, true, false);
		}
	}

	private void drawFooter(GuiGraphics graphics) {
		Chrome.keycap(graphics, 16, UI_H - 21, "ESC", false);
		Txt.draw(graphics, "关闭", 44, UI_H - 18, Palette.DIM);
		String hint = "通勤记录保存在服务端，重新登录后保留";
		Txt.right(graphics, hint, UI_W - 16, UI_H - 18, Palette.DIM);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return super.mouseClicked(mouseX, mouseY, button);
		}
		double uiX = (mouseX - originX) / uiScale;
		double uiY = (mouseY - originY) / uiScale;
		if (!ClientTravel.available() || ClientTravel.cooldown() > 0L) {
			return super.mouseClicked(mouseX, mouseY, button);
		}
		boolean primaryHit = uiX >= BTN_X && uiX < BTN_X + BTN_W && uiY >= PRIMARY_Y && uiY < PRIMARY_Y + BTN_H;
		boolean secondaryHit = uiX >= BTN_X && uiX < BTN_X + BTN_W
				&& uiY >= SECONDARY_Y && uiY < SECONDARY_Y + BTN_H;
		if (ClientTravel.inCity()) {
			if (primaryHit) {
				send(1);
				return true;
			}
			if (secondaryHit) {
				send(2);
				return true;
			}
		} else {
			if (primaryHit) {
				send(0);
				return true;
			}
			if (secondaryHit) {
				onClose();
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private void send(int action) {
		ClientPlayNetworking.send(new DshNetworking.CityTravelActionPayload(action));
		onClose();
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}
}
