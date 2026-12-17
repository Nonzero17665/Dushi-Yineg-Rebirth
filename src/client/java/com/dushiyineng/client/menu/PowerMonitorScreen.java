package com.dushiyineng.client.menu;

import com.dushiyineng.client.state.ClientPower;
import com.dushiyineng.net.DshNetworking;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 城市电网终端：所有电力设施共用的实时监控界面。
 * 开发机额外显示研究进度与 DP 提取按钮。
 */
public final class PowerMonitorScreen extends Screen {
	private static final int UI_W = 440;
	private static final int UI_H = 264;
	private static final int BTN_X = 268;
	private static final int BTN_Y = 216;
	private static final int BTN_W = 150;
	private static final int BTN_H = 20;

	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private int refreshTimer;
	private int noticeTicks;
	private int lastExtractable = -1;
	private int gained;

	public PowerMonitorScreen() {
		super(Component.literal("城市电网终端"));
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
		requestRefresh();
	}

	private void requestRefresh() {
		if (ClientPower.available()) {
			ClientPlayNetworking.send(new DshNetworking.PowerActionPayload(0, ClientPower.pos()));
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (++this.refreshTimer >= 15) {
			this.refreshTimer = 0;
			requestRefresh();
		}
		if (this.noticeTicks > 0) {
			this.noticeTicks--;
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xE8050A12);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);
		int uiMouseX = Math.round((mouseX - this.originX) / this.uiScale);
		int uiMouseY = Math.round((mouseY - this.originY) / this.uiScale);
		Chrome.backdrop(graphics, UI_W, UI_H);
		if (!ClientPower.available()) {
			Txt.centered(graphics, "等待电网遥测数据…", 0, UI_W, UI_H / 2, Palette.GRAY);
			graphics.pose().popPose();
			return;
		}
		drawHeader(graphics);
		drawEnergyCard(graphics);
		drawNetworkCard(graphics);
		drawFooter(graphics, uiMouseX, uiMouseY);
		graphics.pose().popPose();
	}

	private void drawHeader(GuiGraphics graphics) {
		Chrome.rounded(graphics, 9, 8, 3, 24, 1, Palette.CYAN);
		Txt.bold(graphics, "城市电网终端", 18, 8, Palette.PAPER);
		Txt.draw(graphics, "CITY GRID TERMINAL", 18, 21, Palette.DIM);
		String role = switch (ClientPower.role()) {
			case "GENERATOR" -> "发电设施";
			case "BATTERY" -> "储能设施";
			case "RELAY" -> "电网中继";
			case "CONSUMER" -> "用电设施";
			default -> "电网节点";
		};
		int chipW = Txt.width(role) + 10;
		Chrome.chip(graphics, UI_W - 14 - chipW, 8, role, Palette.GOLD,
				Palette.alpha(ClientPower.active() ? Palette.GOLD : Palette.BLOOD, 0.20F));
		String name = Txt.clip(ClientPower.name(), 170);
		Txt.right(graphics, name, UI_W - 16, 22, Palette.PAPER);
		Chrome.rule(graphics, 8, 42, UI_W - 16, Palette.LINE);
	}

	private void drawEnergyCard(GuiGraphics graphics) {
		int x = 10;
		int y = 44;
		int w = 204;
		Chrome.panel(graphics, x, y, w, 146, Palette.BORDER, Palette.SURFACE);
		Chrome.dot(graphics, x + 9, y + 11, Palette.CYAN);
		Txt.draw(graphics, "本地储能", x + 16, y + 8, Palette.CYAN);
		String storage = shortEnergy(ClientPower.stored()) + " / " + shortEnergy(ClientPower.capacity()) + " IF";
		Txt.right(graphics, storage, x + w - 9, y + 8, Palette.PAPER);
		float ratio = ClientPower.capacity() <= 0L ? 0.0F : (float) (ClientPower.stored() / (double) ClientPower.capacity());
		Chrome.bar(graphics, x + 9, y + 24, w - 18, 6, ratio, Palette.CYAN);
		Chrome.rule(graphics, x + 9, y + 37, w - 18, Palette.LINE);
		metric(graphics, x + 9, y + 44, w - 18, "状态", ClientPower.active() ? "在线" : "离线",
				ClientPower.active() ? Palette.GREEN : Palette.DIM);
		metric(graphics, x + 9, y + 58, w - 18, "发电", fmt(ClientPower.generation()) + " IF/t", Palette.CYAN);
		metric(graphics, x + 9, y + 72, w - 18, "负载", fmt(ClientPower.demand()) + " IF/t", Palette.GOLD);
		metric(graphics, x + 9, y + 86, w - 18, "实际供电", fmt(ClientPower.supply()) + " IF/t", Palette.PAPER);
		metric(graphics, x + 9, y + 100, w - 18, "电网成员", ClientPower.networkNodes() + " 节点", Palette.GRAY);
		metric(graphics, x + 9, y + 114, w - 18, "电网储能",
				shortEnergy(ClientPower.networkStored()) + " / " + shortEnergy(ClientPower.networkCapacity()),
				Palette.GRAY);
	}

