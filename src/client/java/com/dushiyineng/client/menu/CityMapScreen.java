package com.dushiyineng.client.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 学园都市城市导览图（一核 · 双轴 · 三环 · 七区 · 十二景）。
 *
 * <p>整张图是把 {@code design/city-map-masterplan.png} 作为资源打进游戏里的「城市导览牌」：
 * 打开时先整幅适配窗口，滚轮放大到 4 倍看细节，按住左键拖动平移；ESC 关闭。
 * 纯客户端屏幕，不暂停世界。
 */
public final class CityMapScreen extends Screen {
	private static final ResourceLocation MAP =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/gui/city_map.png");
	private static final int TEX_W = 3200;
	private static final int TEX_H = 2010;
	private static final float MAX_ZOOM = 4.0F;

	private float zoom = 1.0F;
	private float centerX;
	private float centerY;
	private boolean dragging;
	private double lastMouseX;
	private double lastMouseY;
	private boolean initialized;

	public CityMapScreen() {
		super(Component.literal("学园都市 · 城市总体规划"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		super.init();
		if (!initialized) {
			this.centerX = TEX_W / 2.0F;
			this.centerY = TEX_H / 2.0F;
			this.initialized = true;
		}
		clampCenter();
	}

	private float fitScale() {
		return Math.min(this.width / (float) TEX_W, (this.height - 22) / (float) TEX_H);
	}

	private void clampCenter() {
		float scale = fitScale() * zoom;
		float halfW = TEX_W * scale / 2.0F;
		float halfH = TEX_H * scale / 2.0F;
		float cx = this.width / 2.0F;
		float cy = (this.height - 22) / 2.0F;
		this.centerX = Mth.clamp(this.centerX, Math.min(cx, halfW), Math.max(cx, TEX_W - halfW));
		this.centerY = Mth.clamp(this.centerY, Math.min(cy, halfH), Math.max(cy, TEX_H - halfH));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xF2050A12);
		float scale = fitScale() * zoom;
		float drawW = TEX_W * scale;
		float drawH = TEX_H * scale;
		float left = this.width / 2.0F - this.centerX * scale;
		float top = (this.height - 22) / 2.0F - this.centerY * scale;

		graphics.pose().pushPose();
		graphics.pose().translate(left, top, 0.0F);
		graphics.pose().scale(scale, scale, 1.0F);
		graphics.blit(MAP, 0, 0, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);
		graphics.pose().popPose();

		// 底部状态条
		graphics.fill(0, this.height - 22, this.width, this.height, 0xEE071522);
		Chrome.rule(graphics, 0, this.height - 22, this.width, 0xFF1B3A52);
		Txt.bold(graphics, "学园都市 · 城市总体规划", 10, this.height - 17, 0xFFF2FAFF);
		String tip = String.format(java.util.Locale.ROOT,
				"滚轮缩放 %.1fx（最高 %.0fx） · 左键拖拽平移 · ESC 关闭", zoom, MAX_ZOOM);
		Txt.right(graphics, tip, this.width - 10, this.height - 17, 0xFF9AB0C4);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY == 0.0D) {
			return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}
		float oldZoom = this.zoom;
		float newZoom = Mth.clamp(oldZoom * (scrollY > 0 ? 1.25F : 0.8F), 1.0F, MAX_ZOOM);
		if (newZoom == oldZoom) {
			return true;
		}
		// 以鼠标位置为缩放锚点
		float fit = fitScale();
		float mx = (float) mouseX - this.width / 2.0F;
		float my = (float) mouseY - (this.height - 22) / 2.0F;
		this.centerX += mx / (fit * oldZoom) - mx / (fit * newZoom);
		this.centerY += my / (fit * oldZoom) - my / (fit * newZoom);
		this.zoom = newZoom;
		clampCenter();
		return true;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			this.dragging = true;
			this.lastMouseX = mouseX;
			this.lastMouseY = mouseY;
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (button == 0) {
			this.dragging = false;
		}
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (this.dragging && button == 0) {
			float scale = fitScale() * zoom;
			this.centerX -= (float) (mouseX - this.lastMouseX) / scale;
			this.centerY -= (float) (mouseY - this.lastMouseY) / scale;
			this.lastMouseX = mouseX;
			this.lastMouseY = mouseY;
			clampCenter();
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == 256) {
			onClose();
			return true;
		}
		if (keyCode == 82) { // R：回到整图
			this.zoom = 1.0F;
			this.centerX = TEX_W / 2.0F;
			this.centerY = TEX_H / 2.0F;
			clampCenter();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}
}
