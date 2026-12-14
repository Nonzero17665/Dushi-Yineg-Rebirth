package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientChargeState;
import com.dushiyineng.client.state.ClientCooldowns;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.client.vfx.ScreenFlash;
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
		HudRenderCallback.EVENT.register(HudRenderer::render);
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

		// 重击的屏幕闪光铺在最底下：它是身体感受，不是信息，不参与 HUD 的淡出
		int flash = ScreenFlash.color(delta.getGameTimeDeltaPartialTick(true));
		if (flash != 0) {
			graphics.fill(0, 0, screenWidth, screenHeight, flash);
		}

		renderCharge(graphics, screenWidth, screenHeight, scale);
		renderEnergy(graphics, screenWidth, screenHeight, scale, alpha);
		renderSlots(graphics, screenWidth, screenHeight, scale, alpha);
	}

	/** 蓄力条：在能量条上方，只在按住施法键时出现。 */
	private static void renderCharge(GuiGraphics graphics, int screenWidth, int screenHeight, float scale) {
		if (!ClientChargeState.charging()) {
			return;
		}
		float ratio = ClientChargeState.ratio();
		HudLayout.Box box = HudLayout.bottomRightPixels(screenWidth, screenHeight, scale,
				100.0F, 4.0F, 60.0F + 30.0F * scale, 8.0F * scale);
		int x = (int) box.x();
		int y = (int) box.y();
		int w = (int) box.width();
		int h = Math.max(3, (int) box.height());

		graphics.fill(x, y, x + w, y + h, 0xE60A0A10);
		graphics.fill(x, y, x + w, y + 1, 0x66F3EFE6);
		int filled = Math.round((w - 4) * ratio);
		if (filled > 0) {
			int color = ratio >= 1.0F ? 0xFFFF7A3D : 0xFFD08A4A;
			graphics.fill(x + 2, y + 2, x + 2 + filled, y + h - 1, color);
		}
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
		// 右下角，纵向用 GUI 像素：垫在技能栏上方、血条/饱食度之上。
		HudLayout.Box box = HudLayout.bottomRightPixels(screenWidth, screenHeight, scale,
				135.0F, 10.0F, 52.0F + 20.0F * scale + 4.0F, 8.0F * scale);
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

		// 参考模组的 HUD 直接给数值。画在条内右侧，不再另开一行。
		String value = String.format("%d / %d",
				(int) Math.round(ClientProfile.energy()),
				(int) Math.round(ClientProfile.max()));
		float textScale = scale;
		int textW = (int) Math.ceil(Txt.width(value) * textScale);
		int textH = (int) Math.ceil(9 * textScale);
		int textX = x + w - textW - (int) (3 * scale);
		int textY = y + (h - textH) / 2;
		int textColor = ClientProfile.energyRatio() < 0.3F ? 0xFFFFC2CC : 0xFFF3EFE6;
		int shadow = Math.max(1, (int) scale);
		Txt.scaled(graphics, value, textX + shadow, textY + shadow, textScale, withAlpha(0xD9000000, alpha));
		Txt.scaled(graphics, value, textX, textY, textScale, withAlpha(textColor, alpha));
	}

	private static void renderSlots(GuiGraphics graphics, int screenWidth, int screenHeight,
			float scale, float alpha) {
		int active = ClientLoadout.active();
		float cell = 20.0F;
		float gap = 3.0F;
		float totalWidth = 6 * cell + 5 * gap;
		// 底边固定在 52 GUI 像素：血条顶部约 48，留 4 像素间距。
		HudLayout.Box row = HudLayout.bottomRightPixels(screenWidth, screenHeight, scale,
				totalWidth, cell, 52.0F, 8.0F * scale);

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

			int inner = size - inset * 2;
			if (filled) {
				// 铁魔法式：方框里放 16×16 技能图标，不再是文字首字
				SkillIcons.draw(graphics, id, px + inset, py + inset, inner, alpha);

				// 冷却从下往上退：只表现节奏，不显示秒数
				float cooldown = ClientCooldowns.ratio(id);
				if (cooldown > 0.0F) {
					int covered = Math.max(1, (int) (inner * cooldown));
					graphics.fill(px + inset, py + size - inset - covered,
							px + size - inset, py + size - inset,
							withAlpha(0xB8000000, alpha));
				}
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
