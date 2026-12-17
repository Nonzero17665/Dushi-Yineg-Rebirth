package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientCooldowns;
import com.dushiyineng.client.state.ClientLoadout;
import com.dushiyineng.net.DshNetworking;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * 技能轮盘。
 *
 * <p>**是一个真正的 Screen，不是画在 HUD 上的一层。** 这一点决定了鼠标会不会被抓走 ——
 * 覆盖层再漂亮，只要没有 Screen，视角就会跟着鼠标转，轮盘等于没法选。
 *
 * <p>交互照铁魔法：按住开、移动鼠标选、松开按键确认，中心死区保持当前选择而不是取消，
 * 右键/Esc 才是不选。视觉也参照铁魔法：环形扇区底、选中扇区高亮、分隔线、
 * 图标沿环摆放，上方是当前技能的名称与数值。
 */
public class SkillWheelScreen extends Screen {
	private static final int COUNT = 6;
	/** 参考坐标（360 高）下的环：内半径 / 外半径 / 图标方框。 */
	private static final float RING_INNER = 40.0F;
	private static final float RING_OUTER = 102.0F;
	private static final float ICON_BOX = 26.0F;

	private final net.minecraft.client.KeyMapping wheelKey;
	/** 轻点 G 时按键已经松开，轮盘应保持打开等鼠标点击；按住 G 才走"松开确认"。 */
	private final boolean quickTap;
	private int hovered;

	public SkillWheelScreen(net.minecraft.client.KeyMapping wheelKey, boolean quickTap) {
		super(Component.literal("技能轮盘"));
		this.wheelKey = wheelKey;
		this.quickTap = quickTap;
		ResourceLocation activeId = ClientLoadout.slot(ClientLoadout.active());
		this.hovered = activeId == null ? -1 : ClientLoadout.active();
	}

