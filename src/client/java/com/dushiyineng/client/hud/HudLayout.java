package com.dushiyineng.client.hud;

import net.minecraft.util.Mth;

/**
 * HUD 的坐标系统。
 *
 * <p>和面板（480×270）不同，HUD 用 **360 参考高度** —— 它贴近像素，需要更细的分辨率。
 * 所有元素按参考坐标写，运行时整体缩放，GUI Scale 1–4 下比例一致。
 */
public final class HudLayout {
	public static final float REFERENCE_HEIGHT = 360.0F;
	public static final float MIN_SCALE = 0.5F;
	public static final float MAX_SCALE = 2.5F;

	/** 原版快捷栏高度。元素不能压在这上面。 */
	public static final float HOTBAR_HEIGHT = 22.0F;

	private HudLayout() {
	}

	public static float scale(int screenHeight) {
		return Mth.clamp(screenHeight / REFERENCE_HEIGHT, MIN_SCALE, MAX_SCALE);
	}

	public record Box(float x, float y, float width, float height) {
		public float right() {
			return x + width;
		}

		public float bottom() {
			return y + height;
		}
	}

	/**
	 * 左下角，向右留边距、向上叠。
	 *
	 * <p>左下方是原版 HUD 唯一不占的地方：快捷栏居中、经验条贴底、血量在中间偏左。
	 *
	 * @param offsetY 参考单位，负数向上
	 */
	public static Box bottomLeft(int screenWidth, int screenHeight, float scale,
			float width, float height, float offsetY, float marginX) {
		return new Box(marginX * scale,
				screenHeight + offsetY * scale - height * scale,
				width * scale, height * scale);
	}

	/**
	 * 底部居中，向上偏移。
	 *
	 * @param offsetY 参考单位，负数向上
	 */
	public static Box bottomCenter(int screenWidth, int screenHeight, float scale,
			float width, float height, float offsetY) {
		float cx = screenWidth / 2.0F;
		return new Box(cx - width * scale / 2.0F,
				screenHeight + offsetY * scale - height * scale,
				width * scale, height * scale);
	}

	/**
	 * 右下角，向左留边距、向上叠。
	 *
	 * <p>底部居中会压进原版血条/饱食度的横向区间；右下角避开左侧聊天、
	 * 也避开血条（左）和饱食度（中右），只和右下角空余区域重叠。
	 *
	 * @param offsetY 参考单位，负数向上
	 */
	public static Box bottomRight(int screenWidth, int screenHeight, float scale,
			float width, float height, float offsetY, float marginX) {
		return new Box(screenWidth - marginX * scale - width * scale,
				screenHeight + offsetY * scale - height * scale,
				width * scale, height * scale);
	}

	/**
	 * 右下角，但纵向偏移用**原版 GUI 像素**而不是参考单位。
	 *
	 * <p>血条/饱食度在 GUI 坐标里是固定的（距底约 39～48 像素）。
	 * HUD 要用同一把尺子，才能保证任何 GUI Scale 下都落在它们上方。
	 */
	public static Box bottomRightPixels(int screenWidth, int screenHeight, float scale,
			float width, float height, float bottomOffsetPx, float marginPx) {
		float w = width * scale;
		float h = height * scale;
		return new Box(screenWidth - marginPx - w, screenHeight - bottomOffsetPx - h, w, h);
	}

	/** 底部居中，但纵向偏移用原版 GUI 像素；用于避开第一人称右手。 */
	public static Box bottomCenterPixels(int screenWidth, int screenHeight, float scale,
			float width, float height, float bottomOffsetPx) {
		float w = width * scale;
		float h = height * scale;
		return new Box((screenWidth - w) / 2.0F, screenHeight - bottomOffsetPx - h, w, h);
	}
}
