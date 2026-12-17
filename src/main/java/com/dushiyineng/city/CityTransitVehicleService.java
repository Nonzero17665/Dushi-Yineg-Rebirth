package com.dushiyineng.city;

import com.dushiyineng.block.DshBlocks;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 城市公交/地铁车辆。车辆不是传送 NPC：它沿道路图生成的路径连续移动，
 * 用原版 BlockDisplay 显示，避免额外实体渲染依赖。
 *
 * <p>玩家仍然右键站牌乘车；车辆的存在是城市生活层，不参与乘车判定。
 * 同一条线路投放多辆，错开初始节点，路面才不会只有一辆孤车。
 */
public final class CityTransitVehicleService {
	private static final String BUS_LINE = "M1 学园线";
	private static final String TRAIN_LINE = "M3 湾环线";
	private static final String BUS_TAG = "dsh_city_bus";
	private static final String TRAIN_TAG = "dsh_city_train";
	private static final int BUS_COUNT = 4;
	private static final int TRAIN_COUNT = 2;
	private static final Vector3f BUS_SCALE = new Vector3f(2.0F, 1.5F, 4.0F);
	private static final Vector3f TRAIN_SCALE = new Vector3f(2.0F, 1.5F, 5.0F);
	private static final Map<String, Vehicle> VEHICLES = new HashMap<>();
	private static ServerLevel cachedLevel;
	private static List<BlockPos> cachedBusPath = List.of();
	private static List<BlockPos> cachedTrainPath = List.of();

	private static final class Vehicle {
		private final UUID id;
		private final List<BlockPos> path;
		private final double speed;
		private int node;
		private double progress;

		private Vehicle(UUID id, List<BlockPos> path, double speed, int ordinal, int count,
				int startNode) {
			this.id = id;
			this.path = path;
			this.speed = speed;
			this.node = Math.min(path.size() - 1, startNode + 1);
			// 车辆按段内进度错开：都在玩家附近出生时也不会叠成一团。
			double segment = Math.sqrt(path.get(this.node).distSqr(
					path.get(Math.max(0, this.node - 1))));
			this.progress = count > 1 ? segment * ordinal / count : 0.0;
		}
	}

	private CityTransitVehicleService() {
	}

	public static void tick(ServerLevel city) {
		if (city.players().isEmpty()) {
			return;
		}
		if (cachedLevel != city) {
			cachedLevel = city;
			cachedBusPath = route(city, BUS_LINE);
			cachedTrainPath = route(city, TRAIN_LINE);
			VEHICLES.clear();
		}
		List<BlockPos> busPath = cachedBusPath;
		List<BlockPos> trainPath = cachedTrainPath;
		tickLine(city, BUS_TAG, DshBlocks.CITY_BUS, busPath, BUS_COUNT, 0.18, BUS_SCALE, 0.1F);
		tickLine(city, TRAIN_TAG, DshBlocks.CITY_TRAIN, trainPath, TRAIN_COUNT, 0.12, TRAIN_SCALE,
				0.0F);
	}

	private static void tickLine(ServerLevel city, String baseTag, Block block,
			List<BlockPos> path, int count, double speed, Vector3f scale, float yOffset) {
		if (path.size() < 2) {
			return;
		}
		for (int index = 0; index < count; index++) {
			String tag = index == 0 ? baseTag : baseTag + "_" + index;
			Display.BlockDisplay display = resolve(city, tag);
			if (display == null) {
				display = spawn(city, tag, block, path, index, count, speed, scale, yOffset);
				if (display == null) {
					continue;
				}
			}
			if (!display.isAlive()) {
				VEHICLES.remove(tag);
				continue;
			}
			Vehicle vehicle = VEHICLES.get(tag);
			if (vehicle == null || !vehicle.id.equals(display.getUUID())) {
				int startNode = nearestLoadedNode(city, path);
				if (startNode < 0) {
					startNode = 0;
				}
				vehicle = new Vehicle(display.getUUID(), path, speed, index, count, startNode);
				VEHICLES.put(tag, vehicle);
			}
			step(display, vehicle, yOffset);
		}
	}

