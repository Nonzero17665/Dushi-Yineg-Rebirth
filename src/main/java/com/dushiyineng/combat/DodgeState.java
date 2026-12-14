package com.dushiyineng.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * 闪避的无敌帧。
 *
 * <p>只在服务端记"到哪个 tick 为止不受伤"，不进网络包 —— 客户端看到的是动作本身，
 * 不需要知道判定。伤害入口在 {@code LivingEntityMixin}：无敌帧期间伤害直接归零，
 * 也不会触发"受伤打断"，否则后空翻会被半路打断、白给。
 *
 * <p>用世界 tick 而不是挂状态效果：原版抗性会把伤害削到一个很小的值，
 * 闪避要的是"完全不吃伤害"，也不该在 HUD 上留一排药水图标。
 */
public final class DodgeState {
	private static final Map<UUID, Long> UNTIL = new HashMap<>();

	private DodgeState() {
	}

	/** 进入无敌帧：{@code ticks} 个 tick 内伤害归零。 */
	public static void grant(LivingEntity entity, int ticks) {
		if (ticks <= 0 || !(entity.level() instanceof ServerLevel level)) {
			return;
		}
		UNTIL.put(entity.getUUID(), level.getGameTime() + ticks);
	}

	public static boolean isDodging(LivingEntity entity) {
		Long until = UNTIL.get(entity.getUUID());
		if (until == null) {
			return false;
		}
		if (entity.level() instanceof ServerLevel level && level.getGameTime() < until) {
			return true;
		}
		UNTIL.remove(entity.getUUID());
		return false;
	}

	public static void clear() {
		UNTIL.clear();
	}
}
