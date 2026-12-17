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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 学园都市 · 湾岸都心（v2）的世界生成 Feature。
 *
 * <p>与 v1 的「128 格均质棋盘」不同：这里只做两件事——
 * <ol>
 *   <li>按 {@link BayfrontPlan} 的 2048×2048 蓝图铺地表：澄湾/澄川水系、中央公园、
 *       环海高速 + 主干 + 次干 + 支路 + 标线 + 人行道；</li>
 *   <li>按蓝图放置 500 余栋建筑（12 景 + 命名设施 + 程序化街坊），并把模板裁剪到当前 chunk。</li>
 * </ol>
 * 蓝图的几何来自 {@code tools/city_blueprint_v2.py}（与概念总图同一套数据），
 * 所以改城市 = 改蓝图数据，不再到处改坐标常量。
 */
public final class CityGridFeature extends Feature<NoneFeatureConfiguration> {
	/** 兼容旧接口：CityBuildingSpec / CityRoadGraph 仍引用这些常量。 */
	public static final int CELL = 128;
	public static final int ROAD_WIDTH = 10;
	public static final int CITY_HALF_CELLS = 8;
	public static final int BASE_Y = BayfrontPlan.BASE_Y;
	public static final int CORE_LOCAL_X = 15;
	public static final int CORE_LOCAL_Z = 15;

	private static final Map<ResourceLocation, BuildingModel> CACHE = new ConcurrentHashMap<>();
	/** 每个模板里解析不到注册表的方块 id 数量；自测把它当失败而不是静默变空气。 */
	private static final Map<ResourceLocation, Integer> UNKNOWN_BLOCKS = new ConcurrentHashMap<>();
	private static final Rotation[] ROTATIONS = {Rotation.NONE, Rotation.CLOCKWISE_90,
			Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};

	/** 这些是单层/定制地标，没有「(15,15) 电梯厅」结构，不自动插电梯面板。 */
	private static final Set<String> NO_AUTO_ELEVATOR = Set.of(
			"clock_tower", "gymnasium", "expo_center", "observatory", "hub", "old_town_gate",
			"yunta", "central_station", "grand_theater", "ferris_wheel", "lighthouse",
			"academy_gate", "sports_field", "central_park", "forest_glade", "forecourt",
			"gateway", "bus_terminal", "subway",
			"aurora_tower", "helios_tower", "terra_tower", "harbor_terminal", "gantry_crane");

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
		BayfrontPlan plan = BayfrontPlan.get();
		if (!plan.chunkInCity(chunk.x, chunk.z)) {
			return false;
		}
		int minX = chunk.getMinBlockX();
		int minZ = chunk.getMinBlockZ();
		long seed = level.getSeed();

