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
		Chrome.panel(graphics, 8, 6, UI_W - 16, 32, Palette.LINE, 0xD9071420);
		graphics.fill(8, 6, 10, 38, Palette.CYAN);
		Txt.bold(graphics, "城市通勤终端", 18, 11, Palette.PAPER);
		Txt.draw(graphics, "CITY COMMUTER TERMINAL // ACADEMY CITY TRANSIT", 18, 24, Palette.CYAN);
		String state = ClientTravel.inCity() ? "当前：学园都市" : "当前：主世界";
		Txt.draw(graphics, state, UI_W - 18 - Txt.width(state), 12, ClientTravel.inCity() ? Palette.GOLD : Palette.GREEN);
		long cd = ClientTravel.cooldown();
		String cdText = cd > 0L ? String.format(Locale.ROOT, "冷却 %.1fs", cd / 20.0D) : "通勤就绪";
		Txt.draw(graphics, cdText, UI_W - 18 - Txt.width(cdText), 24, cd > 0L ? Palette.BLOOD : Palette.DIM);
	}

	private void drawStatus(GuiGraphics graphics) {
		int x = 14;
		int y = 46;
		int w = UI_W - 28;
		Chrome.panel(graphics, x, y, w, 108, Palette.LINE, 0xD9071522);
		Txt.draw(graphics, "返程记录 // RETURN ANCHOR", x + 10, y + 9, Palette.CYAN);
		if (ClientTravel.hasReturn()) {
			String dim = ClientTravel.returnDimension();
			String shortDim = dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
			Txt.draw(graphics, "维度  " + shortDim, x + 10, y + 26, Palette.GRAY);
			String coords = String.format(Locale.ROOT, "X %.1f   Y %.1f   Z %.1f",
					ClientTravel.returnX(), ClientTravel.returnY(), ClientTravel.returnZ());
			Txt.bold(graphics, coords, x + 10, y + 42, Palette.PAPER);
			Txt.draw(graphics, "进入城市前的位置会被记住；返回时优先落在原地表的安全点。", x + 10, y + 62, Palette.DIM);
		} else {
			Txt.draw(graphics, "尚未记录主世界返程点", x + 10, y + 26, Palette.GRAY);
			Txt.draw(graphics, "首次进入城市时会自动记录当前主世界位置；", x + 10, y + 42, Palette.DIM);
			Txt.draw(graphics, "之后也可以随时返回世界出生点。", x + 10, y + 54, Palette.DIM);
		}
		graphics.fill(x + 10, y + 80, x + w - 10, y + 81, Palette.LINE);
		Txt.draw(graphics, "通勤方式：随身终端 · 无需实体传送门", x + 10, y + 88, Palette.GRAY);
		Txt.draw(graphics, "自动记录返程点 · 死亡不掉落 · 60 tick 冷却", x + 10, y + 99, Palette.DIM);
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
			drawButton(graphics, PRIMARY_Y, primary, enabled, this.hoverPrimary, Palette.BLOOD);
			drawButton(graphics, SECONDARY_Y, "返回主世界出生点", enabled, this.hoverSecondary, Palette.CYAN);
		} else {
			boolean enabled = ClientTravel.canEnter() && cd <= 0L;
			this.hoverPrimary = enabled && mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= PRIMARY_Y && mouseY < PRIMARY_Y + BTN_H;
			this.hoverSecondary = false;
			drawButton(graphics, PRIMARY_Y, "进入学园都市", enabled, this.hoverPrimary, Palette.CYAN);
			drawButton(graphics, SECONDARY_Y, "取消", true, mouseX >= BTN_X && mouseX < BTN_X + BTN_W
					&& mouseY >= SECONDARY_Y && mouseY < SECONDARY_Y + BTN_H, Palette.LINE);
		}
	}

	private void drawButton(GuiGraphics graphics, int y, String label, boolean enabled, boolean hover, int accent) {
		int border = enabled ? (hover ? Palette.PAPER : accent) : Palette.LINE;
		int fill = enabled ? (hover ? accent : 0xE00B2531) : 0xB8071018;
		Chrome.shape(graphics, BTN_X, y, BTN_W, BTN_H, border);
		Chrome.shape(graphics, BTN_X + 1, y + 1, BTN_W - 2, BTN_H - 2, fill);
		Txt.centered(graphics, label, BTN_X, BTN_W, y + 8, enabled ? (hover ? Palette.INK : Palette.PAPER) : Palette.DIM);
	}

	private void drawFooter(GuiGraphics graphics) {
		Txt.draw(graphics, "ESC 关闭", 16, UI_H - 16, Palette.DIM);
		String hint = "通勤记录保存在服务端，重新登录后保留";
		Txt.draw(graphics, hint, UI_W - 16 - Txt.width(hint), UI_H - 16, Palette.DIM);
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
