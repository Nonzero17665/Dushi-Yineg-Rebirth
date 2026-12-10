package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.CombatState;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;

/**
 * 实体的附属状态。
 *
 * <p>替代 Forge Capability 的位置。三条配置各有理由：
 * <ul>
 *   <li>{@code persistent} —— 服务器重启后战斗状态延续；</li>
 *   <li>{@code initializer} —— 无状态即空闲，读之前不需要判空；</li>
 *   <li>{@code copyOnDeath} —— 玩家死亡重生不重置战斗冷却。</li>
 * </ul>
 */
public final class DshAttachments {
	public static final AttachmentType<CombatState> COMBAT = AttachmentRegistry.create(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "combat"),
			builder -> builder
					.persistent(CombatState.CODEC)
					.initializer(CombatState::new)
					.copyOnDeath());

	private DshAttachments() {
	}

	public static void init() {
		// 类加载即完成注册。
	}
}
