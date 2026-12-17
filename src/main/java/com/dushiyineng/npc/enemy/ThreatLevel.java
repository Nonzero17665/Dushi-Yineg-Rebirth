package com.dushiyineng.npc.enemy;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 怪人 / 怪物造成的灾害等级 —— 设定参考《一拳超人》的威胁分级：
 * 狼 → 虎 → 鬼 → 龙 → 神，分别对应「个人 → 一队人 → 一座城 → 多座城 → 人类」的威胁范围。
 *
 * <p>与 {@link CombatRank} 的区别：
 * <ul>
 *   <li>{@link CombatRank} 是管理局的 E～S <b>战斗等阶</b>，决定面板乘数与赏金；</li>
 *   <li>{@code ThreatLevel} 是旧时代灾害预案留下的 <b>威胁范围</b> 描述，只用于图鉴 / 情报，
 *       不影响任何伤害或掉落。普通失控觉醒者没有登记灾害等级（{@link #NONE}）。</li>
 * </ul>
 * E–S 六档与五级灾害的对照见 {@link #forRank(CombatRank)}。
 */
public enum ThreatLevel implements StringRepresentable {
	NONE("none", "未登记"),
	WOLF("wolf", "狼"),
	TIGER("tiger", "虎"),
	DEMON("demon", "鬼"),
	DRAGON("dragon", "龙"),
	GOD("god", "神");

	public static final Codec<ThreatLevel> CODEC = StringRepresentable.fromEnum(ThreatLevel::values);

	private final String name;
	private final String display;

	ThreatLevel(String name, String display) {
		this.name = name;
		this.display = display;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public String display() {
		return display;
	}

	/** 本模组的 E–S 等阶对应的最低灾害等级；C / B 同属鬼级（B 为鬼·上）。 */
	public static ThreatLevel forRank(CombatRank rank) {
		return switch (rank) {
			case E -> WOLF;
			case D -> TIGER;
			case C, B -> DEMON;
			case A -> DRAGON;
			case S -> GOD;
		};
	}
}
