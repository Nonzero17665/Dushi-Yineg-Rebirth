package com.dushiyineng.client.state;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端侧「矢量偏移 / 矢量反射」两张开关场的开启状态。
 *
 * <p>服务端在开 / 关时各发一次 {@code FIELD} 事件（phase=2 开、phase=0 关），这里只记一个集合
 * 给 HUD 用：选中的是这两张之一且场开着时，左上角面板显示 {@code FIELD ON}，这样开关型技能
 * 一眼能看出现在到底是开是关。断线 / 切世界时由 {@code SkillFxEngine.clear()} 清空。
 */
public final class ClientVectorFieldState {
	private static final Set<ResourceLocation> ACTIVE = new HashSet<>();

	private ClientVectorFieldState() {
	}

	public static void set(ResourceLocation skill, boolean on) {
		if (skill == null) {
			return;
		}
		if (on) {
			ACTIVE.add(skill);
		} else {
			ACTIVE.remove(skill);
		}
	}

	public static boolean active(ResourceLocation skill) {
		return skill != null && ACTIVE.contains(skill);
	}

	public static void clear() {
		ACTIVE.clear();
	}
}
