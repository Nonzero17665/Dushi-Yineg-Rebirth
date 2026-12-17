package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcService;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.enemy.EnemyService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 城市维度/入口/锚点的服务。
 *
 * <p>城市核心城第一次进入时搭建；NPC 锚点由本服务负责“缺失才补”，
 * 不直接把实体塞进结构生成流程，避免区块重载后重复生成。
 */
public final class CityService {
	public static final ResourceKey<Level> CITY_KEY = ResourceKey.create(Registries.DIMENSION,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city"));
	public static final Vec3 CITY_SPAWN = new Vec3(0.5, CityBuilder.GROUND_Y + 1.0, 20.5);

	private static final List<Anchor> ANCHORS = List.of(
			// 管理局总部（中央车站 · 枢纽新城西侧）
			new Anchor("bureau_receptionist", new Vec3(342.5, 65.0, -701.5), false, 180.0F),
			new Anchor("bureau_quartermaster", new Vec3(360.5, 65.0, -701.5), false, 180.0F),
			new Anchor("bureau_captain", new Vec3(354.5, 65.0, -703.5), false, 180.0F),
			new Anchor("bureau_envoy", new Vec3(338.5, 65.0, -701.5), false, 180.0F),
			// 学园都市大学（学园城）
			new Anchor("school_instructor", new Vec3(-729.5, 65.0, -629.5), false, 180.0F),
			// 河埠市场（老城）
			new Anchor("black_market_broker", new Vec3(-317.5, 65.0, 270.5), false, 180.0F),
			// 梧桐里 · 梧桐商店街
			new Anchor("street_vendor", new Vec3(-83.5, 65.0, 754.5), false, 180.0F),
			// 市民广场（中央公园北）
			new Anchor("bureau_guard", new Vec3(-105.5, 65.0, -232.5), false, 180.0F),
			new Anchor("assessment_officer", new Vec3(-97.5, 65.0, -232.5), false, 180.0F),
			new Anchor("rift_guide", new Vec3(-89.5, 65.0, -232.5), false, 180.0F),
			// 中心医院（中央公园北侧）
			new Anchor("hospital_doctor", new Vec3(274.5, 65.0, -421.5), false, 180.0F),
			// 市立图书馆 · 博物馆（文化区）
			new Anchor("library_keeper", new Vec3(226.5, 65.0, -149.5), false, 180.0F),
			// 学园都市银行（云湾 CBD）
			new Anchor("bank_teller", new Vec3(644.5, 65.0, -245.5), false, 180.0F),
			// 蓝马商城（云湾 CBD）
			new Anchor("mall_clerk", new Vec3(381.5, 65.0, -87.5), false, 180.0F),
			// 公交总站（中央车站西）
			new Anchor("bus_driver", new Vec3(269.0, 65.0, -605.0), false, 180.0F),
			// 中央车站 · 地铁站厅
			new Anchor("subway_attendant", new Vec3(252.5, 65.0, -661.5), false, 180.0F),
			// 旧城废墟（河埠东）
			new Anchor("wild_thug_e", new Vec3(65.0, 65.0, 493.0), true, 180.0F),
			new Anchor("electric_d", new Vec3(163.0, 65.0, 453.0), true, 180.0F),
			new Anchor("gale_c", new Vec3(229.0, 65.0, 493.0), true, 180.0F),
			// 十二景讲解员 / 工作人员
			new Anchor("clock_guide", new Vec3(-533.5, 65.0, 434.5), false, 180.0F),
			new Anchor("gym_coach", new Vec3(-787.5, 65.0, -509.5), false, 180.0F),
			new Anchor("expo_host", new Vec3(558.5, 65.0, 464.5), false, 180.0F),
			new Anchor("tv_host", new Vec3(658.5, 65.0, 54.5), false, 180.0F),
			new Anchor("observatory_guide", new Vec3(-737.5, 65.0, -103.5), false, 180.0F),
			new Anchor("institute_researcher", new Vec3(-773.5, 65.0, -249.5), false, 180.0F),
			new Anchor("health_nurse", new Vec3(-157.5, 65.0, 758.5), false, 180.0F),
			new Anchor("hub_attendant", new Vec3(161.5, 65.0, -501.5), false, 180.0F),
			new Anchor("forest_ranger", new Vec3(-120.5, 65.0, -234.5), false, 180.0F),
			new Anchor("gate_guard", new Vec3(-358.5, 65.0, -292.5), false, 180.0F));

	/** key -> 下一次允许补生成的时间。只在本次服务器运行内有效。 */
	private static final Map<String, Long> RESPAWN_AT = new ConcurrentHashMap<>();
	private static boolean gateChecked;
	private static MinecraftServer gateOwner;

	private CityService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(CityService::tickServer);
		ZoneAccessService.init();
	}

	private static void tickServer(MinecraftServer server) {
		// 单人游戏切换/新建世界时，integrated server 进程不重启，静态 boolean 会残留为 true，
		// 导致新世界不再生成入口。这里按 server 实例重置一次。
		if (gateOwner != server) {
			gateOwner = server;
			gateChecked = false;
		}
		if (!gateChecked && server.getTickCount() >= 40) {
			gateChecked = true;
			ensureOverworldGate(server);
		}
		ServerLevel city = server.getLevel(CITY_KEY);
		if (city != null) {
			tickLevel(city);
			CityPedestrianManager.tick(city);
			CityTransitService.tick(city);
			CityTransitVehicleService.tick(city);
		}
	}

	public static void build(ServerLevel city) {
		ensureBuilt(city);
	}

	public static void rebuildOverworldGate(MinecraftServer server) {
		ensureOverworldGate(server);
	}

