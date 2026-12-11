package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Chrome;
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
		HudLayout.Box box = HudLayout.bottomCenter(screenWidth, screenHeight, scale, 120.0F, 4.0F, -54.0F);
		int track = withAlpha(0xFF111118, alpha);
		int fill = withAlpha(Palette.BLOOD, alpha);
		int edge = withAlpha(0xFF3A3A46, alpha);

		graphics.fill((int) box.x() - 1, (int) box.y() - 1, (int) box.right() + 1, (int) box.bottom() + 1, track);
		int filled = Math.round(box.width() * ClientProfile.energyRatio());
		if (filled > 0) {
			Chrome.shape(graphics, (int) box.x(), (int) box.y(), filled,
					(int) Math.max(2, box.height()), fill);
		}
		// 右端刻度：让"还剩多少"有参照，但不给数字
		graphics.fill((int) box.right() - 1, (int) box.y() - 2, (int) box.right(), (int) box.bottom() + 2, edge);
	}

	private static void renderSlots(GuiGraphics graphics, int screenWidth, int screenHeight,
			float scale, float alpha) {
		int active = ClientLoadout.active();
		float cell = 13.0F;
		float gap = 3.0F;
		float totalWidth = 6 * cell + 5 * gap;
		HudLayout.Box row = HudLayout.bottomCenter(screenWidth, screenHeight, scale, totalWidth, cell, -34.0F);

		for (int i = 0; i < 6; i++) {
			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			float x = row.x() + i * (cell + gap) * scale;
			float y = row.y();

			int back = filled ? 0xFF1C1C24 : 0xFF121218;
			graphics.fill((int) x, (int) y, (int) (x + cell * scale), (int) (y + cell * scale),
					withAlpha(back, alpha));
			if (i == active && filled) {
				graphics.fill((int) x, (int) (y - 2 * scale), (int) (x + cell * scale), (int) y,
						withAlpha(Palette.BLOOD, alpha));
			} else if (filled) {
				graphics.fill((int) x, (int) (y - 1 * scale), (int) (x + cell * scale), (int) y,
						withAlpha(0xFF3A3A46, alpha));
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
