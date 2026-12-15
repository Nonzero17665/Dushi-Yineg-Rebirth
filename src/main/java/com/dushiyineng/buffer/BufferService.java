package com.dushiyineng.buffer;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.city.CityBuilder;
import com.dushiyineng.city.CityService;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 缓冲区裂隙与安全区侵蚀。
 *
 * <p>三条循环：
 * <ol>
 *   <li><b>渗出口</b>：每隔 {@code interval_seconds} 在一个方向上开一道裂隙，涌出几波异常体；</li>
 *   <li><b>压力</b>：裂隙里的活体越多，该方向压力涨得越快；清掉就回落；</li>
 *   <li><b>侵蚀</b>：压力越过阈值，该方向冲击安全区边界。守住 → 压力清零 + 声望；
 *       守不住 → 压力减半并记一次"设施停摆"，下一次还得接着打。</li>
 * </ol>
 *
 * <p>为什么按方向算压力而不是全局一个数：玩家可以"守住北面、放掉东面"，
 * 让防守有取舍。全局一个数就变成纯刷怪计时器。
 */
public final class BufferService {
	/** 每个方向一条压力线 + 裂缝状态。 */
	private static final Map<String, DirectionState> DIRECTIONS = new LinkedHashMap<>();
	private static long nextRiftAt;
	private static boolean loadedOnce;

	private static final class DirectionState {
		private final String name;
		private final BufferConfig.Site site;
		private int pressure;
		/** 当前裂隙剩余 tick；0 = 没开。 */
		private long riftUntil;
		/** 裂缝里的活体。 */
		private final List<UUID> riftEnemies = new ArrayList<>();
		/** 防御事件：>0 表示正在防守，值是截止时间。 */
		private long defenseUntil;
		private final List<UUID> defenseEnemies = new ArrayList<>();

		private DirectionState(String name, BufferConfig.Site site) {
			this.name = name;
			this.site = site;
		}

		private boolean rifting(long now) {
			return riftUntil > now;
		}

		private boolean defending(long now) {
			return defenseUntil > now;
		}
	}

