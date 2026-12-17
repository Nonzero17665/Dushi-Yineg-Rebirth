package com.dushiyineng.city;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 湾岸都心（v2）的道路节点图。
 *
 * <p>节点是 8 格网格上的「主连通分量」可行走点（道路 / 人行道 / 广场 / 公园步道 / 桥 / 栈道），
 * 相邻节点之间要求整条 8 格线段都可走——因此行人和公交不会穿楼、不穿水。
 *
 * <p>为什么要有「主连通分量」：蓝图里的公园小径有时并不直接接到人行道，若把孤立小径也当节点，
 * 站点吸附或行人寻路会走进死胡同。这里先在节点图上做一次并查集，只保留最大的那块连通分量
 * （v2 蓝图实测：28,124 个可走节点中 24,995 个在主分量）。启动一次、之后 O(1) 查表。
 */
public final class CityRoadGraph {
	public static final int STEP = 8;
	public static final int HALF = BayfrontPlan.HALF;
	/** 节点网格每边点数：2048 / 8 = 256。 */
	private static final int GRID = (HALF * 2) / STEP;
	private static final int[] DX = {1, -1, 0, 0};
	private static final int[] DZ = {0, 0, 1, -1};

	private static volatile Graph graph;

	private static final class Graph {
		private final boolean[] main;

		private Graph(boolean[] main) {
			this.main = main;
		}
	}

	private CityRoadGraph() {
	}

	/** 懒构建主连通分量（并查集 + 只保留最大分量）。 */
	private static Graph graph() {
		Graph current = graph;
		if (current != null) {
			return current;
		}
		synchronized (CityRoadGraph.class) {
			current = graph;
			if (current != null) {
				return current;
			}
			BayfrontPlan plan = BayfrontPlan.get();
			int total = GRID * GRID;
			boolean[] present = new boolean[total];
			for (int i = 0; i < GRID; i++) {
				int x = -HALF + i * STEP;
				for (int j = 0; j < GRID; j++) {
					int z = -HALF + j * STEP;
					if (plan.walkable(x, z)) {
						present[i * GRID + j] = true;
					}
				}
			}
			int[] parent = new int[total];
			int[] size = new int[total];
			Arrays.fill(parent, -1);
			for (int k = 0; k < total; k++) {
				if (present[k]) {
					parent[k] = k;
					size[k] = 1;
				}
			}
			for (int i = 0; i < GRID; i++) {
				int x = -HALF + i * STEP;
				for (int j = 0; j < GRID; j++) {
					int k = i * GRID + j;
					if (!present[k]) {
						continue;
					}
					int z = -HALF + j * STEP;
					if (i + 1 < GRID && present[(i + 1) * GRID + j] && canStep(plan, x, z, STEP, 0)) {
						union(parent, size, k, (i + 1) * GRID + j);
					}
					if (j + 1 < GRID && present[i * GRID + j + 1] && canStep(plan, x, z, 0, STEP)) {
						union(parent, size, k, i * GRID + j + 1);
					}
				}
			}
			int bestRoot = -1;
			int bestSize = 0;
			for (int k = 0; k < total; k++) {
				if (!present[k]) {
					continue;
				}
				int root = find(parent, k);
				if (size[root] > bestSize) {
					bestSize = size[root];
					bestRoot = root;
				}
			}
			boolean[] main = new boolean[total];
			for (int k = 0; k < total; k++) {
				if (present[k] && find(parent, k) == bestRoot) {
					main[k] = true;
				}
			}
			current = new Graph(main);
			graph = current;
			return current;
		}
	}

	private static int find(int[] parent, int a) {
		int root = a;
		while (parent[root] != root) {
			root = parent[root];
		}
		while (parent[a] != a) {
			int next = parent[a];
			parent[a] = root;
			a = next;
		}
		return root;
	}

	private static void union(int[] parent, int[] size, int a, int b) {
		int ra = find(parent, a);
		int rb = find(parent, b);
		if (ra == rb) {
			return;
		}
		if (size[ra] < size[rb]) {
			int tmp = ra;
			ra = rb;
			rb = tmp;
		}
		parent[rb] = ra;
		size[ra] += size[rb];
	}

	private static boolean isMain(int x, int z) {
		if (x < -HALF || x >= HALF || z < -HALF || z >= HALF) {
			return false;
		}
		int ox = x + HALF;
		int oz = z + HALF;
		if (ox % STEP != 0 || oz % STEP != 0) {
			return false;
		}
		return graph().main[(ox / STEP) * GRID + (oz / STEP)];
	}

