package com.dushiyineng.core;

import com.dushiyineng.net.DshNetworking;
import net.minecraft.server.level.ServerPlayer;

/**
 * 四维加点的服务端入口。
 *
 * <p>点数只能来自觉醒与个人评定升级；客户端只发"加哪一维"的意图，
 * 是否还有自由点、是否超过当前评定上限，全在服务端裁定。
 */
public final class ProfileService {
	public enum Result {
		OK,
		NO_POINTS,
		CAP_REACHED,
		BAD_STAT
	}

	private ProfileService() {
	}

	public static ProfileState of(ServerPlayer player) {
		return player.getAttachedOrCreate(DshAttachments.PROFILE);
	}

	public static Result allocate(ServerPlayer player, ProfileStat stat, int points) {
		ProfileState profile = of(player);
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		int cap = StageStats.statCap(StageStats.grade(ability));
		if (points <= 0) {
			return Result.BAD_STAT;
		}
		if (profile.freePoints() < points) {
			return Result.NO_POINTS;
		}
		if (profile.value(stat) + points > cap) {
			return Result.CAP_REACHED;
		}
		if (!profile.allocate(stat, points, cap)) {
			return Result.CAP_REACHED;
		}
		StageStats.apply(player, false);
		DshNetworking.sendProfile(player);
		return Result.OK;
	}

	/** 上线：老存档补发自由点，并把阶段生命/能量落到属性上。 */
	public static void onJoin(ServerPlayer player) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		ProfileState profile = of(player);
		if (ability.isAwakened() && profile.isUntouched()) {
			// 已有评定但没有点数的旧存档：按 3 + 5×当前阶段补发。
			profile.grantPoints(3 + ability.grade() * 5);
		}
		StageStats.apply(player, false);
		DshNetworking.sendProfile(player);
	}
}
