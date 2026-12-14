package com.dushiyineng.client.state;

import com.dushiyineng.core.AbilityRarity;
import com.dushiyineng.net.DshNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端持有的异能状态：只含觉醒的 id、稀有度与个人评定。
 * 技能清单仍然只通过 loadout_sync 下发已拥有部分。
 */
public final class ClientAbility {
	@Nullable
	private static ResourceLocation ability;
	private static int rarity = -1;
	private static int grade;
	/** 最近一次测定的登记等级：-2 未测定、-1 Level 0、0～5 对应 E～S。 */
	private static int assessed = -2;

	private ClientAbility() {
	}

	public static void apply(DshNetworking.AbilitySyncPayload payload) {
		ability = payload.ability();
		rarity = payload.rarity();
		grade = payload.grade();
		assessed = payload.assessed();
	}

	/** 登记等级：{@code -2} 未测定、{@code -1} 无能力者，其余为 E～S 序号。 */
	public static int assessedGrade() {
		return assessed;
	}

	public static boolean assessedOrNot() {
		return assessed != -2;
	}

	/** 登记等级的中文名。未测定与 Level 0 都要单独说清楚，不能并成一档。 */
	public static String assessedName() {
		if (assessed == -2) {
			return "未测定";
		}
		if (assessed == -1) {
			return "Level 0（无能力者）";
		}
		return Component.translatable(AbilityRarity.byOrdinal(assessed).translationKey()).getString();
	}

	public static boolean awakened() {
		return ability != null;
	}

	@Nullable
	public static ResourceLocation id() {
		return ability;
	}

	public static int grade() {
		return grade;
	}

	/** 显示名走语言文件：ability.<命名空间>.<路径>。 */
	public static String name(@Nullable ResourceLocation id) {
		return id == null
				? "尚未觉醒"
				: Component.translatable("ability." + id.getNamespace() + "." + id.getPath()).getString();
	}

	public static String name() {
		return name(ability);
	}

	public static String rarityName() {
		return rarity < 0 ? "—" : Component.translatable(AbilityRarity.byOrdinal(rarity).translationKey()).getString();
	}

	/** 个人评定也用 E～S。 */
	public static String gradeName() {
		return Component.translatable(AbilityRarity.byOrdinal(grade).translationKey()).getString();
	}
}