	private BufferService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(BufferService::tick);
		// 死怪立刻从"活体"里摘掉，压力才能在玩家清场的那一刻开始回落。
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity instanceof DshHostileNpcEntity)) {
				return;
			}
			for (DirectionState state : DIRECTIONS.values()) {
				state.riftEnemies.remove(entity.getUUID());
				state.defenseEnemies.remove(entity.getUUID());
			}
		});
	}

	/** 进入城市维度时初始化。放在 service 里而不是 CityService，避免两处各维护一份。 */
	private static void ensureLoaded(ServerLevel city) {
		BufferConfig config = BufferTable.get().config();
		if (config == null) {
			return;
		}
		boolean sameSites = DIRECTIONS.size() == config.sites().size();
		if (loadedOnce && sameSites) {
			return;
		}
		DIRECTIONS.clear();
		for (BufferConfig.Site site : config.sites()) {
			DIRECTIONS.put(site.name(), new DirectionState(site.name(), site));
		}
		nextRiftAt = city.getGameTime() + config.intervalSeconds() * 20L;
		loadedOnce = true;
		Dushiyineng.LOGGER.info("[buffer] 初始化 {} 个方向，下一次裂隙 {} 秒后",
				DIRECTIONS.size(), config.intervalSeconds());
	}

	private static void tick(net.minecraft.server.MinecraftServer server) {
		ServerLevel city = server.getLevel(CityService.CITY_KEY);
		if (city == null) {
			return;
		}
		BufferConfig config = BufferTable.get().config();
		if (config == null) {
			return;
		}
		ensureLoaded(city);
		long now = city.getGameTime();

		// 周期性开裂隙
		if (now >= nextRiftAt && !DIRECTIONS.isEmpty()) {
			nextRiftAt = now + config.intervalSeconds() * 20L;
			openRift(city, config, now);
		}

		for (DirectionState state : DIRECTIONS.values()) {
			tickRift(city, config, state, now);
			tickDefense(city, config, state, now);
			accumulate(city, config, state, now);
		}
	}

	/** 开一道裂隙：挑一个当前没开、也没在防守的方向。 */
	private static void openRift(ServerLevel city, BufferConfig config, long now) {
		List<DirectionState> candidates = new ArrayList<>();
		for (DirectionState state : DIRECTIONS.values()) {
			if (!state.rifting(now) && !state.defending(now)) {
				candidates.add(state);
			}
		}
		if (candidates.isEmpty()) {
			return;
		}
		DirectionState state = candidates.get(city.getRandom().nextInt(candidates.size()));
		state.riftUntil = now + config.riftDurationSeconds() * 20L;
		state.riftEnemies.clear();
		spawnSet(city, config.riftEnemies(), state.site, state.riftEnemies, null);
		city.sendParticles(ParticleTypes.REVERSE_PORTAL, state.site.x(), state.site.y() + 1.0,
				state.site.z(), 40, 2.5, 2.0, 2.5, 0.04);
		broadcast(city, state.name + "出现裂隙。清掉它，别让它渗进来。", SoundEvents.SCULK_SHRIEKER_SHRIEK);
		Dushiyineng.LOGGER.info("[buffer] {} 裂隙开启（{} 只）", state.name, state.riftEnemies.size());
	}

	private static void tickRift(ServerLevel city, BufferConfig config, DirectionState state, long now) {
		if (!state.rifting(now)) {
			if (state.riftUntil > 0 && !state.rifting(now)) {
				state.riftUntil = 0;
			}
			return;
		}
		state.riftEnemies.removeIf(id -> {
			var entity = city.getEntity(id);
			return entity == null || !entity.isAlive();
		});
		if (now % 20 == 0) {
			city.sendParticles(ParticleTypes.PORTAL, state.site.x(), state.site.y() + 1.0,
					state.site.z(), 8, 2.0, 1.2, 2.0, 0.03);
		}
	}

	/** 压力累积：活着的裂隙敌人 + 防守波次，每 40 tick 结一次。 */
	private static void accumulate(ServerLevel city, BufferConfig config, DirectionState state, long now) {
		if (now % 40 != 0) {
			return;
		}
		int alive = 0;
		for (UUID id : state.riftEnemies) {
			var entity = city.getEntity(id);
			if (entity != null && entity.isAlive()) {
				alive++;
			}
		}
		if (alive > 0) {
			state.pressure = Math.min(200, state.pressure + config.pressurePerEnemy() * alive);
		} else if (!state.defending(now) && state.pressure > 0) {
			// 玩家清场后自然回落；回得比涨得慢，清剿才"值得做"。
			state.pressure = Math.max(0, state.pressure - 1);
		}
		if (state.pressure >= config.pressureThreshold() && !state.defending(now) && !state.rifting(now)) {
			startDefense(city, config, state, now);
		}
	}

	private static void startDefense(ServerLevel city, BufferConfig config, DirectionState state, long now) {
		state.defenseUntil = now + config.defenseSeconds() * 20L;
		state.defenseEnemies.clear();
		spawnSet(city, config.defenseEnemies(), state.site, state.defenseEnemies, null);
		broadcast(city, "安全区侵蚀：" + state.name + "防线被冲击，守住 " + config.defenseSeconds() + " 秒。",
				SoundEvents.RAID_HORN.value());
		Dushiyineng.LOGGER.info("[buffer] {} 侵蚀开始（压力 {}）", state.name, state.pressure);
	}

	private static void tickDefense(ServerLevel city, BufferConfig config, DirectionState state, long now) {
		if (!state.defending(now)) {
			return;
		}
		state.defenseEnemies.removeIf(id -> {
			var entity = city.getEntity(id);
			return entity == null || !entity.isAlive();
		});
		boolean cleared = state.defenseEnemies.isEmpty();
		if (cleared) {
			state.defenseUntil = 0;
			state.pressure = 0;
			for (ServerPlayer player : city.players()) {
				FactionService.addReputation(player, "bureau", config.rewardReputation());
				player.displayClientMessage(Component.literal(
						state.name + "防线守住。管理局记了一笔。"), false);
			}
			city.playSound(null, state.site.x(), state.site.y(), state.site.z(),
					SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.0F);
			Dushiyineng.LOGGER.info("[buffer] {} 防守成功", state.name);
			return;
		}
		if (now >= state.defenseUntil) {
			state.defenseUntil = 0;
			state.pressure = Math.max(0, state.pressure / 2);
			for (ServerPlayer player : city.players()) {
				player.displayClientMessage(Component.literal(
						state.name + "没守住。设施暂时停摆，压力还在。"), false);
			}
			city.playSound(null, state.site.x(), state.site.y(), state.site.z(),
					SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 0.5F, 0.7F);
			Dushiyineng.LOGGER.info("[buffer] {} 防守失败，压力减半至 {}", state.name, state.pressure);
		}
	}

	private static void spawnSet(ServerLevel city, List<String> ids, BufferConfig.Site site,
			List<UUID> tracker, ServerPlayer target) {
		for (int i = 0; i < ids.size(); i++) {
			ResourceLocation id = ids.get(i).contains(":")
					? ResourceLocation.tryParse(ids.get(i))
					: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, ids.get(i));
			if (id == null) {
				continue;
			}
			BlockPos pos = findGround(city, (int) site.x() + i * 3 - ids.size(), (int) site.z());
			if (pos == null) {
				continue;
			}
			DshHostileNpcEntity enemy = EnemyService.spawn(city, id,
					new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5),
					city.getRandom().nextFloat() * 360.0F);
			if (enemy == null) {
				continue;
			}
			if (target != null) {
				enemy.setTarget(target);
			}
			tracker.add(enemy.getUUID());
		}
	}

	private static BlockPos findGround(ServerLevel city, int x, int z) {
		for (int offset = 0; offset < 8; offset++) {
			BlockPos feet = new BlockPos(x, CityBuilder.GROUND_Y + 1 + offset, z);
			BlockPos below = feet.below();
			if (city.getBlockState(below).isSolid() && city.getBlockState(feet).isAir()
					&& city.getBlockState(feet.above()).isAir()) {
				return feet;
			}
		}
		return null;
	}

	private static void broadcast(ServerLevel city, String message, net.minecraft.sounds.SoundEvent sound) {
		for (ServerPlayer player : city.players()) {
			player.displayClientMessage(Component.literal(message), false);
			player.playNotifySound(sound, SoundSource.HOSTILE, 0.8F, 0.9F);
		}
	}

	// ------------------------------------------------------------------
	// 对外：命令/自测
	// ------------------------------------------------------------------

	public static List<String> status() {
		List<String> lines = new ArrayList<>();
		BufferConfig config = BufferTable.get().config();
		if (config == null) {
			lines.add("缓冲区配置未加载（data/dushiyineng/buffer/rift.json）");
			return lines;
		}
		lines.add("方向 " + DIRECTIONS.size() + " 个，阈值 " + config.pressureThreshold());
		for (DirectionState state : DIRECTIONS.values()) {
			lines.add(String.format("%s：压力 %d/%d%s%s", state.name, state.pressure,
					config.pressureThreshold(),
					state.rifting(0) ? "" : "",
					state.defending(0) ? "（防守中）" : ""));
			}
		return lines;
	}

	/** 立刻开一道裂隙（命令用）。 */
	public static boolean forceRift(ServerLevel city) {
		BufferConfig config = BufferTable.get().config();
		if (config == null) {
			return false;
		}
		ensureLoaded(city);
		openRift(city, config, city.getGameTime());
		return true;
	}

	/** 直接给某个方向加压（命令/自测用）。 */
	public static boolean addPressure(String direction, int amount) {
		DirectionState state = DIRECTIONS.get(direction);
		if (state == null) {
			return false;
		}
		state.pressure = Math.max(0, Math.min(200, state.pressure + amount));
		return true;
	}

	/** 服务端自测：配置可读、方向齐、增减压可用。 */
	public static int selftest() {
		BufferConfig config = BufferTable.get().config();
		boolean configOk = config != null && !config.sites().isEmpty();
		if (!configOk) {
			Dushiyineng.LOGGER.warn("[buffer-test] 配置不可用");
			return 0;
		}
		// 不依赖世界生成：直接用配置里的站点造方向状态，验证压力模型。
		DIRECTIONS.clear();
		for (BufferConfig.Site site : config.sites()) {
			DIRECTIONS.put(site.name(), new DirectionState(site.name(), site));
		}
		String first = config.sites().get(0).name();
		boolean addOk = addPressure(first, config.pressureThreshold());
		boolean clampOk = DIRECTIONS.get(first).pressure >= config.pressureThreshold();
		addPressure(first, -9999);
		boolean decayOk = DIRECTIONS.get(first).pressure == 0;
		Dushiyineng.LOGGER.info("[buffer-test] 方向={} 加压={} 钳制={} 回落={}",
				DIRECTIONS.size(), addOk, clampOk, decayOk);
		loadedOnce = false;
		return addOk && clampOk && decayOk ? 1 : 0;
	}
}
