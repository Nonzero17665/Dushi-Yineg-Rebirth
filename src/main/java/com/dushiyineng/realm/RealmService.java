package com.dushiyineng.realm;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AssessmentService;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.ProfileService;
import com.dushiyineng.city.ZoneAccessService;
import com.dushiyineng.city.OldTownEventService;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 秘境实例服务。
 *
 * <p>用同一个 {@code dushiyineng:realm} 维度、按"场地号"在 X 轴上远距离摆开：
 * 每场一个人在属于自己的孤岛上打自己的波次，互不干扰。比"每个玩家动态开一个维度"轻得多，
 * 而且存档、重进、清理都不复杂。
 *
 * <p>生命周期：入场 → 逐波清怪 → 清完给奖励 → 送回原处；超时/离线/死亡都会把剩余敌人清掉、
 * 把自己送回。所有路径都走同一个 {@link #end}，不会出现"忘了清理"的半场。
 */
public final class RealmService {
	public static final ResourceKey<Level> REALM_KEY = ResourceKey.create(Registries.DIMENSION,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "realm"));

	/** 场地号间距（格）。每个场地 21×21，留足余量。 */
	private static final int SLOT_SPACING = 256;
	/** 场地平台所在高度（玩家站在 GROUND_Y+1）。 */
	private static final int FLOOR_Y = 64;
	/** 场地半径（含边界）。 */
	private static final int HALF = 10;
	/** 最多同时存在的场地数。 */
	private static final int MAX_SLOTS = 64;

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	private static final Map<Integer, UUID> SLOTS = new HashMap<>();

	private static final class Session {
		private final UUID playerId;
		private final ResourceLocation templateId;
		private final RealmTemplate template;
		private final int slot;
		private final int centerX;
		private final int centerZ;
		private final long startTick;
		private final long deadlineTick;
		private final ResourceKey<Level> returnDimension;
		private final double returnX;
		private final double returnY;
		private final double returnZ;
		private final float returnYaw;
		private final float returnPitch;
		private final List<UUID> enemies = new ArrayList<>();
		private int waveIndex;
		private long nextWaveAt;
		private boolean done;

		private Session(UUID playerId, ResourceLocation templateId, RealmTemplate template, int slot, int centerX, int centerZ,
				long startTick, long deadlineTick, ResourceKey<Level> returnDimension,
				double returnX, double returnY, double returnZ, float returnYaw, float returnPitch) {
			this.playerId = playerId;
			this.templateId = templateId;
			this.template = template;
			this.slot = slot;
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.startTick = startTick;
			this.deadlineTick = deadlineTick;
			this.returnDimension = returnDimension;
			this.returnX = returnX;
			this.returnY = returnY;
			this.returnZ = returnZ;
			this.returnYaw = returnYaw;
			this.returnPitch = returnPitch;
		}
	}

	private RealmService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(RealmService::tick);
		OldTownEventService.init();
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leaveSession(handler.getPlayer(), false));
	}

	/**
	 * 进秘境。所有前置校验都在这里：模板存在、登记等级够、没在别的秘境里、冷却已过。
	 */
	public static boolean enter(ServerPlayer player, ResourceLocation templateId) {
		RealmTemplate template = RealmTable.get().get(templateId);
		if (template == null) {
			player.displayClientMessage(Component.literal("秘境模板不存在：" + templateId), false);
			return false;
		}
		if (SESSIONS.containsKey(player.getUUID())) {
			player.displayClientMessage(Component.literal("你已经在秘境里了。"), false);
			return false;
		}
		int assessed = player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade();
		if (assessed < template.minAssessed()) {
			player.displayClientMessage(Component.literal(
					"登记等级不足：需要 " + AssessmentService.label(template.minAssessed()) + " 才能进入。"), false);
			return false;
		}
		MinecraftServer server = player.getServer();
		if (server == null) {
			return false;
		}
		if (ZoneAccessService.blocking(player) != null) {
			player.displayClientMessage(Component.literal("当前区域管制中，暂时不能进入秘境。"), false);
			return false;
		}
		long nowMillis = Util.getMillis();
		RealmCooldownData cooldowns = RealmCooldownData.of(server.overworld());
		long until = cooldowns.until(player.getUUID(), templateId.toString());
		if (until > nowMillis) {
			player.displayClientMessage(Component.literal(
					"裂隙还在收束：" + Math.max(1, (until - nowMillis + 999L) / 1000L) + " 秒后可再进。"), false);
			return false;
		}
		ServerLevel realm = server.getLevel(REALM_KEY);
		if (realm == null) {
			player.displayClientMessage(Component.literal("秘境维度没有加载，请检查 dimension/realm.json"), false);
			return false;
		}
		Integer slot = allocateSlot();
		if (slot == null) {
			player.displayClientMessage(Component.literal("秘境已满，稍后再来。"), false);
			return false;
		}

		ServerLevel origin = player.serverLevel();
		long now = origin.getGameTime();
		int centerX = slot * SLOT_SPACING;
		buildArena(realm, centerX, 0);

		Session session = new Session(player.getUUID(), templateId, template, slot, centerX, 0, now,
			now + template.durationSeconds() * 20L, origin.dimension(),
				player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
		SESSIONS.put(player.getUUID(), session);
		SLOTS.put(slot, player.getUUID());

		player.teleportTo(realm, centerX + 0.5, FLOOR_Y + 1.0, 0.5, 0.0F, 0.0F);
		if (!player.level().dimension().equals(REALM_KEY)) {
			SESSIONS.remove(player.getUUID(), session);
			SLOTS.remove(slot, player.getUUID());
			clearArena(realm, centerX, 0);
			return false;
		}
		spawnWave(realm, session);
		player.displayClientMessage(Component.literal(
				"进入「" + template.name() + "」：共 " + template.waveCount() + " 波，"
						+ template.durationSeconds() + " 秒内清完。"), false);
		Dushiyineng.LOGGER.info("[realm] {} 进入 {}（场地 {}）", player.getGameProfile().getName(),
				templateId, slot);
		return true;
	}

	/** 主动离开（不给奖励，剩余敌人清掉）。 */
	public static boolean leave(ServerPlayer player) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null) {
			return false;
		}
		end(player.getServer(), session, "你离开了秘境。", EndReason.LEAVE);
		return true;
	}

	/** 玩家断线：清场，等他们回来时人已经不在秘境里了。 */
	private static void leaveSession(ServerPlayer player, boolean message) {
		Session session = SESSIONS.get(player.getUUID());
		if (session != null) {
			MinecraftServer server = player.getServer();
			if (server != null) {
				cleanupEnemies(server, session);
			}
			if (server != null) {
				RealmCooldownData.of(server.overworld()).set(player.getUUID(), session.templateId.toString(),
						Util.getMillis() + Math.max(5, session.template.cooldownSeconds() / 4) * 1000L);
			}
			releaseSession(session);
		}
	}

	private static Integer allocateSlot() {
		for (int slot = 0; slot < MAX_SLOTS; slot++) {
			if (!SLOTS.containsKey(slot)) {
				return slot;
			}
		}
		return null;
	}

	private static void spawnWave(ServerLevel realm, Session session) {
		List<String> wave = session.waveIndex < session.template.waves().size()
				? session.template.waves().get(session.waveIndex) : List.of();
		for (String raw : wave) {
			ResourceLocation id = raw.contains(":")
					? ResourceLocation.tryParse(raw)
					: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, raw);
			if (id == null) {
				continue;
			}
			double angle = realm.getRandom().nextDouble() * Math.PI * 2.0;
			double radius = 4.0 + realm.getRandom().nextDouble() * 4.0;
			Vec3 at = new Vec3(session.centerX + Math.cos(angle) * radius, FLOOR_Y + 1.0,
					session.centerZ + Math.sin(angle) * radius);
			var enemy = EnemyService.spawn(realm, id, at, (float) (realm.getRandom().nextDouble() * 360.0));
			if (enemy == null) {
				Dushiyineng.LOGGER.warn("[realm] 敌人 {} 生成失败", raw);
				continue;
			}
			session.enemies.add(enemy.getUUID());
		}
		realm.playSound(null, session.centerX, FLOOR_Y, session.centerZ, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
				SoundSource.HOSTILE, 0.8F, 0.8F);
	}

	private static int aliveEnemies(ServerLevel realm, Session session) {
		int alive = 0;
		Iterator<UUID> iterator = session.enemies.iterator();
		while (iterator.hasNext()) {
			var entity = realm.getEntity(iterator.next());
			if (entity == null || !entity.isAlive()) {
				iterator.remove();
				continue;
			}
			alive++;
		}
		return alive;
	}

	private static void tick(MinecraftServer server) {
		long now = server.getTickCount();
		if (!SESSIONS.isEmpty()) {
			for (Iterator<Session> iterator = new ArrayList<>(SESSIONS.values()).iterator(); iterator.hasNext();) {
				Session session = iterator.next();
				ServerPlayer player = server.getPlayerList().getPlayer(session.playerId);
				ServerLevel realm = server.getLevel(REALM_KEY);
				if (player == null || realm == null) {
					cleanupEnemies(server, session);
					releaseSession(session);
					continue;
				}
				// 玩家已经不在秘境维度（自己传送出去/被抓走）：按离开处理。
				if (!player.level().dimension().equals(REALM_KEY)) {
					end(server, session, "秘境闭合。", EndReason.FORCED_EXIT);
					continue;
				}
				if (!player.isAlive()) {
					end(server, session, "你倒在了秘境里，被送了出来。", EndReason.DEFEAT);
					continue;
				}
				if (now > session.deadlineTick) {
					end(server, session, "秘境关闭，你被送了出来。", EndReason.TIMEOUT);
					continue;
				}
				int alive = aliveEnemies(realm, session);
				if (alive > 0) {
					session.nextWaveAt = 0;
					ambient(realm, session, now);
					continue;
				}
				if (session.nextWaveAt == 0) {
					session.nextWaveAt = now + 30;
				}
				if (now < session.nextWaveAt) {
					continue;
				}
				if (session.waveIndex + 1 < session.template.waves().size()) {
					session.waveIndex++;
					spawnWave(realm, session);
					player.displayClientMessage(Component.literal(
							"第 " + (session.waveIndex + 1) + " / " + session.template.waveCount() + " 波"), true);
					session.nextWaveAt = 0;
				} else {
					complete(server, session, player);
				}
			}
		}
		// 重启后没有会话记录却仍在秘境里的人：送回主世界出生点。
		if (now % 20 == 0) {
			RealmCooldownData.of(server.overworld()).prune(Util.getMillis());
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.level().dimension().equals(REALM_KEY) && !SESSIONS.containsKey(player.getUUID())) {
					player.sendSystemMessage(Component.literal("秘境记录已丢失，正在送你回到城市入口。"));
					ServerLevel city = server.getLevel(com.dushiyineng.city.CityService.CITY_KEY);
					if (city != null) {
						player.teleportTo(city, com.dushiyineng.city.CityService.CITY_SPAWN.x,
								com.dushiyineng.city.CityService.CITY_SPAWN.y,
								com.dushiyineng.city.CityService.CITY_SPAWN.z, 180.0F, 0.0F);
					} else {
						ServerLevel overworld = server.overworld();
						BlockPos spawn = overworld.getSharedSpawnPos();
						player.teleportTo(overworld, spawn.getX() + 0.5,
								overworld.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
										spawn.getX(), spawn.getZ()) + 1.0,
								spawn.getZ() + 0.5, 0.0F, 0.0F);
					}
				}
			}
		}
	}

	/** 场地上空的环境粒子：让秘境看起来不像普通刷怪场。 */
	private static void ambient(ServerLevel realm, Session session, long now) {
		if (now % 10 != 0) {
			return;
		}
		realm.sendParticles(ParticleTypes.PORTAL, session.centerX + 0.5, FLOOR_Y + 2.0, session.centerZ + 0.5,
				6, 6.0, 1.5, 6.0, 0.05);
	}

	private static void complete(MinecraftServer server, Session session, ServerPlayer player) {
		session.done = true;
		RealmTemplate template = session.template;
		for (RealmTemplate.ItemReward reward : template.rewards()) {
			ResourceLocation itemId = ResourceLocation.tryParse(reward.item());
			Item item = itemId == null ? null : BuiltInRegistries.ITEM.get(itemId);
			if (item == null || item == net.minecraft.world.item.Items.AIR) {
				Dushiyineng.LOGGER.warn("[realm] 奖励物品 {} 不存在", reward.item());
				continue;
			}
			ItemStack stack = new ItemStack(item, reward.amount());
			if (!player.getInventory().add(stack)) {
				player.drop(stack, false);
			}
		}
		if (template.gradeProgress() > 0.0) {
			AwakeningService.onSkillUsed(player, template.gradeProgress());
		}
		if (template.attributePoints() > 0) {
			ProfileService.of(player).grantPoints(template.attributePoints());
			Dushiyineng.LOGGER.debug("[realm] 发放属性点 {}", template.attributePoints());
		}
		FactionService.addReputation(player, "bureau", 4);
		player.displayClientMessage(Component.literal("「" + template.name() + "」通关，奖励已发放。"), false);
		end(server, session, "", EndReason.COMPLETE);
	}

	private enum EndReason {
		COMPLETE,
		LEAVE,
		FORCED_EXIT,
		DEFEAT,
		TIMEOUT
	}

	/**
	 * 统一的收场。所有路径都清敌人、退场地、记冷却；完整通关与主动离场用不同冷却。
	 */
	private static void end(MinecraftServer server, Session session, String message, EndReason reason) {
		if (server == null) {
			releaseSession(session);
			return;
		}
		ServerPlayer player = server.getPlayerList().getPlayer(session.playerId);
		ServerLevel realm = server.getLevel(REALM_KEY);
		if (realm != null) {
			killRemaining(realm, session);
		}
		if (player != null) {
			if (!message.isBlank()) {
				player.displayClientMessage(Component.literal(message), false);
			}
			ServerLevel back = server.getLevel(session.returnDimension);
			if (back == null) {
				back = server.overworld();
			}
			player.teleportTo(back, session.returnX, session.returnY, session.returnZ,
					session.returnYaw, session.returnPitch);
			player.setDeltaMovement(Vec3.ZERO);
		}
		// 冷却是玩家持久状态而不是内存 map：退出/断线/重启不能绕过。
		if (player != null) {
			int cooldownSeconds = switch (reason) {
				case COMPLETE -> session.template.cooldownSeconds();
				case LEAVE, FORCED_EXIT -> Math.max(5, session.template.cooldownSeconds() / 4);
				case DEFEAT, TIMEOUT -> Math.max(10, session.template.cooldownSeconds() / 2);
			};
			RealmCooldownData.of(server.overworld()).set(player.getUUID(), session.templateId.toString(),
					Util.getMillis() + cooldownSeconds * 1000L);
		}
		releaseSession(session);
		Dushiyineng.LOGGER.info("[realm] {} {} 于 {}（场地 {}）",
				player == null ? "?" : player.getGameProfile().getName(),
				reason, session.template.name(), session.slot);
	}

	private static void cleanupEnemies(MinecraftServer server, Session session) {
		ServerLevel realm = server.getLevel(REALM_KEY);
		if (realm != null) {
			killRemaining(realm, session);
		}
	}

	private static void killRemaining(ServerLevel realm, Session session) {
		for (UUID id : new ArrayList<>(session.enemies)) {
			var entity = realm.getEntity(id);
			if (entity != null && entity.isAlive()) {
				entity.discard();
			}
		}
		session.enemies.clear();
	}

	private static void releaseSession(Session session) {
		SESSIONS.remove(session.playerId, session);
		SLOTS.remove(session.slot, session.playerId);
	}

	/**
	 * 在秘境维度里搭一个 21×21 的可站立平台。重复调用是幂等的 ——
	 * 场地号会轮换，上一次的残骸会被这次重建覆盖。
	 */
	public static void buildArena(ServerLevel level, int centerX, int centerZ) {
		BlockState edge = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState floorA = Blocks.POLISHED_ANDESITE.defaultBlockState();
		BlockState floorB = Blocks.STONE_BRICKS.defaultBlockState();
		BlockState accent = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
		BlockState lantern = Blocks.SEA_LANTERN.defaultBlockState();
		// 先把上空清干净
		for (int dx = -HALF - 2; dx <= HALF + 2; dx++) {
			for (int dz = -HALF - 2; dz <= HALF + 2; dz++) {
				for (int dy = 1; dy <= 14; dy++) {
					level.setBlock(new BlockPos(centerX + dx, FLOOR_Y + dy, centerZ + dz),
							Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}
		for (int dx = -HALF; dx <= HALF; dx++) {
			for (int dz = -HALF; dz <= HALF; dz++) {
				boolean border = Math.abs(dx) == HALF || Math.abs(dz) == HALF;
				BlockState state;
				if (border) {
					state = edge;
				} else if (dx == 0 || dz == 0) {
					state = accent;
				} else {
					state = ((dx + dz) & 1) == 0 ? floorA : floorB;
				}
				level.setBlock(new BlockPos(centerX + dx, FLOOR_Y, centerZ + dz), state, 3);
			}
		}
		// 不可见屏障墙：敌人和玩家都不能从场地边缘掉进虚空。
		for (int h = 1; h <= 5; h++) {
			for (int d = -HALF; d <= HALF; d++) {
				level.setBlock(new BlockPos(centerX - HALF, FLOOR_Y + h, centerZ + d), Blocks.BARRIER.defaultBlockState(), 3);
				level.setBlock(new BlockPos(centerX + HALF, FLOOR_Y + h, centerZ + d), Blocks.BARRIER.defaultBlockState(), 3);
				level.setBlock(new BlockPos(centerX + d, FLOOR_Y + h, centerZ - HALF), Blocks.BARRIER.defaultBlockState(), 3);
				level.setBlock(new BlockPos(centerX + d, FLOOR_Y + h, centerZ + HALF), Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		// 四角灯柱：给场地一个明确边界，也让夜间/暗处有光。
		int[][] corners = {{-HALF + 1, -HALF + 1}, {HALF - 1, -HALF + 1}, {-HALF + 1, HALF - 1}, {HALF - 1, HALF - 1}};
		for (int[] c : corners) {
			level.setBlock(new BlockPos(centerX + c[0], FLOOR_Y + 1, centerZ + c[1]), accent, 3);
			level.setBlock(new BlockPos(centerX + c[0], FLOOR_Y + 2, centerZ + c[1]), lantern, 3);
		}
	}

	/** 清掉场地（自测用）。 */
	public static void clearArena(ServerLevel level, int centerX, int centerZ) {
		for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
			for (int dz = -HALF - 1; dz <= HALF + 1; dz++) {
				for (int dy = 0; dy <= 14; dy++) {
					level.setBlock(new BlockPos(centerX + dx, FLOOR_Y + dy, centerZ + dz),
							Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}
	}

	/** 服务端自测（无需玩家）：模板数、维度可用、场地可搭可清。 */
	/**
	 * 模板引用检查：波次里的敌人 id、奖励物品 id 都必须真实存在。
	 *
	 * <p>秘境是要真生成实体的，一个拼错的敌人 id 会在开打那一刻变成空波次 —— 提前拦掉。
	 */
	private static int validateTemplates() {
		int errors = 0;
		for (var entry : RealmTable.get().all().entrySet()) {
			RealmTemplate template = entry.getValue();
			if (template.waves().isEmpty()) {
				errors++;
				Dushiyineng.LOGGER.error("[realm-test] {} 没有任何波次", entry.getKey());
			}
			for (List<String> wave : template.waves()) {
				if (wave.isEmpty()) {
					errors++;
					Dushiyineng.LOGGER.error("[realm-test] {} 有空波次", entry.getKey());
				}
				for (String raw : wave) {
					net.minecraft.resources.ResourceLocation id = raw.contains(":")
							? net.minecraft.resources.ResourceLocation.tryParse(raw)
							: net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
									Dushiyineng.MOD_ID, raw);
					if (id == null || com.dushiyineng.npc.enemy.EnemyTable.get().get(id) == null) {
						errors++;
						Dushiyineng.LOGGER.error("[realm-test] {} 的波次敌人不存在：{}", entry.getKey(), raw);
					}
				}
			}
			for (RealmTemplate.ItemReward reward : template.rewards()) {
				net.minecraft.resources.ResourceLocation item =
						net.minecraft.resources.ResourceLocation.tryParse(reward.item());
				if (item == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM
						.containsKey(item)) {
					errors++;
					Dushiyineng.LOGGER.error("[realm-test] {} 的奖励物品不存在：{}",
							entry.getKey(), reward.item());
				}
			}
		}
		return errors;
	}
	public static int selftest(MinecraftServer server) {
		int templates = RealmTable.get().all().size();
		ServerLevel realm = server.getLevel(REALM_KEY);
		boolean dim = realm != null;
		boolean built = false;
		if (realm != null) {
			int testX = 9000 * SLOT_SPACING;
			buildArena(realm, testX, 0);
			boolean floor = !realm.getBlockState(new BlockPos(testX, FLOOR_Y, 0)).isAir();
			boolean open = realm.getBlockState(new BlockPos(testX, FLOOR_Y + 1, 0)).isAir();
			clearArena(realm, testX, 0);
			boolean cleared = realm.getBlockState(new BlockPos(testX, FLOOR_Y, 0)).isAir();
			built = floor && open && cleared;
		}
		int referenceErrors = validateTemplates();
		Dushiyineng.LOGGER.info("[realm-test] 模板={} 维度={} 场地搭清={} 引用错误={}", templates, dim, built, referenceErrors);
		return templates > 0 && dim && built && referenceErrors == 0 ? 1 : 0;
	}
}
