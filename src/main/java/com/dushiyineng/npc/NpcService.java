package com.dushiyineng.npc;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.dialogue.DialogueAction;
import com.dushiyineng.npc.dialogue.DialogueCondition;
import com.dushiyineng.npc.dialogue.DialogueDefinition;
import com.dushiyineng.npc.dialogue.DialogueNode;
import com.dushiyineng.npc.dialogue.DialogueOption;
import com.dushiyineng.npc.dialogue.DialogueTable;
import com.dushiyineng.quest.QuestTable;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * NPC 的装配、放置、清理与数据自检。
 *
 * <p>生成只走命令，不做自然刷怪、不做结构自动填充：城市还没定稿之前，
 * 让 NPC 数量完全可控，比“自动生成一座城”更稳。
 */
public final class NpcService {
	private static final double WORLD_BOUND = 30_000_000.0;

	private NpcService() {
	}

	@Nullable
	public static DshNpcEntity spawn(ServerLevel level, ResourceLocation definitionId, Vec3 pos, float yaw) {
		NpcDefinition definition = NpcTable.get().get(definitionId);
		if (definition == null) {
			return null;
		}
		DshNpcEntity npc = definition.model().gecko()
				? DshEntities.SPECIAL_NPC.create(level)
				: DshEntities.NPC.create(level);
		if (npc == null) {
			return null;
		}
		npc.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
		npc.setHomePosition(BlockPos.containing(pos));
		npc.applyDefinition(definition, definitionId, true);
		level.addFreshEntity(npc);
		return npc;
	}

	public static List<String> listLines(ServerLevel level) {
		List<String> lines = new ArrayList<>();
		for (DshNpcEntity npc : all(level)) {
			lines.add(npc.getName().getString() + "  " + npc.definitionId() + "  "
					+ String.format("%.1f, %.1f, %.1f", npc.getX(), npc.getY(), npc.getZ()));
		}
		return lines;
	}

