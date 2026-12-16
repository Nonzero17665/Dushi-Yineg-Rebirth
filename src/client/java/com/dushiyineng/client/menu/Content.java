package com.dushiyineng.client.menu;

import com.dushiyineng.client.hud.SkillIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 页面里反复出现的几种小块。抽出来是为了让六个页面看起来是同一套界面，
 * 而不是六个人各画各的。
 */
public final class Content {
	private Content() {
	}

	/** 一行键值，下面带一条细线。 */
	public static int row(GuiGraphics graphics, int x, int y, int width, String key, String value, int valueColor) {
		Txt.draw(graphics, key, x, y, Palette.GRAY);
		Txt.draw(graphics, value, x + width - Txt.width(value), y, valueColor);
		Chrome.rule(graphics, x, y + 11, width, Palette.LINE);
		return y + 14;
	}

	/** 一行键值 + 进度条。 */
	public static int barRow(GuiGraphics graphics, int x, int y, int width, String key, String value,
			float ratio, int color) {
		Txt.draw(graphics, key, x, y, Palette.GRAY);
		Txt.draw(graphics, value, x + width - Txt.width(value), y, Palette.PAPER);
		Chrome.bar(graphics, x, y + 11, width, 4, ratio, color);
		return y + 19;
	}

	/**
	 * 中栏人像区。所有页面共用同一套构图，换页时中栏不会跳。
	 *
	 * @param watermark 背景大字，低透明度
	 */
	public static void portrait(GuiGraphics graphics, int x, int y, int width, int height,
			String tag, String name, String sub, String watermark) {
		// 红带只占右半，顶宽底窄
		Chrome.band(graphics, x, y, width, height, Palette.BLOOD);

		// 人形压在红带偏左的位置：一半落在红底上，一半落在黑底上
		Chrome.figure(graphics, x + (int) (width * 0.70F), y + 14,
				Math.min(height - 18, 176), Palette.INK);

		// 背景大字放在左下的暗部，不与人形抢位置
		Txt.scaled(graphics, watermark, x + 3, y + height - 62, 2.0F, 0x1AF3EFE6);

		int tagWidth = Txt.width(tag) + 8;
		Chrome.shape(graphics, x + 7, y + 7, tagWidth, 11, Palette.PAPER);
		Txt.draw(graphics, tag, x + 11, y + 8, Palette.INK);

		Txt.scaled(graphics, name, x + 7, y + 26, 2.0F, Palette.PAPER);
		Txt.draw(graphics, sub, x + 8, y + 50, Palette.GRAY);
	}

	/**
	 * 带真实玩家模型的中栏。模型用本地玩家实体渲染，鼠标移动会带动朝向；
	 * 只在本客户端画，不产生任何实体/网络同步。
	 */
	public static void playerPortrait(GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY, String tag, String name, String sub, String watermark) {
		Chrome.band(graphics, x, y, width, height, Palette.BLOOD);

		Player player = Minecraft.getInstance().player;
		if (player != null) {
			float centerX = x + width * 0.60F;
			float centerY = y + height * 0.58F;
			float angleX = (float) Math.atan((centerX - mouseX) / 40.0F);
			float angleY = (float) Math.atan((centerY - mouseY) / 40.0F);
			float scale = Math.max(24.0F, height * 0.30F);

			float oldBodyRot = player.yBodyRot;
			float oldYRot = player.getYRot();
			float oldXRot = player.getXRot();
			float oldHeadRot = player.yHeadRot;
			float oldHeadRotO = player.yHeadRotO;
			try {
				player.yBodyRot = 180.0F + angleX * 20.0F;
				player.setYRot(180.0F + angleX * 40.0F);
				player.setXRot(-angleY * 20.0F);
				player.yHeadRot = player.getYRot();
				player.yHeadRotO = player.yHeadRot;
				InventoryScreen.renderEntityInInventory(
						graphics, centerX, centerY, scale,
						new Vector3f(0.0F, player.getBbHeight() / 2.0F, 0.0F),
						new Quaternionf().rotateZ((float) Math.PI),
						new Quaternionf().rotateX(angleY * 20.0F * 0.017453292F),
						player);
			} finally {
				player.yBodyRot = oldBodyRot;
				player.setYRot(oldYRot);
				player.setXRot(oldXRot);
				player.yHeadRot = oldHeadRot;
				player.yHeadRotO = oldHeadRotO;
			}
		} else {
			Chrome.figure(graphics, x + (int) (width * 0.70F), y + 14,
					Math.min(height - 18, 176), Palette.INK);
		}

		Txt.scaled(graphics, watermark, x + 3, y + height - 62, 2.0F, 0x1AF3EFE6);

		int tagWidth = Txt.width(tag) + 8;
		Chrome.shape(graphics, x + 7, y + 7, tagWidth, 11, Palette.PAPER);
		Txt.draw(graphics, tag, x + 11, y + 8, Palette.INK);

		Txt.scaled(graphics, name, x + 7, y + 26, 2.0F, Palette.PAPER);
		Txt.draw(graphics, sub, x + 8, y + 50, Palette.GRAY);
	}

	/** 装填槽。空槽只画底；实槽反色并嵌技能图标。 */
	public static void slot(GuiGraphics graphics, int x, int y, int width, int height,
			int index, @Nullable ResourceLocation id, String name, String cost, boolean filled) {
		Chrome.shape(graphics, x, y, width, height, filled ? Palette.CYAN : Palette.LINE);
		Chrome.shape(graphics, x + 1, y + 1, width - 2, height - 2, filled ? 0xE00B2531 : 0xC8081725);
		Txt.draw(graphics, String.format("%02d", index + 1), x + 6, y + (height - 8) / 2,
				filled ? Palette.CYAN : Palette.DIM);
		if (filled && id != null) {
			// 图标底垫一块暗色，骨白图标才在反色槽里读得出来
			graphics.fill(x + 17, y + (height - 16) / 2, x + 33, y + (height + 16) / 2, 0xFF15151C);
			SkillIcons.draw(graphics, id, x + 18, y + (height - 14) / 2, 14, 1.0F);
		}
		Txt.draw(graphics, Txt.clip(name, width - 60), x + 38, y + (height - 8) / 2,
				filled ? Palette.PAPER : Palette.DIM);
		if (filled) {
			Txt.draw(graphics, cost, x + width - 24, y + (height - 8) / 2, Palette.CYAN);
		}
	}

	/** 开关。状态只画，不点击。 */
	public static void toggle(GuiGraphics graphics, int x, int y, int width, String label, boolean on) {
		Txt.draw(graphics, label, x, y, Palette.GRAY);
		int sw = 16;
		int sx = x + width - sw;
		graphics.fill(sx, y - 1, sx + sw, y + 7, on ? 0xFF2A1015 : 0xFF1C1C25);
		graphics.fill(sx, y - 1, sx + sw, y, on ? Palette.BLOOD : 0xFF2A2A35);
		graphics.fill(sx + (on ? 9 : 1), y, sx + (on ? 15 : 7), y + 6, on ? Palette.BLOOD : 0xFF5A5A66);
		Chrome.rule(graphics, x, y + 12, width, Palette.LINE);
	}
}
