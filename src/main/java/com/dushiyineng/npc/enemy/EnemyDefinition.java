package com.dushiyineng.npc.enemy;

import com.dushiyineng.npc.NpcModel;
import com.dushiyineng.npc.NpcStats;
import com.dushiyineng.npc.faction.NpcFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * E～S 人形敌人的完整定义。与城市 NPC 分开：
 * 敌人不需要对话/任务发布/商店，需要等阶、技能组、掉落和赏金。
 *
 * <p>{@code energyRegenPercent}（JSON {@code energy_regen}）是最大能量的百分比/秒，
 * 默认 2.0；用于避免能量打空后永久沉默，数值可在每个敌人的 JSON 里单独调。
 *
 * <p>{@code threat}（灾害等级：狼/虎/鬼/龙/神）与 {@code lore}（怪人图鉴的一两句情报）是
 * 纯设定字段：只给 {@code /dsh enemy info} 与图鉴文档用，不参与战斗结算；旧 10 个失控觉醒者
 * 不填时默认为 {@link ThreatLevel#NONE} / 空字符串。
 */
public record EnemyDefinition(
		String name,
		CombatRank rank,
		NpcFactions factions,
		NpcStats stats,
		int energy,
		List<ResourceLocation> skills,
		int skillInterval,
		NpcModel model,
		List<EnemyDrop> drops,
		int xp,
		String bountyFaction,
		int bountyRep,
		double energyRegenPercent,
		EnemyAiProfile ai,
		ThreatLevel threat,
		String lore
) {
	public static final Codec<EnemyDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(EnemyDefinition::name),
			CombatRank.CODEC.optionalFieldOf("rank", CombatRank.E).forGetter(EnemyDefinition::rank),
			NpcFactions.CODEC.optionalFieldOf("factions",
					new NpcFactions("wild", List.of("wild"), "hostile")).forGetter(EnemyDefinition::factions),
			NpcStats.CODEC.optionalFieldOf("stats", NpcStats.DEFAULT).forGetter(EnemyDefinition::stats),
			Codec.intRange(0, 100_000).optionalFieldOf("energy", 160).forGetter(EnemyDefinition::energy),
			ResourceLocation.CODEC.listOf().optionalFieldOf("skills", List.of())
					.forGetter(EnemyDefinition::skills),
			Codec.intRange(10, 1200).optionalFieldOf("skill_interval", 60)
					.forGetter(EnemyDefinition::skillInterval),
			NpcModel.CODEC.optionalFieldOf("model", NpcModel.PLAYER).forGetter(EnemyDefinition::model),
			EnemyDrop.CODEC.listOf().optionalFieldOf("drops", List.of()).forGetter(EnemyDefinition::drops),
			Codec.intRange(0, 10_000).optionalFieldOf("xp", 10).forGetter(EnemyDefinition::xp),
			Codec.STRING.optionalFieldOf("bounty_faction", "").forGetter(EnemyDefinition::bountyFaction),
			Codec.intRange(-100, 100).optionalFieldOf("bounty_rep", 0).forGetter(EnemyDefinition::bountyRep),
			Codec.doubleRange(0.0, 100.0).optionalFieldOf("energy_regen", 2.0)
					.forGetter(EnemyDefinition::energyRegenPercent),
			EnemyAiProfile.CODEC.optionalFieldOf("ai", EnemyAiProfile.DEFAULT)
					.forGetter(EnemyDefinition::ai),
			ThreatLevel.CODEC.optionalFieldOf("threat", ThreatLevel.NONE)
					.forGetter(EnemyDefinition::threat),
			Codec.STRING.optionalFieldOf("lore", "").forGetter(EnemyDefinition::lore)
	).apply(instance, EnemyDefinition::new));

	public EnemyDefinition {
		name = name == null ? "" : name.trim();
		if (name.isBlank()) {
			throw new IllegalArgumentException("敌人名称不能为空");
		}
		rank = rank == null ? CombatRank.E : rank;
		factions = factions == null ? new NpcFactions("wild", List.of("wild"), "hostile") : factions;
		stats = stats == null ? NpcStats.DEFAULT : stats;
		skills = skills == null ? List.of() : List.copyOf(skills);
		model = model == null ? NpcModel.PLAYER : model;
		drops = drops == null ? List.of() : List.copyOf(drops);
		bountyFaction = bountyFaction == null ? "" : bountyFaction.trim();
		if (!model.gecko()) {
			throw new IllegalArgumentException("敌人 " + name + " 必须使用 GeckoLib 模型");
			}
		if (model.texture().isBlank()) {
			throw new IllegalArgumentException("敌人 " + name + " 缺少 model.texture");
		}
		energyRegenPercent = Math.max(0.0D, energyRegenPercent);
		ai = ai == null ? EnemyAiProfile.DEFAULT : ai;
		threat = threat == null ? ThreatLevel.NONE : threat;
		lore = lore == null ? "" : lore.trim();
	}

	public double scaledHealth() {
		return stats.health() * rank.healthMultiplier();
	}

	public double scaledArmor() {
		return stats.armor() * rank.armorMultiplier();
	}

	public double scaledDamage() {
		return stats.damage() * rank.damageMultiplier();
	}

	public double scaledEnergy() {
		return energy * rank.energyMultiplier();
	}
}
