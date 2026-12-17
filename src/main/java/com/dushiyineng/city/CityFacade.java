package com.dushiyineng.city;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 程序化街墙与天际线：不改 NBT 模板本身，只在建筑外侧追加有城市语义的
 * 构造层。这样同一批模块楼也能产生不同立面——住宅有阳台，办公楼有竖向
 * 遮阳翼，酒店/商场有雨棚和招牌，塔楼有屋顶冠部。
 *
 * <p>只装饰朝向街区外部的立面。地块内部相邻楼之间只有 2 格缝，阳台伸进去
 * 会变成“握手楼”；所有写入都只落在当前 chunk，且不覆盖已有方块。
 */
public final class CityFacade {
	public enum Style {
		OFFICE, RESIDENTIAL, HOTEL, RETAIL, CIVIC, HOSPITAL, LAB, ACADEMY, LIBRARY, LANDMARK
	}

	public static final int SIDE_WEST = 1;
	public static final int SIDE_EAST = 1 << 1;
	public static final int SIDE_NORTH = 1 << 2;
	public static final int SIDE_SOUTH = 1 << 3;

	private static final BlockState OFFICE_FIN = Blocks.POLISHED_ANDESITE.defaultBlockState();
	private static final BlockState LAB_FIN = Blocks.CYAN_CONCRETE.defaultBlockState();
	private static final BlockState BALCONY_SLAB = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState();
	private static final BlockState HOTEL_SLAB = Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState();
	private static final BlockState BALCONY_RAIL = Blocks.OAK_FENCE.defaultBlockState();
	private static final BlockState HOTEL_RAIL = Blocks.DARK_OAK_FENCE.defaultBlockState();
	private static final BlockState CROWN_MAST = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
	private static final BlockState CROWN_LIGHT = Blocks.SEA_LANTERN.defaultBlockState();

	private CityFacade() {
	}

	/** 装饰一栋 32×32 的模块化楼层建筑。 */
	public static void decoratePart(WorldGenLevel level, BlockPos origin, int floors, int roofTopY,
			Style style, int openSides, ChunkPos chunk, long seed, int cellX, int cellZ) {
		if (floors <= 0 || openSides == 0) {
			return;
		}
		long hash = hash(seed, cellX, cellZ, floors);
		for (int side = 0; side < 4; side++) {
			if ((openSides & (1 << side)) == 0) {
				continue;
			}
			groundFloor(level, origin, style, side, chunk, hash);
			beltCourses(level, origin, floors, style, side, chunk);
			if (style == Style.RESIDENTIAL || style == Style.HOTEL) {
				balconies(level, origin, floors, style, side, chunk, hash, cellX, cellZ);
			} else if (style == Style.OFFICE || style == Style.LAB) {
				fins(level, origin, floors, style, side, chunk, hash);
			}
		}
		boolean landmark = style == Style.OFFICE || style == Style.HOTEL || style == Style.LANDMARK;
		if (landmark && floors >= 8) {
			crown(level, origin, 32, 32, roofTopY, chunk, hash);
		}
	}

	/** 装饰主楼（layout.json 中的完整 NBT 地标）的屋顶冠部。 */
	public static void decorateLandmark(WorldGenLevel level, BlockPos origin, int width, int depth,
			int height, ChunkPos chunk, long seed) {
		if (height < 48) {
			return;
		}
		crown(level, origin, width, depth, origin.getY() + height, chunk,
				hash(seed, origin.getX(), origin.getZ(), height));
		// 高层楼顶四角加航空障碍灯，远处天际线能读出高度。
		int topY = origin.getY() + height;
		for (int x : new int[]{origin.getX() + 3, origin.getX() + width - 4}) {
			for (int z : new int[]{origin.getZ() + 3, origin.getZ() + depth - 4}) {
				setIfAir(level, chunk, new BlockPos(x, topY, z), CROWN_LIGHT);
			}
		}
	}

