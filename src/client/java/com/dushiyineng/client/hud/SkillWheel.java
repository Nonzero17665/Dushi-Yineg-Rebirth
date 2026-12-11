package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;

/**
 * 技能轮盘。
 *
 * <p>交互照铁魔法：**按住开、移动鼠标选、松手确认**。不做"点一下开、再点一下关"的切换式，
 * 因为战斗中多一次点击就多一次误操作。
 *
 * <p>用六个斜切方块绕圆排布，而不是扇形 —— MC 没有三角形绘制接口，
 * 扇形要做就得自建 RenderType，收益不值。
 */
public final class SkillWheel {
	private static final int COUNT = 6;
	private static final float RADIUS = 62.0F;
	private static final float BOX_W = 54.0F;
	private static final float BOX_H = 15.0F;

	private static boolean opened;
	private static int hovered = -1;

	private SkillWheel() {
	}

	public static boolean isOpen() {
		return opened;
	}

	public static void open() {
		opened = true;
		hovered = ClientLoadout.active();
	}

	/** 松手时调用。返回要切到的槽位，-1 表示没选中。 */
	public static int confirm() {
		opened = false;
		int result = hovered;
		hovered = -1;
		return result >= 0 && ClientLoadout.slot(result) != null ? result : -1;
	}

	public static void render(GuiGraphics graphics) {
		if (!opened) {
			return;
		}
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		float scale = HudLayout.scale(screenHeight);

		// 半透明压暗，让轮盘从世界里"浮"出来
		graphics.fill(0, 0, screenWidth, screenHeight, 0x66000000);

		updateHover(screenWidth, screenHeight);

		int centerX = screenWidth / 2;
		int centerY = screenHeight / 2;
		Txt.draw(graphics, "松开确认 · 滚轮与数字键不受影响", centerX - 62, centerY - 6, 0xFF8C9099);

		for (int i = 0; i < COUNT; i++) {
			double angle = Math.toRadians(-90 + i * 60);
			float bx = centerX + (float) Math.cos(angle) * RADIUS * scale - BOX_W * scale / 2.0F;
			float by = centerY + (float) Math.sin(angle) * RADIUS * scale - BOX_H * scale / 2.0F;

			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean selected = i == hovered && filled;
			boolean active = i == ClientLoadout.active();

			int back = selected ? Palette.BLOOD : (filled ? Palette.PAPER : 0xFF15151C);
			int text = selected || filled ? (selected ? 0xFFFFFFFF : Palette.INK) : 0xFF4D4D59;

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

	private static void updateHover(int screenWidth, int screenHeight) {
		Minecraft client = Minecraft.getInstance();
		double mouseX = client.mouseHandler.xpos() * screenWidth / client.getWindow().getScreenWidth();
		double mouseY = client.mouseHandler.ypos() * screenHeight / client.getWindow().getScreenHeight();

		double dx = mouseX - screenWidth / 2.0;
		double dy = mouseY - screenHeight / 2.0;
		if (dx * dx + dy * dy < 24 * 24) {
			hovered = -1;
			return;
		}
		double degrees = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
		if (degrees < 0) {
			degrees += 360;
		}
		hovered = Mth.clamp((int) (degrees / 60.0), 0, COUNT - 1);
	}
}