	public static int removeNear(ServerLevel level, Vec3 center, double radius) {
		AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
				center.x + radius, center.y + radius, center.z + radius);
		int count = 0;
		for (DshNpcEntity npc : level.getEntitiesOfClass(DshNpcEntity.class, box)) {
			npc.discard();
			count++;
		}
		return count;
	}

	public static int purge(ServerLevel level) {
		int count = 0;
		for (DshNpcEntity npc : all(level)) {
			npc.discard();
			count++;
		}
		return count;
	}

	public static List<DshNpcEntity> all(ServerLevel level) {
		return level.getEntitiesOfClass(DshNpcEntity.class,
				new AABB(-WORLD_BOUND, -256.0, -WORLD_BOUND, WORLD_BOUND, 512.0, WORLD_BOUND));
	}

	@Nullable
	public static ResourceLocation resolve(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		if (value.contains(":")) {
			return ResourceLocation.tryParse(value);
		}
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, value);
	}

	/**
	 * 数据自检：解析/回读每条定义与对话，检查跨表引用。
	 * 返回错误数；warning 只写日志，不算失败。
	 */
	public static int selftest() {
		int errors = 0;
		int warnings = 0;
		int npcCount = NpcTable.get().size();
		int dialogueCount = DialogueTable.get().size();

		// 玩家 NPC 状态也要走一遍存档编解码：这是新增的 persistent attachment，
		// 一旦某个 getter 返回 null，玩家存档会在保存阶段直接 NPE。
		NpcPlayerState sampleState = new NpcPlayerState();
		sampleState.addReputation("bureau", 3);
		sampleState.setFlag("met_receptionist", true);
		var stateEncoded = NpcPlayerState.CODEC.encodeStart(JsonOps.INSTANCE, sampleState);
		if (stateEncoded.error().isPresent()) {
			errors++;
			Dushiyineng.LOGGER.error("[npctest] NpcPlayerState 编码失败：{}",
					stateEncoded.error().get().message());
		} else if (NpcPlayerState.CODEC.parse(JsonOps.INSTANCE, stateEncoded.result().orElseThrow())
				.error().isPresent()) {
			errors++;
			Dushiyineng.LOGGER.error("[npctest] NpcPlayerState 回读失败");
		}

		for (Map.Entry<ResourceLocation, NpcDefinition> entry : NpcTable.get().snapshot().entrySet()) {
			ResourceLocation id = entry.getKey();
			NpcDefinition definition = entry.getValue();

			var encoded = NpcDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition);
			if (encoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[npctest] NPC {} 编码失败：{}", id, encoded.error().get().message());
			} else if (NpcDefinition.CODEC.parse(JsonOps.INSTANCE, encoded.result().orElseThrow())
					.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[npctest] NPC {} 回读失败", id);
			}

			if (definition.hasDialogue()) {
				ResourceLocation dialogueId = resolve(definition.dialogue());
				if (dialogueId == null || DialogueTable.get().get(dialogueId) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[npctest] NPC {} 引用不存在的对话：{}", id, definition.dialogue());
				}
			}
			if (definition.skin().hasTexture()) {
				ResourceLocation skin = ResourceLocation.tryParse(definition.skin().texture());
				if (skin == null) {
					errors++;
					Dushiyineng.LOGGER.error("[npctest] NPC {} 皮肤路径非法：{}", id, definition.skin().texture());
				}
			}
			if (definition.model().gecko()) {
				ResourceLocation texture = ResourceLocation.tryParse(definition.model().texture());
				if (texture == null) {
					errors++;
					Dushiyineng.LOGGER.error("[npctest] NPC {} Gecko 纹理路径非法：{}", id,
							definition.model().texture());
				}
				if (!definition.model().animation().isBlank()
						&& ResourceLocation.tryParse(definition.model().animation()) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[npctest] NPC {} Gecko 动画路径非法：{}", id,
							definition.model().animation());
				}
			}
			if (definition.merchant().hasTrade()) {
				ResourceLocation trade = resolve(definition.merchant().trade());
				if (trade == null || com.dushiyineng.npc.merchant.TradeTable.get().get(trade) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[npctest] NPC {} 引用不存在的货架：{}", id,
							definition.merchant().trade());
				}
			}
			if (definition.movement() == NpcMovement.PATROL && definition.patrol().isEmpty()) {
				warnings++;
				Dushiyineng.LOGGER.warn("[npctest] NPC {} movement=patrol 但没有巡逻点，将原地站立", id);
			}
			if (definition.questTags().isEmpty() && definition.role() == NpcRole.QUEST_GIVER) {
				warnings++;
				Dushiyineng.LOGGER.warn("[npctest] NPC {} 是 quest_giver 但没有 quest_tags", id);
			}
		}

		for (Map.Entry<ResourceLocation, DialogueDefinition> entry : DialogueTable.get().snapshot().entrySet()) {
			ResourceLocation id = entry.getKey();
			DialogueDefinition dialogue = entry.getValue();
			var encoded = DialogueDefinition.CODEC.encodeStart(JsonOps.INSTANCE, dialogue);
			if (encoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[dialogue-test] 对话 {} 编码失败：{}", id, encoded.error().get().message());
			} else if (DialogueDefinition.CODEC.parse(JsonOps.INSTANCE, encoded.result().orElseThrow())
					.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[dialogue-test] 对话 {} 回读失败", id);
			}
			for (Map.Entry<String, DialogueNode> nodeEntry : dialogue.nodes().entrySet()) {
				DialogueNode node = nodeEntry.getValue();
				for (DialogueCondition condition : node.conditions()) {
					errors += validateCondition(id, nodeEntry.getKey(), condition);
				}
				for (DialogueAction action : node.actions()) {
					errors += validateAction(id, nodeEntry.getKey(), action);
				}
				for (DialogueOption option : node.options()) {
					for (DialogueCondition condition : option.conditions()) {
						errors += validateCondition(id, nodeEntry.getKey(), condition);
					}
					for (DialogueAction action : option.actions()) {
						errors += validateAction(id, nodeEntry.getKey(), action);
					}
				}
			}
		}

		Dushiyineng.LOGGER.info("[npctest] NPC={} 对话={} 错误={} 警告={}", npcCount, dialogueCount,
				errors, warnings);
		return errors;
	}

	private static int validateCondition(ResourceLocation dialogueId, String nodeId,
			DialogueCondition condition) {
		if (condition.type().equals("quest_state")) {
			ResourceLocation questId = resolve(condition.quest());
			if (questId == null || QuestTable.get().get(questId) == null) {
				Dushiyineng.LOGGER.error("[dialogue-test] {}#{} 引用不存在的委托：{}", dialogueId, nodeId,
						condition.quest());
				return 1;
			}
		}
		if (condition.type().equals("item")) {
			ResourceLocation itemId = resolve(condition.item());
			if (itemId == null || BuiltInRegistries.ITEM.get(itemId) == net.minecraft.world.item.Items.AIR) {
				Dushiyineng.LOGGER.error("[dialogue-test] {}#{} 引用不存在的物品：{}", dialogueId, nodeId,
						condition.item());
				return 1;
			}
		}
		return 0;
	}

	private static int validateAction(ResourceLocation dialogueId, String nodeId, DialogueAction action) {
		if (action.type().equals("accept_quest") || action.type().equals("claim_quest")) {
			ResourceLocation questId = resolve(action.quest());
			if (questId == null || QuestTable.get().get(questId) == null) {
				Dushiyineng.LOGGER.error("[dialogue-test] {}#{} 引用不存在的委托：{}", dialogueId, nodeId,
						action.quest());
				return 1;
			}
		}
		if (action.type().equals("give_item")) {
			ResourceLocation itemId = resolve(action.item());
			if (itemId == null || BuiltInRegistries.ITEM.get(itemId) == net.minecraft.world.item.Items.AIR) {
				Dushiyineng.LOGGER.error("[dialogue-test] {}#{} 引用不存在的物品：{}", dialogueId, nodeId,
						action.item());
				return 1;
			}
		}
		return 0;
	}
}
