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
	/** 三段连击的入口（轻击）。同一个键连按即可接出下一段。 */
	public static final ResourceLocation BASIC_STRIKE = id("basic_strike");
	/** 第二段：重击。 */
	public static final ResourceLocation HEAVY_STRIKE = id("heavy_strike");
	/** 第三段：连击。一段动作内结算多次，不是终结技。 */
	public static final ResourceLocation COMBO = id("combo");
	/** 基础闪避：后空翻。所有人都有，给短暂无敌帧。 */
	public static final ResourceLocation FLIP = id("basic_flip");

	private SkillIds() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}
}
