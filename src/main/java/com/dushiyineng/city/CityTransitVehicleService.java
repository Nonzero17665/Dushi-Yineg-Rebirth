package com.dushiyineng.city;

import com.dushiyineng.block.DshBlocks;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 城市公交车辆。车辆不是传送 NPC：它沿道路图生成的路径连续移动，
 * 用原版 BlockDisplay 显示，避免额外实体渲染依赖。
 *
 * <p>玩家仍然右键站牌乘车；车辆的存在是城市生活层，不参与乘车判定。
 */
public final class CityTransitVehicleService {
	private static final String BUS_LINE = "公交 1 号线";
	private static final String TAG = "dsh_city_bus";
	private static final String TRAIN_TAG = "dsh_city_train";
	private static final List<BlockPos> TRAIN_PATH = List.of(
			new BlockPos(319, 47, 184), new BlockPos(319, 47, 196));
	private static Vehicle BUS;
	private static Vehicle TRAIN;

	private static final class Vehicle {
		private final UUID id;
		private final List<BlockPos> path;
		private int node;
		private double progress;

		private Vehicle(UUID id, List<BlockPos> path) {
			this.id = id;
			this.path = path;
			this.node = 1;
			this.progress = 0.0;
		}
	}

	private CityTransitVehicleService() {
	}

	public static void tick(ServerLevel city) {
		if (city.players().isEmpty()) {
			return;
		}
		Display.BlockDisplay bus = resolveBus(city);
		if (bus == null) {
			bus = spawnBus(city);
			if (bus == null) {
				return;
			}
		}
		if (BUS == null || !BUS.id.equals(bus.getUUID()) || BUS.path.size() < 2) {
			BUS = new Vehicle(bus.getUUID(), route(city));
			if (BUS.path.size() < 2) {
				return;
			}
		}
		if (!bus.isAlive()) {
			BUS = null;
			return;
		}
		BlockPos from = BUS.path.get(Math.max(0, BUS.node - 1));
		BlockPos to = BUS.path.get(Math.min(BUS.node, BUS.path.size() - 1));
		double distance = Math.sqrt(from.distSqr(to));
		if (distance < 0.001) {
			advance();
			return;
		}
		BUS.progress += 0.18;
		if (BUS.progress >= distance) {
			BUS.progress -= distance;
			BUS.node++;
			if (BUS.node >= BUS.path.size()) {
				BUS.node = 1;
				BUS.progress = 0.0;
			}
			return;
		}
		double t = BUS.progress / distance;
		double x = from.getX() + 0.5 + (to.getX() - from.getX()) * t;
		double z = from.getZ() + 0.5 + (to.getZ() - from.getZ()) * t;
		float yaw = (float) Math.toDegrees(Math.atan2(to.getZ() - from.getZ(),
				to.getX() - from.getX())) - 90.0F;
		bus.setPos(x, from.getY() + 0.1, z);
		bus.setYRot(yaw);
		bus.setYHeadRot(yaw);
		bus.setPosRotInterpolationDuration(2);
		tickTrain(city);
	}

	private static void tickTrain(ServerLevel city) {
		Display.BlockDisplay train = resolveTrain(city);
		if (train == null) {
			train = spawnTrain(city);
			if (train == null) {
				return;
			}
		}
		if (TRAIN == null || !TRAIN.id.equals(train.getUUID())) {
			TRAIN = new Vehicle(train.getUUID(), TRAIN_PATH);
		}
		if (!train.isAlive()) {
			TRAIN = null;
			return;
		}
		BlockPos from = TRAIN.path.get(Math.max(0, TRAIN.node - 1));
		BlockPos to = TRAIN.path.get(Math.min(TRAIN.node, TRAIN.path.size() - 1));
		double distance = Math.sqrt(from.distSqr(to));
		TRAIN.progress += 0.12;
		if (TRAIN.progress >= distance) {
			TRAIN.progress = 0.0;
			TRAIN.node++;
			if (TRAIN.node >= TRAIN.path.size()) {
				TRAIN.node = 1;
			}
			return;
		}
		double t = distance < 0.001 ? 0.0 : TRAIN.progress / distance;
		double x = from.getX() + 0.5;
		double z = from.getZ() + 0.5 + (to.getZ() - from.getZ()) * t;
		float yaw = to.getZ() >= from.getZ() ? 0.0F : 180.0F;
		train.setPos(x, from.getY(), z);
		train.setYRot(yaw);
		train.setYHeadRot(yaw);
		train.setPosRotInterpolationDuration(2);
	}

	private static Display.BlockDisplay resolveTrain(ServerLevel city) {
		List<Display.BlockDisplay> displays = city.getEntitiesOfClass(Display.BlockDisplay.class,
				new AABB(-1200.0, 0.0, -1200.0, 1200.0, 256.0, 1200.0),
				entity -> entity.getTags().contains(TRAIN_TAG));
		return displays.isEmpty() ? null : displays.getFirst();
	}

	private static Display.BlockDisplay spawnTrain(ServerLevel city) {
		BlockPos start = TRAIN_PATH.getFirst();
		if (!city.isLoaded(start)) {
			return null;
		}
		Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(city);
		if (display == null) {
			return null;
		}
		display.setBlockState(DshBlocks.CITY_TRAIN.defaultBlockState());
		display.setTransformation(new Transformation(
				new Vector3f(), new Quaternionf(), new Vector3f(2.0F, 1.5F, 5.0F), new Quaternionf()));
		display.setPosRotInterpolationDuration(2);
		display.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0.0F, 0.0F);
		display.addTag(TRAIN_TAG);
		city.addFreshEntity(display);
		TRAIN = new Vehicle(display.getUUID(), TRAIN_PATH);
		return display;
	}

	private static void advance() {
		if (BUS == null) {
			return;
		}
		BUS.node++;
		if (BUS.node >= BUS.path.size()) {
			BUS.node = 1;
		}
	}

	private static Display.BlockDisplay resolveBus(ServerLevel city) {
		List<Display.BlockDisplay> displays = city.getEntitiesOfClass(Display.BlockDisplay.class,
				new AABB(-1200.0, 0.0, -1200.0, 1200.0, 256.0, 1200.0),
				entity -> entity.getTags().contains(TAG));
		return displays.isEmpty() ? null : displays.getFirst();
	}

	private static Display.BlockDisplay spawnBus(ServerLevel city) {
		List<BlockPos> path = route(city);
		if (path.isEmpty()) {
			return null;
		}
		Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(city);
		if (display == null) {
			return null;
		}
		BlockPos start = path.getFirst();
		display.setBlockState(DshBlocks.CITY_BUS.defaultBlockState());
		display.setTransformation(new Transformation(
				new Vector3f(), new Quaternionf(), new Vector3f(2.0F, 1.5F, 4.0F), new Quaternionf()));
		display.setPosRotInterpolationDuration(2);
		display.moveTo(start.getX() + 0.5, start.getY() + 0.1, start.getZ() + 0.5, 0.0F, 0.0F);
		display.addTag(TAG);
		city.addFreshEntity(display);
		BUS = new Vehicle(display.getUUID(), path);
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
