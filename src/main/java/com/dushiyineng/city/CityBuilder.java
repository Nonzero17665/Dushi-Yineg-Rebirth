package com.dushiyineng.city;

import com.dushiyineng.block.DshBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 固定核心城的程序化搭建。第一版不依赖巨型 NBT：
 * 平坦基底 + 道路网格 + 几个明确的建筑盒 + 旧城区废墟。
 *
 * <p>这是“可玩的城市骨架”，不是最终建筑艺术资产；后续可以逐个把建筑盒替换成
 * StructureTemplate NBT，而不改 NPC 锚点/城市服务。
 */
public final class CityBuilder {
	public static final int GROUND_Y = 64;
	public static final int CITY_RADIUS = 84;
	private static final BlockPos MARKER = new BlockPos(0, 63, 0);

	private CityBuilder() {
	}

	public static boolean isBuilt(ServerLevel level) {
		return level.getBlockState(MARKER).is(Blocks.BEDROCK);
	}

	public static void build(ServerLevel level) {
		if (isBuilt(level)) {
			return;
		}
		// 先把城市范围区块载入，setBlock 不会因为区块未加载而静默失败。
		for (int cx = -6; cx <= 6; cx++) {
			for (int cz = -6; cz <= 6; cz++) {
				level.getChunk(cx, cz);
			}
		}
		buildGroundAndRoads(level);
		buildCoreBuildings(level);
		buildOldDistrict(level);
		buildGate(level, 0, GROUND_Y, 12);
		level.setBlock(MARKER, Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	private static void buildGroundAndRoads(ServerLevel level) {
		// 广场
		fill(level, -22, -22, 22, 22, GROUND_Y, Blocks.POLISHED_ANDESITE);
		fill(level, -16, -16, 16, 16, GROUND_Y, Blocks.POLISHED_DIORITE);
		// 主干道
		fill(level, -CITY_RADIUS, -26, CITY_RADIUS, -24, GROUND_Y, Blocks.GRAY_CONCRETE);
		fill(level, -26, -CITY_RADIUS, -24, CITY_RADIUS, GROUND_Y, Blocks.GRAY_CONCRETE);
		fill(level, 24, -CITY_RADIUS, 26, CITY_RADIUS, GROUND_Y, Blocks.GRAY_CONCRETE);
		fill(level, -CITY_RADIUS, 24, CITY_RADIUS, 26, GROUND_Y, Blocks.GRAY_CONCRETE);
		// 中间街区道路
		fill(level, -CITY_RADIUS, 58, CITY_RADIUS, 60, GROUND_Y, Blocks.BLACK_CONCRETE);
		fill(level, -44, -CITY_RADIUS, -42, 58, GROUND_Y, Blocks.BLACK_CONCRETE);
		fill(level, 42, -CITY_RADIUS, 44, 58, GROUND_Y, Blocks.BLACK_CONCRETE);
		// 城市边界墙
		fill(level, -CITY_RADIUS, -CITY_RADIUS, CITY_RADIUS, -CITY_RADIUS + 2, GROUND_Y,
				Blocks.POLISHED_DEEPSLATE);
		fill(level, -CITY_RADIUS, CITY_RADIUS - 2, CITY_RADIUS, CITY_RADIUS, GROUND_Y,
				Blocks.POLISHED_DEEPSLATE);
		for (int y = GROUND_Y + 1; y <= GROUND_Y + 5; y++) {
			wallRing(level, y, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
		}
		// 路灯：沿主干道每 12 格一盏
		for (int x = -72; x <= 72; x += 12) {
			lamp(level, x, 23);
			lamp(level, x, -23);
		}
		for (int z = -72; z <= 72; z += 12) {
			lamp(level, 23, z);
			lamp(level, -23, z);
		}
	}

	private static void buildCoreBuildings(ServerLevel level) {
		// 管理局总部：北侧。正面朝南，门在 z=-32。
		building(level, -18, -56, 18, -32, 12,
				Blocks.SMOOTH_QUARTZ, Blocks.LIGHT_BLUE_CONCRETE, Blocks.SEA_LANTERN,
				Blocks.GLASS, true);
		// 学院：西侧。
		building(level, -68, -16, -44, 16, 9,
				Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.GOLD_BLOCK,
				Blocks.GLASS, true);
		// 黑市：东侧。
		building(level, 44, -16, 68, 16, 8,
				Blocks.DEEPSLATE_BRICKS, Blocks.BLACK_CONCRETE, Blocks.REDSTONE_LAMP,
				Blocks.TINTED_GLASS, true);
		// 公寓：南侧，old town 之前。
		building(level, -18, 32, 18, 54, 10,
				Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.SEA_LANTERN,
				Blocks.GLASS, false);
		// 市政厅前的小广场/喷泉
		fill(level, -4, -4, 4, 4, GROUND_Y, Blocks.SMOOTH_QUARTZ);
		fill(level, -1, -1, 1, 1, GROUND_Y + 1, Blocks.WATER);
	}

	private static void buildOldDistrict(ServerLevel level) {
		RandomSource random = RandomSource.create(0x5EEDL);
		for (int i = 0; i < 5; i++) {
			int x = -20 + i * 10;
			int z = 64 + (i % 2) * 5;
			ruin(level, x, z, 8, 7, random);
		}
		// 裂缝/危险区地面暗示
		fill(level, -24, 62, 24, 78, GROUND_Y, Blocks.COBBLED_DEEPSLATE);
		for (int i = 0; i < 24; i++) {
			int x = random.nextInt(44) - 22;
			int z = random.nextInt(14) + 63;
			set(level, x, GROUND_Y, z, Blocks.CRACKED_DEEPSLATE_BRICKS);
		}
	}

	private static void building(ServerLevel level, int x1, int z1, int x2, int z2, int height,
			Block wall, Block accent, Block roofLight, Block glass, boolean doorOnSouth) {
		int top = GROUND_Y + height;
		fill(level, x1, z1, x2, z2, GROUND_Y, wall);
		for (int y = GROUND_Y + 1; y <= top; y++) {
			for (int x = x1; x <= x2; x++) {
				for (int z = z1; z <= z2; z++) {
					boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
					if (edge) {
						boolean window = y > GROUND_Y + 2 && y < top - 1
								&& y % 3 == 0 && !(z == z1 && x == x1 + 2)
								&& !(z == z1 && x == x2 - 2);
						set(level, x, y, z, window ? glass : wall);
					} else if (y == GROUND_Y + 1) {
						set(level, x, y, z, Blocks.AIR);
					}
				}
			}
		}
		// 屋顶
		fill(level, x1, z1, x2, z2, top, wall);
		for (int x = x1 + 2; x <= x2 - 2; x += 4) {
			set(level, x, top, z1 + 2, roofLight);
			set(level, x, top, z2 - 2, roofLight);
		}
		// 入口：南/北面中心打通 2×2
		int doorZ = doorOnSouth ? z2 : z1;
		int doorX = (x1 + x2) / 2;
		set(level, doorX, GROUND_Y + 1, doorZ, Blocks.AIR);
		set(level, doorX, GROUND_Y + 2, doorZ, Blocks.AIR);
		set(level, doorX - 1, GROUND_Y + 1, doorZ, Blocks.AIR);
		// 内部地灯
		set(level, x1 + 3, GROUND_Y + 1, z1 + 3, accent);
		set(level, x2 - 3, GROUND_Y + 1, z2 - 3, accent);
	}

	private static void ruin(ServerLevel level, int x, int z, int width, int depth, RandomSource random) {
		fill(level, x, z, x + width, z + depth, GROUND_Y, Blocks.CRACKED_STONE_BRICKS);
		int height = 4 + random.nextInt(4);
		for (int y = GROUND_Y + 1; y <= GROUND_Y + height; y++) {
			for (int px = x; px <= x + width; px++) {
				for (int pz = z; pz <= z + depth; pz++) {
					boolean edge = px == x || px == x + width || pz == z || pz == z + depth;
					if (edge && random.nextInt(5) != 0) {
						set(level, px, y, pz, random.nextBoolean()
								? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS);
					}
				}
			}
		}
	}

	/**
	 * 学园都市通勤站：原版石英/深板岩站台 + 雨棚 + 灯带 + 中央定位基座。
	 * 不再生成任何实体传送门；通勤通过随身终端完成。origin 是底边中心。
	 */
	public static void buildGate(ServerLevel level, int x, int y, int z) {
		// 站台面
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				set(level, x + dx, y - 1, z + dz, Blocks.POLISHED_DEEPSLATE);
			}
		}
		// 深板岩基座与石英立柱
		for (int dy = 0; dy <= 3; dy++) {
			set(level, x - 2, y + dy, z, Blocks.QUARTZ_PILLAR);
			set(level, x + 2, y + dy, z, Blocks.QUARTZ_PILLAR);
		}
		set(level, x, y, z, Blocks.LODESTONE);
		set(level, x - 1, y, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		set(level, x + 1, y, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		// 雨棚与灯带
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -1; dz <= 2; dz++) {
				set(level, x + dx, y + 4, z + dz, Blocks.POLISHED_DEEPSLATE);
			}
		}
		set(level, x, y + 3, z, Blocks.SEA_LANTERN);
		set(level, x - 2, y + 3, z, Blocks.SEA_LANTERN);
		set(level, x + 2, y + 3, z, Blocks.SEA_LANTERN);
		// 侧向玻璃导视板
		for (int dz = -1; dz <= 2; dz++) {
			set(level, x - 3, y + 1, z + dz, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
			set(level, x + 3, y + 1, z + dz, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
		}
	}

	private static void wallRing(ServerLevel level, int y, BlockState block) {
		for (int x = -CITY_RADIUS; x <= CITY_RADIUS; x++) {
			set(level, x, y, -CITY_RADIUS, block);
			set(level, x, y, CITY_RADIUS, block);
		}
		for (int z = -CITY_RADIUS; z <= CITY_RADIUS; z++) {
			set(level, -CITY_RADIUS, y, z, block);
			set(level, CITY_RADIUS, y, z, block);
		}
	}

	private static void lamp(ServerLevel level, int x, int z) {
		set(level, x, GROUND_Y, z, Blocks.POLISHED_BLACKSTONE);
		set(level, x, GROUND_Y + 1, z, Blocks.SEA_LANTERN);
	}

	private static void fill(ServerLevel level, int x1, int z1, int x2, int z2, int y, Block block) {
		for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
			for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
				set(level, x, y, z, block);
			}
		}
	}

	private static void set(ServerLevel level, int x, int y, int z, Block block) {
		level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
		level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_CLIENTS);
	}
}