	/** 玩家周围 radius 内所有主分量节点。 */
	public static List<BlockPos> nodesNear(Vec3 center, double radius) {
		double safeRadius = radius * radius;
		List<BlockPos> nodes = new ArrayList<>();
		int minI = Math.max(0, (int) Math.floor((center.x - radius + HALF) / STEP));
		int maxI = Math.min(GRID - 1, (int) Math.ceil((center.x + radius + HALF) / STEP));
		int minJ = Math.max(0, (int) Math.floor((center.z - radius + HALF) / STEP));
		int maxJ = Math.min(GRID - 1, (int) Math.ceil((center.z + radius + HALF) / STEP));
		for (int i = minI; i <= maxI; i++) {
			int x = i * STEP - HALF;
			for (int j = minJ; j <= maxJ; j++) {
				int z = j * STEP - HALF;
				if (!isMain(x, z)) {
					continue;
				}
				double dist = center.distanceToSqr(x + 0.5, nodeY(), z + 0.5);
				if (dist <= safeRadius) {
					nodes.add(new BlockPos(x, nodeY(), z));
				}
			}
		}
		return nodes;
	}

	/** 离 (x,z) 最近的主分量节点；没有则 null。 */
	@Nullable
	public static BlockPos nearestNode(double x, double z) {
		int bi = (int) Math.round((x + HALF) / STEP);
		int bj = (int) Math.round((z + HALF) / STEP);
		bi = Math.max(0, Math.min(GRID - 1, bi));
		bj = Math.max(0, Math.min(GRID - 1, bj));
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int ring = 0; ring <= 40; ring++) {
			for (int i = bi - ring; i <= bi + ring; i++) {
				for (int j = bj - ring; j <= bj + ring; j++) {
					if (Math.abs(i - bi) != ring && Math.abs(j - bj) != ring) {
						continue;
					}
					if (i < 0 || i >= GRID || j < 0 || j >= GRID || !isMain(i * STEP - HALF, j * STEP - HALF)) {
						continue;
					}
					int gx = i * STEP - HALF;
					int gz = j * STEP - HALF;
					double d = (gx + 0.5 - x) * (gx + 0.5 - x) + (gz + 0.5 - z) * (gz + 0.5 - z);
					if (d < bestDist) {
						bestDist = d;
						best = new BlockPos(gx, nodeY(), gz);
					}
				}
			}
			if (best != null && ring >= 1) {
				break;
			}
		}
		return best;
	}

	/** 从节点 A 到节点 B 的 BFS 路径（节点级，8 格一段）。 */
	public static List<BlockPos> pathBetween(BlockPos start, BlockPos end) {
		BlockPos from = nearestNode(start.getX() + 0.5, start.getZ() + 0.5);
		BlockPos to = nearestNode(end.getX() + 0.5, end.getZ() + 0.5);
		if (from == null || to == null) {
			return List.of();
		}
		if (from.equals(to)) {
			return List.of(from);
		}
		long target = key(to.getX(), to.getZ());
		long startKey = key(from.getX(), from.getZ());
		Map<Long, Long> parent = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		parent.put(startKey, startKey);
		queue.add(from);
		boolean found = false;
		while (!queue.isEmpty()) {
			BlockPos current = queue.poll();
			long currentKey = key(current.getX(), current.getZ());
			if (currentKey == target) {
				found = true;
				break;
			}
			for (int i = 0; i < 4; i++) {
				int nx = current.getX() + DX[i] * STEP;
				int nz = current.getZ() + DZ[i] * STEP;
				long nextKey = key(nx, nz);
				if (parent.containsKey(nextKey) || !canStep(BayfrontPlan.get(), current.getX(), current.getZ(), DX[i], DZ[i])) {
					continue;
				}
				parent.put(nextKey, currentKey);
				queue.add(new BlockPos(nx, nodeY(), nz));
			}
		}
		if (!found) {
			return List.of();
		}
		List<BlockPos> path = new ArrayList<>();
		long cursor = target;
		while (true) {
			path.add(0, new BlockPos((int) (cursor >> 32), nodeY(), (int) cursor));
			long parentKey = parent.get(cursor);
			if (parentKey == cursor) {
				break;
			}
			cursor = parentKey;
		}
		return path;
	}

	/** 从 start 出发随机走 steps 步（尽量不原路返回）。用于行人的连续街道路线。 */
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
				int nx = currentX + DX[direction] * STEP;
				int nz = currentZ + DZ[direction] * STEP;
				if (!canStep(BayfrontPlan.get(), currentX, currentZ, DX[direction], DZ[direction])) {
					continue;
				}
				boolean back = nx == previousX && nz == previousZ;
				candidates[count++] = direction + (back ? 4 : 0);
			}
			if (count == 0) {
				break;
			}
			int chosen = candidates[random.nextInt(count)];
			int direction = chosen % 4;
			previousX = currentX;
			previousZ = currentZ;
			currentX += DX[direction] * STEP;
			currentZ += DZ[direction] * STEP;
			nodes.add(new BlockPos(currentX, nodeY(), currentZ));
		}
		return nodes;
	}

	private static int nodeY() {
		return CityBuilder.GROUND_Y + 1;
	}

	/** 从 (x,z) 沿 (dx,dz) 走 STEP 格是否全程可走。 */
	private static boolean canStep(BayfrontPlan plan, int x, int z, int dx, int dz) {
		for (int i = 1; i <= STEP; i++) {
			if (!plan.walkable(x + dx * i, z + dz * i)) {
				return false;
			}
		}
		return true;
	}

	private static long key(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}
}
