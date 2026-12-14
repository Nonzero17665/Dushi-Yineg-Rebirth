package com.dushiyineng.client.menu;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 一个页面。三栏由 {@link DshScreen} 统一排版，页面只负责在自己的那一格里画东西。
 *
 * <p>页面拿不到屏幕尺寸，也拿不到缩放倍数 —— 所有坐标都是 480×270 逻辑坐标，
 * 由外层统一缩放。这条约束保证换分辨率不会让版式走样。
 */
public interface Page {
	/** 页签上的两个字。 */
	String tabLabel();

	/** 底栏提示。 */
	String hint();

	/** 该栏的标题。 */
	String columnTitle(int column);

	/**
	 * 在给定矩形内绘制内容。
	 *
	 * @param column 0 左 / 1 中 / 2 右
	 */
	void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY);

	/** 三栏之外的点击（坐标已换算到逻辑空间）。{@code button} 0 左键 / 1 右键。 */
	default boolean clicked(double mouseX, double mouseY, int button) {
		return false;
	}
}
