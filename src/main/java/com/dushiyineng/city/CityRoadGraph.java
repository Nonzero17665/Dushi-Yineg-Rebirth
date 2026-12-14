package com.dushiyineng.city;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 城市道路节点图。节点位于道路中心线交点上，间距与城市地块一致；
 * 行人只在这些节点之间行走，因此路径始终落在道路/人行道走廊内。
 */
public final class CityRoadGraph {
	public static final int STEP = CityGridFeature.CELL;
	public static final int HALF = CityGridFeature.CITY_HALF_CELLS * CityGridFeature.CELL;
	private static final int[] DIRECTIONS = {-1, 0, 1, 0, -1};

	private CityRoadGraph() {
	}

	public static List<BlockPos> nodesNear(Vec3 center, double radius) {
		double safeRadius = radius * radius;
		List<BlockPos> nodes = new ArrayList<>();
		int minX = clampCell((int) Math.floor((center.x - radius) / STEP) * STEP);
		int maxX = clampCell((int) Math.ceil((center.x + radius) / STEP) * STEP);
		int minZ = clampCell((int) Math.floor((center.z - radius) / STEP) * STEP);
		int maxZ = clampCell((int) Math.ceil((center.z + radius) / STEP) * STEP);
		for (int x = minX; x <= maxX; x += STEP) {
			for (int z = minZ; z <= maxZ; z += STEP) {
				if (isPlazaNode(x, z) || isWallNode(x, z)) {
					continue;
				}
				double dist = center.distanceToSqr(x + 0.5, CityBuilder.GROUND_Y + 1.0, z + 0.5);
				if (dist <= safeRadius) {
					nodes.add(new BlockPos(x, CityBuilder.GROUND_Y + 1, z));
				}
			}
		}
		return nodes;
	}

	@Nullable
	public static BlockPos nearestNode(double x, double z) {
		int nodeX = clampCell(Math.round((float) x / STEP) * STEP);
		int nodeZ = clampCell(Math.round((float) z / STEP) * STEP);
		if (isPlazaNode(nodeX, nodeZ)) {
			nodeX = nodeX == 0 ? STEP : nodeX;
			nodeZ = nodeZ == 0 ? STEP : nodeZ;
		}
		return new BlockPos(nodeX, CityBuilder.GROUND_Y + 1, nodeZ);
	}

	public static List<BlockPos> pathBetween(BlockPos start, BlockPos end) {
		BlockPos from = nearestNode(start.getX(), start.getZ());
		BlockPos to = nearestNode(end.getX(), end.getZ());
		if (from == null || to == null) {
			return List.of();
		}
		if (from.equals(to)) {
			return List.of(from);
		}
		Map<Long, Long> parent = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		long target = key(to.getX(), to.getZ());
		long startKey = key(from.getX(), from.getZ());
		parent.put(startKey, startKey);
		queue.add(from);
		while (!queue.isEmpty()) {
			BlockPos current = queue.poll();
			long currentKey = key(current.getX(), current.getZ());
			if (currentKey == target) {
				break;
			}
			for (int i = 0; i < 4; i++) {
				int dx = DIRECTIONS[i];
				int dz = DIRECTIONS[i + 1];
				int nx = current.getX() + dx * STEP;
				int nz = current.getZ() + dz * STEP;
				if (Math.abs(nx) > HALF || Math.abs(nz) > HALF) {
					continue;
				}
				long nextKey = key(nx, nz);
				if (parent.containsKey(nextKey)) {
					continue;
				}
				parent.put(nextKey, currentKey);
				queue.add(new BlockPos(nx, current.getY(), nz));
			}
		}
		if (!parent.containsKey(target)) {
			return List.of();
		}
		List<BlockPos> path = new ArrayList<>();
		long cursor = target;
		while (true) {
			path.add(0, new BlockPos((int) (cursor >> 32), from.getY(), (int) cursor));
			long parentKey = parent.get(cursor);
			if (parentKey == cursor) {
				break;
			}
			cursor = parentKey;
		}
		return path;
	}

	private static long key(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	public static List<BlockPos> route(BlockPos start, RandomSource random, int steps) {
		List<BlockPos> nodes = new ArrayList<>(steps + 1);
		nodes.add(start);
		int previousX = start.getX();
		int previousZ = start.getZ();
		int currentX = start.getX();
		int currentZ = start.getZ();
		for (int step = 0; step < steps; step++) {
			int[] candidates = new int[4];
			int count = 0;
			for (int direction = 0; direction < 4; direction++) {
				int dx = DIRECTIONS[direction];
				int dz = DIRECTIONS[direction + 1];
				int nextX = currentX + dx * STEP;
				int nextZ = currentZ + dz * STEP;
				if (Math.abs(nextX) > HALF || Math.abs(nextZ) > HALF
						|| isPlazaNode(nextX, nextZ)) {
					continue;
				}
				boolean back = nextX == previousX && nextZ == previousZ;
				candidates[count++] = direction + (back ? 4 : 0);
			}
			if (count == 0) {
				break;
			}
			int chosen = candidates[random.nextInt(count)];
			int direction = chosen % 4;
			int dx = DIRECTIONS[direction];
			int dz = DIRECTIONS[direction + 1];
			previousX = currentX;
			previousZ = currentZ;
			currentX += dx * STEP;
			currentZ += dz * STEP;
			nodes.add(new BlockPos(currentX, start.getY(), currentZ));
		}
		return nodes;
	}

	private static boolean isPlazaNode(int x, int z) {
		return x == 0 && z == 0;
	}

	private static boolean isWallNode(int x, int z) {
		// 现实城市不设封闭城墙，外环道路节点仍然可用。
		return false;
	}

	private static int clampCell(int value) {
		return Math.max(-HALF, Math.min(HALF, value));
	}
}
