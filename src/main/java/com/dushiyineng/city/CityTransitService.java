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
 * 城市公交/地铁的最小可用线路。
 *
 * <p>每个站点是一个可右键的 transit 方块；右键按线路顺序前往下一站。
 * 这是“真实运营线路”的服务器端骨架，后续可以把方块换成公交站/地铁闸机模型，
 * 并加候车时间、票价、车辆实体。
 */
public final class CityTransitService {
	private record Stop(String line, String label, Vec3 pos, boolean shelter) {
	}

	private static final List<Stop> STOPS = List.of(
			// 公交环线
			new Stop("公交 1 号线", "公交总站", new Vec3(69.5, 65.0, 185.5), false),
			new Stop("公交 1 号线", "中央广场", new Vec3(32.5, 65.0, 30.5), true),
			new Stop("公交 1 号线", "蓝马商城", new Vec3(641.5, 65.0, -128.5), false),
			new Stop("公交 1 号线", "中心医院", new Vec3(324.5, 65.0, -585.5), false),
			new Stop("公交 1 号线", "学院", new Vec3(-571.5, 65.0, -201.5), false),
			new Stop("公交 1 号线", "住宅区", new Vec3(-187.5, 65.0, 438.5), false),
			// 地铁线
			new Stop("地铁 1 号线", "地铁入口", new Vec3(325.5, 65.0, 185.5), false),
			new Stop("地铁 1 号线", "中央广场", new Vec3(40.5, 65.0, 30.5), true),
			new Stop("地铁 1 号线", "旧城区站", new Vec3(451.5, 65.0, 834.5), false),
			new Stop("地铁 1 号线", "银行站", new Vec3(-571.5, 65.0, -585.5), false));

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
