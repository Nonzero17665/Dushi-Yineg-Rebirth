package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端持有的装载状态。
 *
 * <p>只有<b>已拥有</b>的技能会到达这里 —— 技能表整体不下发，面板看不到没学过的东西。
 */
public final class ClientLoadout {
	private static List<ResourceLocation> known = List.of();
	private static List<ResourceLocation> slots = List.of();
	private static Map<ResourceLocation, DshNetworking.SkillBrief> briefs = Map.of();
	private static int active;

	private ClientLoadout() {
	}

	public static void apply(DshNetworking.LoadoutSyncPayload payload) {
		known = List.copyOf(payload.known());
		slots = payload.slots();
		active = payload.active();
		Map<ResourceLocation, DshNetworking.SkillBrief> next = new HashMap<>();
		for (DshNetworking.SkillBrief brief : payload.briefs()) {
			next.put(brief.id(), brief);
		}
		briefs = Map.copyOf(next);
	}

	public static List<ResourceLocation> known() {
		return known;
	}

	public static List<ResourceLocation> slots() {
		return slots;
	}

	public static int active() {
		return active;
	}

	/** 已拥有技能的展示数据；没有同步到时返回 null。 */
	@Nullable
	public static DshNetworking.SkillBrief brief(ResourceLocation id) {
		return briefs.get(id);
	}

	@Nullable
	public static ResourceLocation slot(int index) {
		return index >= 0 && index < slots.size() ? slots.get(index) : null;
	}

	public static int filledCount() {
		int count = 0;
		for (ResourceLocation id : slots) {
			if (id != null) {
				count++;
			}
		}
		return count;
	}

	/** 显示名走语言文件：skill.<命名空间>.<路径>。客户端不需要知道技能数值。 */
	public static String name(ResourceLocation id) {
		return Component.translatable("skill." + id.getNamespace() + "." + id.getPath()).getString();
	}

	public static String slotName(int index) {
		ResourceLocation id = slot(index);
		return id == null ? "空槽" : name(id);
	}
}
