package com.dushiyineng.combat;

/**
 * 非玩家施法者也可以提供“评定等级”，让 NPC 技能复用 StageStats 的伤害/射程缩放。
 * 城市 NPC 不实现；E～S 敌人按自己的 rank 实现。
 */
public interface SkillGradeProvider {
	int skillGrade();
}
