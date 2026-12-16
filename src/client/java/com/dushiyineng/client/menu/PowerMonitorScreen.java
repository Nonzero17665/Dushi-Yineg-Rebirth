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
		Chrome.panel(graphics, 8, 6, UI_W - 16, 32, Palette.LINE, 0xE6071420);
		graphics.fill(8, 6, 10, 38, Palette.CYAN);
		Txt.bold(graphics, "城市电网终端", 17, 11, Palette.PAPER);
		Txt.draw(graphics, "CITY GRID TERMINAL // ACADEMY CITY INFRASTRUCTURE", 17, 25, Palette.CYAN);
		String role = switch (ClientPower.role()) {
			case "GENERATOR" -> "发电设施";
			case "BATTERY" -> "储能设施";
			case "RELAY" -> "电网中继";
			case "CONSUMER" -> "用电设施";
			default -> "电网节点";
		};
		Txt.draw(graphics, role, UI_W - 18 - Txt.width(role), 11, Palette.GOLD);
		String name = Txt.clip(ClientPower.name(), 170);
		Txt.draw(graphics, name, UI_W - 18 - Txt.width(name), 23, Palette.PAPER);
	}

	private void drawEnergyCard(GuiGraphics graphics) {
		int x = 10;
		int y = 44;
		int w = 204;
		Chrome.panel(graphics, x, y, w, 146, Palette.LINE, 0xD9071522);
		Txt.draw(graphics, "本地储能", x + 9, y + 9, Palette.GRAY);
		String storage = shortEnergy(ClientPower.stored()) + " / " + shortEnergy(ClientPower.capacity()) + " IF";
		Txt.draw(graphics, storage, x + w - 9 - Txt.width(storage), y + 9, Palette.PAPER);
		float ratio = ClientPower.capacity() <= 0L ? 0.0F : (float) (ClientPower.stored() / (double) ClientPower.capacity());
		Chrome.bar(graphics, x + 9, y + 24, w - 18, 7, ratio, Palette.CYAN);
		Txt.draw(graphics, "状态 " + (ClientPower.active() ? "在线" : "离线"), x + 9, y + 42,
				ClientPower.active() ? Palette.GREEN : Palette.DIM);
		Txt.draw(graphics, "发电 " + fmt(ClientPower.generation()) + " IF/t", x + 9, y + 58, Palette.CYAN);
		Txt.draw(graphics, "负载 " + fmt(ClientPower.demand()) + " IF/t", x + 9, y + 72, Palette.GOLD);
		Txt.draw(graphics, "实际供电 " + fmt(ClientPower.supply()) + " IF/t", x + 9, y + 86, Palette.PAPER);
		Txt.draw(graphics, "电网成员 " + ClientPower.networkNodes() + " 节点", x + 9, y + 100, Palette.GRAY);
		Txt.draw(graphics, "电网储能 " + shortEnergy(ClientPower.networkStored()) + " / "
				+ shortEnergy(ClientPower.networkCapacity()), x + 9, y + 114, Palette.GRAY);
	}

	private void drawNetworkCard(GuiGraphics graphics) {
		int x = 222;
		int y = 44;
		int w = 208;
		Chrome.panel(graphics, x, y, w, 146, Palette.LINE, 0xD9071522);
		Txt.draw(graphics, "电网遥测 // GRID TELEMETRY", x + 9, y + 9, Palette.CYAN);
		String state = ClientPower.active() ? "供电正常" : "待机 / 无出力";
		Txt.draw(graphics, state, x + w - 9 - Txt.width(state), y + 22,
				ClientPower.active() ? Palette.GREEN : Palette.DIM);
		float ratio = ClientPower.networkCapacity() <= 0L ? 0.0F
				: (float) (ClientPower.networkStored() / (double) ClientPower.networkCapacity());
		Chrome.bar(graphics, x + 9, y + 38, w - 18, 7, ratio, Palette.BLOOD);
		Txt.draw(graphics, "总发电", x + 9, y + 56, Palette.GRAY);
		String gen = fmt(ClientPower.generation()) + " IF/t";
		Txt.draw(graphics, gen, x + w - 9 - Txt.width(gen), y + 56, Palette.CYAN);
		Txt.draw(graphics, "总负载", x + 9, y + 70, Palette.GRAY);
		String dem = fmt(ClientPower.demand()) + " IF/t";
		Txt.draw(graphics, dem, x + w - 9 - Txt.width(dem), y + 70, Palette.GOLD);
		Txt.draw(graphics, "实际供电", x + 9, y + 84, Palette.GRAY);
		String sup = fmt(ClientPower.supply()) + " IF/t";
		Txt.draw(graphics, sup, x + w - 9 - Txt.width(sup), y + 84, Palette.PAPER);
		Txt.draw(graphics, "网络规模", x + 9, y + 98, Palette.GRAY);
		String nodes = ClientPower.networkNodes() + " 节点";
		Txt.draw(graphics, nodes, x + w - 9 - Txt.width(nodes), y + 98, Palette.PAPER);
		Txt.draw(graphics, "链路：同类 12 格 · 中继 24 格", x + 9, y + 118, Palette.DIM);
	}

	private void drawFooter(GuiGraphics graphics, int mouseX, int mouseY) {
		int x = 10;
		int y = 194;
		Chrome.panel(graphics, x, y, 420, 44, Palette.LINE, 0xD9071522);
		if (!"ability_developer".equals(ClientPower.kind())) {
			Txt.draw(graphics, "该设施没有研究负载；右键任意电力设施可查看所在电网。", x + 9, y + 8, Palette.GRAY);
			Txt.draw(graphics, "ESC 关闭 · 终端每 15 tick 自动刷新", x + 9, y + 22, Palette.DIM);
			return;
		}
		Txt.draw(graphics, "研究进度", x + 9, y + 8, Palette.GRAY);
		float ratio = ClientPower.researchCap() <= 0L ? 0.0F
				: (float) (ClientPower.research() / (double) ClientPower.researchCap());
		Chrome.bar(graphics, x + 9, y + 21, 226, 7, ratio, Palette.CYAN);
		String progress = shortEnergy(ClientPower.research()) + " / " + shortEnergy(ClientPower.researchCap());
		Txt.draw(graphics, progress, x + 9, y + 31, Palette.DIM);
		String lab = "实验室开发点 " + ClientPower.labDp() + " / " + ClientPower.labCap();
		Txt.draw(graphics, Txt.clip(lab, 100), x + 128, y + 31, Palette.GRAY);
		int can = ClientPower.extractable();
		boolean hover = mouseX >= BTN_X && mouseX < BTN_X + BTN_W && mouseY >= BTN_Y && mouseY < BTN_Y + BTN_H;
		int bg = can > 0 ? (hover ? Palette.BLOOD : 0xFF2A1020) : 0xFF101B28;
		Chrome.shape(graphics, BTN_X, BTN_Y, BTN_W, BTN_H, bg);
		String label = can > 0 ? "提取 " + can + " DP（ESC 关闭）" : (ClientPower.labDp() >= ClientPower.labCap() ? "实验室 DP 已达上限" : "研究进度不足");
		if (can > 0) {
			label = "提取 " + can + " DP";
		}
		Txt.centered(graphics, label, BTN_X, BTN_W, BTN_Y + 6, can > 0 ? Palette.PAPER : Palette.DIM);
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
