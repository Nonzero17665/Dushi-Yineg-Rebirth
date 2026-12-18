package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientCastState;
import com.dushiyineng.client.state.ClientChargeState;
import com.dushiyineng.client.state.ClientCooldowns;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.client.state.ClientProfile;
import com.dushiyineng.client.state.ClientTimeState;
import com.dushiyineng.client.state.ClientVectorFieldState;
import com.dushiyineng.client.vfx.ScreenFlash;
import java.util.Locale;
import java.util.Objects;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 第一人称 HUD —— 左上角只显示「当前选中的技能」（HUD v2.2）。
 *
 * <p>按用户验收意见连续收敛：中下方六格技能栏、选中的底部技能卡、右上角地点 / 状态芯片、
 * 屏幕四角刻度与自绘准星全部移除；HUD 仅保留左上角这一块，框内只显示当前选中的技能：
 * 图标、名称、槽位 / 施放键提示，以及轻量的 READY / CHARGE / GUARD / CAST / TEMPORAL 状态标签。
 * 面板底部另有能量条（v4.3）：实时显示当前能量 / 上限与填充比例，施法掉能时唤醒面板。
 * 个人评定等其它信息仍留给档案面板。
 *
 * <p>视觉参考 AcademyCraft-Reborn：深色半透明平面 + 细白线做结构，青色只表示在线 /
 * 就绪，琥珀只表示蓄力，品红只表示告急，紫色只表示时缓 / 加速；方形 + 1px 切角，
 * 不使用圆角卡片与大块发光。技能名称与图标走客户端已有数据（{@link ClientLoadout}），
 * 不改动任何服务端协议。
 */
public final class HudRenderer {
	private static final int HOLD_MS = 3200;
	private static final int FADE_MS = 480;
	private static final float IDLE_ALPHA = 0.72F;

	private static final int TEXT = 0xFFF2FAFF;
	private static final int TEXT_DIM = 0xB8FFFFFF;
	private static final int CYAN = 0xFF52E6FF;
	private static final int AMBER = 0xFFFFB454;
	private static final int GOLD = 0xFFFFD37A;
	private static final int ROSE = 0xFFFF6C8A;
	private static final int VIOLET = 0xFFB7A4FF;
	private static final int COOLDOWN = 0xFFC9D6E2;
	/** 能量条填充色（青绿）；告急时换成琥珀 / 玫红。 */
	private static final int ENERGY = 0xFF7DF7E4;

	private static long lastActiveAt;
	private static int lastActiveSlot = -1;
	private static ResourceLocation lastSkill;
	private static boolean lastCharging;
	private static boolean lastGuarding;
	private static boolean lastCasting;
	private static boolean lastTemporal;
	private static boolean lastHaste;
	private static boolean lastField;
	private static float lastEnergy;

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

		// ---- 状态边沿：换槽 / 蓄力 / 防御 / 施法 / 时缓 任一变化都把面板唤醒 ----
		int active = ClientLoadout.active();
		ResourceLocation skill = ClientLoadout.slot(active);
		boolean charging = ClientChargeState.charging();
		boolean guarding = ClientProfile.guarding();
		boolean casting = ClientCastState.isCasting();
		boolean temporal = ClientTimeState.active();
		boolean haste = ClientTimeState.hasting();
		boolean field = ClientVectorFieldState.active(skill);
		if (active != lastActiveSlot || !Objects.equals(skill, lastSkill) || charging != lastCharging
				|| guarding != lastGuarding || casting != lastCasting || temporal != lastTemporal
				|| haste != lastHaste || field != lastField) {
			pulse();
			lastActiveSlot = active;
			lastSkill = skill;
			lastCharging = charging;
			lastGuarding = guarding;
			lastCasting = casting;
			lastTemporal = temporal;
			lastHaste = haste;
			lastField = field;
		}
		if (charging || guarding || casting || temporal || haste || field) {
			pulse();
		}
		// 能量条：服务端每 5 tick 同步一次 ClientProfile；掉能（施法 / 蓄力 / 开关场抽能）时唤醒面板。
		float energyNow = ClientProfile.energy();
		if (energyNow < lastEnergy - 0.5F) {
			pulse();
		}
		lastEnergy = energyNow;

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		float scale = HudLayout.scale(screenHeight);
		float alpha = currentAlpha();

		// 重击的屏幕闪光铺在最底下：它是身体感受，不是信息，不参与 HUD 的淡出。
		int flash = ScreenFlash.color(delta.getGameTimeDeltaPartialTick(true));
		if (flash != 0) {
			graphics.fill(0, 0, screenWidth, screenHeight, flash);
		}