	/** 战斗中开轮盘不能暂停世界。 */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** 打开时不显示原版的模糊背景，世界保持可见。 */
	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xB8050A12);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics, mouseX, mouseY, partialTick);
		float scale = HudLayout.scale(this.height);
		int centerX = this.width / 2;
		int centerY = this.height / 2;
		updateHover(mouseX, mouseY, scale);

		drawRing(graphics, centerX, centerY, scale);
		drawIcons(graphics, centerX, centerY, scale);
		drawDetails(graphics, centerX, centerY, scale);
	}

	private void drawRing(GuiGraphics graphics, int centerX, int centerY, float scale) {
		float inner = RING_INNER * scale;
		float outer = RING_OUTER * scale;
		// 内圆：把中央留出来放提示与当前技能
		drawSector(graphics, centerX, centerY, 0.01F, inner, 0.0F, (float) (Math.PI * 2.0D),
				0xD9081320);

		float full = 360.0F / COUNT;
		for (int i = 0; i < COUNT; i++) {
			@Nullable ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean active = i == ClientLoadout.active();
			int fill;
			if (i == this.hovered && filled) {
				fill = 0x7A2A8EAE;
			} else if (i == this.hovered) {
				fill = 0x33EAF8FF;
			} else if (active && filled) {
				fill = 0x4D2B7E9E;
			} else {
				fill = filled ? 0xB00B1B2A : 0x6608111C;
			}
			float center = (float) Math.toRadians(-90.0F + i * full);
			float half = (float) Math.toRadians(full * 0.5D);
			drawSector(graphics, centerX, centerY, inner, outer, center - half, center + half, fill);
		}

		// 外圈与内圈的细边
		float edge = Math.max(1.0F, 1.2F * scale);
		drawSector(graphics, centerX, centerY, outer - edge, outer, 0.0F,
				(float) (Math.PI * 2.0D), 0x9952E6FF);
		drawSector(graphics, centerX, centerY, inner, inner + edge, 0.0F,
				(float) (Math.PI * 2.0D), 0x5552E6FF);

		// 外圈刻度：每 15° 一针，90° 的定位针更长、用品红。
		for (int i = 0; i < 24; i++) {
			float angle = (float) Math.toRadians(-90.0F + i * 15.0F);
			float length = i % 6 == 0 ? 7.0F : 3.0F;
			drawRadialLine(graphics, centerX, centerY, outer + 2.0F * scale,
					outer + (2.0F + length) * scale, angle, Math.max(0.5F, 0.7F * scale),
					i % 6 == 0 ? 0xCCFF4D7A : 0x5552E6FF);
		}
		drawSector(graphics, centerX, centerY, inner - 3.0F * scale, inner - 1.5F * scale,
				0.0F, (float) (Math.PI * 2.0D), 0x3352E6FF);

		// 分隔线：放在每两个槽之间
		float lineWidth = Math.max(0.7F, 0.9F * scale) * 0.5F;
		for (int i = 0; i < COUNT; i++) {
			float boundary = (float) Math.toRadians(-90.0F + (i + 0.5F) * full);
			drawRadialLine(graphics, centerX, centerY, inner, outer, boundary, lineWidth, 0x3352E6FF);
		}
		// 手绘几何进了 buffer，先刷掉再让图标/文字按顺序叠上来
		graphics.flush();
	}

	private void drawIcons(GuiGraphics graphics, int centerX, int centerY, float scale) {
		for (int i = 0; i < COUNT; i++) {
			IconRect rect = iconRect(i, centerX, centerY, scale);
			int bx = rect.x;
			int by = rect.y;
			int boxSize = rect.size;
			int inset = rect.inset;

			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean selected = i == this.hovered && filled;
			boolean active = i == ClientLoadout.active();

			int border = selected ? Palette.PAPER
					: (active ? Palette.BLOOD : (filled ? Palette.alpha(Palette.CYAN, 0.65F) : Palette.BORDER));
			com.dushiyineng.client.menu.Chrome.rounded(graphics, bx, by + 2, boxSize, boxSize, 6, 0x45000000);
			com.dushiyineng.client.menu.Chrome.rounded(graphics, bx, by, boxSize, boxSize, 6, border);
			com.dushiyineng.client.menu.Chrome.rounded(graphics, bx + inset, by + inset,
					boxSize - inset * 2, boxSize - inset * 2, 4,
					selected ? 0xFF12283C : (filled ? 0xFF0B1A29 : 0xFF07121D));

			if (filled) {
				SkillIcons.draw(graphics, id, bx + inset, by + inset, boxSize - inset * 2, 1.0F);
				float cooldown = ClientCooldowns.ratio(id);
				if (cooldown > 0.0F) {
					int innerSize = boxSize - inset * 2;
					int covered = Math.max(1, (int) (innerSize * cooldown));
					graphics.fill(bx + inset, by + boxSize - inset - covered,
							bx + boxSize - inset, by + boxSize - inset, 0xB8000000);
				}
			} else {
				Txt.centered(graphics, "—", bx, boxSize, by + boxSize / 2 - 4, Palette.DIM);
			}
			// 槽位序号缩在左上角，不抢图标的位置
			Txt.draw(graphics, String.format("%02d", i + 1), bx + 2, by + 1,
					selected ? 0xCCFFFFFF : 0x66FFFFFF);
			if (active) {
				// 当前槽的角标：右上一个小圆点
				com.dushiyineng.client.menu.Chrome.dot(graphics, bx + boxSize - 7, by + 2, Palette.BLOOD);
			}
		}
	}

	private record IconRect(int x, int y, int size, int inset) {
	}

	/** 图标框的唯一几何来源：绘制与命中都用它，避免两套半径/缩放算错。 */
	private IconRect iconRect(int index, int centerX, int centerY, float scale) {
		float inner = RING_INNER * scale;
		float outer = RING_OUTER * scale;
		float radius = (inner + outer) * 0.5F;
		int boxSize = Math.max(14, Math.round(ICON_BOX * scale));
		int inset = Math.max(1, Math.round(2.0F * scale));
		double angle = Math.toRadians(-90.0D + index * (360.0D / COUNT));
		int bx = Math.round(centerX + (float) Math.cos(angle) * radius - boxSize / 2.0F);
		int by = Math.round(centerY + (float) Math.sin(angle) * radius - boxSize / 2.0F);
		return new IconRect(bx, by, boxSize, inset);
	}

	private void drawDetails(GuiGraphics graphics, int centerX, int centerY, float scale) {
		int innerRadius = Math.round(RING_INNER * scale);
		int outerRadius = Math.round(RING_OUTER * scale);
		@Nullable ResourceLocation id = this.hovered >= 0 ? ClientLoadout.slot(this.hovered) : null;

		String name;
		int nameColor;
		if (this.hovered < 0) {
			name = "未选择";
			nameColor = Palette.GRAY;
		} else if (id == null) {
			name = "空槽";
			nameColor = Palette.DIM;
		} else {
			name = Txt.clip(ClientLoadout.name(id), Math.max(120, this.width - 40));
			nameColor = Palette.PAPER;
		}

		// 标题放在环上方；低分辨率下夹到屏幕内，不与环重叠
		int titleY = Math.max(4, centerY - outerRadius - 52);
		Txt.bold(graphics, name, centerX - Txt.width(name) / 2, titleY, nameColor);

		String line2;
		String line3;
		int line3Color = Palette.GRAY;
		if (this.hovered < 0) {
			line2 = "移到外圈选择技能";
			line3 = "中心 · 保持当前";
		} else if (id == null) {
			line2 = String.format("第 %02d 槽 · 未装填", this.hovered + 1);
			line3 = "空槽 · 不可选";
			line3Color = Palette.DIM;
		} else {
			DshNetworking.SkillBrief brief = ClientLoadout.brief(id);
			boolean active = this.hovered == ClientLoadout.active();
			int remaining = ClientCooldowns.remainingTicks(id);
			if (brief == null) {
				line2 = String.format("第 %02d 槽", this.hovered + 1);
				line3 = active ? "当前生效" : "可切换";
			} else {
				line2 = String.format("消耗 %s · 射程 %s · 伤害 %s",
						trim(brief.cost()), trim(brief.range()), trim(brief.damage()));
				String status = remaining > 0
						? String.format(Locale.ROOT, "冷却中 %.1f 秒", remaining / 20.0D)
						: (active ? "当前生效" : "可切换");
				line3 = String.format(Locale.ROOT, "冷却 %s 秒 · %s",
						trim((brief.durationTicks() + brief.cooldownTicks()) / 20.0D), status);
			}
			if (remaining > 0) {
				line3Color = Palette.GOLD;
			} else {
				line3Color = Palette.CYAN;
			}
		}
		Txt.centered(graphics, line2, centerX - 160, 320, titleY + 13, Palette.GRAY);
		Txt.centered(graphics, line3, centerX - 160, 320, titleY + 24, line3Color);

		// 中央提示：操作方式放在内圆里
		Txt.centered(graphics, this.quickTap ? "点击选择" : "松开确认",
				centerX - 70, 140, centerY - 9, Palette.PAPER);
		if (innerRadius >= 28) {
			Txt.centered(graphics, "中心 · 保持当前", centerX - 70, 140, centerY + 5, Palette.DIM);
		}
	}

	private static String trim(double value) {
		if (Math.abs(value - Math.rint(value)) < 0.05D) {
			return String.format(Locale.ROOT, "%.0f", value);
		}
		return String.format(Locale.ROOT, "%.1f", value);
	}

	/** 画一个扇形环：从 inner 到 outer、从 a0 到 a1（弧度，屏幕坐标）。 */
	private static void drawSector(GuiGraphics graphics, float centerX, float centerY,
			float inner, float outer, float a0, float a1, int argb) {
		VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.gui());
		Matrix4f matrix = graphics.pose().last().pose();
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		int a = (argb >>> 24) & 0xFF;
		int steps = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / (Math.PI / 18.0D)));
		for (int i = 0; i < steps; i++) {
			float t0 = a0 + (a1 - a0) * i / steps;
			float t1 = a0 + (a1 - a0) * (i + 1) / steps;
			float cos0 = Mth.cos(t0);
			float sin0 = Mth.sin(t0);
			float cos1 = Mth.cos(t1);
			float sin1 = Mth.sin(t1);
			addVertex(consumer, matrix, centerX + cos0 * inner, centerY + sin0 * inner, r, g, b, a);
			addVertex(consumer, matrix, centerX + cos1 * inner, centerY + sin1 * inner, r, g, b, a);
			addVertex(consumer, matrix, centerX + cos1 * outer, centerY + sin1 * outer, r, g, b, a);
			addVertex(consumer, matrix, centerX + cos0 * outer, centerY + sin0 * outer, r, g, b, a);
		}
	}

	/** 从 inner 到 outer 的一条细径向线。 */
	private static void drawRadialLine(GuiGraphics graphics, float centerX, float centerY,
			float inner, float outer, float angle, float halfWidth, int argb) {
		VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.gui());
		Matrix4f matrix = graphics.pose().last().pose();
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		int a = (argb >>> 24) & 0xFF;
		// 内圈与外圈各算一次角宽，保证线在整条半径上看起来一样细
		float innerHalf = halfWidth / Math.max(0.01F, inner);
		float outerHalf = halfWidth / Math.max(0.01F, outer);
		addVertex(consumer, matrix, centerX + Mth.cos(angle - innerHalf) * inner,
				centerY + Mth.sin(angle - innerHalf) * inner, r, g, b, a);
		addVertex(consumer, matrix, centerX + Mth.cos(angle + innerHalf) * inner,
				centerY + Mth.sin(angle + innerHalf) * inner, r, g, b, a);
		addVertex(consumer, matrix, centerX + Mth.cos(angle + outerHalf) * outer,
				centerY + Mth.sin(angle + outerHalf) * outer, r, g, b, a);
		addVertex(consumer, matrix, centerX + Mth.cos(angle - outerHalf) * outer,
				centerY + Mth.sin(angle - outerHalf) * outer, r, g, b, a);
	}

	private static void addVertex(VertexConsumer consumer, Matrix4f matrix,
			float x, float y, int r, int g, int b, int a) {
		consumer.addVertex(matrix, x, y, 0.0F).setColor(r, g, b, a);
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

	/** 左键确认，右键取消（不切换）。 */
	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			updateHover(mouseX, mouseY, HudLayout.scale(this.height));
			confirm();
			return true;
		}
		if (button == 1) {
			onClose();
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

	private void updateHover(double mouseX, double mouseY, float scale) {
		// 先按真实图标框命中；鼠标落在图标上时必须选中它，
		// 不能只靠中心角度扇区反推，否则图标边缘会有一圈“点不中”的偏差。
		for (int i = 0; i < COUNT; i++) {
			IconRect rect = iconRect(i, this.width / 2, this.height / 2, scale);
			if (mouseX >= rect.x && mouseX < rect.x + rect.size
					&& mouseY >= rect.y && mouseY < rect.y + rect.size) {
				this.hovered = i;
				return;
			}
		}
		double dx = mouseX - this.width / 2.0D;
		double dy = mouseY - this.height / 2.0D;
		double inner = RING_INNER * scale;
		if (dx * dx + dy * dy < inner * inner) {
			// 中心死区：保持当前槽（铁魔法做法），不取消 —— 避免手抖滑回中心就白开
			ResourceLocation activeId = ClientLoadout.slot(ClientLoadout.active());
			this.hovered = activeId != null ? ClientLoadout.active() : -1;
			return;
		}
		double degrees = Math.toDegrees(Math.atan2(dy, dx)) + 90.0D;
		if (degrees < 0.0D) {
			degrees += 360.0D;
		}
		this.hovered = Mth.clamp((int) (degrees / (360.0D / COUNT)), 0, COUNT - 1);
	}
}