	public static boolean enter(ServerPlayer player) {
		MinecraftServer server = player.getServer();
		if (server == null) {
			return false;
		}
		ServerLevel city = server.getLevel(CITY_KEY);
		if (city == null) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
					"城市维度没有加载，请检查 data/dushiyineng/dimension/city.json"));
			return false;
		}
		ensureBuilt(city);
		player.teleportTo(city, CITY_SPAWN.x, CITY_SPAWN.y, CITY_SPAWN.z, 180.0F, 0.0F);
		// 传送后玩家附近的区块已加载，立刻补一次锚点，避免进城先看到空城。
		ensureAnchors(city, true);
		CityTransitService.ensureStops(city);
		return true;
	}

	public static boolean leave(ServerPlayer player) {
		MinecraftServer server = player.getServer();
		if (server == null) {
			return false;
		}
		ServerLevel overworld = server.overworld();
		BlockPos spawn = overworld.getSharedSpawnPos();
		int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		player.teleportTo(overworld, spawn.getX() + 0.5, y + 1.0, spawn.getZ() + 0.5, 0.0F, 0.0F);
		return true;
	}

	private static void ensureBuilt(ServerLevel city) {
		// 城市由 CityGridFeature 在区块生成阶段搭建；这里只检查锚点。
		// 保留 CityBuilder.isBuilt 作为调试/旧存档判断，不再在进入时摆整城。
		if (!CityBuilder.isBuilt(city)) {
			Dushiyineng.LOGGER.debug("[city] 城市中心区块尚未生成，等待区块加载");
		}
		ensureAnchors(city, false);
	}

	private static void tickLevel(ServerLevel city) {
		if (city.getGameTime() % 100L != 0L) {
			return;
		}
		ensureAnchors(city, false);
	}

	private static void ensureAnchors(ServerLevel city, boolean immediate) {
		long now = city.getGameTime();
		for (Anchor anchor : ANCHORS) {
			if (!city.isLoaded(BlockPos.containing(anchor.position()))) {
				continue;
			}
			String key = anchor.definition() + "@" + anchor.position();
			if (findAnchor(city, anchor)) {
				RESPAWN_AT.remove(key);
				continue;
			}
			Long due = RESPAWN_AT.get(key);
			if (immediate) {
				spawnAnchor(city, anchor);
				RESPAWN_AT.remove(key);
			} else if (due == null) {
				// 第一次发现缺失：给玩家一个短暂的“被击倒后撤离”窗口。
				RESPAWN_AT.put(key, now + 200L);
			} else if (now >= due) {
				spawnAnchor(city, anchor);
				RESPAWN_AT.remove(key);
			}
		}
	}

	private static boolean findAnchor(ServerLevel city, Anchor anchor) {
		AABB box = new AABB(anchor.position(), anchor.position()).inflate(10.0);
		if (anchor.enemy()) {
			return city.getEntitiesOfClass(DshHostileNpcEntity.class, box).stream()
					.anyMatch(entity -> anchor.definition().equals(
							entity.enemyDefinitionId() == null ? "" : entity.enemyDefinitionId().getPath()));
		}
		return city.getEntitiesOfClass(DshNpcEntity.class, box).stream()
				.anyMatch(entity -> anchor.definition().equals(
						entity.definitionId() == null ? "" : entity.definitionId().getPath()));
	}

	private static void spawnAnchor(ServerLevel city, Anchor anchor) {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, anchor.definition());
		if (anchor.enemy()) {
			EnemyService.spawn(city, id, anchor.position(), anchor.yaw());
		} else {
			NpcService.spawn(city, id, anchor.position(), anchor.yaw());
		}
	}

	/** 主世界出生点旁的城市入口。只搭入口，不在主世界生成整座城市。 */
	private static void ensureOverworldGate(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		BlockPos spawn = overworld.getSharedSpawnPos();
		int x = spawn.getX() + 8;
		int z = spawn.getZ() + 4;
		int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (overworld.getBlockState(new BlockPos(x, y, z)).is(
				net.minecraft.world.level.block.Blocks.LODESTONE)) {
			return;
		}
		// 先清出一个小平台，防止门框卡在树/草里。
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				overworld.setBlock(new BlockPos(x + dx, y - 1, z + dz),
						net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 3);
			}
		}
		CityBuilder.buildGate(overworld, x, y, z);
		Dushiyineng.LOGGER.info("[city] 主世界入口已生成：{}, {}, {}", x, y, z);
	}

	public static List<String> info(ServerLevel city) {
		List<String> lines = new ArrayList<>();
		lines.add("城市维度：" + CITY_KEY.location());
		BayfrontPlan plan = BayfrontPlan.get();
		lines.add("湾岸蓝图：建筑 " + plan.buildings().size() + " 栋 · 12 景 + 3 座副塔 · 9 片区");
		lines.add("蓝绿空间：" + String.format(java.util.Locale.ROOT, "%.2f",
				(plan.count(BayfrontPlan.S_WATER) + plan.count(BayfrontPlan.S_BRIDGE)
						+ plan.count(BayfrontPlan.S_BRIDGE_RAIL) + plan.count(BayfrontPlan.S_PARK))
						* 100.0 / ((long) BayfrontPlan.SIZE * BayfrontPlan.SIZE))
				+ "%（含 16 格翡翠绿环、68 格环城林带、88 个口袋公园）");
		lines.add("锚点：" + ANCHORS.size());
		lines.add("城市出生点：" + CITY_SPAWN);
		lines.add("港区：潮汐湾客运码头 · 港区岸桥 · 集装箱堆场");
		lines.add("公交/地铁/电车：" + CityTransitService.lines().size() + " 个站点（4 条线）");
		lines.add("旧城区事件：" + OldTownEventService.activeCount() + " 个进行中");
		return lines;
	}

	private record Anchor(String definition, Vec3 position, boolean enemy, float yaw) {
	}
}