		// 唯一的常驻 HUD：左上角「当前选中技能」面板。
		drawSkillPanel(graphics, scale, alpha, active, skill, charging, guarding, casting, temporal, haste,
				field);
	}

	// ------------------------------------------------------------------
	// 左上角：当前选中的技能
	// ------------------------------------------------------------------

	private static void drawSkillPanel(GuiGraphics g, float s, float alpha, int active, @Nullable ResourceLocation skill,
			boolean charging, boolean guarding, boolean casting, boolean temporal, boolean haste,
			boolean field) {
		int x = Math.round(18.0F * s);
		int y = Math.round(16.0F * s);
		int w = Math.round(208.0F * s);
		// 62 → 87：底部多出 ~25 格给能量条（标签 / 数值 / 条）
		int h = Math.round(87.0F * s);
		int cut = Math.max(2, Math.round(5.0F * s));
		float micro = Math.max(0.55F, Math.min(0.86F, s * 0.78F));
		float title = Math.max(0.84F, Math.min(1.24F, s * 1.06F));

		boolean filled = skill != null;
		float chargeRatio = ClientChargeState.ratio();
		int stateColor = charging ? (chargeRatio >= 1.0F ? CYAN : AMBER)
				: guarding ? CYAN : (temporal || haste) ? VIOLET : casting ? TEXT : CYAN;
		float statePulse = charging ? 0.82F + 0.18F * (float) Math.sin(Util.getMillis() / 120.0)
				: field ? 0.86F + 0.14F * (float) Math.sin(Util.getMillis() / 160.0) : 1.0F;

		// 柔光 + 主体玻璃板（方形小切角，AcademyCraft 式结构层）
		HoloUi.chamfer(g, x - 1, y - 1, w + 2, h + 2, cut + 1,
				HoloUi.mul(Palette.alpha(stateColor, 0.18F * statePulse), alpha));
		HoloUi.plate(g, x, y, w, h, cut, HoloUi.mul(0x66FFFFFF, alpha), HoloUi.mul(0xD208121B, alpha));
		HoloUi.corner(g, x + 1, y + 1, Math.max(5, Math.round(8.0F * s)), 1,
				HoloUi.mul(stateColor, alpha * 0.9F), 0);
		HoloUi.corner(g, x + w - 2, y + h - 2, Math.max(5, Math.round(8.0F * s)), 1,
				HoloUi.mul(TEXT_DIM, alpha * 0.55F), 3);

		int pad = Math.round(10.0F * s);
		int topY = y + Math.round(5.0F * s);
		HoloUi.text(g, Txt.tracked("ACTIVE SKILL"), x + pad, topY, micro, HoloUi.mul(TEXT_DIM, alpha));

		// 右上角状态：READY / CHARGE LV.X / GUARD / CAST / TEMPORAL / HASTE
		String tag;
		if (charging) {
			float major = ClientChargeState.majorRatio();
			float minor = ClientChargeState.minorRatio();
			String tier = chargeRatio >= 1.0F ? "MAX" : chargeRatio >= major ? "II" : chargeRatio >= minor ? "I" : "0";
			tag = "CHARGE LV." + tier;
		} else if (guarding) {
			tag = "GUARD";
		} else if (temporal) {
			tag = "TEMPORAL";
		} else if (haste) {
			tag = "HASTE";
		} else if (casting) {
			tag = "CAST";
		} else if (field) {
			tag = "FIELD ON";
		} else {
			tag = filled ? "READY" : "IDLE";
		}
		int tagColor = charging || guarding || casting || temporal || haste || field ? stateColor
				: filled ? CYAN : 0x99FFFFFF;
		int tagW = HoloUi.width(tag, micro);
		int tagX = x + w - pad - tagW;
		HoloUi.text(g, tag, tagX, topY, micro, HoloUi.mul(tagColor, alpha * statePulse));
		HoloUi.diamond(g, tagX - Math.round(6.0F * s), topY + Math.round(4.0F * s),
				Math.max(1, Math.round(2.0F * s)), HoloUi.mul(tagColor, alpha * statePulse));

		int lineY = y + Math.round(17.0F * s);
		g.fill(x + pad, lineY, x + w - pad, lineY + 1, HoloUi.mul(0x40FFFFFF, alpha));

		// 图标 + 名称 + 槽位 / 按键提示
		int iconSize = Math.round(26.0F * s);
		int iconX = x + pad;
		int iconY = y + Math.round(22.0F * s);
		int accent = filled ? stateColor : 0x66FFFFFF;
		drawSkillIcon(g, skill, iconX, iconY, iconSize, alpha, accent);

		int tx = iconX + iconSize + Math.round(9.0F * s);
		int maxTextW = x + w - pad - tx;
		String name = filled ? ClientLoadout.name(skill) : "NO SKILL";
		HoloUi.text(g, HoloUi.clip(name, maxTextW, title), tx, iconY + Math.round(1.0F * s), title,
				HoloUi.mul(filled ? TEXT : TEXT_DIM, alpha));
		String sub;
		if (!filled) {
			sub = "EMPTY SLOT  ·  G WHEEL";
		} else if (charging) {
			sub = String.format(Locale.ROOT, "SLOT %02d / 06  ·  RELEASE R", active + 1);
		} else {
			sub = String.format(Locale.ROOT, "SLOT %02d / 06  ·  R CAST  ·  G WHEEL", active + 1);
		}
		HoloUi.text(g, HoloUi.clip(sub, maxTextW, micro), tx, iconY + Math.round(15.0F * s), micro,
				HoloUi.mul(TEXT_DIM, alpha));

		// 底部细轨：蓄力时是琥珀→金→青的三档条；冷却时是恢复进度；平时只是一根发丝线。
		int bx = iconX;
		int bw = w - pad * 2;
		int bh = Math.max(2, Math.round(4.0F * s));
		int by = y + Math.round(54.0F * s);
		float cooldown = filled ? ClientCooldowns.ratio(skill) : 0.0F;
		if (charging) {
			drawSegmentedBar(g, bx, by, bw, bh, chargeRatio, stateColor, alpha * statePulse, 0.78F);
		} else if (cooldown > 0.0F) {
			drawSegmentedBar(g, bx, by, bw, bh, 1.0F - cooldown, COOLDOWN, alpha, 0.45F);
		} else {
			g.fill(bx, by + bh / 2, bx + bw, by + bh / 2 + 1, HoloUi.mul(0x2EFFFFFF, alpha));
			HoloUi.vTick(g, bx, by, by + bh, 1, HoloUi.mul(accent, alpha * 0.7F));
			HoloUi.vTick(g, bx + bw - 1, by, by + bh, 1, HoloUi.mul(accent, alpha * 0.7F));
			HoloUi.diamond(g, bx + bw / 2, by + bh / 2, Math.max(1, Math.round(1.4F * s)),
					HoloUi.mul(accent, alpha * 0.6F));
		}
		drawEnergySection(g, s, alpha, x, y, w, pad, micro);
	}

	/**
	 * 面板底部的能量条（v4.3）：`ENERGY` 小标 + 右侧「当前 / 上限」数值 + 一条连续填充条。
	 *
	 * <p>数据来自 {@link ClientProfile#energy()} / {@link ClientProfile#max()} —— 服务端每 5 tick
	 * （4 Hz）同步一次，施法扣能 / 回能都能看到变化。填充色：正常青绿，≤30% 琥珀，≤12% 玫红
	 * 并做呼吸提示（沿用 HUD v2 的语义色：玫红只留给「能量告急」）。
	 */
	private static void drawEnergySection(GuiGraphics g, float s, float alpha, int x, int y, int w, int pad,
			float micro) {
		float max = Math.max(1.0F, ClientProfile.max());
		float energy = Math.max(0.0F, Math.min(max, ClientProfile.energy()));
		float ratio = energy / max;
		int color = ratio <= 0.12F ? ROSE : ratio <= 0.30F ? AMBER : ENERGY;
		float pulse = ratio <= 0.12F ? 0.70F + 0.30F * (float) Math.sin(Util.getMillis() / 150.0) : 1.0F;
		int labelY = y + Math.round(62.0F * s);
		HoloUi.text(g, Txt.tracked("ENERGY"), x + pad, labelY, micro, HoloUi.mul(TEXT_DIM, alpha));
		String value = String.format(Locale.ROOT, "%.0f / %.0f", energy, max);
		HoloUi.textRight(g, value, x + w - pad, labelY, micro, HoloUi.mul(color, alpha * pulse), false);
		// 轨道（与底部细轨同一套 1px 描边 + 深色底）
		int barX = x + pad;
		int barW = w - pad * 2;
		int barH = Math.max(3, Math.round(6.0F * s));
		int barY = y + Math.round(73.0F * s);
		g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, HoloUi.mul(0x40FFFFFF, alpha));
		g.fill(barX, barY, barX + barW, barY + barH, HoloUi.mul(0xB008111A, alpha));
		int fillW = Math.round(barW * ratio);
		if (fillW > 0) {
			g.fill(barX, barY, barX + fillW, barY + barH, HoloUi.mul(color, alpha * pulse));
			g.fill(barX, barY, barX + fillW, barY + Math.max(1, barH / 3),
					HoloUi.mul(0x55FFFFFF, alpha * pulse));
			if (ratio < 1.0F) {
				HoloUi.vTick(g, Math.max(barX, barX + fillW - 1), barY - 1, barY + barH + 1, 1,
						HoloUi.mul(0xD8FFFFFF, alpha));
			}
		}
		// 25 / 50 / 75% 刻度（压暗细线，不抢填充）
		for (int i = 1; i <= 3; i++) {
			int tx = barX + barW * i / 4;
			g.fill(tx, barY, tx + 1, barY + barH, HoloUi.mul(0x3A000000, alpha));
		}
	}

	private static void drawSkillIcon(GuiGraphics g, @Nullable ResourceLocation id, int x, int y, int size,
			float alpha, int accent) {
		int cut = Math.max(2, Math.round(4.0F * size / 26.0F));
		HoloUi.plate(g, x, y, size, size, cut, HoloUi.mul(Palette.alpha(accent, 0.72F), alpha),
				HoloUi.mul(0xF00A141E, alpha));
		if (id != null) {
			int pad = Math.max(2, Math.round(size * 0.12F));
			SkillIcons.draw(g, id, x + pad, y + pad, size - pad * 2, alpha);
		} else {
			HoloUi.diamond(g, x + size / 2, y + size / 2, Math.max(2, size / 5),
					HoloUi.mul(0x66FFFFFF, alpha));
		}
	}

	/**
	 * 分段全息条。{@code filledFraction} 取 0..1；{@code minSegmentPx} 是每段最小可读宽度。
	 * 用于左上技能卡的蓄力 / 冷却细轨，不再显示任何数值。
	 */
	private static void drawSegmentedBar(GuiGraphics g, int x, int y, int w, int h, float ratio, int color,
			float alpha, float segmentRatio) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, HoloUi.mul(0x40FFFFFF, alpha));
		g.fill(x, y, x + w, y + h, HoloUi.mul(0xB008111A, alpha));
		int n = Math.max(8, Math.min(28, Math.round(w / Math.max(3.0F, 6.0F * segmentRatio))));
		int gapPx = 1;
		int segW = Math.max(2, (w - gapPx * (n - 1)) / n);
		int used = n * segW + (n - 1) * gapPx;
		int start = x + (w - used) / 2;
		float filled = Math.max(0.0F, Math.min(1.0F, ratio)) * n;
		for (int i = 0; i < n; i++) {
			int sx = start + i * (segW + gapPx);
			g.fill(sx, y + 1, sx + segW, y + h - 1, HoloUi.mul(0x38FFFFFF, alpha));
			if (filled > i) {
				float f = Math.min(1.0F, filled - i);
				int fw = Math.max(1, Math.round(segW * f));
				g.fill(sx, y + 1, sx + fw, y + h - 1, HoloUi.mul(color, alpha));
				g.fill(sx, y + 1, sx + fw, y + 1 + Math.max(1, (h - 2) / 3), HoloUi.mul(0x55FFFFFF, alpha));
			}
		}
		if (ratio > 0.0F && ratio < 1.0F) {
			int head = x + Math.round(w * ratio);
			HoloUi.vTick(g, Math.max(x, head - 1), y - 1, y + h + 1, 1, HoloUi.mul(0xD8FFFFFF, alpha));
		}
	}

	// ------------------------------------------------------------------
	// 工具
	// ------------------------------------------------------------------

	/** 待机时降到 72% 亮度；任何技能动作期间保持全亮；结束后 480ms 平滑回落。 */
	private static float currentAlpha() {
		if (ClientChargeState.charging() || ClientProfile.guarding() || ClientCastState.isCasting()
				|| ClientTimeState.active() || ClientTimeState.hasting()) {
			return 1.0F;
		}
		long since = Util.getMillis() - lastActiveAt;
		if (since <= HOLD_MS) {
			return 1.0F;
		}
		float fade = Math.min(1.0F, (since - HOLD_MS) / (float) FADE_MS);
		return 1.0F - fade * (1.0F - IDLE_ALPHA);
	}

	/** 兼容旧调用方（技能轮盘 / 面板过渡）。 */
	public static int alpha(int color) {
		return HoloUi.mul(color, currentAlpha());
	}

	/** 准星中心再往外 32 像素的禁区，任何信息型 HUD 都不该进来。 */
	public static boolean insideCrosshairSafeZone(int screenWidth, int screenHeight, int x, int y) {
		float dx = x - screenWidth / 2.0F;
		float dy = y - screenHeight / 2.0F;
		return dx * dx + dy * dy < 32 * 32;
	}
}
