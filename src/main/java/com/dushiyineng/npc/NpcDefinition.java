package com.dushiyineng.npc;

import com.dushiyineng.npc.faction.NpcFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * 一个 NPC 的静态定义。id 来自数据包文件名，不写在 JSON 里。
 *
 * <p>这些字段刻意只描述“这个人是谁、站在哪、能说什么”，不描述世界坐标：
 * 同一份定义可以在不同城区生成多个实例，实例自己的 home/巡逻点落在实体 NBT 里。
 *
 * <p>{@code auto_quests} 是总开关；具体对话节点还要标 {@code "quests": true}
 * 才会自动追加可接/可交选项，避免每个节点的选项都被委托塞满。
 */
public record NpcDefinition(
		String name,
		NpcRole role,
		String faction,
		NpcSkin skin,
		boolean protectedNpc,
		NpcMovement movement,
		String dialogue,
		List<String> questTags,
		boolean autoQuests,
		NpcStats stats,
		boolean nameVisible,
		double wanderRadius,
		List<String> patrol,
		NpcFactions factions,
		NpcModel model,
		NpcMerchant merchant
) {
	public static final Codec<NpcDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(NpcDefinition::name),
			NpcRole.CODEC.optionalFieldOf("role", NpcRole.CIVILIAN).forGetter(NpcDefinition::role),
			Codec.STRING.optionalFieldOf("faction", "civilian").forGetter(NpcDefinition::faction),
			NpcSkin.CODEC.optionalFieldOf("skin", NpcSkin.EMPTY).forGetter(NpcDefinition::skin),
			Codec.BOOL.optionalFieldOf("protected", true).forGetter(NpcDefinition::protectedNpc),
			NpcMovement.CODEC.optionalFieldOf("movement", NpcMovement.STATIONARY)
					.forGetter(NpcDefinition::movement),
			Codec.STRING.optionalFieldOf("dialogue", "").forGetter(NpcDefinition::dialogue),
			Codec.STRING.listOf().optionalFieldOf("quest_tags", List.of())
					.forGetter(NpcDefinition::questTags),
			Codec.BOOL.optionalFieldOf("auto_quests", true).forGetter(NpcDefinition::autoQuests),
			NpcStats.CODEC.optionalFieldOf("stats", NpcStats.DEFAULT).forGetter(NpcDefinition::stats),
			Codec.BOOL.optionalFieldOf("name_visible", true).forGetter(NpcDefinition::nameVisible),
			Codec.doubleRange(2.0, 32.0).optionalFieldOf("wander_radius", 8.0)
					.forGetter(NpcDefinition::wanderRadius),
			Codec.STRING.listOf().optionalFieldOf("patrol", List.of()).forGetter(NpcDefinition::patrol),
			NpcFactions.CODEC.optionalFieldOf("factions", NpcFactions.EMPTY)
					.forGetter(NpcDefinition::factions),
			NpcModel.CODEC.optionalFieldOf("model", NpcModel.PLAYER).forGetter(NpcDefinition::model),
			NpcMerchant.CODEC.optionalFieldOf("merchant", NpcMerchant.EMPTY)
					.forGetter(NpcDefinition::merchant)
	).apply(instance, NpcDefinition::new));

	public NpcDefinition {
		name = name == null ? "" : name.trim();
		if (name.isBlank()) {
			throw new IllegalArgumentException("NPC 名称不能为空");
		}
		role = role == null ? NpcRole.CIVILIAN : role;
		faction = faction == null || faction.isBlank() ? "civilian" : faction.trim();
		skin = skin == null ? NpcSkin.EMPTY : skin;
		movement = movement == null ? NpcMovement.STATIONARY : movement;
		dialogue = dialogue == null ? "" : dialogue.trim();
		questTags = normalize(questTags);
		stats = stats == null ? NpcStats.DEFAULT : stats;
		patrol = normalize(patrol);
		factions = factions == null ? NpcFactions.EMPTY : factions;
		model = model == null ? NpcModel.PLAYER : model;
		merchant = merchant == null ? NpcMerchant.EMPTY : merchant;
		if (movement == NpcMovement.PATROL && patrol.isEmpty()) {
			// 没写巡逻点时不拒绝，运行时退化为原地站立；数据自检会把它标成 warning。
			patrol = List.of();
		}
		if (model.gecko() && model.texture().isBlank()) {
			throw new IllegalArgumentException("GeckoLib NPC 缺少 model.texture");
		}
	}

	private static List<String> normalize(List<String> values) {
		if (values == null || values.isEmpty()) {
			return List.of();
		}
		List<String> result = new ArrayList<>(values.size());
		for (String value : values) {
			if (value != null && !value.isBlank()) {
				result.add(value.trim());
			}
		}
		return List.copyOf(result);
	}

	public boolean hasDialogue() {
		return !dialogue.isBlank();
	}
}
