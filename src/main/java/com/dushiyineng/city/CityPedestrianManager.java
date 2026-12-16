package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcService;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 城市氛围行人。只在有玩家的城市区块附近维持少量平民，不把他们做成永久任务 NPC。
 * 参考 BleedZone7 的 PedestrianManager：有玩家才生成、离玩家过远回收、总数量有上限。
 *
 * <p>行人不是原地闲逛：每个行人从道路图节点出发，按连续的交叉口路线行走；
 * 到达路线终点后从当前节点重新抽一条路线。这样他们始终沿街道移动，而不是穿楼。
 */
public final class CityPedestrianManager {
	/** 玩家附近维持的行人上限。18 在 2 公里见方的城市里约等于空城，提到 48 才有街面感。 */
	public static final int PEDESTRIAN_CAP = 48;
	/** 每轮最多补几个，避免一帧内刷满整条街。 */
	private static final int SPAWN_PER_PASS = 3;
	private static final double DESPAWN_SQR = 96.0 * 96.0;
	private static final List<ResourceLocation> TYPES = List.of(
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_a"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_b"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_c"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_d"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_e"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_f"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_g"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_h"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_i"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_j"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_k"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_l"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_m"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_n"),
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_walker_o"));
	private static final Map<UUID, RouteState> ROUTES = new ConcurrentHashMap<>();

	private static final class RouteState {
		private final List<BlockPos> nodes;
		private int index;
		private long sinceProgress;

		private RouteState(List<BlockPos> nodes) {
			this.nodes = nodes;
			this.index = 0;
			this.sinceProgress = 0L;
		}

		private BlockPos current() {
			return nodes.get(Math.min(index, nodes.size() - 1));
		}

		private void advance() {
			index++;
			sinceProgress = 0L;
		}
	}

	private CityPedestrianManager() {
	}

	public static void tick(ServerLevel city) {
		if (city.players().isEmpty()) {
			return;
		}
		if (city.getGameTime() % 20L == 0L) {
			tickRoutes(city);
		}
		if (city.getGameTime() % 40L != 0L) {
			return;
		}
		List<DshNpcEntity> pedestrians = city.getEntitiesOfClass(DshNpcEntity.class,
				new AABB(-1150.0, 0.0, -1150.0, 1150.0, 256.0, 1150.0),
				entity -> isCityWalker(entity.definitionId()));
		// 离玩家太远/超过上限的回收，防止城市人口无限堆积。
		for (DshNpcEntity pedestrian : pedestrians) {
			double nearest = nearestPlayerSqr(city, pedestrian.position());
			if (nearest > DESPAWN_SQR || pedestrians.size() > PEDESTRIAN_CAP) {
				ROUTES.remove(pedestrian.getUUID());
				pedestrian.discard();
			}
		}
		int room = PEDESTRIAN_CAP - pedestrians.size();
		if (room <= 0) {
			return;
		}
		int budget = Math.min(SPAWN_PER_PASS, room);
		for (int i = 0; i < budget; i++) {
			if (!spawnOne(city)) {
				break;
			}
		}
	}

	/** 在随机玩家附近的道路节点上放一个行人。 */
	private static boolean spawnOne(ServerLevel city) {
		ServerPlayer player = city.players().get(city.random.nextInt(city.players().size()));
		ResourceLocation type = TYPES.get(city.random.nextInt(TYPES.size()));
		List<BlockPos> nodes = CityRoadGraph.nodesNear(player.position(), 180.0);
		if (nodes.isEmpty()) {
			return false;
		}
		for (int attempt = 0; attempt < 12 && !nodes.isEmpty(); attempt++) {
			BlockPos spawn = nodes.get(city.random.nextInt(nodes.size()));
			if (spawn.distToCenterSqr(player.getX(), player.getY(), player.getZ()) < 64.0
					|| !city.isLoaded(spawn) || !standable(city, spawn)) {
				continue;
			}
			Vec3 pos = new Vec3(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
			DshNpcEntity walker = NpcService.spawn(city, type, pos,
					city.random.nextFloat() * 360.0F);
			if (walker != null) {
				ROUTES.put(walker.getUUID(), new RouteState(
						CityRoadGraph.route(spawn, city.random, 5 + city.random.nextInt(4))));
				return true;
			}
		}
		return false;
	}

	public static int pedestrianCap() {
		return PEDESTRIAN_CAP;
	}

	private static void tickRoutes(ServerLevel city) {
		Iterator<Map.Entry<UUID, RouteState>> iterator = ROUTES.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, RouteState> entry = iterator.next();
			if (!(city.getEntity(entry.getKey()) instanceof DshNpcEntity walker) || !walker.isAlive()) {
				iterator.remove();
				continue;
			}
			RouteState route = entry.getValue();
			route.sinceProgress += 20L;
			if (!walker.getNavigation().isDone()) {
				// 卡在方块上/被门挡住时不要永久停在原地，换下一个节点。
				if (route.sinceProgress < 260L) {
					continue;
				}
				walker.getNavigation().stop();
			}
			route.advance();
			if (route.index >= route.nodes.size() - 1) {
				BlockPos end = route.current();
				route = new RouteState(CityRoadGraph.route(end, walker.getRandom(),
						5 + walker.getRandom().nextInt(4)));
				entry.setValue(route);
			}
			BlockPos next = route.nodes.get(route.index);
			if (!city.isLoaded(next)) {
				route.sinceProgress = 0L;
				continue;
			}
			walker.getNavigation().moveTo(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, 0.6);
			walker.getLookControl().setLookAt(next.getX() + 0.5, next.getY() + 1.0,
					next.getZ() + 0.5, 15.0F, 15.0F);
		}
	}

	public static boolean isCityWalker(ResourceLocation id) {
		return id != null && id.getPath().startsWith("city_walker_");
	}

	private static boolean standable(ServerLevel city, BlockPos pos) {
		BlockPos below = pos.below();
		return !city.getBlockState(below).isAir()
				&& city.getBlockState(below).isSolid()
				&& city.getBlockState(pos).isAir()
				&& city.getBlockState(pos.above()).isAir();
	}

	private static double nearestPlayerSqr(ServerLevel city, Vec3 position) {
		double nearest = Double.MAX_VALUE;
		for (ServerPlayer player : city.players()) {
			nearest = Math.min(nearest, player.position().distanceToSqr(position));
		}
		return nearest;
	}
}
