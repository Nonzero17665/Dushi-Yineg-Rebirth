package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.block.DshBlocks;
import com.mojang.serialization.Codec;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;


/**
 * 城市生成 Feature。参考 BleedZone7 的 road_grid：
 * 平坦维度 + Biome Feature + 地块道路网格 + NBT 建筑模板，在城市区块生成时逐块放置。
 *
 * <p>建筑只把落在当前 chunk 内的部分写入当前 chunk，避免跨 chunk 写入在相邻区块生成时被覆盖。
 */
public final class CityGridFeature extends Feature<NoneFeatureConfiguration> {
	public static final int CELL = 128;
	public static final int ROAD_WIDTH = 10;
	public static final int CITY_HALF_CELLS = 8;
	public static final int BASE_Y = 64;
	/** 32×32 模块楼层的电梯厅本地坐标；与 citygen.py 的 (15,15) 保持一致。 */
	public static final int CORE_LOCAL_X = 15;
	public static final int CORE_LOCAL_Z = 15;

	private static final Map<ResourceLocation, BuildingModel> CACHE = new ConcurrentHashMap<>();
	/** 每个模板里解析不到注册表的方块 id 数量；自测把它当失败而不是静默变空气。 */
	private static final Map<ResourceLocation, Integer> UNKNOWN_BLOCKS = new ConcurrentHashMap<>();
	private static final Rotation[] ROTATIONS = {Rotation.NONE, Rotation.CLOCKWISE_90,
			Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};

	private record BlockEntry(BlockPos pos, BlockState state, CompoundTag nbt) {
	}

	private record BuildingModel(int width, int height, int depth, List<BlockEntry> blocks,
			Set<BlockPos> exposedGlass) {
	}

