package com.dushiyineng.client.menu;

/**
 * 全系 UI 配色：学园都市全息终端风格。
 *
 * <p>底色是近乎黑的深海军蓝；面板与卡片用两级蓝灰面区分层次；青色承担主信息，
 * 品红只作警示/强调，金色用于通用素养与稀有度，绿色用于成功/在线。
 * 颜色只从这一处取，避免各页硬编码色值导致风格漂移。
 */
public final class Palette {
	/** 最深底色：全屏 backdrop。 */
	public static final int INK = 0xFF050A12;
	/** 主文字：标题与关键数值。 */
	public static final int PAPER = 0xFFF2FAFF;
	/** 强调/警示。 */
	public static final int BLOOD = 0xFFFF4D7A;
	/** 主信息色：交互、可学、在线。 */
	public static final int CYAN = 0xFF52E6FF;
	/** 次要正文。 */
	public static final int GRAY = 0xFF9AB0C4;
	/** 弱化说明。 */
	public static final int DIM = 0xFF5F7B94;
	/** 细分隔线。 */
	public static final int LINE = 0xFF183247;
	/** 一级面板底色。 */
	public static final int PANEL = 0xFF0A1624;
	/** 卡片/输入槽底色。 */
	public static final int SURFACE = 0xFF0D1B2B;
	/** 悬浮/选中底色。 */
	public static final int SURFACE_HI = 0xFF14283C;
	/** 面板描边。 */
	public static final int BORDER = 0xFF1B3A52;
	/** 高亮描边。 */
	public static final int BORDER_HI = 0xFF2E6A8A;
	/** 半透明玻璃面板。 */
	public static final int GLASS = 0xE60A1828;
	/** 通用素养/金色强调。 */
	public static final int GOLD = 0xFFFFC857;
	/** 成功/在线。 */
	public static final int GREEN = 0xFF58F0B0;
	/** 稀有/终极。 */
	public static final int VIOLET = 0xFFA98BFF;

	private Palette() {
	}

	/** 给任意 ARGB 颜色换一个 alpha（0～1）。 */
	public static int alpha(int color, float alpha) {
		int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, alpha)));
		return (a << 24) | (color & 0xFFFFFF);
	}

	/** 两个 RGB 颜色线性混合，返回不透明色；alpha 取自 from。 */
	public static int mix(int from, int to, float t) {
		t = Math.max(0.0F, Math.min(1.0F, t));
		int r = Math.round(((from >> 16) & 0xFF) * (1.0F - t) + ((to >> 16) & 0xFF) * t);
		int g = Math.round(((from >> 8) & 0xFF) * (1.0F - t) + ((to >> 8) & 0xFF) * t);
		int b = Math.round((from & 0xFF) * (1.0F - t) + (to & 0xFF) * t);
		return (from & 0xFF000000) | (r << 16) | (g << 8) | b;
	}
}
