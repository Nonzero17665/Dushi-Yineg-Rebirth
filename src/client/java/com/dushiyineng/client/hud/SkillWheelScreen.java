package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 技能轮盘。
 *
 * <p>**是一个真正的 Screen，不是画在 HUD 上的一层。** 这一点决定了鼠标会不会被抓走 ——
 * 覆盖层再漂亮，只要没有 Screen，视角就会跟着鼠标转，轮盘等于没法选。
 *
 * <p>交互照铁魔法：按住开、移动鼠标选、**松开按键确认**。不暂停游戏。
 */
public class SkillWheelScreen extends Screen {
	private static final int COUNT = 6;
	private static final float RADIUS = 62.0F;
	private static final float BOX_W = 56.0F;
	private static final float BOX_H = 16.0F;

	private final net.minecraft.client.KeyMapping wheelKey;
	private int hovered;

	public SkillWheelScreen(net.minecraft.client.KeyMapping wheelKey) {
		super(Component.literal("技能轮盘"));
		this.wheelKey = wheelKey;
		this.hovered = ClientLoadout.active();
	}

	/** 战斗中开轮盘不能暂停世界。 */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** 打开时不显示原版的模糊背景，世界保持可见。 */
	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0x66000000);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics, mouseX, mouseY, partialTick);
		updateHover(mouseX, mouseY);

		int centerX = this.width / 2;
		int centerY = this.height / 2;
		float scale = HudLayout.scale(this.height);

		Txt.draw(graphics, "松开确认 · 移到准星附近取消", centerX - 62, centerY - 6, 0xFF8C9099);

		for (int i = 0; i < COUNT; i++) {
			double angle = Math.toRadians(-90 + i * 60);
			float bx = centerX + (float) Math.cos(angle) * RADIUS * scale - BOX_W * scale / 2.0F;
			float by = centerY + (float) Math.sin(angle) * RADIUS * scale - BOX_H * scale / 2.0F;

			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean selected = i == hovered && filled;
			boolean active = i == ClientLoadout.active();

			int back = selected ? Palette.BLOOD : (filled ? Palette.PAPER : 0xFF15151C);
			int text = selected ? 0xFFFFFFFF : (filled ? Palette.INK : 0xFF4D4D59);

			Chrome.shape(graphics, (int) bx, (int) by, (int) (BOX_W * scale), (int) (BOX_H * scale), back);
			Txt.draw(graphics, String.format("%02d", i + 1),
					(int) (bx + 4 * scale), (int) (by + (BOX_H - 8) * scale / 2),
					selected ? 0x88FFFFFF : 0x66000000);
			String name = filled ? Txt.clip(ClientLoadout.name(id), (int) (BOX_W - 18)) : "空槽";
			Txt.draw(graphics, name, (int) (bx + 16 * scale), (int) (by + (BOX_H - 8) * scale / 2), text);

			if (active && !selected) {
				graphics.fill((int) bx, (int) (by - 2 * scale), (int) (bx + BOX_W * scale), (int) by, Palette.BLOOD);
			}
		}
	}

	/** 松开轮盘键就确认。铁魔法就是这么收的，不需要再点一次。 */
	@Override
	public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
		if (this.wheelKey.matches(keyCode, scanCode)) {
			confirm();
			return true;
		}
		return super.keyReleased(keyCode, scanCode, modifiers);
	}

	/** 顺手支持"点了就选"，鼠标党也能用。 */
	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			updateHover(mouseX, mouseY);
			confirm();
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	private void confirm() {
		int selected = this.hovered;
		if (selected >= 0 && selected != ClientLoadout.active() && ClientLoadout.slot(selected) != null) {
			ClientPlayNetworking.send(new DshNetworking.SelectSlotPayload(selected));
			HudRenderer.pulse();
		}
		onClose();
	}

	private void updateHover(double mouseX, double mouseY) {
		double dx = mouseX - this.width / 2.0;
		double dy = mouseY - this.height / 2.0;
		if (dx * dx + dy * dy < 24 * 24) {
			// 回到准星附近 = 取消，避免误选
			this.hovered = -1;
			return;
		}
		double degrees = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
		if (degrees < 0) {
			degrees += 360;
		}
		this.hovered = Mth.clamp((int) (degrees / 60.0), 0, COUNT - 1);
	}
}