	private static void groundFloor(WorldGenLevel level, BlockPos origin, Style style, int side,
			ChunkPos chunk, long hash) {
		int center = 12 + (int) Math.floorMod(hash >>> 9, 8);
		int half = style == Style.RETAIL ? 4 : 3;
		int canopyY = origin.getY() + 3;
		BlockState canopy = canopy(style, hash);
		BlockState accent = accent(style, hash);
		for (int along = center - half; along <= center + half; along++) {
			setIfAir(level, chunk, at(origin, side, along, 1, canopyY), canopy);
			setIfAir(level, chunk, at(origin, side, along, 2, canopyY), canopy);
		}
		// 两根落地支柱，雨棚不再像凭空贴上去的。
		for (int along : new int[]{center - half, center + half}) {
			setIfAir(level, chunk, at(origin, side, along, 2, origin.getY() + 1),
					canopyPost(style));
			setIfAir(level, chunk, at(origin, side, along, 2, origin.getY() + 2),
					canopyPost(style));
		}
		if (style != Style.RESIDENTIAL && style != Style.OFFICE) {
			// 细长的门头灯带：一行五格宽，中心一格光源，比原来 5×2 的色块轻。
			for (int along = center - 2; along <= center + 2; along++) {
				setIfAir(level, chunk, at(origin, side, along, 1, canopyY + 1), accent);
			}
			setIfAir(level, chunk, at(origin, side, center, 1, canopyY + 1), CROWN_LIGHT);
		}
	}

	private static void balconies(WorldGenLevel level, BlockPos origin, int floors, Style style,
			int side, ChunkPos chunk, long hash, int cellX, int cellZ) {
		BlockState slab = style == Style.HOTEL ? HOTEL_SLAB : BALCONY_SLAB;
		BlockState rail = style == Style.HOTEL ? HOTEL_RAIL : BALCONY_RAIL;
		int offset = (int) Math.floorMod(hash >>> 17, 3);
		for (int floor = 1; floor < floors; floor++) {
			int y = origin.getY() + floor * 4;
			for (int along = 2 + offset; along + 3 < 30; along += 8) {
				boolean present = style == Style.HOTEL
						|| Math.floorMod(hash >>> (floor * 5 + along), 3L) != 0;
				if (!present) {
					continue;
				}
				for (int i = 0; i < 4; i++) {
					setIfAir(level, chunk, at(origin, side, along + i, 1, y), slab);
					setIfAir(level, chunk, at(origin, side, along + i, 2, y), slab);
				}
				for (int i = 0; i < 4; i++) {
					setIfAir(level, chunk, at(origin, side, along + i, 2, y + 1), rail);
				}
				// 两侧栏杆，避免只像一块悬空板。
				setIfAir(level, chunk, at(origin, side, along, 1, y + 1), rail);
				setIfAir(level, chunk, at(origin, side, along + 3, 1, y + 1), rail);
				if (Math.floorMod(hash >>> (floor * 11 + along + cellX + cellZ), 4L) == 0) {
					setIfAir(level, chunk, at(origin, side, along + 1, 1, y + 1),
							Blocks.OAK_LEAVES.defaultBlockState());
				}
			}
		}
	}

	/** 每两层一道外挑薄檐：给大面积玻璃幕墙加一条水平阴影线，减少盒子感。 */
	private static void beltCourses(WorldGenLevel level, BlockPos origin, int floors, Style style,
			int side, ChunkPos chunk) {
		BlockState band = style == Style.OFFICE || style == Style.LAB
				? Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState()
				: Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState();
		for (int floor = 2; floor < floors; floor += 2) {
			int y = origin.getY() + floor * 4;
			for (int along = 1; along < 31; along++) {
				setIfAir(level, chunk, at(origin, side, along, 1, y), band);
			}
		}
	}

	private static void fins(WorldGenLevel level, BlockPos origin, int floors, Style style,
			int side, ChunkPos chunk, long hash) {
		BlockState fin = style == Style.LAB ? LAB_FIN : OFFICE_FIN;
		int top = origin.getY() + floors * 4 - 1;
		int stride = 8;
		int offset = (int) Math.floorMod(hash >>> 23, 3);
		for (int along = 2 + offset; along < 30; along += stride) {
			for (int y = origin.getY() + 2; y <= top; y++) {
				setIfAir(level, chunk, at(origin, side, along, 1, y), fin);
			}
			setIfAir(level, chunk, at(origin, side, along, 1, top), CROWN_LIGHT);
		}
	}