	public CityGridFeature(Codec<NoneFeatureConfiguration> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
		WorldGenLevel level = context.level();
		ChunkPos chunk = new ChunkPos(context.origin().getX() >> 4, context.origin().getZ() >> 4);
		int minX = chunk.getMinBlockX();
		int minZ = chunk.getMinBlockZ();

		if (!insideCity(minX, minZ) && !insideCity(minX + 15, minZ + 15)) {
			return false;
		}

		// 先铺路/广场，再放建筑；建筑地块内不会和道路带重叠。
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int worldX = minX + x;
				int worldZ = minZ + z;
					if (isCenterPlaza(worldX, worldZ)) {
						// 中央广场是行人广场，道路在广场边界终止，不能让大道穿过喷泉和候车亭。
						set(level, worldX, BASE_Y, worldZ, Blocks.POLISHED_ANDESITE);
					} else if (isRoad(worldX, worldZ)) {
						set(level, worldX, BASE_Y, worldZ, Blocks.BLACK_CONCRETE);
						if (isCrosswalk(worldX, worldZ)) {
							set(level, worldX, BASE_Y, worldZ, Blocks.WHITE_CONCRETE);
						} else if (isLaneMark(worldX, worldZ)) {
							set(level, worldX, BASE_Y, worldZ,
									isArterialMark(worldX, worldZ)
											? Blocks.YELLOW_CONCRETE : Blocks.WHITE_CONCRETE);
						} else if (isRoadEdge(worldX, worldZ)) {
							set(level, worldX, BASE_Y, worldZ, Blocks.POLISHED_ANDESITE);
						} else if (isManhole(worldX, worldZ, level.getSeed())) {
							set(level, worldX, BASE_Y, worldZ, Blocks.POLISHED_BLACKSTONE);
						}
					} else if (isSidewalk(worldX, worldZ)) {
						set(level, worldX, BASE_Y, worldZ, Blocks.SMOOTH_STONE);
						if (isLampPost(worldX, worldZ)) {
							set(level, worldX, BASE_Y + 1, worldZ, Blocks.POLISHED_BLACKSTONE);
							set(level, worldX, BASE_Y + 2, worldZ, Blocks.SEA_LANTERN);
						} else if (isNeonCorner(worldX, worldZ)) {
							set(level, worldX, BASE_Y + 1, worldZ, neon(level.getSeed(), worldX, worldZ));
							set(level, worldX, BASE_Y + 2, worldZ, Blocks.SEA_LANTERN);
						} else if (isStreetProp(worldX, worldZ, level.getSeed())) {
							placeStreetProp(level, worldX, worldZ, level.getSeed());
						}
					} else if (insideCity(worldX, worldZ)) {
					boolean park = isParkCell(worldX, worldZ, level.getSeed());
					set(level, worldX, BASE_Y, worldZ,
							park ? Blocks.GRASS_BLOCK : Blocks.LIGHT_GRAY_CONCRETE);
					if (park && Math.floorMod(worldX * 31 + worldZ * 17, 23) == 0) {
						set(level, worldX, BASE_Y + 1, worldZ, Blocks.OAK_LOG);
						set(level, worldX, BASE_Y + 2, worldZ, Blocks.OAK_LEAVES);
					}
				}
			}
		}

		// 广场中心喷泉与返回传送门
		if (chunk.x == 0 && chunk.z == 0) {
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 3; z++) {
					set(level, x, BASE_Y, z, Blocks.SMOOTH_QUARTZ);
				}
			}
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					set(level, x, BASE_Y + 1, z, Blocks.WATER);
				}
			}
			// 旧版广场裸传送门已移除；入口改为独立的空间枢纽建筑。
			// 广场树池，避免中心只剩一块广场板。
			for (int x : new int[]{-12, 12}) {
				for (int z : new int[]{-12, 12}) {
					set(level, x, BASE_Y, z, Blocks.OAK_LOG);
					set(level, x, BASE_Y + 1, z, Blocks.OAK_LOG);
					set(level, x, BASE_Y + 2, z, Blocks.OAK_LEAVES);
					set(level, x, BASE_Y + 3, z, Blocks.OAK_LEAVES);
				}
			}
			level.setBlock(new BlockPos(0, BASE_Y - 1, 0), Blocks.BEDROCK.defaultBlockState(),
					Block.UPDATE_CLIENTS);
		}

		for (CityBuildingSpec building : CityLayoutTable.get().buildings()) {
			placeBuildingPart(level, building, chunk);
		}
		placeFillerParts(level, chunk, level.getSeed());
		placeParkParts(level, chunk, level.getSeed());
		placeConstructionParts(level, chunk, level.getSeed());

		// 现实城市不做封闭城墙；外环路由道路系统承担城市边界。
		return true;
	}

	private static void placeBuildingPart(WorldGenLevel level, CityBuildingSpec building, ChunkPos chunk) {
		BuildingModel model = template(level, building.template());
		if (model == null) {
			return;
		}
		BlockPos origin = buildingOrigin(building, model);
		// 按 footprint 粗筛，支持 1×1 与 2×2 大楼。
		int span = building.footprint() * CELL - ROAD_WIDTH;
		if (!intersects(chunk, origin, span)) {
			return;
		}
		placeModel(level, model, origin, chunk, 0, building.baseY() == BASE_Y);
		if (model.height() >= 48) {
			CityFacade.decorateLandmark(level, origin, model.width(), model.depth(),
					model.height(), chunk, level.getSeed());
		}
	}

	private static boolean isConstructionCell(int cellX, int cellZ, long seed) {
		int distance = Math.max(Math.abs(cellX), Math.abs(cellZ));
		if (distance < 4 || distance > CITY_HALF_CELLS - 1 || isMainCell(cellX, cellZ)) {
			return false;
		}
		District district = district(cellX, cellZ);
		if (district != District.INDUSTRIAL && district != District.MIXED) {
			return false;
		}
		return Math.floorMod(mix(seed, cellX, cellZ), 37L) == 0L;
	}

	private static void placeConstructionParts(WorldGenLevel level, ChunkPos chunk, long seed) {
		int minCellX = Math.floorDiv(chunk.getMinBlockX(), CELL) - 1;
		int maxCellX = Math.floorDiv(chunk.getMaxBlockX(), CELL) + 1;
		int minCellZ = Math.floorDiv(chunk.getMinBlockZ(), CELL) - 1;
		int maxCellZ = Math.floorDiv(chunk.getMaxBlockZ(), CELL) + 1;
		for (int cellX = minCellX; cellX <= maxCellX; cellX++) {
			for (int cellZ = minCellZ; cellZ <= maxCellZ; cellZ++) {
				if (!isConstructionCell(cellX, cellZ, seed)) {
					continue;
				}
				BuildingModel model = template(level, id("construction_site"));
				if (model == null) {
					continue;
				}
				BlockPos origin = new BlockPos(cellX * CELL + (CELL - model.width()) / 2, BASE_Y,
						cellZ * CELL + (CELL - model.depth()) / 2);
				if (intersects(chunk, origin, model.width() - 1)) {
					placeModel(level, model, origin, chunk, 0, false);
				}
			}
		}
	}

	private static void placeParkParts(WorldGenLevel level, ChunkPos chunk, long seed) {
		int minCellX = Math.floorDiv(chunk.getMinBlockX(), CELL) - 1;
		int maxCellX = Math.floorDiv(chunk.getMaxBlockX(), CELL) + 1;
		int minCellZ = Math.floorDiv(chunk.getMinBlockZ(), CELL) - 1;
		int maxCellZ = Math.floorDiv(chunk.getMaxBlockZ(), CELL) + 1;
		for (int cellX = minCellX; cellX <= maxCellX; cellX++) {
			for (int cellZ = minCellZ; cellZ <= maxCellZ; cellZ++) {
				int distance = Math.max(Math.abs(cellX), Math.abs(cellZ));
				if (distance < 2 || distance > CITY_HALF_CELLS - 1
						|| isMainCell(cellX, cellZ) || !isParkCell(cellX * CELL, cellZ * CELL, seed)) {
					continue;
				}
				BuildingModel park = template(level, id("park"));
				if (park == null) {
					continue;
				}
				BlockPos origin = new BlockPos(cellX * CELL + (CELL - park.width()) / 2, BASE_Y,
						cellZ * CELL + (CELL - park.depth()) / 2);
				if (intersects(chunk, origin, park.width() - 1)) {
					placeModel(level, park, origin, chunk, 0, false);
				}
			}
		}
	}

	private static void placeFillerParts(WorldGenLevel level, ChunkPos chunk, long seed) {
		int minCellX = Math.floorDiv(chunk.getMinBlockX(), CELL) - 1;
		int maxCellX = Math.floorDiv(chunk.getMaxBlockX(), CELL) + 1;
		int minCellZ = Math.floorDiv(chunk.getMinBlockZ(), CELL) - 1;
		int maxCellZ = Math.floorDiv(chunk.getMaxBlockZ(), CELL) + 1;
		for (int cellX = minCellX; cellX <= maxCellX; cellX++) {
			for (int cellZ = minCellZ; cellZ <= maxCellZ; cellZ++) {
				for (FillerPlacement filler : filler(cellX, cellZ, seed)) {
					BlockPos origin = new BlockPos(cellX * CELL + filler.offsetX(), BASE_Y,
							cellZ * CELL + filler.offsetZ());
					if (filler.part() != null) {
						placePartBuilding(level, filler.part(), origin, chunk, filler.rotation(),
								seed, cellX, cellZ, filler.openSides());
						continue;
					}
					BuildingModel model = template(level, filler.template());
					if (model == null) {
						continue;
					}
					if (!intersects(chunk, origin, model.width() - 1)) {
						continue;
					}
					placeModel(level, model, origin, chunk, filler.rotation(), true);
				}
			}
		}
	}

	private static boolean intersects(ChunkPos chunk, BlockPos origin, int span) {
		return chunk.getMaxBlockX() >= origin.getX() && chunk.getMinBlockX() <= origin.getX() + span
				&& chunk.getMaxBlockZ() >= origin.getZ() && chunk.getMinBlockZ() <= origin.getZ() + span;
	}

	private static void placePartBuilding(WorldGenLevel level, PartBuilding part, BlockPos origin,
			ChunkPos chunk, int rotation, long seed, int cellX, int cellZ, int openSides) {
		// 立面装饰会伸出建筑 2 格；只处理真正相交的 chunk，避免无谓加载模板。
		if (!intersects(chunk, origin.offset(-2, 0, -2), 35)) {
			return;
		}
		BuildingModel lobby = template(level, part.lobby());
		if (lobby == null) {
			return;
		}
		long hash = mix(seed, cellX, cellZ);
		int floors = part.minFloors() + (int) Math.floorMod(hash >>> 12,
				part.maxFloors() - part.minFloors() + 1);
		floors += skylineBonus(part, cellX, cellZ, origin, hash);
		placeModel(level, lobby, origin, chunk, rotation, false);
		for (int floor = 1; floor < floors; floor++) {
			long floorHash = mix(seed, cellX * 31 + floor, cellZ * 17 + floor);
			ResourceLocation floorId = part.floors().get((int) Math.floorMod(floorHash,
					part.floors().size()));
			BuildingModel model = template(level, floorId);
			if (model == null) {
				continue;
			}
			placeModel(level, model, origin.above(floor * 4), chunk, rotation, false);
		}
		BuildingModel roof = template(level, part.roof());
		if (roof != null) {
			placeModel(level, roof, origin.above(floors * 4), chunk, rotation, false);
		}
		// 电梯面板贯穿所有楼层。
		// 新模块的电梯厅在楼层正中 (15,15)；旧 8,8 坐标只对应旧版半层平面。
		BlockPos core = rotate(new BlockPos(CORE_LOCAL_X, 0, CORE_LOCAL_Z), 32, 32, rotation);
		for (int floor = 0; floor < floors; floor++) {
			BlockPos elevator = origin.offset(core.getX(), 1 + floor * 4, core.getZ());
			if ((elevator.getX() >> 4) == chunk.x && (elevator.getZ() >> 4) == chunk.z) {
				level.setBlock(elevator,
						com.dushiyineng.block.DshBlocks.CITY_ELEVATOR.defaultBlockState(),
						Block.UPDATE_CLIENTS);
			}
		}
		int roofHeight = roof == null ? 0 : roof.height();
		CityFacade.decoratePart(level, origin, floors, origin.getY() + floors * 4 + roofHeight,
				part.style(), openSides, chunk, seed, cellX, cellZ);
	}

	private static void placeModel(WorldGenLevel level, BuildingModel model, BlockPos origin,
			ChunkPos chunk, int rotation, boolean autoElevator) {
		Rotation turns = ROTATIONS[Math.floorMod(rotation, 4)];
		for (BlockEntry entry : model.blocks()) {
			BlockPos local = rotate(entry.pos(), model.width(), model.depth(), rotation);
			BlockPos world = origin.offset(local);
			if ((world.getX() >> 4) != chunk.x || (world.getZ() >> 4) != chunk.z) {
				continue;
			}
			BlockState state = rotation == 0 ? entry.state() : entry.state().rotate(turns);
			// 朝外的玻璃里抽一部分换成自发光亮窗：夜里看起来是"整栋楼有灯亮着"，
			// 不依赖光影/资源包；白天则是一块浅色窗格，不影响立面辨识。
			if (isFacadeGlass(state) && model.exposedGlass().contains(entry.pos())
					&& isLitWindow(level.getSeed(), world)) {
				state = litWindowBlock(level.getSeed(), world);
			}
			level.setBlock(world, state, Block.UPDATE_CLIENTS);
			if (entry.nbt() != null) {
				loadBlockEntity(level, world, entry.nbt());
			}
		}
		// 电梯面板每个楼层一份，玩家上行后能在新楼层继续操作；电梯井本身不额外占方块。
		if (autoElevator && model.height() > 11) {
		BlockPos core = rotate(new BlockPos(CORE_LOCAL_X, 0, CORE_LOCAL_Z), model.width(),
				model.depth(), rotation);
			for (int floor = 0; 1 + floor * 4 < model.height(); floor++) {
				BlockPos elevator = origin.offset(core.getX(), 1 + floor * 4, core.getZ());
				if ((elevator.getX() >> 4) == chunk.x && (elevator.getZ() >> 4) == chunk.z) {
					level.setBlock(elevator,
							com.dushiyineng.block.DshBlocks.CITY_ELEVATOR.defaultBlockState(),
							Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/**
	 * 楼体里朝外的玻璃。只看四个水平方向：空气或缺失的邻居 = 朝外；
	 * 这样塔楼内缩后的立面玻璃也能识别出来。
	 */
	private static Set<BlockPos> exposedGlass(List<BlockEntry> entries) {
		Map<BlockPos, BlockState> states = new HashMap<>(entries.size());
		for (BlockEntry entry : entries) {
			states.put(entry.pos(), entry.state());
		}
		Set<BlockPos> result = new HashSet<>();
		for (BlockEntry entry : entries) {
			if (!isFacadeGlass(entry.state())) {
				continue;
			}
			BlockPos pos = entry.pos();
			if (isOpen(states, pos.offset(1, 0, 0)) || isOpen(states, pos.offset(-1, 0, 0))
					|| isOpen(states, pos.offset(0, 0, 1)) || isOpen(states, pos.offset(0, 0, -1))) {
				result.add(pos);
			}
		}
		return Set.copyOf(result);
	}

	/** 幕墙玻璃：旧模板用普通玻璃，读入新模板后改为浅蓝染色玻璃；二者都算可亮窗的窗面。 */
	private static boolean isFacadeGlass(BlockState state) {
		return state.is(Blocks.GLASS) || state.is(Blocks.LIGHT_BLUE_STAINED_GLASS);
	}

	private static boolean isOpen(Map<BlockPos, BlockState> states, BlockPos pos) {
		BlockState state = states.get(pos);
		return state == null || state.isAir();
	}

	/** 按世界坐标稳定抽亮窗；同一个种子每次生成结果一致。 */
	private static boolean isLitWindow(long seed, BlockPos world) {
		long value = mix(seed ^ ((long) world.getY() * 0x9E3779B97F4A7C15L),
				world.getX(), world.getZ());
		return Math.floorMod(value, 100L) < 20L;
	}

	/** 夜间亮窗：用原版 froglight / 海晶灯 / 菌光体替代旧 city_lit_window，暖冷混合。 */
	private static BlockState litWindowBlock(long seed, BlockPos world) {
		long value = mix(seed ^ ((long) world.getY() * 0x9E3779B97F4A7C15L),
				world.getX(), world.getZ());
		int pick = (int) Math.floorMod(value >>> 11, 100L);
		if (pick < 48) {
			return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
		}
		if (pick < 72) {
			return Blocks.SEA_LANTERN.defaultBlockState();
		}
		if (pick < 90) {
			return Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
		}
		return Blocks.SHROOMLIGHT.defaultBlockState();
	}

	/**
	 * 自测探针：读一个模板并返回朝外玻璃数量（读不到返回 -1）。
	 * 亮窗替换依赖这张表；表空了会悄悄退化成"一栋不亮灯的楼"。
	 */
	public static int exposedWindowCount(ServerLevel level, ResourceLocation id) {
		BuildingModel model = template(level, id);
		return model == null ? -1 : model.exposedGlass().size();
	}

	/**
	 * 自测探针：布局表、全部填充池、独立地标与模块化模板都必须可读且非空。
	 * 这条把"某个 NBT 没生成/被删/坏了"挡在进游戏之前。
	 */
	public static int validateAllTemplates(ServerLevel level) {
		Set<ResourceLocation> ids = new HashSet<>();
		for (CityBuildingSpec building : CityLayoutTable.get().buildings()) {
			ids.add(building.template());
		}
		ids.addAll(TALL_FILLERS);
		ids.addAll(MID_FILLERS);
		ids.addAll(LOW_FILLERS);
		ids.addAll(RESIDENTIAL_FILLERS);
		ids.addAll(CIVIC_FILLERS);
		ids.addAll(INDUSTRIAL_FILLERS);
		ids.addAll(List.of(id("mall"), id("bus_terminal"), id("subway"), id("gateway"),
				id("park"), id("construction_site")));
		for (PartBuilding part : ALL_PARTS) {
			ids.add(part.lobby());
			ids.addAll(part.floors());
			ids.add(part.roof());
		}
		int errors = 0;
		for (ResourceLocation id : ids) {
			BuildingModel model = template(level, id);
			if (model == null || model.blocks().isEmpty()) {
				errors++;
				Dushiyineng.LOGGER.error("[city-test] 建筑模板缺失或为空：{}", id);
			}
			int unknown = UNKNOWN_BLOCKS.getOrDefault(id, 0);
			if (unknown > 0) {
				errors += unknown;
			}
		}
		Dushiyineng.LOGGER.info("[city-test] 布局/填充/地标/模块模板合计 {} 个，错误={}",
				ids.size(), errors);
		return errors;
	}

	private static BlockPos rotate(BlockPos pos, int width, int depth, int rotation) {
		return switch (Math.floorMod(rotation, 4)) {
			case 1 -> new BlockPos(depth - 1 - pos.getZ(), pos.getY(), pos.getX());
			case 2 -> new BlockPos(width - 1 - pos.getX(), pos.getY(), depth - 1 - pos.getZ());
			case 3 -> new BlockPos(pos.getZ(), pos.getY(), width - 1 - pos.getX());
			default -> pos;
		};
	}

	private record FillerPlacement(ResourceLocation template, int rotation, int offsetX, int offsetZ,
			PartBuilding part, int openSides) {
	}

	/** 楼层模块建筑：lobby + 可重复标准层 + roof。 */
	private record PartBuilding(ResourceLocation lobby, List<ResourceLocation> floors,
			ResourceLocation roof, int minFloors, int maxFloors, CityFacade.Style style) {
	}

	private static final PartBuilding PART_OFFICE = new PartBuilding(
			id("part_lobby_a"), List.of(id("part_office_floor_a"), id("part_office_floor_b"),
					id("part_office_floor_c")),
			id("part_roof_a"), 4, 15, CityFacade.Style.OFFICE);
	private static final PartBuilding PART_APARTMENT = new PartBuilding(
			id("part_lobby_b"), List.of(id("part_apartment_floor_a"), id("part_apartment_floor_b"),
					id("part_apartment_floor_c")),
			id("part_roof_b"), 3, 7, CityFacade.Style.RESIDENTIAL);
	private static final PartBuilding PART_HOTEL = new PartBuilding(
			id("part_lobby_hotel"), List.of(id("part_hotel_floor_a"), id("part_hotel_floor_b"),
					id("part_hotel_floor_c")),
			id("part_roof_hotel"), 4, 11, CityFacade.Style.HOTEL);
	private static final PartBuilding PART_RETAIL = new PartBuilding(
			id("part_lobby_shop"), List.of(id("part_retail_floor_a"), id("part_retail_floor_b")),
			id("part_roof_c"), 2, 4, CityFacade.Style.RETAIL);
	private static final PartBuilding PART_CIVIC = new PartBuilding(
			id("part_lobby_civic"), List.of(id("part_civic_floor_a"), id("part_civic_floor_b")),
			id("part_roof_civic"), 3, 5, CityFacade.Style.CIVIC);
	private static final PartBuilding PART_HOSPITAL = new PartBuilding(
			id("part_lobby_hospital"), List.of(id("part_hospital_floor_a"),
					id("part_hospital_floor_b")),
			id("part_roof_hospital"), 3, 6, CityFacade.Style.HOSPITAL);
	private static final PartBuilding PART_LAB = new PartBuilding(
			id("part_lobby_lab"), List.of(id("part_lab_floor_a"), id("part_lab_floor_b")),
			id("part_roof_lab"), 3, 7, CityFacade.Style.LAB);
	private static final PartBuilding PART_ACADEMY = new PartBuilding(
			id("part_lobby_academy"), List.of(id("part_academy_floor_a"),
					id("part_academy_floor_b")),
			id("part_roof_academy"), 3, 5, CityFacade.Style.ACADEMY);
	private static final PartBuilding PART_LIBRARY = new PartBuilding(
			id("part_lobby_library"), List.of(id("part_library_floor_a")),
			id("part_roof_library"), 3, 5, CityFacade.Style.LIBRARY);
	private static final List<PartBuilding> ALL_PARTS = List.of(PART_OFFICE, PART_APARTMENT,
			PART_HOTEL, PART_RETAIL, PART_CIVIC, PART_HOSPITAL, PART_LAB, PART_ACADEMY,
			PART_LIBRARY);

	/** 128×128 街区内的四个标准地块，建筑不随机撒点。 */
	private static final int[][] LOTS = {{14, 14}, {48, 14}, {82, 14},
			{14, 48}, {48, 48}, {82, 48}, {14, 82}, {48, 82}, {82, 82}};

	private static final List<ResourceLocation> TALL_FILLERS = List.of(
			id("office_a"), id("office_b"), id("hotel"), id("bank"), id("tower_a"));
	private static final List<ResourceLocation> MID_FILLERS = List.of(
			id("apartment"), id("apartment_b"), id("library"), id("academy"), id("clinic"));
	private static final List<ResourceLocation> LOW_FILLERS = List.of(
			id("apartment_c"), id("shop"), id("convenience"), id("community_center"),
			id("cafeteria"), id("training_hall"), id("corner_shop"), id("rowhouse"),
			id("rowhouse_b"), id("parking_garage"));
	private static final List<ResourceLocation> RESIDENTIAL_FILLERS = List.of(
			id("rowhouse"), id("rowhouse_b"), id("apartment"), id("apartment_b"),
			id("apartment_c"), id("residential_block"), id("corner_shop"));
	private static final List<ResourceLocation> CIVIC_FILLERS = List.of(
			id("library"), id("academy"), id("clinic"), id("community_center"),
			id("civic_hall"), id("low_office"));
	private static final List<ResourceLocation> INDUSTRIAL_FILLERS = List.of(
			id("workshop"), id("parking_garage"), id("warehouse"), id("power_station"),
			id("convenience"), id("cafeteria"));

	private static List<FillerPlacement> filler(int cellX, int cellZ, long seed) {
		int distance = Math.max(Math.abs(cellX), Math.abs(cellZ));
		if (distance < 2 || distance > CITY_HALF_CELLS - 1 || isMainCell(cellX, cellZ)) {
			return List.of();
		}
		long hash = mix(seed, cellX, cellZ);
		// 少量完整街区留作公园/广场或施工地块。
		if (isParkCell(cellX * CELL, cellZ * CELL, seed)
				|| isConstructionCell(cellX, cellZ, seed)) {
			return List.of();
		}
		List<FillerPlacement> result = new ArrayList<>(LOTS.length);
		District district = district(cellX, cellZ);
		for (int lot = 0; lot < LOTS.length; lot++) {
			int rotation = LOTS[lot][1] < CELL / 2 ? 0 : 2;
			int openSides = 0;
			if (LOTS[lot][0] == 14) {
				openSides |= CityFacade.SIDE_WEST;
			}
			if (LOTS[lot][0] == 82) {
				openSides |= CityFacade.SIDE_EAST;
			}
			if (LOTS[lot][1] == 14) {
				openSides |= CityFacade.SIDE_NORTH;
			}
			if (LOTS[lot][1] == 82) {
				openSides |= CityFacade.SIDE_SOUTH;
			}
			PartBuilding part = partFor(district, lot, distance, hash);
			if (part != null) {
				result.add(new FillerPlacement(null, rotation, LOTS[lot][0], LOTS[lot][1], part,
						openSides));
				continue;
			}
			List<ResourceLocation> pool;
			if (district == District.CBD && distance <= 4 && lot == 0
					&& Math.floorMod(hash >>> 41, 4L) == 0L) {
				pool = TALL_FILLERS;
			} else if (district == District.CBD && distance <= 8 && lot < 3) {
				pool = MID_FILLERS;
			} else if (district == District.RESIDENTIAL) {
				pool = lot < 2 ? RESIDENTIAL_FILLERS : LOW_FILLERS;
			} else if (district == District.CIVIC) {
				pool = CIVIC_FILLERS;
			} else if (district == District.INDUSTRIAL) {
				pool = INDUSTRIAL_FILLERS;
			} else {
				pool = LOW_FILLERS;
			}
			ResourceLocation template = pool.get((int) Math.floorMod(hash >>> (17 + lot * 7), pool.size()));
			result.add(new FillerPlacement(template, rotation, LOTS[lot][0], LOTS[lot][1], null,
					openSides));
		}
		return result;
	}

	private static boolean isMainCell(int cellX, int cellZ) {
		for (CityBuildingSpec building : CityLayoutTable.get().buildings()) {
			int span = building.footprint();
			if (cellX >= building.cellX() && cellX < building.cellX() + span
					&& cellZ >= building.cellZ() && cellZ < building.cellZ() + span) {
				return true;
			}
		}
		return false;
	}

	private enum District {
		CBD, RESIDENTIAL, CIVIC, INDUSTRIAL, MIXED
	}

	private static PartBuilding partFor(District district, int lot, int distance, long hash) {
		if (district == District.RESIDENTIAL) {
			return lot < 2 ? PART_APARTMENT : PART_RETAIL;
		}
		if (district == District.CIVIC) {
			long pick = Math.floorMod(hash >>> 37, 12L);
			if (pick == 0L) {
				return PART_LIBRARY;
			} else if (pick == 1L) {
				return PART_ACADEMY;
			} else if (pick == 2L) {
				return PART_HOSPITAL;
			} else if (pick == 3L) {
				return PART_LAB;
			}
			return PART_CIVIC;
		}
		if (district == District.CBD) {
			if (lot == 0 && distance <= 4 && Math.floorMod(hash >>> 41, 4L) == 0L) {
				return null; // 保留一个真正的全塔楼地块
			}
			if (lot < 2) {
				return PART_OFFICE;
			}
			if (lot == 2) {
				long pick = Math.floorMod(hash >>> 29, 6L);
				if (pick == 0L) {
					return PART_HOTEL;
				} else if (pick == 1L) {
					return PART_LAB;
				}
			}
			return PART_RETAIL;
		}
		if (district == District.MIXED) {
			if (lot == 0) {
				return PART_OFFICE;
			}
			if (lot == 1 && Math.floorMod(hash >>> 43, 3L) == 0L) {
				return PART_HOTEL;
			}
			return PART_RETAIL;
		}
		return null; // 工业区保留完整厂房/停车楼资产
	}

	/**
	 * 天际线编排：中央商务区（距离 2–4 个街区）只抬升转角地块的办公/酒店，
	 * 形成一圈有高度差的地标簇，而不是每栋楼都随机变高。
	 */
	private static int skylineBonus(PartBuilding part, int cellX, int cellZ, BlockPos origin, long hash) {
		if (part.style() != CityFacade.Style.OFFICE && part.style() != CityFacade.Style.HOTEL) {
			return 0;
		}
		int distance = Math.max(Math.abs(cellX), Math.abs(cellZ));
		if (distance < 2 || distance > 4) {
			return 0;
		}
		int offsetX = origin.getX() - cellX * CELL;
		int offsetZ = origin.getZ() - cellZ * CELL;
		boolean corner = (offsetX == 14 || offsetX == 82)
				&& (offsetZ == 14 || offsetZ == 82);
		if (!corner) {
			return 0;
		}
		return 2 + (int) Math.floorMod(hash >>> 45, 3);
	}

	private static District district(int cellX, int cellZ) {
		int distance = Math.max(Math.abs(cellX), Math.abs(cellZ));
		if (distance <= 4) {
			return District.CBD;
		}
		if (cellZ >= 4) {
			return District.RESIDENTIAL;
		}
		if (cellX <= -4) {
			return District.CIVIC;
		}
		if (cellZ <= -4) {
			return District.INDUSTRIAL;
		}
		return District.MIXED;
	}

	private static long mix(long seed, int x, int z) {
		long value = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
		value ^= value >>> 30;
		value *= 0xBF58476D1CE4E5B9L;
		value ^= value >>> 27;
		value *= 0x94D049BB133111EBL;
		return value ^ (value >>> 31);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city/" + path);
	}

	private static void loadBlockEntity(WorldGenLevel level, BlockPos world, CompoundTag saved) {
		BlockEntity blockEntity = level.getBlockEntity(world);
		if (blockEntity == null) {
			return;
		}
		CompoundTag tag = saved.copy();
		tag.putInt("x", world.getX());
		tag.putInt("y", world.getY());
		tag.putInt("z", world.getZ());
		blockEntity.loadWithComponents(tag, level.registryAccess());
	}

	private static BuildingModel template(WorldGenLevel level, ResourceLocation id) {
		BuildingModel cached = CACHE.get(id);
		if (cached != null) {
			return cached;
		}
		ServerLevel serverLevel = level.getLevel();
		ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
				"structures/" + id.getPath() + ".nbt");
		try (InputStream input = serverLevel.getServer().getResourceManager()
				.getResource(resourceId).orElseThrow().open()) {
			CompoundTag root = NbtIo.readCompressed(input, NbtAccounter.unlimitedHeap());
			ListTag size = root.getList("size", 3);
			int width = size.getInt(0);
			int height = size.getInt(1);
			int depth = size.getInt(2);
			ListTag palette = root.getList("palette", 10);
			List<BlockState> states = new ArrayList<>(palette.size());
			int unknownBlocks = 0;
				for (int i = 0; i < palette.size(); i++) {
					CompoundTag entry = palette.getCompound(i);
					ResourceLocation blockId = ResourceLocation.tryParse(entry.getString("Name"));
					Block block = blockId == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(blockId);
					if (block == Blocks.AIR && blockId != null && !"air".equals(blockId.getPath())) {
						Dushiyineng.LOGGER.warn("[city] 模板 {} 引用了未知方块：{}", id, blockId);
						unknownBlocks++;
					}
					states.add(blockState(block, entry));
				}
			if (unknownBlocks > 0) {
				UNKNOWN_BLOCKS.put(id, unknownBlocks);
			} else {
				UNKNOWN_BLOCKS.remove(id);
			}
			ListTag blocks = root.getList("blocks", 10);
			List<BlockEntry> entries = new ArrayList<>(blocks.size());
			for (int i = 0; i < blocks.size(); i++) {
				CompoundTag entry = blocks.getCompound(i);
				ListTag pos = entry.getList("pos", 3);
				int state = entry.getInt("state");
				if (state >= 0 && state < states.size()) {
					CompoundTag blockNbt = entry.contains("nbt", 10)
							? entry.getCompound("nbt").copy() : null;
					entries.add(new BlockEntry(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)),
							states.get(state), blockNbt));
				}
			}
			Set<BlockPos> exposedGlass = exposedGlass(entries);
			BuildingModel model = new BuildingModel(width, height, depth, List.copyOf(entries),
					exposedGlass);
			CACHE.put(id, model);
			Dushiyineng.LOGGER.debug("[city] 模板 {} 读取成功：{} 方块", id, entries.size());
			return model;
		} catch (Exception exception) {
			Dushiyineng.LOGGER.warn("[city] 建筑模板读取失败 {}：{}", id, exception.getMessage());
			return null;
		}
	}

	private static BlockState blockState(Block block, CompoundTag paletteEntry) {
		BlockState state = block.defaultBlockState();
		if (!paletteEntry.contains("Properties")) {
			return state;
		}
		CompoundTag properties = paletteEntry.getCompound("Properties");
		for (String key : properties.getAllKeys()) {
			Property<?> property = block.getStateDefinition().getProperty(key);
			if (property == null) {
				continue;
			}
			Optional<?> value = property.getValue(properties.getString(key));
			if (value.isEmpty()) {
				continue;
			}
			state = setProperty(state, property, value.get());
		}
		return state;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static BlockState setProperty(BlockState state, Property property, Object value) {
		return state.setValue(property, (Comparable) value);
	}

	private static BlockPos buildingOrigin(CityBuildingSpec building, BuildingModel model) {
		int cellSpan = building.footprint() * CELL;
		return new BlockPos(building.cellX() * CELL + (cellSpan - model.width()) / 2,
				building.baseY(),
				building.cellZ() * CELL + (cellSpan - model.depth()) / 2);
	}

	/** 建筑从道路半宽之外开始，给每侧留一格人行道余量。 */
	private static int inset(int boundary) {
		int abs = Math.abs(boundary);
		int width;
		if (abs == 0) {
			width = 10;
		} else if (abs == 128) {
			width = 8;
		} else if (abs == 256) {
			width = 12;
		} else {
			width = 6;
		}
		return width / 2 + 1;
	}

	private static boolean insideCity(int x, int z) {
		int half = CITY_HALF_CELLS * CELL;
		return x >= -half - CELL && x <= half + CELL && z >= -half - CELL && z <= half + CELL;
	}

	/**
	 * 道路分级：外环 12 格、主干道 10 格、次干道 8 格、街区道路 6 格。
	 * 每条中心线向两侧展开半宽，不是只画一格中心线。
	 * 建筑从地块内 ROAD_WIDTH 格之后开始，因此道路升级不会吃掉建筑主体。
	 */
	public static int roadWidth(int x, int z) {
		int width = 0;
		int[] secondary = {-512, 512};
		int[] ring = {-CITY_HALF_CELLS * CELL, CITY_HALF_CELLS * CELL};
		// 中央大道 24 格，双向四车道。
		if (Math.abs(x) <= 11 || Math.abs(z) <= 11) {
			width = Math.max(width, 24);
		}
		// 次干道 16 格。
		for (int center : secondary) {
			if (Math.abs(x - center) <= 7 || Math.abs(z - center) <= 7) {
				width = Math.max(width, 16);
			}
		}
		// 外环路 32 格。
		for (int center : ring) {
			if (Math.abs(x - center) <= 15 || Math.abs(z - center) <= 15) {
				width = Math.max(width, 32);
			}
		}
		// 128 格街区道路 10 格，双向两车道。
		int rx = Math.floorMod(x, CELL);
		int rz = Math.floorMod(z, CELL);
		if (rx <= 4 || rx >= 124 || rz <= 4 || rz >= 124) {
			width = Math.max(width, 10);
		}
		return width;
	}

	public static boolean isRoad(int x, int z) {
		return roadWidth(x, z) > 0;
	}

	private static boolean isRoadEdge(int x, int z) {
		return isRoad(x, z) && (!isRoad(x - 1, z) || !isRoad(x + 1, z)
				|| !isRoad(x, z - 1) || !isRoad(x, z + 1));
	}

	public static boolean isCenterPlaza(int x, int z) {
		return x >= -48 && x <= 48 && z >= -48 && z <= 48;
	}

	/** 沿道路外缘铺 3 格人行道，广场单独铺石板。 */
	public static boolean isSidewalk(int x, int z) {
		if (isRoad(x, z) || isCenterPlaza(x, z)) {
			return false;
		}
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				if (isRoad(x + dx, z + dz)) {
					return true;
				}
			}
		}
		return false;
	}

	/** 道路中心线：主干道、次干道、外环以及每个 32 格地块道路。 */
	private static boolean isCenterline(int coordinate) {
		int abs = Math.abs(coordinate);
		return abs == 0 || abs == 512 || abs == CITY_HALF_CELLS * CELL
				|| Math.floorMod(coordinate, CELL) == 0;
	}

	private static boolean isLaneMark(int x, int z) {
		return isRoad(x, z)
				&& ((isCenterline(x) && Math.floorMod(z, 8) < 3)
						|| (isCenterline(z) && Math.floorMod(x, 8) < 3));
	}

	private static boolean isArterialMark(int x, int z) {
		return isLaneMark(x, z) && (x == 0 || z == 0);
	}

	private static boolean isLampPost(int x, int z) {
		return isSidewalk(x, z) && Math.floorMod(x, 16) == 0 && Math.floorMod(z, 16) == 8;
	}

	private static boolean isParkCell(int x, int z, long seed) {
		int cellX = Math.floorDiv(x, CELL);
		int cellZ = Math.floorDiv(z, CELL);
		return Math.floorMod(mix(seed, cellX, cellZ), 29L) == 0L;
	}

	private static boolean isCrosswalk(int x, int z) {
		int centerX = Math.round((float) x / CELL) * CELL;
		int centerZ = Math.round((float) z / CELL) * CELL;
		int dx = Math.abs(x - centerX);
		int dz = Math.abs(z - centerZ);
		int half = Math.max(5, roadWidth(centerX, centerZ) / 2);
		return (dx <= half && dz >= 3 && dz <= 7)
				|| (dz <= half && dx >= 3 && dx <= 7);
	}

	private static boolean isManhole(int x, int z, long seed) {
		if (!isRoad(x, z) || isLaneMark(x, z) || isRoadEdge(x, z)) {
			return false;
		}
		return Math.floorMod(mix(seed, x, z), 211L) == 0L;
	}

	private static boolean isNeonCorner(int x, int z) {
		// 每个路口的四个角都竖霓虹：原来只命中一个象限，夜里路口几乎不亮。
		return isSidewalk(x, z) && isNeonCoordinate(x) && isNeonCoordinate(z);
	}

	private static boolean isNeonCoordinate(int coordinate) {
		int mod = Math.floorMod(coordinate, 64);
		return mod == 5 || mod == 59;
	}

	private static boolean isStreetProp(int x, int z, long seed) {
		if (!isSidewalk(x, z) || isLampPost(x, z) || isNeonCorner(x, z)) {
			return false;
		}
		return Math.floorMod(mix(seed, x, z), 127L) == 0L;
	}

	private static void placeStreetProp(WorldGenLevel level, int x, int z, long seed) {
		int kind = (int) Math.floorMod(mix(seed, x, z) >>> 16, 6);
		switch (kind) {
			// 长椅
			case 0 -> set(level, x, BASE_Y + 1, z, Blocks.SPRUCE_STAIRS);
			// 花箱 / 盆栽
			case 1 -> set(level, x, BASE_Y + 1, z, Blocks.POTTED_BAMBOO);
			// 垃圾桶
			case 2 -> {
				set(level, x, BASE_Y + 1, z, Blocks.CAULDRON);
			}
			// 行道树
			case 3 -> {
				set(level, x, BASE_Y + 1, z, Blocks.OAK_LOG);
				set(level, x, BASE_Y + 2, z, Blocks.OAK_LEAVES);
				set(level, x, BASE_Y + 3, z, Blocks.OAK_LEAVES);
			}
			// 自动售货机
			case 4 -> {
				set(level, x, BASE_Y + 1, z, Blocks.WHITE_CONCRETE);
				set(level, x, BASE_Y + 2, z, Blocks.CYAN_STAINED_GLASS);
			}
			default -> {
				set(level, x, BASE_Y + 1, z, Blocks.DISPENSER);
				set(level, x, BASE_Y + 2, z, Blocks.GLASS);
			}
		}
	}

	private static net.minecraft.world.level.block.Block neon(long seed, int x, int z) {
		return switch ((int) Math.floorMod(mix(seed, x, z) >>> 23, 4)) {
			case 0 -> Blocks.SEA_LANTERN;
			case 1 -> Blocks.PEARLESCENT_FROGLIGHT;
			case 2 -> Blocks.OCHRE_FROGLIGHT;
			default -> Blocks.SHROOMLIGHT;
		};
	}

	private static void placeGate(WorldGenLevel level, int x, int y, int z) {
		for (int dx = -2; dx <= 2; dx++) {
			set(level, x + dx, y, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
			set(level, x + dx, y + 4, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		}
		for (int dy = 1; dy <= 3; dy++) {
			set(level, x - 2, y + dy, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
			set(level, x + 2, y + dy, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 1; dy <= 3; dy++) {
				set(level, x + dx, y + dy, z, com.dushiyineng.block.DshBlocks.CITY_PORTAL);
			}
		}
	}

	private static void buildWallParts(WorldGenLevel level, ChunkPos chunk) {
		int half = CITY_HALF_CELLS * CELL;
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				boolean xWall = x == -half || x == half;
				boolean zWall = z == -half || z == half;
				if (!xWall && !zWall) {
					continue;
				}
				// 四条主路与围墙相交处留 11 格门洞，避免城市把自己封死。
				boolean gate = (xWall && Math.abs(z) <= 5) || (zWall && Math.abs(x) <= 5);
				if (gate) {
					buildWallGate(level, x, z, xWall, zWall, half);
					continue;
				}
				for (int y = BASE_Y + 1; y <= BASE_Y + 8; y++) {
					set(level, x, y, z, (y == BASE_Y + 3 || y == BASE_Y + 7)
							? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE);
				}
			}
		}
	}

	private static void buildWallGate(WorldGenLevel level, int x, int z, boolean xWall, boolean zWall,
			int half) {
		boolean pillar = xWall ? Math.abs(z) == 5 : Math.abs(x) == 5;
		boolean beam = xWall ? Math.abs(z) < 5 : Math.abs(x) < 5;
		if (pillar) {
			for (int y = BASE_Y + 1; y <= BASE_Y + 6; y++) {
				set(level, x, y, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
			}
		}
		if (beam) {
			set(level, x, BASE_Y + 6, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		}
		// 门洞底部铺一道城市路面，保证从门洞走出去不会掉进墙体缝隙。
		set(level, x, BASE_Y, z, Blocks.POLISHED_BLACKSTONE);
	}

	private static void set(WorldGenLevel level, int x, int y, int z, Block block) {
		set(level, x, y, z, block.defaultBlockState());
	}

	private static void set(WorldGenLevel level, int x, int y, int z, BlockState state) {
		level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_CLIENTS);
	}

}
