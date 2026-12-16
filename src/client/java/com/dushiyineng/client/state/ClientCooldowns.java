package com.dushiyineng.client.state;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端技能冷却表。
 *
 * <p>服务端在 {@code skill_start} 里带一份“从起手到冷却结束”的总 tick，客户端只记录本地玩家
 * 自己的技能。HUD/轮盘据此画从下往上收缩的暗色遮罩 —— 只表现节奏，不显示秒数。
 */
public final class ClientCooldowns {
	private record Cooldown(long start, long end) {
	}

	private static final Map<ResourceLocation, Cooldown> COOLDOWNS = new HashMap<>();

	private ClientCooldowns() {
	}

	public static void start(ResourceLocation skill, int totalTicks) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		long now = client.level.getGameTime();
		COOLDOWNS.put(skill, new Cooldown(now, now + Math.max(1, totalTicks)));
	}

	/** 剩余冷却比例，1 = 刚开始，0 = 已好。 */
	public static float ratio(ResourceLocation skill) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return 0.0F;
		}
		Cooldown cooldown = COOLDOWNS.get(skill);
		if (cooldown == null) {
			return 0.0F;
		}
		long now = client.level.getGameTime();
		if (now >= cooldown.end()) {
			COOLDOWNS.remove(skill);
			return 0.0F;
		}
		return (float) (cooldown.end() - now) / (float) (cooldown.end() - cooldown.start());
	}

	/** 剩余冷却 tick；已好返回 0。轮盘详情用它显示"还要几秒"。 */
	public static int remainingTicks(ResourceLocation skill) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return 0;
		}
		Cooldown cooldown = COOLDOWNS.get(skill);
		if (cooldown == null) {
			return 0;
		}
		long now = client.level.getGameTime();
		if (now >= cooldown.end()) {
			COOLDOWNS.remove(skill);
			return 0;
		}
		return (int) (cooldown.end() - now);
	}

	public static void clear() {
		COOLDOWNS.clear();
	}
}