	private void drawNetworkCard(GuiGraphics graphics) {
		int x = 222;
		int y = 44;
		int w = 208;
		Chrome.panel(graphics, x, y, w, 146, Palette.BORDER, Palette.SURFACE);
		Chrome.dot(graphics, x + 9, y + 11, Palette.CYAN);
		Txt.draw(graphics, "电网遥测", x + 16, y + 8, Palette.CYAN);
		String state = ClientPower.active() ? "供电正常" : "待机 / 无出力";
		Chrome.chip(graphics, x + w - 9 - (Txt.width(state) + 10), y + 6, state,
				ClientPower.active() ? Palette.GREEN : Palette.DIM,
				Palette.alpha(ClientPower.active() ? Palette.GREEN : Palette.GRAY, 0.16F));
		float ratio = ClientPower.networkCapacity() <= 0L ? 0.0F
				: (float) (ClientPower.networkStored() / (double) ClientPower.networkCapacity());
		Chrome.bar(graphics, x + 9, y + 24, w - 18, 6, ratio, Palette.CYAN);
		Chrome.rule(graphics, x + 9, y + 37, w - 18, Palette.LINE);
		Txt.draw(graphics, "总发电", x + 9, y + 44, Palette.GRAY);
		String gen = fmt(ClientPower.generation()) + " IF/t";
		Txt.right(graphics, gen, x + w - 9, y + 44, Palette.CYAN);
		Txt.draw(graphics, "总负载", x + 9, y + 58, Palette.GRAY);
		String dem = fmt(ClientPower.demand()) + " IF/t";
		Txt.right(graphics, dem, x + w - 9, y + 58, Palette.GOLD);
		Txt.draw(graphics, "实际供电", x + 9, y + 72, Palette.GRAY);
		String sup = fmt(ClientPower.supply()) + " IF/t";
		Txt.right(graphics, sup, x + w - 9, y + 72, Palette.PAPER);
		Txt.draw(graphics, "网络规模", x + 9, y + 86, Palette.GRAY);
		String nodes = ClientPower.networkNodes() + " 节点";
		Txt.right(graphics, nodes, x + w - 9, y + 86, Palette.PAPER);
		Chrome.rule(graphics, x + 9, y + 102, w - 18, Palette.LINE);
		Txt.draw(graphics, "链路规则", x + 9, y + 109, Palette.DIM);
		Txt.right(graphics, "同类 12 格 · 中继 24 格", x + w - 9, y + 109, Palette.DIM);
		metric(graphics, x + 9, y + 122, w - 18, "电网储能",
				shortEnergy(ClientPower.networkStored()) + " / " + shortEnergy(ClientPower.networkCapacity()),
				Palette.GRAY);
	}

	private static void metric(GuiGraphics graphics, int x, int y, int width, String key, String value, int color) {
		Txt.draw(graphics, key, x, y, Palette.GRAY);
		Txt.right(graphics, value, x + width, y, color);
	}

	private void drawFooter(GuiGraphics graphics, int mouseX, int mouseY) {
		int x = 10;
		int y = 194;
		Chrome.panel(graphics, x, y, 420, 44, Palette.BORDER, Palette.SURFACE);
		if (!"ability_developer".equals(ClientPower.kind())) {
			Chrome.dot(graphics, x + 9, y + 11, Palette.DIM);
			Txt.draw(graphics, "该设施没有研究负载；右键任意电力设施可查看所在电网。", x + 16, y + 8, Palette.GRAY);
			Txt.draw(graphics, "ESC 关闭 · 终端每 15 tick 自动刷新", x + 16, y + 22, Palette.DIM);
			return;
		}
		Chrome.dot(graphics, x + 9, y + 11, Palette.CYAN);
		Txt.draw(graphics, "研究进度", x + 16, y + 8, Palette.CYAN);
		float ratio = ClientPower.researchCap() <= 0L ? 0.0F
				: (float) (ClientPower.research() / (double) ClientPower.researchCap());
		Chrome.bar(graphics, x + 9, y + 21, 226, 7, ratio, Palette.CYAN);
		String progress = shortEnergy(ClientPower.research()) + " / " + shortEnergy(ClientPower.researchCap());
		Txt.draw(graphics, progress, x + 9, y + 31, Palette.DIM);
		String lab = "实验室开发点 " + ClientPower.labDp() + " / " + ClientPower.labCap();
		Txt.draw(graphics, Txt.clip(lab, 100), x + 128, y + 31, Palette.GRAY);
		int can = ClientPower.extractable();
		boolean hover = mouseX >= BTN_X && mouseX < BTN_X + BTN_W && mouseY >= BTN_Y && mouseY < BTN_Y + BTN_H;
		String label = can > 0 ? "提取 " + can + " DP"
				: (ClientPower.labDp() >= ClientPower.labCap() ? "实验室 DP 已达上限" : "研究进度不足");
		Chrome.button(graphics, BTN_X, BTN_Y, BTN_W, BTN_H, label, Palette.CYAN, hover, can > 0, can > 0);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		double uiX = (mouseX - originX) / uiScale;
		double uiY = (mouseY - originY) / uiScale;
		if (button == 0 && "ability_developer".equals(ClientPower.kind()) && ClientPower.extractable() > 0
				&& uiX >= BTN_X && uiX < BTN_X + BTN_W && uiY >= BTN_Y && uiY < BTN_Y + BTN_H) {
			ClientPlayNetworking.send(new DshNetworking.PowerActionPayload(1, ClientPower.pos()));
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private static String fmt(double value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}

	private static String shortEnergy(long value) {
		if (value >= 100000L) {
			return String.format(Locale.ROOT, "%.0fk", value / 1000.0D);
		}
		if (value >= 1000L) {
			return String.format(Locale.ROOT, "%.1fk", value / 1000.0D);
		}
		return Long.toString(value);
	}
}
