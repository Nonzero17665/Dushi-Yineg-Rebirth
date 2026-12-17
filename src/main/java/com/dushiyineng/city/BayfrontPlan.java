package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * 学园都市 · 湾岸都心（蓝图 v3）的静态蓝图。
 *
 * <p>蓝图由 {@code tools/city_blueprint_v3.py} 从概念总图 {@code design/city-map-v2-concept.png}
 * 的同一套几何生成：
 * <ul>
 *   <li>{@code bayfront_surface.bin.gz}：2048×2048 字节，1 格 = 1 字节的地表码；</li>
 *   <li>{@code bayfront_buildings.json}：542 个建筑放置、71 个模板（12 景 + 3 座天际线副塔 + 命名设施 + 港区码头/岸桥
 *       + 程序化街坊 + 24/16 格小尺度补密）；{@code version} 必须为 3。
 * </ul>
 *
 * <p>世界生成只负责按蓝图采样 + 放模板，不再在 Java 里硬编码「模 128」的街道。
 * 只用内存里读一份，约 4 MB + 小列表。
 */
public final class BayfrontPlan {
	public static final int HALF = 1024;
	public static final int SIZE = HALF * 2;
	public static final int BASE_Y = 64;

	// ---- 地表码（必须与 tools/city_blueprint_v2.py 的说明一致） ----
	public static final int S_GROUND = 0;
	public static final int S_WATER = 1;
	public static final int S_PARK = 2;
	public static final int S_SAND = 3;
	public static final int S_OLD_STONE = 4;
	public static final int S_CAMPUS_STONE = 5;
	public static final int S_CBD_STONE = 6;
	public static final int S_PLAZA = 7;
	public static final int S_SIDEWALK = 8;
	public static final int S_PARK_PATH = 9;
	public static final int S_ROAD_LOCAL = 10;
	public static final int S_ROAD_COLLECTOR = 11;
	public static final int S_ROAD_ARTERIAL = 12;
	public static final int S_ROAD_HIGHWAY = 13;
	public static final int S_PAINT_WHITE = 14;
	public static final int S_PAINT_YELLOW = 15;
	public static final int S_BRIDGE = 16;
	public static final int S_BRIDGE_RAIL = 17;
	public static final int S_PIER = 18;
	public static final int S_PARKING = 19;
	public static final int S_PLAZA_LIGHT = 20;
	public static final int S_PROMENADE = 22;

	private static volatile BayfrontPlan instance;

	/** 建筑放置。x/z 是模板原点（西北角）在世界坐标里的位置；y 固定为 64。 */
	public record Building(String template, int x, int z, String kind, String name,
			int w, int h, int d) {
	}

	private final byte[] surface;
	private final List<Building> buildings;
	private final Map<Long, List<Building>> byChunk;
	private final Set<String> templates;
	private final int[] histogram = new int[256];
	private final boolean[] blocked;

