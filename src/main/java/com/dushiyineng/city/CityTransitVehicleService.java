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
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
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
	private static final String BUS_LINE = "公交 1 号线";
	private static final String BUS_TAG = "dsh_city_bus";
	private static final String TRAIN_TAG = "dsh_city_train";
	private static final int BUS_COUNT = 4;
	private static final int TRAIN_COUNT = 2;
	private static final List<BlockPos> TRAIN_PATH = List.of(
			new BlockPos(319, 47, 184), new BlockPos(319, 47, 196));
	private static final Vector3f BUS_SCALE = new Vector3f(2.0F, 1.5F, 4.0F);
	private static final Vector3f TRAIN_SCALE = new Vector3f(2.0F, 1.5F, 5.0F);
	private static final Map<String, Vehicle> VEHICLES = new HashMap<>();

	private static final class Vehicle {
		private final UUID id;
		private final List<BlockPos> path;
		private final double speed;
		private int node;
		private double progress;

		private Vehicle(UUID id, List<BlockPos> path, double speed, int ordinal, int count) {
			this.id = id;
			this.path = path;
			this.speed = speed;
			this.node = initialNode(path, ordinal, count);
			// 地铁线只有两个节点，靠节点错不开，就给第二辆车一个段内进度偏移。
			if (path.size() <= 2 && count > 1) {
				double segment = Math.sqrt(path.get(this.node).distSqr(
						path.get(Math.max(0, this.node - 1))));
				this.progress = segment * ordinal / count;
			} else {
				this.progress = 0.0;
			}
		}
	}

	private CityTransitVehicleService() {
	}

	public static void tick(ServerLevel city) {
		if (city.players().isEmpty()) {
			return;
		}
		List<BlockPos> busPath = route(city);
		tickLine(city, BUS_TAG, DshBlocks.CITY_BUS, busPath, BUS_COUNT, 0.18, BUS_SCALE, 0.1F);
		tickLine(city, TRAIN_TAG, DshBlocks.CITY_TRAIN, TRAIN_PATH, TRAIN_COUNT, 0.12, TRAIN_SCALE,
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
				vehicle = new Vehicle(display.getUUID(), path, speed, index, count);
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

	private static int initialNode(List<BlockPos> path, int ordinal, int count) {
		if (count <= 1 || path.size() <= 2) {
			return 1;
		}
		int spread = Math.max(1, (path.size() - 1) / count);
		return Math.min(path.size() - 1, 1 + spread * ordinal);
	}

	private static void advance(Vehicle vehicle) {
		vehicle.node++;
		if (vehicle.node >= vehicle.path.size()) {
			vehicle.node = 1;
			vehicle.progress = 0.0;
		}
	}

	private static Display.BlockDisplay resolve(ServerLevel city, String tag) {
		List<Display.BlockDisplay> displays = city.getEntitiesOfClass(Display.BlockDisplay.class,
				new AABB(-1200.0, 0.0, -1200.0, 1200.0, 256.0, 1200.0),
				entity -> entity.getTags().contains(tag));
		return displays.isEmpty() ? null : displays.getFirst();
	}

	private static Display.BlockDisplay spawn(ServerLevel city, String tag,
			Block block, List<BlockPos> path, int index, int count,
			double speed, Vector3f scale, float yOffset) {
		int startNode = initialNode(path, index, count);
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
		VEHICLES.put(tag, new Vehicle(display.getUUID(), path, speed, index, count));
		return display;
	}

	private static List<BlockPos> route(ServerLevel city) {
		List<Vec3> stops = CityTransitService.linePositions(BUS_LINE);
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
