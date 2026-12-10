package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import net.minecraft.resources.ResourceLocation;

/**
 * 内置技能 id。
 *
 * <p>只放 id，不放行为 —— 客户端与服务端都会引用这里的常量，所以这个类不能有任何
 * 依赖世界状态的静态初始化。
 */
public final class SkillIds {
	/** S1 唯一的近身技能。S2 起会由技能槽位取代。 */
	public static final ResourceLocation BASIC_STRIKE = id("basic_strike");

	private SkillIds() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}
}
