package com.dushiyineng.client.hud;

import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientCooldowns;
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
	/** 铁魔法式方形格位：26×26 外框，内嵌 18×18 图标。 */
	private static final float BOX = 26.0F;

	private final net.minecraft.client.KeyMapping wheelKey;
	/** 轻点 G 时按键已经松开，轮盘应保持打开等鼠标点击；按住 G 才走“松开确认”。 */
	private final boolean quickTap;
	private int hovered;

	public SkillWheelScreen(net.minecraft.client.KeyMapping wheelKey, boolean quickTap) {
		super(Component.literal("技能轮盘"));
		this.wheelKey = wheelKey;
		this.quickTap = quickTap;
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

		Txt.centered(graphics, quickTap ? "点击选择" : "松开确认", centerX - 70, 140, centerY - 18, 0xFF8C9099);
		ResourceLocation focusId = hovered >= 0 ? ClientLoadout.slot(hovered) : null;
		String focus;
		if (hovered < 0) {
			focus = "移到中心取消";
		} else if (focusId == null) {
			focus = "空槽 · 不可选";
		} else {
			focus = Txt.clip(ClientLoadout.name(focusId), 180);
		}
		Txt.centered(graphics, focus, centerX - 90, 180, centerY - 6, Palette.PAPER);

		int boxSize = (int) (BOX * scale);
		int inset = Math.max(1, (int) (2 * scale));
		for (int i = 0; i < COUNT; i++) {
			double angle = Math.toRadians(-90 + i * 60);
			int bx = (int) (centerX + Math.cos(angle) * RADIUS * scale - boxSize / 2.0F);
			int by = (int) (centerY + Math.sin(angle) * RADIUS * scale - boxSize / 2.0F);

			ResourceLocation id = ClientLoadout.slot(i);
			boolean filled = id != null;
			boolean selected = i == hovered && filled;
			boolean active = i == ClientLoadout.active();

			int border = selected ? Palette.PAPER : (active ? Palette.BLOOD : (filled ? 0xB3F3EFE6 : 0x403F3F4A));
			graphics.fill(bx, by, bx + boxSize, by + boxSize, border);
			graphics.fill(bx + inset, by + inset, bx + boxSize - inset, by + boxSize - inset,
					filled ? 0xFF15151C : 0xFF0C0C12);

			if (filled) {
				SkillIcons.draw(graphics, id, bx + inset, by + inset, boxSize - inset * 2, 1.0F);
				float cooldown = ClientCooldowns.ratio(id);
				if (cooldown > 0.0F) {
					int inner = boxSize - inset * 2;
					int covered = Math.max(1, (int) (inner * cooldown));
					graphics.fill(bx + inset, by + inset + inner - covered,
							bx + boxSize - inset, by + boxSize - inset, 0xB8000000);
				}
			} else {
				Txt.centered(graphics, "—", bx, boxSize, by + boxSize / 2 - 4, Palette.DIM);
			}
			// 槽位序号缩在左上角，不抢图标的位置
			Txt.draw(graphics, String.format("%02d", i + 1), bx + 2, by + 1,
					selected ? 0xCCFFFFFF : 0x66FFFFFF);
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
