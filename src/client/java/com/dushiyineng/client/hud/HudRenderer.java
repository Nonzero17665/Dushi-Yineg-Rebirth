package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.resources.ResourceLocation;

/**
 * 第一人称 HUD。
 *
 * <p>三条硬规则：
 * <ol>
 *   <li>准星 32 像素内不放任何东西 —— 这是第一人称唯一的硬约束。</li>
 *   <li>只显示能量与装填，不显示伤害、冷却秒数、等级。</li>
 *   <li>脱战后淡出，不常驻占视野。</li>
 * </ol>
 */
public final class HudRenderer {
	private static final int HOLD_MS = 3000;
	private static final int FADE_MS = 400;

	private static long lastActiveAt;
	private static float lastEnergy = -1.0F;

	private HudRenderer() {
	}

	/** 有动作发生就重置淡出计时。 */
	public static void pulse() {
		lastActiveAt = Util.getMillis();
	}

	public static void register() {
		HudRenderCallback.EVENT.register((graphics, delta) -> {
			render(graphics, delta);
			SkillWheel.render(graphics);
		});
	}

	public static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.options.hideGui || client.getDebugOverlay().showDebugScreen()) {
			return;
		}

		float energy = ClientProfile.energy();
		if (lastEnergy < 0.0F || Math.abs(energy - lastEnergy) >= 1.0F) {
			pulse();
			lastEnergy = energy;
		}

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		float scale = HudLayout.scale(screenHeight);
		float alpha = alpha();

		renderEnergy(graphics, screenWidth, screenHeight, scale, alpha);
		renderSlots(graphics, screenWidth, screenHeight, scale, alpha);
	}

	private static float alpha() {
		long since = Util.getMillis() - lastActiveAt;
		if (since <= HOLD_MS) {
			return 1.0F;
		}
		float fade = (since - HOLD_MS) / (float) FADE_MS;
		return 1.0F - Math.min(1.0F, fade) * 0.82F;
	}

	private static void renderEnergy(GuiGraphics graphics, int screenWidth, int screenHeight,
			float scale, float alpha) {
		HudLayout.Box box = HudLayout.bottomCenter(screenWidth, screenHeight, scale, 135.0F, 10.0F, -52.0F);
		int x = (int) box.x();
		int y = (int) box.y();
		int w = (int) box.width();
		int h = (int) Math.max(6, (int) box.height());

		// 外壳：1px 浅描边 + 两端装饰块，照铁魔法的条状件
		graphics.fill(x, y, x + w, y + h, withAlpha(0xE60A0A10, alpha));
		graphics.fill(x, y, x + w, y + 1, withAlpha(0x66F3EFE6, alpha));
		graphics.fill(x, y + h - 1, x + w, y + h, withAlpha(0x40F3EFE6, alpha));
		graphics.fill(x, y, x + 2, y + h, withAlpha(0x66F3EFE6, alpha));
		graphics.fill(x + w - 2, y, x + w, y + h, withAlpha(0x66F3EFE6, alpha));

		int filled = Math.round((w - 6) * ClientProfile.energyRatio());
		if (filled > 0) {
			int fx = x + 3;
			int fy = y + 2;
			int fh = h - 4;
			// 上亮下暗，做出一点斜面感 —— 不能真做渐变，两行就行
			graphics.fill(fx, fy, fx + filled, fy + fh / 2, withAlpha(0xFFFF3B54, alpha));
			graphics.fill(fx, fy + fh / 2, fx + filled, fy + fh, withAlpha(0xFFC0142A, alpha));
		}
		graphics.fill(x + 3, y + 2, x + 3 + 1, y + h - 2, withAlpha(0x33FFFFFF, alpha));
	}

	private static void renderSlots(GuiGraphics graphics, int screenWidth, int screenHeight,
			float scale, float alpha) {
		int active = ClientLoadout.active();
		float cell = 20.0F;
		float gap = 3.0F;
		float totalWidth = 6 * cell + 5 * gap;
		HudLayout.Box row = HudLayout.bottomCenter(screenWidth, screenHeight, scale, totalWidth, cell, -30.0F);

		for (int i = 0; i < 6; i++) {
			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean selected = i == active;
			float x = row.x() + i * (cell + gap) * scale;
			float y = row.y();
			int px = (int) x;
			int py = (int) y;
			int size = (int) (cell * scale);

			// 方框描边：空槽暗边，实槽骨白边，当前槽猩红边
			int border = selected ? Palette.BLOOD : (filled ? 0xB3F3EFE6 : 0x403F3F4A);
			graphics.fill(px, py, px + size, py + size, withAlpha(border, alpha));
			int inset = Math.max(1, (int) (2 * scale));
			graphics.fill(px + inset, py + inset, px + size - inset, py + size - inset,
					withAlpha(filled ? 0xFF15151C : 0xFF0C0C12, alpha));

			if (filled) {
				// 没有技能图标，用首字当占位 —— 比空白格子可读
				String name = ClientLoadout.name(id);
				String label = name.isEmpty() ? "?" : name.substring(0, 1);
				int textX = px + size / 2 - Txt.width(label) / 2;
				int textY = py + size / 2 - 4;
				graphics.drawString(Minecraft.getInstance().font, label, textX, textY,
						withAlpha(selected ? Palette.BLOOD : Palette.PAPER, alpha), false);
			}
		}
	}

	/** 准星中心再往外 32 像素的禁区，任何 HUD 都不该进来。 */
	public static boolean insideCrosshairSafeZone(int screenWidth, int screenHeight, int x, int y) {
		float dx = x - screenWidth / 2.0F;
		float dy = y - screenHeight / 2.0F;
		return dx * dx + dy * dy < 32 * 32;
	}

	private static int withAlpha(int argb, float alpha) {
		int a = (int) (((argb >>> 24) & 0xFF) * alpha);
		return (a << 24) | (argb & 0x00FFFFFF);
	}

	/** 供轮盘绘制时复用。 */
	public static int alpha(int color) {
		return withAlpha(color, alpha());
	}
}