	private static void step(Display.BlockDisplay display, Vehicle vehicle, float yOffset) {
		BlockPos from = vehicle.path.get(Math.max(0, vehicle.node - 1));
		BlockPos to = vehicle.path.get(Math.min(vehicle.node, vehicle.path.size() - 1));
		double distance = Math.sqrt(from.distSqr(to));
		if (distance < 0.001D) {
			advance(vehicle);
			return;
		}
		vehicle.progress += vehicle.speed;
		if (vehicle.progress >= distance) {
			vehicle.progress -= distance;
			advance(vehicle);
			return;
		}
		double t = vehicle.progress / distance;
		double x = from.getX() + 0.5D + (to.getX() - from.getX()) * t;
		double z = from.getZ() + 0.5D + (to.getZ() - from.getZ()) * t;
		float yaw = (float) Math.toDegrees(Math.atan2(to.getZ() - from.getZ(),
				to.getX() - from.getX())) - 90.0F;
		display.setPos(x, from.getY() + yOffset, z);
		display.setYRot(yaw);
		display.setYHeadRot(yaw);
		display.setPosRotInterpolationDuration(2);
	}

	private static void advance(Vehicle vehicle) {
		vehicle.node++;
		if (vehicle.node >= vehicle.path.size()) {
			vehicle.node = 1;
			vehicle.progress = 0.0;
		}
	}

	private static Display.BlockDisplay resolve(ServerLevel city, String tag) {
		// Display 实体的包围盒是 0×0，getEntitiesOfClass 的 AABB 候选筛选在某些情况下
		// 找不到它们；之前因此每 tick 都判定“车不存在”而重复生成，一条线路攒出几十辆。
		// 直接遍历已加载实体，顺手把同标签的重复车清掉。
		Display.BlockDisplay found = null;
		List<Display.BlockDisplay> duplicates = null;
		for (Entity entity : city.getAllEntities()) {
			if (!(entity instanceof Display.BlockDisplay display)
					|| !display.getTags().contains(tag)) {
				continue;
			}
			if (found == null) {
				found = display;
			} else {
				if (duplicates == null) {
					duplicates = new ArrayList<>();
				}
				duplicates.add(display);
			}
		}
		if (duplicates != null) {
			for (Display.BlockDisplay duplicate : duplicates) {
				duplicate.discard();
			}
		}
		return found;
	}

	private static Display.BlockDisplay spawn(ServerLevel city, String tag,
			Block block, List<BlockPos> path, int index, int count,
			double speed, Vector3f scale, float yOffset) {
		// 多车线路不能固定从首站出生：整条线只有玩家附近几个区块是加载的，
		// 车在远端节点出生会被 isLoaded 挡掉，屏幕上就一辆也看不到。
		// 统一从"离玩家最近的已加载节点"出生，再用段内进度把多辆车拉开。
		int startNode = nearestLoadedNode(city, path);
		if (startNode < 0) {
			return null;
		}
		BlockPos start = path.get(startNode);
		if (!city.isLoaded(start)) {
			return null;
		}
		Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(city);
		if (display == null) {
			return null;
		}
		display.setBlockState(block.defaultBlockState());
		display.setTransformation(new Transformation(
				new Vector3f(), new Quaternionf(), scale, new Quaternionf()));
		display.setPosRotInterpolationDuration(2);
		display.moveTo(start.getX() + 0.5, start.getY() + yOffset, start.getZ() + 0.5, 0.0F, 0.0F);
		display.addTag(tag);
		city.addFreshEntity(display);
		VEHICLES.put(tag, new Vehicle(display.getUUID(), path, speed, index, count, startNode));
		return display;
	}

	/** 从路径里挑一个已加载、且离任意玩家最近的节点；只取非末节点，保证 node+1 可前进。 */
	private static int nearestLoadedNode(ServerLevel city, List<BlockPos> path) {
		int best = -1;
		double bestDistance = Double.MAX_VALUE;
		int lastCandidate = Math.max(0, path.size() - 2);
		for (int i = 0; i <= lastCandidate; i++) {
			BlockPos node = path.get(i);
			if (!city.isLoaded(node)) {
				continue;
			}
			double distance = Double.MAX_VALUE;
			for (ServerPlayer player : city.players()) {
				distance = Math.min(distance, node.distToCenterSqr(
						player.getX(), player.getY(), player.getZ()));
			}
			if (distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	private static List<BlockPos> route(ServerLevel city, String lineName) {
		List<Vec3> stops = CityTransitService.linePositions(lineName);
		if (stops.size() < 2) {
			return List.of();
		}
		List<BlockPos> result = new ArrayList<>();
		for (int i = 0; i < stops.size(); i++) {
			BlockPos from = BlockPos.containing(stops.get(i));
			BlockPos to = BlockPos.containing(stops.get((i + 1) % stops.size()));
			List<BlockPos> path = CityRoadGraph.pathBetween(from, to);
			for (BlockPos node : path) {
				if (result.isEmpty() || !result.getLast().equals(node)) {
					result.add(node);
				}
			}
		}
		return result.size() < 2 ? List.of() : result;
	}
}