	private static void crown(WorldGenLevel level, BlockPos origin, int width, int depth, int topY,
			ChunkPos chunk, long hash) {
		int cx = origin.getX() + width / 2;
		int cz = origin.getZ() + depth / 2;
		int[][] candidates = {
				{cx, cz},
				{origin.getX() + 5, origin.getZ() + 5},
				{origin.getX() + width - 6, origin.getZ() + 5},
				{origin.getX() + 5, origin.getZ() + depth - 6},
				{origin.getX() + width - 6, origin.getZ() + depth - 6}
		};
		for (int[] candidate : candidates) {
			BlockPos base = new BlockPos(candidate[0], topY, candidate[1]);
			if (!inChunk(chunk, base) || !level.getBlockState(base).isAir()) {
				continue;
			}
			int mastHeight = 3 + (int) Math.floorMod(hash >>> 31, 3);
			for (int i = 0; i < mastHeight; i++) {
				setIfAir(level, chunk, base.above(i), CROWN_MAST);
			}
			setIfAir(level, chunk, base.above(mastHeight), CROWN_LIGHT);
			return;
		}
	}

	private static BlockState canopy(Style style, long hash) {
		return switch (style) {
			case RETAIL, OFFICE -> Blocks.POLISHED_DEEPSLATE.defaultBlockState();
			case HOTEL -> Blocks.GOLD_BLOCK.defaultBlockState();
			case CIVIC -> Blocks.SMOOTH_QUARTZ.defaultBlockState();
			case HOSPITAL -> Blocks.WHITE_CONCRETE.defaultBlockState();
			case ACADEMY -> Blocks.YELLOW_CONCRETE.defaultBlockState();
			case LIBRARY -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
			case LAB -> Blocks.CYAN_CONCRETE.defaultBlockState();
			default -> Blocks.POLISHED_ANDESITE.defaultBlockState();
		};
	}

	private static BlockState accent(Style style, long hash) {
		return switch (style) {
			case RETAIL -> switch ((int) Math.floorMod(hash >>> 19, 3)) {
				case 0 -> Blocks.CYAN_CONCRETE.defaultBlockState();
				case 1 -> Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState();
				default -> Blocks.ORANGE_CONCRETE.defaultBlockState();
			};
			case HOTEL -> Blocks.GOLD_BLOCK.defaultBlockState();
			case CIVIC -> Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState();
			case HOSPITAL -> Blocks.RED_CONCRETE.defaultBlockState();
			case ACADEMY -> Blocks.YELLOW_CONCRETE.defaultBlockState();
			case LIBRARY -> Blocks.BLUE_CONCRETE.defaultBlockState();
			case LAB -> Blocks.CYAN_CONCRETE.defaultBlockState();
			default -> Blocks.WHITE_CONCRETE.defaultBlockState();
		};
	}

	private static BlockState canopyPost(Style style) {
		return style == Style.RETAIL || style == Style.LIBRARY
				? Blocks.DARK_OAK_FENCE.defaultBlockState()
				: Blocks.IRON_BARS.defaultBlockState();
	}

	private static BlockPos at(BlockPos origin, int side, int along, int outward, int y) {
		int x = switch (side) {
			case 0 -> origin.getX() - outward;
			case 1 -> origin.getX() + 31 + outward;
			default -> origin.getX() + along;
		};
		int z = switch (side) {
			case 2 -> origin.getZ() - outward;
			case 3 -> origin.getZ() + 31 + outward;
			default -> origin.getZ() + along;
		};
		return new BlockPos(x, y, z);
	}

	private static void setIfAir(WorldGenLevel level, ChunkPos chunk, BlockPos pos, BlockState state) {
		if (!inChunk(chunk, pos) || !level.getBlockState(pos).isAir()) {
			return;
		}
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
	}

	private static boolean inChunk(ChunkPos chunk, BlockPos pos) {
		return (pos.getX() >> 4) == chunk.x && (pos.getZ() >> 4) == chunk.z;
	}

	private static long hash(long seed, int x, int z, int salt) {
		long value = seed ^ ((long) x * 0x9E3779B97F4A7C15L)
				^ ((long) z * 0xC2B2AE3D27D4EB4FL) ^ ((long) salt * 0x165667B19E3779F9L);
		value ^= value >>> 30;
		value *= 0xBF58476D1CE4E5B9L;
		value ^= value >>> 27;
		value *= 0x94D049BB133111EBL;
		return value ^ (value >>> 31);
	}
}