		// 1) 地表：水、草地、铺地、道路、标线、桥面
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int wx = minX + x;
				int wz = minZ + z;
				int code = plan.surface(wx, wz);
				applySurface(level, wx, wz, code);
				if (code == BayfrontPlan.S_SIDEWALK) {
					decorateSidewalk(level, wx, wz, seed);
				} else if (code == BayfrontPlan.S_PARK_PATH) {
					decorateGreenPath(level, wx, wz, seed);
				}
			}
		}

		// 2) 公园树木（扫描 ±3 格边缘，让跨 chunk 的树冠在相邻 chunk 也能补全）
		for (int dx = -3; dx < 19; dx++) {
			for (int dz = -3; dz < 19; dz++) {
				int wx = minX + dx;
				int wz = minZ + dz;
				if (plan.surface(wx, wz) != BayfrontPlan.S_PARK) {
					continue;
				}
				long h = mix(seed, wx, wz);
				if (Math.floorMod(h, 121L) == 0L) {
					parkTree(level, chunk, wx, wz, h);
				} else if (Math.floorMod(h >>> 13, 23L) == 0L) {
					// 草甸花斑：绿地 / 绿环 / 环城林带在树下与空地上有野花，不至于是一片纯绿。
					Block flower = switch ((int) Math.floorMod(h >>> 27, 6L)) {
						case 0 -> Blocks.DANDELION;
						case 1 -> Blocks.POPPY;
						case 2 -> Blocks.CORNFLOWER;
						case 3 -> Blocks.AZURE_BLUET;
						case 4 -> Blocks.OXEYE_DAISY;
						default -> Blocks.LILY_OF_THE_VALLEY;
					};
					BlockPos pos = new BlockPos(wx, BASE_Y + 1, wz);
					if ((wx >> 4) == chunk.x && (wz >> 4) == chunk.z
							&& level.getBlockState(pos).isAir()) {
						setState(level, pos, flower.defaultBlockState());
					}
				}
			}
		}

		// 3) 建筑（模板只写入当前 chunk 的部分）
		for (BayfrontPlan.Building building : plan.buildingsInChunk(chunk.x, chunk.z)) {
			placeBuilding(level, building, chunk);
		}
		return true;
	}

	// -----------------------------------------------------------------------
	// 地表
	// -----------------------------------------------------------------------
	private static void applySurface(WorldGenLevel level, int wx, int wz, int code) {
		BlockPos pos = new BlockPos(wx, BASE_Y, wz);
		switch (code) {
			case BayfrontPlan.S_WATER -> {
				set(level, pos, Blocks.AIR);
				set(level, pos.below(), Blocks.WATER);
			}
			case BayfrontPlan.S_PARK -> set(level, pos, Blocks.GRASS_BLOCK);
			case BayfrontPlan.S_SAND -> set(level, pos, Blocks.SAND);
			case BayfrontPlan.S_OLD_STONE -> set(level, pos, Blocks.STONE_BRICKS);
			case BayfrontPlan.S_CAMPUS_STONE -> set(level, pos, Blocks.SMOOTH_STONE);
			case BayfrontPlan.S_CBD_STONE -> set(level, pos, Blocks.POLISHED_ANDESITE);
			case BayfrontPlan.S_PLAZA -> set(level, pos, Blocks.POLISHED_ANDESITE);
			case BayfrontPlan.S_SIDEWALK -> set(level, pos, Blocks.SMOOTH_STONE);
			case BayfrontPlan.S_PARK_PATH -> set(level, pos, Blocks.DIRT_PATH);
			case BayfrontPlan.S_ROAD_LOCAL -> set(level, pos, Blocks.GRAY_CONCRETE);
			case BayfrontPlan.S_ROAD_COLLECTOR, BayfrontPlan.S_ROAD_ARTERIAL,
					BayfrontPlan.S_ROAD_HIGHWAY -> set(level, pos, Blocks.BLACK_CONCRETE);
			case BayfrontPlan.S_PAINT_WHITE -> set(level, pos, Blocks.WHITE_CONCRETE);
			case BayfrontPlan.S_PAINT_YELLOW -> set(level, pos, Blocks.YELLOW_CONCRETE);
			case BayfrontPlan.S_BRIDGE -> {
				set(level, pos, Blocks.BLACK_CONCRETE);
				set(level, pos.below(), Blocks.WATER);
			}
			case BayfrontPlan.S_BRIDGE_RAIL -> {
				set(level, pos, Blocks.POLISHED_ANDESITE);
				set(level, pos.below(), Blocks.WATER);
			}
			case BayfrontPlan.S_PIER -> set(level, pos, Blocks.DARK_OAK_PLANKS);
			case BayfrontPlan.S_PARKING -> set(level, pos, Blocks.GRAY_CONCRETE);
			case BayfrontPlan.S_PLAZA_LIGHT -> set(level, pos, Blocks.SMOOTH_QUARTZ);
			case BayfrontPlan.S_PROMENADE -> set(level, pos, Blocks.SMOOTH_STONE);
			default -> set(level, pos, Blocks.LIGHT_GRAY_CONCRETE);
		}
	}

	private static void set(WorldGenLevel level, BlockPos pos, Block block) {
		level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	private static void setState(WorldGenLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
	}

	// -----------------------------------------------------------------------
	// 公园树 / 行道树 / 路灯
	// -----------------------------------------------------------------------
	private static void putIfInChunk(WorldGenLevel level, ChunkPos chunk, int x, int y, int z,
			BlockState state) {
		if ((x >> 4) == chunk.x && (z >> 4) == chunk.z) {
			level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_CLIENTS);
		}
	}

	private static void parkTree(WorldGenLevel level, ChunkPos chunk, int wx, int wz, long h) {
		int variant = (int) Math.floorMod(h >>> 20, 10L);
		Block log;
		Block leaves;
		if (variant < 6) {
			log = Blocks.OAK_LOG;
			leaves = Blocks.OAK_LEAVES;
		} else if (variant < 8) {
			log = Blocks.BIRCH_LOG;
			leaves = Blocks.BIRCH_LEAVES;
		} else {
			log = Blocks.CHERRY_LOG;
			leaves = Blocks.CHERRY_LEAVES;
		}
		int trunk = 4 + (int) Math.floorMod(h >>> 7, 3L); // 4–6 格
		BlockState logState = log.defaultBlockState();
		BlockState leafState = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (int i = 1; i <= trunk; i++) {
			putIfInChunk(level, chunk, wx, BASE_Y + i, wz, logState);
		}
		int top = BASE_Y + trunk;
		for (int dy = -2; dy <= 2; dy++) {
			int radius = dy >= 1 ? 1 : 2;
			if (dy == -2) {
				radius = 2;
			}
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (dx * dx + dz * dz > radius * radius + 1) {
						continue;
					}
					if (dy == 2 && Math.abs(dx) + Math.abs(dz) > 1) {
						continue;
					}
					int x = wx + dx;
					int z = wz + dz;
					if ((x >> 4) != chunk.x || (z >> 4) != chunk.z) {
						continue;
					}
					BlockPos pos = new BlockPos(x, top + dy, z);
					if (level.getBlockState(pos).isAir()) {
						level.setBlock(pos, leafState, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	private static void decorateSidewalk(WorldGenLevel level, int wx, int wz, long seed) {
		long h = mix(seed, wx, wz);
		if (Math.floorMod(h, 211L) == 0L) {
			// 路灯：黑石灯杆 + 海晶灯
			set(level, new BlockPos(wx, BASE_Y + 1, wz), Blocks.POLISHED_BLACKSTONE);
			set(level, new BlockPos(wx, BASE_Y + 2, wz), Blocks.SEA_LANTERN);
		} else if (Math.floorMod(h >>> 9, 317L) == 0L) {
			// 行道树：种在树池里的小树，不抢道路
			set(level, new BlockPos(wx, BASE_Y, wz), Blocks.POLISHED_BLACKSTONE);
			set(level, new BlockPos(wx, BASE_Y + 1, wz), Blocks.OAK_LOG);
			set(level, new BlockPos(wx, BASE_Y + 2, wz), Blocks.OAK_LOG);
			BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState()
					.setValue(LeavesBlock.PERSISTENT, true);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dz == 0) {
						continue;
					}
					BlockPos p = new BlockPos(wx + dx, BASE_Y + 3, wz + dz);
					if (level.getBlockState(p).isAir()) {
						setState(level, p, leaves);
					}
				}
			}
			setState(level, new BlockPos(wx, BASE_Y + 4, wz), leaves);
		}
	}

	/** 绿环/公园步道上的细灯：每约 100 格一盏，让 16 格宽绿道在夜里也能读出来。 */
	private static void decorateGreenPath(WorldGenLevel level, int wx, int wz, long seed) {
		long h = mix(seed, wx, wz);
		if (Math.floorMod(h, 103L) != 0L) {
			return;
		}
		BlockPos base = new BlockPos(wx, BASE_Y + 1, wz);
		if (!level.getBlockState(base).isAir()) {
			return;
		}
		setState(level, base, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
		setState(level, base.above(), Blocks.SEA_LANTERN.defaultBlockState());
	}

	// -----------------------------------------------------------------------
	// 建筑
	// -----------------------------------------------------------------------
	private static void placeBuilding(WorldGenLevel level, BayfrontPlan.Building building,
			ChunkPos chunk) {
		int maxX = building.x() + building.w() - 1;
		int maxZ = building.z() + building.d() - 1;
		if (maxX < chunk.getMinBlockX() || building.x() > chunk.getMaxBlockX()
				|| maxZ < chunk.getMinBlockZ() || building.z() > chunk.getMaxBlockZ()) {
			return;
		}
		BuildingModel model = template(level, id(building.template()));
		if (model == null) {
			return;
		}
		BlockPos origin = new BlockPos(building.x(), BASE_Y, building.z());
		boolean autoElevator = model.width() == 32 && model.depth() == 32 && model.height() > 11
				&& !NO_AUTO_ELEVATOR.contains(building.template());
		placeModel(level, model, origin, chunk, 0, autoElevator);
		if (model.height() >= 48 && !"landmark".equals(building.kind())) {
			CityFacade.decorateLandmark(level, origin, model.width(), model.depth(),
					model.height(), chunk, level.getSeed());
		}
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
			// 朝外的玻璃里抽一部分换成自发光亮窗：夜里看起来是「整栋楼有灯亮着」。
			if (isFacadeGlass(state) && model.exposedGlass().contains(entry.pos())
					&& isLitWindow(level.getSeed(), world)) {
				state = litWindowBlock(level.getSeed(), world);
			}
			level.setBlock(world, state, Block.UPDATE_CLIENTS);
			if (entry.nbt() != null) {
				loadBlockEntity(level, world, entry.nbt());
			}
		}
		// 电梯面板每个楼层一份；电梯井本身不额外占方块。
		if (autoElevator && model.height() > 11) {
			BlockPos core = rotate(new BlockPos(CORE_LOCAL_X, 0, CORE_LOCAL_Z), model.width(),
					model.depth(), rotation);
			for (int floor = 0; 1 + floor * 4 < model.height(); floor++) {
				BlockPos elevator = origin.offset(core.getX(), 1 + floor * 4, core.getZ());
				if ((elevator.getX() >> 4) == chunk.x && (elevator.getZ() >> 4) == chunk.z) {
					level.setBlock(elevator,
							DshBlocks.CITY_ELEVATOR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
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

	// -----------------------------------------------------------------------
	// 模板读取（NBT → BuildingModel）
	// -----------------------------------------------------------------------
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

	private static BlockPos rotate(BlockPos pos, int width, int depth, int rotation) {
		return switch (Math.floorMod(rotation, 4)) {
			case 1 -> new BlockPos(depth - 1 - pos.getZ(), pos.getY(), pos.getX());
			case 2 -> new BlockPos(width - 1 - pos.getX(), pos.getY(), depth - 1 - pos.getZ());
			case 3 -> new BlockPos(pos.getZ(), pos.getY(), width - 1 - pos.getX());
			default -> pos;
		};
	}

	// -----------------------------------------------------------------------
	// 玻璃 / 亮窗
	// -----------------------------------------------------------------------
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

	private static boolean isFacadeGlass(BlockState state) {
		return state.is(Blocks.GLASS) || state.is(Blocks.LIGHT_BLUE_STAINED_GLASS);
	}

	private static boolean isOpen(Map<BlockPos, BlockState> states, BlockPos pos) {
		BlockState state = states.get(pos);
		return state == null || state.isAir();
	}

	private static boolean isLitWindow(long seed, BlockPos world) {
		long value = mix(seed ^ ((long) world.getY() * 0x9E3779B97F4A7C15L),
				world.getX(), world.getZ());
		return Math.floorMod(value, 100L) < 20L;
	}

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

	// -----------------------------------------------------------------------
	// 自测探针
	// -----------------------------------------------------------------------
	public static int exposedWindowCount(ServerLevel level, ResourceLocation id) {
		BuildingModel model = template(level, id);
		return model == null ? -1 : model.exposedGlass().size();
	}

	/**
	 * 自测探针：蓝图里用到的每个模板都必须可读且非空；未知方块计数直接算错误。
	 * 把「某个 NBT 没生成 / 被删 / 坏了」挡在进游戏之前。
	 */
	public static int validateAllTemplates(ServerLevel level) {
		BayfrontPlan plan = BayfrontPlan.get();
		int errors = 0;
		for (String name : plan.templates()) {
			ResourceLocation resource = id(name);
			BuildingModel model = template(level, resource);
			if (model == null || model.blocks().isEmpty()) {
				errors++;
				Dushiyineng.LOGGER.error("[city-test] 建筑模板缺失或为空：{}", resource);
			}
			errors += UNKNOWN_BLOCKS.getOrDefault(resource, 0);
		}
		Dushiyineng.LOGGER.info("[city-test] 蓝图模板 {} 个，错误={}", plan.templates().size(),
				errors);
		return errors;
	}

	/** 自测探针：某坐标的地表码（0=越界/城市铺地）。 */
	public static int surfaceCode(int x, int z) {
		return BayfrontPlan.get().surface(x, z);
	}
}
