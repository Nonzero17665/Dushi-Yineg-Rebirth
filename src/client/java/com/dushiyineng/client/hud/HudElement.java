package com.dushiyineng.client.hud;

/**
 * HUD 元素。先只有三个 —— 元素越少，淡出规则越好定。
 */
public enum HudElement {
	/** 能量条：唯一常驻元素。 */
	ENERGY,
	/** 六个装填槽。 */
	SLOTS,
	/** 槽位提示（切槽/命中的短提示）。 */
	TIP
}
