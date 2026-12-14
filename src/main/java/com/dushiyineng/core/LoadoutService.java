package com.dushiyineng.core;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 装填与切槽的服务端唯一入口。
 *
 * <p>所有写操作在这里做校验并返回结果码，网络层只负责转发意图。
 * 客户端永远不能"声明自己装好了什么"。
 */
public final class LoadoutService {
	public enum Result {
		OK,
		ALREADY_KNOWN,
		NOT_KNOWN,
		BAD_SLOT
	}

	private LoadoutService() {
	}

	public static LoadoutState of(LivingEntity entity) {
		return entity.getAttachedOrCreate(DshAttachments.LOADOUT);
	}

	/** 授予技能。S5 起由觉醒、学习、交易等世界内事件调用。 */
	public static Result learn(LivingEntity entity, ResourceLocation id) {
		return of(entity).learn(id) ? Result.OK : Result.ALREADY_KNOWN;
	}

	public static Result equip(LivingEntity entity, int slot, @Nullable ResourceLocation id) {
		if (slot < 0 || slot >= LoadoutState.SLOTS) {
			return Result.BAD_SLOT;
		}
		LoadoutState state = of(entity);
		if (id == null) {
			state.put(slot, null);
			return Result.OK;
		}
		if (!state.knows(id)) {
			return Result.NOT_KNOWN;
		}
		// 同一个技能只占一格：换到新槽时自动从旧槽移除
		for (int i = 0; i < LoadoutState.SLOTS; i++) {
			if (id.equals(state.slot(i))) {
				state.put(i, null);
			}
		}
		state.put(slot, id);
		return Result.OK;
	}

	/**
	 * 切换当前槽。空槽也允许选中 —— 选中是"编辑光标的落点"，不是"必须能施法"：
	 * 不允许选空槽，玩家就永远没法把新技能装进第四个槽。
	 */
	public static Result select(LivingEntity entity, int slot) {
		if (slot < 0 || slot >= LoadoutState.SLOTS) {
			return Result.BAD_SLOT;
		}
		of(entity).setActive(slot);
		return Result.OK;
	}

	/** 把整份状态推给客户端。面板与轮盘都只读这一份数据。 */
	public static void sync(ServerPlayer player) {
		LoadoutState state = of(player);
		// 数据包删过技能时，存档里可能留着已经不存在的 id；同步前先清掉。
		state.pruneUnknown(id -> SkillTable.get().get(id) != null);
		com.dushiyineng.net.DshNetworking.sendLoadout(player, state);
	}
}
