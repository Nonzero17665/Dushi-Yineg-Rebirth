package com.dushiyineng.gear;

import java.util.Map;

/** 套装说明。件数只统计四个护甲槽，随身饰品不凑套装。 */
public final class GearSets {
	public record SetInfo(String id, String display, String twoPiece, String fourPiece) {
	}

	private static final Map<String, SetInfo> SETS = Map.of(
			"school", new SetInfo("school", "白鸦制服", "能量回复 +5%", "学院声望获取 +10%"),
			"sports", new SetInfo("sports", "疾走运动服", "移动速度 +5%", "闪避距离 +1 格"),
			"bureau", new SetInfo("bureau", "第七分局战术装", "格挡体力消耗 -10%", "减伤 +4%，能量上限 +5%"),
			"lab", new SetInfo("lab", "白塔外勤装甲", "技能伤害 +4%", "技能伤害 +6%"),
			"night", new SetInfo("night", "夜莺战术装甲", "技能能耗 -4%", "技能伤害 +5%，声望获取 -10%"),
			"prototype", new SetInfo("prototype", "零号原型装甲", "能量上限 +4%", "减伤 +6%，移动 +5%，每 90 秒免死一次")
	);

	private GearSets() {
	}

	public static SetInfo get(String id) {
		return id == null ? null : SETS.get(id);
	}

	public static Map<String, SetInfo> all() {
		return SETS;
	}
}
