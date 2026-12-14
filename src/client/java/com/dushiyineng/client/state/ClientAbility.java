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

	private ClientAbility() {
	}

	public static void apply(DshNetworking.AbilitySyncPayload payload) {
		ability = payload.ability();
		rarity = payload.rarity();
		grade = payload.grade();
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