	private BayfrontPlan(byte[] surface, List<Building> buildings) {
		this.surface = surface;
		for (byte value : surface) {
			histogram[value & 0xff]++;
		}
		this.buildings = List.copyOf(buildings);
		Map<Long, List<Building>> map = new HashMap<>();
		Set<String> names = new LinkedHashSet<>();
		for (Building building : buildings) {
			names.add(building.template());
			int cx0 = Math.floorDiv(building.x(), 16);
			int cx1 = Math.floorDiv(building.x() + building.w() - 1, 16);
			int cz0 = Math.floorDiv(building.z(), 16);
			int cz1 = Math.floorDiv(building.z() + building.d() - 1, 16);
			for (int cx = cx0; cx <= cx1; cx++) {
				for (int cz = cz0; cz <= cz1; cz++) {
					map.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>()).add(building);
				}
			}
		}
		this.byChunk = map;
		this.templates = Collections.unmodifiableSet(names);
		boolean[] covered = new boolean[SIZE * SIZE];
		for (Building building : buildings) {
			int x0 = Math.max(0, building.x() + HALF);
			int x1 = Math.min(SIZE, building.x() + HALF + building.w());
			int z0 = Math.max(0, building.z() + HALF);
			int z1 = Math.min(SIZE, building.z() + HALF + building.d());
			for (int z = z0; z < z1; z++) {
				int row = z * SIZE;
				for (int x = x0; x < x1; x++) {
					covered[row + x] = true;
				}
			}
		}
		this.blocked = covered;
	}

	public static BayfrontPlan get() {
		BayfrontPlan plan = instance;
		if (plan != null) {
			return plan;
		}
		synchronized (BayfrontPlan.class) {
			plan = instance;
			if (plan == null) {
				plan = load();
				instance = plan;
			}
			return plan;
		}
	}

	private static BayfrontPlan load() {
		byte[] surface;
		try (InputStream raw = open("bayfront_surface.bin.gz");
				GZIPInputStream gz = new GZIPInputStream(raw);
				ByteArrayOutputStream out = new ByteArrayOutputStream(SIZE * SIZE)) {
			gz.transferTo(out);
			surface = out.toByteArray();
			if (surface.length != SIZE * SIZE) {
				throw new IllegalStateException("surface 长度应为 " + (SIZE * SIZE) + "，实际 "
						+ surface.length);
			}
		} catch (Exception exception) {
			throw new IllegalStateException("湾岸都心蓝图读取失败：bayfront_surface.bin.gz", exception);
		}
		List<Building> buildings = new ArrayList<>();
		try (InputStream in = open("bayfront_buildings.json")) {
			String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			// 蓝图版本必须与 Java 的地表码 / 建筑字段 / 尺寸约定一致；改 schema 要同时改这里。
			int version = root.has("version") ? root.get("version").getAsInt() : -1;
			if (version != 3) {
				throw new IllegalStateException("湾岸都心蓝图版本不匹配：需要 version 3，实际 " + version);
			}
			int world = root.has("world") ? root.get("world").getAsInt() : -1;
			if (world != SIZE) {
				throw new IllegalStateException("湾岸都心蓝图边长不匹配：需要 " + SIZE + "，实际 " + world);
			}
			JsonArray array = root.getAsJsonArray("buildings");
			for (JsonElement element : array) {
				JsonObject o = element.getAsJsonObject();
				buildings.add(new Building(o.get("template").getAsString(), o.get("x").getAsInt(),
						o.get("z").getAsInt(), o.get("kind").getAsString(),
						o.has("name") ? o.get("name").getAsString() : "",
						o.get("w").getAsInt(), o.get("h").getAsInt(), o.get("d").getAsInt()));
			}
		} catch (Exception exception) {
			throw new IllegalStateException("湾岸都心蓝图读取失败：bayfront_buildings.json", exception);
		}
		Dushiyineng.LOGGER.info("[bayfront] 蓝图载入：{} 栋建筑、{} 个模板、{} 个地标",
				buildings.size(), buildings.stream().map(Building::template).distinct().count(),
				buildings.stream().filter(b -> b.kind().equals("landmark")).count());
		return new BayfrontPlan(surface, buildings);
	}

	private static InputStream open(String name) {
		InputStream in = BayfrontPlan.class.getClassLoader()
				.getResourceAsStream("data/dushiyineng/city/" + name);
		if (in == null) {
			throw new IllegalStateException("找不到资源 data/dushiyineng/city/" + name);
		}
		return in;
	}

	private static long chunkKey(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xffffffffL);
	}

	public boolean inBounds(int x, int z) {
		return x >= -HALF && x < HALF && z >= -HALF && z < HALF;
	}

	/** 越界返回 0（城市边界以外的草原由原版平坦生成器负责）。 */
	public int surface(int x, int z) {
		if (!inBounds(x, z)) {
			return S_GROUND;
		}
		return surface[(z + HALF) * SIZE + (x + HALF)] & 0xff;
	}

	public boolean chunkInCity(int chunkX, int chunkZ) {
		int minX = chunkX << 4;
		int minZ = chunkZ << 4;
		return minX >= -HALF && minX + 15 < HALF && minZ >= -HALF && minZ + 15 < HALF;
	}

	public List<Building> buildingsInChunk(int chunkX, int chunkZ) {
		return byChunk.getOrDefault(chunkKey(chunkX, chunkZ), List.of());
	}

	public List<Building> buildings() {
		return buildings;
	}

	/** 全城各地表码的格数（自测/统计用）。 */
	public int count(int code) {
		return code >= 0 && code < histogram.length ? histogram[code] : 0;
	}

	public int landmarkBuildings() {
		return (int) buildings.stream().filter(b -> "landmark".equals(b.kind())).count();
	}

	public Set<String> templates() {
		return templates;
	}

	/** 某个坐标是否可行走（路面 / 人行道 / 桥 / 广场 / 步道）——供道路图、行人使用。 */
	public boolean walkable(int x, int z) {
		if (!inBounds(x, z) || inBuilding(x, z)) {
			return false;
		}
		int code = surface(x, z);
		return code == S_SIDEWALK || code == S_PLAZA || code == S_PLAZA_LIGHT || code == S_PARK_PATH
				|| code == S_PROMENADE || code == S_ROAD_LOCAL || code == S_ROAD_COLLECTOR
				|| code == S_ROAD_ARTERIAL || code == S_ROAD_HIGHWAY || code == S_BRIDGE
				|| code == S_BRIDGE_RAIL || code == S_PIER || code == S_PARKING
				|| code == S_PAINT_WHITE || code == S_PAINT_YELLOW;
	}

	public boolean isWalkableSurface(int x, int z) {
		return walkable(x, z);
	}

	public boolean isRoad(int x, int z) {
		int code = surface(x, z);
		return code == S_ROAD_LOCAL || code == S_ROAD_COLLECTOR || code == S_ROAD_ARTERIAL
				|| code == S_ROAD_HIGHWAY || code == S_BRIDGE || code == S_PAINT_WHITE
				|| code == S_PAINT_YELLOW || code == S_BRIDGE_RAIL;
	}

	public boolean inBuilding(int x, int z) {
		if (!inBounds(x, z)) {
			return false;
		}
		return blocked[(z + HALF) * SIZE + (x + HALF)];
	}

	/** 从 (x,z) 向外螺旋找最近的一个可行走、不在建筑里的格子。 */
	public int[] nearestWalkable(int x, int z, int maxRadius) {
		for (int r = 0; r <= maxRadius; r += 2) {
			for (int dx = -r; dx <= r; dx += 2) {
				for (int dz = -r; dz <= r; dz += 2) {
					if (Math.abs(dx) != r && Math.abs(dz) != r) {
						continue;
					}
					if (walkable(x + dx, z + dz)) {
						return new int[]{x + dx, z + dz};
					}
				}
			}
		}
		return null;
	}

	/** 道路/人行道/桥面/标线/停车：公交站与车道节点的落点只用这一类，避免吸附到孤立的公园小径。 */
	public boolean isRoadside(int x, int z) {
		if (!inBounds(x, z) || inBuilding(x, z)) {
			return false;
		}
		int code = surface(x, z);
		return code == S_SIDEWALK || code == S_ROAD_LOCAL || code == S_ROAD_COLLECTOR
				|| code == S_ROAD_ARTERIAL || code == S_ROAD_HIGHWAY || code == S_BRIDGE
				|| code == S_BRIDGE_RAIL || code == S_PAINT_WHITE || code == S_PAINT_YELLOW
				|| code == S_PARKING;
	}

	/** 从 (x,z) 向外螺旋找最近的 road-side 格（公交/电车站吸附用）。 */
	public int[] nearestRoadside(int x, int z, int maxRadius) {
		for (int r = 0; r <= maxRadius; r += 2) {
			for (int dx = -r; dx <= r; dx += 2) {
				for (int dz = -r; dz <= r; dz += 2) {
					if (Math.abs(dx) != r && Math.abs(dz) != r) {
						continue;
					}
					if (isRoadside(x + dx, z + dz)) {
						return new int[]{x + dx, z + dz};
					}
				}
			}
		}
		return null;
	}
}
