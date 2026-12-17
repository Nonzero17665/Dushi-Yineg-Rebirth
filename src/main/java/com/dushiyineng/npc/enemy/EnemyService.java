package com.dushiyineng.npc.enemy;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.DshEntities;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.quest.QuestTable;
import com.dushiyineng.core.SkillTable;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * E～S 敌人的生成、掉落与自检。自然生成先不做：城区安全区需要可控的敌人点位，
 * 现阶段用命令/后续副本事件放置。
 */
public final class EnemyService {
	private static final double WORLD_BOUND = 30_000_000.0;

	private EnemyService() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity instanceof DshHostileNpcEntity enemy)
					|| !(source.getEntity() instanceof ServerPlayer player)) {
				return;
			}
			EnemyDefinition definition = enemy.enemyDefinition();
			if (definition == null) {
				return;
			}
			for (EnemyDrop drop : definition.drops()) {
				if (drop.chance() < 1.0 && player.getRandom().nextDouble() > drop.chance()) {
					continue;
				}
				int count = drop.min() + (drop.max() > drop.min()
						? player.getRandom().nextInt(drop.max() - drop.min() + 1) : 0);
				give(player, drop.item(), count);
			}
			if (!definition.bountyFaction().isBlank() && definition.bountyRep() != 0) {
				FactionService.addReputation(player, definition.bountyFaction(), definition.bountyRep());
			}
		});
	}

	@Nullable
	public static DshHostileNpcEntity spawn(ServerLevel level, ResourceLocation id, Vec3 pos, float yaw) {
		EnemyDefinition definition = EnemyTable.get().get(id);
		if (definition == null) {
			return null;
		}
		DshHostileNpcEntity enemy = DshEntities.HOSTILE_NPC.create(level);
		if (enemy == null) {
			return null;
		}
		enemy.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
		enemy.applyDefinition(definition, id, true);
		level.addFreshEntity(enemy);
		return enemy;
	}

	public static List<String> listLines(ServerLevel level) {
		List<String> lines = new ArrayList<>();
		for (DshHostileNpcEntity enemy : all(level)) {
			EnemyDefinition definition = enemy.enemyDefinition();
			lines.add((definition == null ? "?" : definition.rank().getSerializedName())
					+ "  " + enemy.getName().getString() + "  " + enemy.enemyDefinitionId()
					+ "  " + String.format("%.1f, %.1f, %.1f", enemy.getX(), enemy.getY(), enemy.getZ()));
		}
		return lines;
	}

	public static int removeNear(ServerLevel level, Vec3 center, double radius) {
		AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
				center.x + radius, center.y + radius, center.z + radius);
		int count = 0;
		for (DshHostileNpcEntity enemy : level.getEntitiesOfClass(DshHostileNpcEntity.class, box)) {
			enemy.discard();
			count++;
		}
		return count;
	}

	public static int purge(ServerLevel level) {
		int count = 0;
		for (DshHostileNpcEntity enemy : all(level)) {
			enemy.discard();
			count++;
		}
		return count;
	}

	private static List<DshHostileNpcEntity> all(ServerLevel level) {
		return level.getEntitiesOfClass(DshHostileNpcEntity.class,
				new AABB(-WORLD_BOUND, -256.0, -WORLD_BOUND, WORLD_BOUND, 512.0, WORLD_BOUND));
	}

	private static void give(ServerPlayer player, ResourceLocation itemId, int count) {
		Item item = BuiltInRegistries.ITEM.get(itemId);
		int remaining = count;
		while (remaining > 0 && item != Items.AIR) {
			int size = Math.min(remaining, new ItemStack(item).getMaxStackSize());
			ItemStack stack = new ItemStack(item, size);
			if (!player.getInventory().add(stack)) {
				player.drop(stack, false);
			}
			remaining -= size;
		}
	}

	public static int selftest() {
		int errors = 0;
		int kaijin = 0;
		int monsters = 0;
		int awakened = 0;
		for (var entry : EnemyTable.get().snapshot().entrySet()) {
			ResourceLocation id = entry.getKey();
			EnemyDefinition definition = entry.getValue();
			var encoded = EnemyDefinition.CODEC.encodeStart(
					com.mojang.serialization.JsonOps.INSTANCE, definition);
			if (encoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[enemy-test] {} 编码失败：{}", id,
						encoded.error().get().message());
			} else if (EnemyDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					encoded.result().orElseThrow()).error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[enemy-test] {} 回读失败", id);
			}
			for (ResourceLocation skill : definition.skills()) {
				if (SkillTable.get().get(skill) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[enemy-test] {} 技能不存在：{}", id, skill);
				}
			}
			for (EnemyDrop drop : definition.drops()) {
				if (BuiltInRegistries.ITEM.get(drop.item()) == Items.AIR) {
					errors++;
					Dushiyineng.LOGGER.error("[enemy-test] {} 掉落物不存在：{}", id, drop.item());
				}
			}
			if (!definition.bountyFaction().isBlank()
					&& FactionTable.get().get(definition.bountyFaction()) == null) {
				errors++;
				Dushiyineng.LOGGER.error("[enemy-test] {} 赏金阵营不存在：{}", id,
						definition.bountyFaction());
			}
			if (definition.rank() == CombatRank.S && definition.skills().isEmpty()) {
				errors++;
				Dushiyineng.LOGGER.error("[enemy-test] {} 是 S 级但没有技能组", id);
			}
			// 怪人 / 怪物图鉴字段：灾害等级必须与本模组 E–S 等阶对应，且必须有一句设定。
			if (definition.threat() == ThreatLevel.NONE) {
				awakened++;
			} else {
				if (definition.threat() != ThreatLevel.forRank(definition.rank())) {
					errors++;
					Dushiyineng.LOGGER.error("[enemy-test] {} 的灾害等级 {} 与等阶 {} 不匹配",
							id, definition.threat().getSerializedName(), definition.rank().getSerializedName());
				}
				if (definition.lore().isBlank()) {
					errors++;
					Dushiyineng.LOGGER.error("[enemy-test] {} 登记了灾害等级却没有设定 lore", id);
				}
				String primary = definition.factions().primary();
				if ("kaijin".equals(primary)) {
					kaijin++;
				} else if ("mutant".equals(primary)) {
					monsters++;
				} else {
					errors++;
					Dushiyineng.LOGGER.error("[enemy-test] {} 有灾害等级但主阵营不是 kaijin/mutant：{}",
							id, primary);
				}
			}
		}
		if (kaijin < 6 || monsters < 6) {
			errors++;
			Dushiyineng.LOGGER.error("[enemy-test] 怪人/怪物图鉴不足：怪人={} 怪物={}（应各 >= 6）",
					kaijin, monsters);
		}
		Dushiyineng.LOGGER.info("[enemy-test] 敌人={} 怪人={} 怪物={} 旧觉醒者={} 错误={}",
				EnemyTable.get().size(), kaijin, monsters, awakened, errors);
		// 只检查引用存在性，不检查任务是否有击杀目标；任务内容可以单独扩展。
		if (QuestTable.get().size() == 0) {
			errors++;
			Dushiyineng.LOGGER.error("[enemy-test] 委托表为空，赏金任务无法挂接");
		}
		return errors;
	}
}
