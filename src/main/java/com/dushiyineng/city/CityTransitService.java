package com.dushiyineng.city;

import com.dushiyineng.block.DshBlocks;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 湾岸都心（v2）的公交 / 地铁 / 观光电车线路。
 *
 * <p>线路与站点按 design/city-map-v2-proposal.md：
 * M1 学园线 / M2 中央线 / M3 湾环线 / T1 滨海观光电车。
 * 每个站点是一个可右键的 transit 方块；右键按线路顺序前往下一站。
 * 站位会在蓝图里自动吸附到最近的可走地面（人行道 / 广场 / 公园步道），
 * 不会落在建筑或水里。
 */
public final class CityTransitService {
	private record Stop(String line, String label, Vec3 pos, boolean shelter) {
	}

	private static final List<Stop> STOPS = buildStops();

	private static Stop stop(String line, String label, double x, double z, boolean shelter) {
		// 站位只吸附到 roadside（人行道/路面/桥面）：公园小径等孤立地面会让车辆线路断开。
		int[] snapped = BayfrontPlan.get().nearestRoadside((int) Math.round(x), (int) Math.round(z), 300);
		if (snapped == null) {
			return new Stop(line, label, new Vec3(x, 65.0, z), shelter);
		}
		return new Stop(line, label, new Vec3(snapped[0] + 0.5, 65.0, snapped[1] + 0.5), shelter);
	}

	private static List<Stop> buildStops() {
		List<Stop> stops = new java.util.ArrayList<>();
		// M1 学园线：中央车站 — 市民中心 — 中央公园 — 云湾站 — 星海广场 — 国际会展 — 潮汐湾
		stops.add(stop("M1 学园线", "中央车站", 251, -702, true));
		stops.add(stop("M1 学园线", "市民中心", 60, -300, false));
		stops.add(stop("M1 学园线", "中央公园", -100, -110, true));
		stops.add(stop("M1 学园线", "云湾站", 480, -80, false));
		stops.add(stop("M1 学园线", "星海广场", 600, 300, false));
		stops.add(stop("M1 学园线", "国际会展", 556, 474, true));
		stops.add(stop("M1 学园线", "潮汐湾", 600, 830, true));
		// M2 中央线：学园城北 — 学园城 — 中央车站 — 学园大道 — 中央公园南 — 河埠 — 梧桐里 — 南城
		stops.add(stop("M2 中央线", "学园城北", -640, -880, false));
		stops.add(stop("M2 中央线", "学园城", -728, -620, true));
		stops.add(stop("M2 中央线", "中央车站", 251, -702, true));
		stops.add(stop("M2 中央线", "学园大道", 190, -300, false));
		stops.add(stop("M2 中央线", "中央公园南", 190, 60, false));
		stops.add(stop("M2 中央线", "河埠", -420, 360, false));
		stops.add(stop("M2 中央线", "梧桐里", 60, 800, true));
		stops.add(stop("M2 中央线", "南城", 60, 980, false));
		// M3 湾环线：中央车站 — 学园城 — 光子谷 — 河埠 — 梧桐里西 — 梧桐里 — 潮汐湾 — 国际会展 — 星海广场 — 云湾站 — 中央车站
		stops.add(stop("M3 湾环线", "中央车站", 251, -702, true));
		stops.add(stop("M3 湾环线", "学园城", -728, -620, true));
		stops.add(stop("M3 湾环线", "光子谷", -600, -80, false));
		stops.add(stop("M3 湾环线", "河埠", -420, 360, false));
		stops.add(stop("M3 湾环线", "梧桐里西", -420, 800, false));
		stops.add(stop("M3 湾环线", "梧桐里", 60, 800, true));
		stops.add(stop("M3 湾环线", "潮汐湾", 600, 830, true));
		stops.add(stop("M3 湾环线", "国际会展", 556, 474, true));
		stops.add(stop("M3 湾环线", "星海广场", 600, 300, false));
		stops.add(stop("M3 湾环线", "云湾站", 480, -80, false));
		// T1 滨海观光电车：滨海公园北 — 星海广场 — 游艇码头 — 国际会展 — 渔人码头 — 潮汐湾
		stops.add(stop("T1 滨海观光电车", "滨海公园北", 642, 150, false));
		stops.add(stop("T1 滨海观光电车", "星海广场", 600, 300, false));
		stops.add(stop("T1 滨海观光电车", "游艇码头", 682, 388, false));
		stops.add(stop("T1 滨海观光电车", "国际会展", 556, 474, true));
		stops.add(stop("T1 滨海观光电车", "渔人码头", 560, 640, false));
		stops.add(stop("T1 滨海观光电车", "潮汐湾", 600, 830, true));
		return java.util.List.copyOf(stops);
	}

	private static final Map<UUID, Long> COOLDOWN = new ConcurrentHashMap<>();

	private CityTransitService() {
	}

	public static void tick(ServerLevel city) {
		if (city.getGameTime() % 100L != 0L) {
			return;
		}
		ensureStops(city);
	}

	public static void ensureStops(ServerLevel city) {
		for (Stop stop : STOPS) {
			BlockPos pos = BlockPos.containing(stop.pos());
			if (!city.isLoaded(pos)) {
				continue;
			}
			if (!city.getBlockState(pos).is(DshBlocks.CITY_TRANSIT)) {
				city.setBlock(pos, DshBlocks.CITY_TRANSIT.defaultBlockState(),
						net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
			}
			if (stop.shelter()) {
				buildShelter(city, pos);
			}
		}
	}

	private static void buildShelter(ServerLevel city, BlockPos center) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				city.setBlock(center.offset(dx, 3, dz),
						net.minecraft.world.level.block.Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(),
						net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
			}
		}
		for (int dx : new int[]{-2, 2}) {
			for (int dz : new int[]{-2, 2}) {
				for (int y = 0; y < 3; y++) {
					city.setBlock(center.offset(dx, y, dz),
							net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
							net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
				}
			}
		}
		for (int dx : new int[]{-2, 2}) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int y = 1; y <= 2; y++) {
					city.setBlock(center.offset(dx, y, dz),
							net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(),
							net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
				}
			}
		}
		city.setBlock(center.above(2),
				net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState(),
				net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
	}

	public static void ride(ServerPlayer player, BlockPos clicked) {
		ServerLevel level = player.serverLevel();
		long now = level.getGameTime();
		long last = COOLDOWN.getOrDefault(player.getUUID(), -100L);
		if (now - last < 20L) {
			return;
		}
		Stop current = null;
		for (Stop stop : STOPS) {
			if (BlockPos.containing(stop.pos()).equals(clicked)) {
				current = stop;
				break;
			}
		}
		if (current == null) {
			return;
		}
		int index = STOPS.indexOf(current);
		int nextIndex = index;
		for (int i = 0; i < STOPS.size(); i++) {
			int candidate = (index + i + 1) % STOPS.size();
			if (STOPS.get(candidate).line().equals(current.line())) {
				nextIndex = candidate;
				break;
			}
		}
		Stop next = STOPS.get(nextIndex);
		COOLDOWN.put(player.getUUID(), now);
		player.teleportTo(level, next.pos().x, next.pos().y, next.pos().z,
				player.getYRot(), player.getXRot());
		player.displayClientMessage(Component.literal(current.line() + " → " + next.label()), true);
	}

	public static List<String> lines() {
		return STOPS.stream().map(stop -> stop.line() + " · " + stop.label()).toList();
	}

	public static List<Vec3> linePositions(String line) {
		return STOPS.stream().filter(stop -> stop.line().equals(line))
				.map(Stop::pos).toList();
	}
}
