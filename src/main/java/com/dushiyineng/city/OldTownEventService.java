package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.faction.FactionService;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * 旧城区独立事件：玩家踏入废墟范围后触发三波异常敌人，
 * 清空当前波后自动推进下一波，三波结束给予管理局声望与物资。
 * 事件状态按玩家维护，同一玩家有冷却，不会反复刷在同一片废墟里。
 */
public final class OldTownEventService {
	private static final int WAVE_COUNT = 3;
	private static final long COOLDOWN_TICKS = 12_000L;
	private static final long EVENT_TIMEOUT = 6_000L;
	/** 河埠东 · 旧城废墟（v2）：三座废墟在 (58,450) / (160,450) / (222,490) 一带。 */
	private static final AABB AREA = new AABB(0.0, 60.0, 380.0, 300.0, 90.0, 560.0);
	private static final Map<UUID, ActiveEvent> ACTIVE = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_COMPLETED = new ConcurrentHashMap<>();

	private record WaveEnemy(ResourceLocation definition, Vec3Position position) {
	}

	private record Vec3Position(double x, double z) {
	}

	private static final WaveEnemy[][] WAVES = {
			{
				// v3：废墟 A 西移/南移后，第一波落在它西、东两侧的旧城石砖空地。
				new WaveEnemy(id("wild_thug_e"), new Vec3Position(48.5, 490.5)),
				new WaveEnemy(id("wild_thug_e"), new Vec3Position(76.5, 488.5))
			},
			{
					new WaveEnemy(id("gale_c"), new Vec3Position(162.5, 452.5)),
					new WaveEnemy(id("wild_thug_e"), new Vec3Position(196.5, 470.5))
			},
			{
					new WaveEnemy(id("electric_d"), new Vec3Position(224.5, 492.5)),
					new WaveEnemy(id("wild_thug_e"), new Vec3Position(252.5, 480.5))
			}
	};

	private static final class ActiveEvent {
		private final UUID player;
		private int wave;
		private long startedAt;
		private final Set<UUID> enemies = new HashSet<>();

		private ActiveEvent(UUID player, int wave, long startedAt) {
			this.player = player;
			this.wave = wave;
			this.startedAt = startedAt;
		}
	}

	private OldTownEventService() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity instanceof DshHostileNpcEntity enemy)) {
				return;
			}
			for (ActiveEvent event : ACTIVE.values()) {
				event.enemies.remove(enemy.getUUID());
			}
		});
	}

	public static void tick(ServerLevel city) {
		if (city.getGameTime() % 20L != 0L) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveEvent>> iterator = ACTIVE.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, ActiveEvent> entry = iterator.next();
			ActiveEvent event = entry.getValue();
			ServerPlayer player = city.getServer().getPlayerList().getPlayer(event.player);
			if (player == null || !player.isAlive()
					|| city.getGameTime() - event.startedAt > EVENT_TIMEOUT) {
				cancel(city, event);
				iterator.remove();
				continue;
			}
			if (city.getGameTime() % 40L == 0L) {
				city.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
						player.getX(), player.getY() + 1.0, player.getZ(),
						18, 3.5, 2.0, 3.5, 0.01);
			}
			if (event.enemies.isEmpty()) {
				event.wave++;
				if (event.wave >= WAVE_COUNT) {
					complete(city, player);
					iterator.remove();
				} else {
					spawnWave(city, player, event);
					player.displayClientMessage(Component.literal(
							"旧城区 · 异常波动 " + (event.wave + 1) + "/" + WAVE_COUNT), true);
				}
			}
		}
		for (ServerPlayer player : city.players()) {
			if (ACTIVE.containsKey(player.getUUID()) || !AREA.contains(player.position())) {
				continue;
			}
			Long completedAt = LAST_COMPLETED.get(player.getUUID());
			if (completedAt != null && city.getGameTime() - completedAt < COOLDOWN_TICKS) {
				continue;
			}
			ActiveEvent event = new ActiveEvent(player.getUUID(), 0, city.getGameTime());
			ACTIVE.put(player.getUUID(), event);
			spawnWave(city, player, event);
			player.displayClientMessage(Component.literal(
					"旧城区 · 异常波动 1/" + WAVE_COUNT + " — 清理废墟中的失控者"), true);
		}
	}

	public static boolean start(ServerPlayer player) {
		ServerLevel city = player.serverLevel();
		if (city.dimension() != CityService.CITY_KEY) {
			return false;
		}
		// 手动触发也走 B 区登记门槛；不让命令/旧对话绕过管制区准入。
		if (ZoneAccessService.blocking(player) != null) {
			player.displayClientMessage(Component.literal("你的登记等级不够，无法接触旧城区封锁线。"), false);
			return false;
		}
		ActiveEvent existing = ACTIVE.remove(player.getUUID());
		if (existing != null) {
			cancel(city, existing);
		}
		ActiveEvent event = new ActiveEvent(player.getUUID(), 0, city.getGameTime());
		ACTIVE.put(player.getUUID(), event);
		LAST_COMPLETED.remove(player.getUUID());
		spawnWave(city, player, event);
		player.displayClientMessage(Component.literal("旧城区事件已手动触发"), true);
		return true;
	}

	public static int activeCount() {
		return ACTIVE.size();
	}

	private static void spawnWave(ServerLevel city, ServerPlayer player, ActiveEvent event) {
		WaveEnemy[] wave = WAVES[Math.min(event.wave, WAVES.length - 1)];
		for (WaveEnemy spawn : wave) {
			BlockPos pos = findGround(city, (int) spawn.position().x(), (int) spawn.position().z());
			if (pos == null) {
				continue;
			}
			DshHostileNpcEntity enemy = EnemyService.spawn(city, spawn.definition(),
					new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY(),
							pos.getZ() + 0.5), 180.0F);
			if (enemy != null) {
				event.enemies.add(enemy.getUUID());
				enemy.setTarget(player);
			}
		}
		if (event.enemies.isEmpty()) {
			// 极端情况下区块未加载：直接取消，避免事件卡在空波次。
			cancel(city, event);
			ACTIVE.remove(player.getUUID());
		}
	}

	private static BlockPos findGround(ServerLevel city, int x, int z) {
		for (int offset = 0; offset < 6; offset++) {
			for (int dx = -offset; dx <= offset; dx++) {
				for (int dz = -offset; dz <= offset; dz++) {
					BlockPos feet = new BlockPos(x + dx, CityBuilder.GROUND_Y + 1 + offset, z + dz);
					if (standable(city, feet)) {
						return feet;
					}
				}
			}
		}
		return null;
	}

	private static boolean standable(ServerLevel city, BlockPos pos) {
		BlockPos below = pos.below();
		return city.getBlockState(below).isSolid()
				&& city.getBlockState(pos).isAir()
				&& city.getBlockState(pos.above()).isAir();
	}

	private static void complete(ServerLevel city, ServerPlayer player) {
		LAST_COMPLETED.put(player.getUUID(), city.getGameTime());
		FactionService.addReputation(player, "bureau", 3);
		ItemStack reward = new ItemStack(Items.EMERALD, 8);
		if (!player.getInventory().add(reward)) {
			player.drop(reward, false);
		}
		player.displayClientMessage(Component.literal(
				"旧城区事件完成：管理局声望 +3，绿宝石 ×8"), false);
	}

	private static void cancel(ServerLevel city, ActiveEvent event) {
		for (UUID id : event.enemies) {
			var entity = city.getEntity(id);
			if (entity != null) {
				entity.discard();
			}
		}
		event.enemies.clear();
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}
}
