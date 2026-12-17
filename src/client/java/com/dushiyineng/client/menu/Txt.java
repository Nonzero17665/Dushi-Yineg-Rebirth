package com.dushiyineng.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 文本绘制。
 *
 * <p>原版字体没有粗体，也没有描边。粗体靠四向偏移叠画，代价是四条绘制指令 ——
 * 只用在标题与关键数字上，正文不加粗。
 */
public final class Txt {
	private Txt() {
	}

	public static int width(String text) {
		return Minecraft.getInstance().font.width(text);
	}

	public static void draw(GuiGraphics graphics, String text, int x, int y, int color) {
		graphics.drawString(Minecraft.getInstance().font, text, x, y, color, false);
	}

	/**
	 * 标题用的轻量强调。以前用四向偏移叠画，中文笔画密，GUI 放大后会像两层文字；
	 * 改用原版阴影绘制，保留粗细感但不产生重影。
	 */
	public static void bold(GuiGraphics graphics, String text, int x, int y, int color) {
		Minecraft minecraft = Minecraft.getInstance();
		graphics.drawString(minecraft.font, text, x, y, color, true);
	}

	/** 按倍数放大绘制。位图字体放大后会变硬边，与像素风一致。 */
	public static void scaled(GuiGraphics graphics, String text, int x, int y, float scale, int color) {
		graphics.pose().pushPose();
		graphics.pose().translate(x, y, 0);
		graphics.pose().scale(scale, scale, 1.0f);
		draw(graphics, text, 0, 0, color);
		graphics.pose().popPose();
	}

	/** 在给定宽度内居中。 */
	public static void centered(GuiGraphics graphics, String text, int x, int width, int y, int color) {
		draw(graphics, text, x + (width - width(text)) / 2, y, color);
	}

	/** 右对齐：给定右边界，文字从右侧贴齐。 */
	public static void right(GuiGraphics graphics, String text, int rightX, int y, int color) {
		draw(graphics, text, rightX - width(text), y, color);
	}

	/** 带轻微字距的英文小标签（用插空格模拟 tracking）。 */
	public static String tracked(String text) {
		StringBuilder builder = new StringBuilder(text.length() * 2);
		for (int i = 0; i < text.length(); i++) {
			if (i > 0) {
				builder.append(' ');
			}
			builder.append(text.charAt(i));
		}
		return builder.toString();
	}

	/** 省略号截断，避免长文本溢出面板。 */
	public static String clip(String text, int maxWidth) {
		if (width(text) <= maxWidth) {
			return text;
		}
		StringBuilder builder = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (width(builder.toString() + c) > maxWidth - 6) {
				break;
			}
			builder.append(c);
		}
		return builder + "…";
	}
}
