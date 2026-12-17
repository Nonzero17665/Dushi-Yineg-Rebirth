package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.mojang.brigadier.ParseResults;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * `/dsh selftest all`：把散落的自测收成一次可回放的回归。
 *
 * <p>两类测试分开处理：
 * <ul>
 *   <li><b>同步</b>：执行完就有返回值，直接按返回值判通过；</li>
 *   <li><b>异步</b>：要等若干 tick 才出结论，靠 {@link SelfTestResults} 里登记的结果来判断，
 *       每个都有超时——超时算失败，不挂死整个流程。</li>
 * </ul>
 *
 * <p>异步项一条一条串行跑：它们都在同一片地面生成实体，一次性全开会互相干扰。
 * 每条的耗时也都远小于超时上限，所以串行换来的确定性是划算的。
 */
public final class SelfTestAll {
	/** 一条自测：显示名、命令、要等的 result key、超时 tick、是否必须有玩家。 */
	private record Item(String label, String command, List<String> keys, int timeoutTicks,
			boolean needsPlayer) {
		private static Item sync(String label, String command) {
			return new Item(label, command, List.of(), 0, false);
		}

		private static Item syncPlayer(String label, String command) {
			return new Item(label, command, List.of(), 0, true);
		}

		private static Item async(String label, String command, String key, int timeoutTicks) {
			return new Item(label, command, List.of(key), timeoutTicks, false);
		}

		private static Item async(String label, String command, List<String> keys, int timeoutTicks,
				boolean needsPlayer) {
			return new Item(label, command, keys, timeoutTicks, needsPlayer);
		}
	}

	/**
	 * 有断言的同步项：返回值 > 0 即通过。
	 *
	 * <p>不把 `stages` / `ability` 放进这里——它们只打印报表、没有失败路径，
	 * 计进 PASS 会虚增通过数。
	 */
	private static final List<Item> SYNC = List.of(
			Item.sync("energy", "dsh selftest energy"),
			Item.sync("loadout", "dsh selftest loadout"),
			Item.sync("content", "dsh selftest content"),
			Item.sync("animation", "dsh selftest animation"),
			Item.sync("skill", "dsh selftest skill"),
			Item.sync("cooldown", "dsh selftest cooldown"),
			Item.sync("balance", "dsh selftest balance"),
			Item.sync("city", "dsh selftest city"),
			Item.sync("zone", "dsh selftest zone"),
			Item.sync("realm", "dsh selftest realm"),
			Item.sync("buffer", "dsh selftest buffer"),
			Item.sync("shop", "dsh shop selftest"),
			Item.sync("quest", "dsh quest selftest"),
			Item.sync("enemy", "dsh enemy selftest"),
			Item.sync("faction", "dsh faction selftest"),
			Item.sync("npc", "dsh npc selftest"),
			Item.sync("ai", "dsh selftest ai"),
			Item.sync("trial", "dsh selftest trial"),
			Item.sync("party", "dsh selftest party"),
			Item.syncPlayer("assess", "dsh selftest assess"),
			Item.syncPlayer("wanted", "dsh selftest wanted"));

	/** 只打印报表、没有断言的项：跑出来给人看，不计入通过数。 */
	private static final List<Item> INFO = List.of(
			Item.sync("stages", "dsh selftest stages"),
			Item.sync("ability", "dsh selftest ability"));

	/** 异步项：串行排队，每条等到自己的结果再下一条。 */
	private static final List<Item> ASYNC = List.of(
			Item.async("guard", "dsh selftest guard", "guard", 200),
			Item.async("damage", "dsh selftest damage", "damage", 120),
			Item.async("heavy", "dsh selftest heavy", "launch", 80),
			Item.async("combo", "dsh selftest combo", "combo", 160),
			Item.async("charge", "dsh selftest charge", "charge", 160),
			Item.async("cdind", "dsh selftest cdind", "cdind", 160),
			Item.async("fx", "dsh selftest fx", "fx", 120),
			Item.async("world", "dsh selftest world",
					List.of("world.motion", "world.hurt"), 120, false),
			Item.async("time", "dsh selftest time", List.of("time"), 200, true));

	private static final class Run {
		private CommandSourceStack source;
		/** 只跑同步项：用于提交前快速回归，不生成实体、不等 tick。 */
		private final boolean quick;
		private final ServerLevel level;
		private final BlockPos spawn;
		private final Map<String, Boolean> results = new LinkedHashMap<>();
		private final List<String> skipped = new ArrayList<>();
		private int cursor;
		private Item current;
		private long deadline;

		private Run(CommandSourceStack source, boolean quick, ServerLevel level, BlockPos spawn) {
			this.source = source;
			this.quick = quick;
			this.level = level;
			this.spawn = spawn;
		}
	}

	/** 进行中的全量回归；同一时刻只允许一个。 */
	private static Run RUN;

	private SelfTestAll() {
	}

	public static boolean isRunning() {
		return RUN != null;
	}

	public static int start(CommandSourceStack raw) {
		return start(raw, false);
	}

	public static int start(CommandSourceStack raw, boolean quick) {
		if (RUN != null) {
			return 0;
		}
		MinecraftServer server = raw.getServer();
		if (server == null) {
			return 0;
		}
		ServerLevel level = raw.getLevel() != null ? raw.getLevel() : server.overworld();
		if (level == null) {
			return 0;
		}
		// 统一挪到出生点附近一块平整空地：控制台原点 (0,0,0) 在地底，实体会卡进石头；
		// 而出生点本身可能是斜坡或贴着建筑，命中判定的射线会被挡住。
		BlockPos base = findArena(level, level.getSharedSpawnPos());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		CommandSourceStack source = raw
				.withLevel(level)
				.withPosition(new Vec3(base.getX() + 0.5D, surface, base.getZ() + 0.5D));

		SelfTestResults.clear();
		Run run = new Run(source, quick, level, level.getSharedSpawnPos());
		RUN = run;
		Dushiyineng.LOGGER.info("[selftest-all] 测试场地=({}, {}, {})", base.getX(), surface, base.getZ());

		for (Item item : INFO) {
			dispatch(source, item.command());
		}
		boolean hasPlayer = source.getEntity() instanceof ServerPlayer;
		for (Item item : SYNC) {
			if (item.needsPlayer() && !hasPlayer) {
				run.skipped.add(item.label());
				continue;
			}
			run.results.put(item.label(), dispatch(source, item.command()) > 0);
		}
		advance(run);
		return 1;
	}

	public static void tick(MinecraftServer server) {
		Run run = RUN;
		if (run == null) {
			return;
		}
		Item item = run.current;
		if (item != null) {
			boolean done = item.keys().stream().allMatch(SelfTestResults::has);
			if (!done && server.getTickCount() <= run.deadline) {
				return;
			}
			if (!done) {
				Dushiyineng.LOGGER.warn("[selftest-all] {} 超时：{} tick 内没有结果，判失败",
						item.label(), item.timeoutTicks());
			}
			boolean pass = done && item.keys().stream().allMatch(SelfTestResults::passed);
			run.results.put(item.label(), pass);
			run.current = null;
		}
		advance(run);
	}

	private static void advance(Run run) {
		if (run.quick) {
			run.cursor = ASYNC.size();
			finish(run);
			return;
		}
		while (run.cursor < ASYNC.size()) {
			Item item = ASYNC.get(run.cursor++);
			if (item.needsPlayer() && !(run.source.getEntity() instanceof ServerPlayer)) {
				run.skipped.add(item.label());
				continue;
			}
			// 每条自测单独选一次场地：破坏型技能（heavy/world）会在地上留坑，
			// 下一个测试如果还用同一块地，靶子就会站到坑里，命中判定随之失败。
			run.source = reposition(run.level, run.spawn, run.source);
			int started = dispatch(run.source, item.command());
			if (started <= 0) {
				Dushiyineng.LOGGER.warn("[selftest-all] {} 启动失败（命令返回 {}）", item.label(), started);
				run.results.put(item.label(), false);
				continue;
			}
			run.current = item;
			run.deadline = run.source.getServer().getTickCount() + item.timeoutTicks();
			return;
		}
		finish(run);
	}

	private static int dispatch(CommandSourceStack source, String command) {
		try {
			ParseResults<CommandSourceStack> parsed =
					source.getServer().getCommands().getDispatcher().parse(command, source);
			return source.getServer().getCommands().getDispatcher().execute(parsed);
		} catch (Exception error) {
			Dushiyineng.LOGGER.warn("[selftest-all] 执行 {} 失败", command, error);
			return 0;
		}
	}

	/** 把命令位置挪到当前可用的平整空地。 */
	private static CommandSourceStack reposition(ServerLevel level, BlockPos spawn, CommandSourceStack source) {
		BlockPos arena = findArena(level, spawn);
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				arena.getX(), arena.getZ());
		return source.withPosition(new Vec3(arena.getX() + 0.5D, surface, arena.getZ() + 0.5D));
	}

	/**
	 * 找一块 7×7 内高度一致、头顶 4 格全空的地面。
	 *
	 * <p>所有实体自测都在同一片地面上生成，坡地会让「距离 4 格」变成「高差一格」，
	 * 命中盒与射线都可能判定失败——那是场地问题，不是功能问题。
	 */
	private static BlockPos findArena(ServerLevel level, BlockPos spawn) {
		for (int radius = 0; radius <= 48; radius += 4) {
			for (int dx = -radius; dx <= radius; dx += 4) {
				for (int dz = -radius; dz <= radius; dz += 4) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
						continue;
					}
					BlockPos candidate = spawn.offset(dx, 0, dz);
					if (isFlatClear(level, candidate)) {
						return candidate;
					}
				}
			}
		}
		return spawn;
	}

	/** 采样要覆盖到 ±6 格：自测的靶子最远摆在 4 格外，只查 ±3 会漏掉那根柱子。 */
	private static final int[] SAMPLES = {-6, -4, -2, 0, 2, 4, 6};

	private static boolean isFlatClear(ServerLevel level, BlockPos center) {
		if (!level.canSeeSky(center.above())) {
			// 洞穴里的"平地"头顶是岩层，光线和视线都不可靠。
			return false;
		}
		int height = Integer.MIN_VALUE;
		for (int dx : SAMPLES) {
			for (int dz : SAMPLES) {
				int column = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
						center.getX() + dx, center.getZ() + dz);
				if (height == Integer.MIN_VALUE) {
					height = column;
				} else if (column != height) {
					return false;
				}
				for (int dy = 0; dy < 4; dy++) {
					if (!level.isEmptyBlock(new BlockPos(center.getX() + dx, column + dy,
							center.getZ() + dz))) {
						return false;
					}
				}
			}
		}
		return height != Integer.MIN_VALUE;
	}

	private static void finish(Run run) {
		RUN = null;
		int pass = 0;
		int fail = 0;
		for (Boolean value : run.results.values()) {
			if (Boolean.TRUE.equals(value)) {
				pass++;
			} else {
				fail++;
			}
		}
		Dushiyineng.LOGGER.info("[selftest-all] 汇总 PASS={} FAIL={} SKIP={}",
				pass, fail, run.skipped.size());
		for (Map.Entry<String, Boolean> entry : run.results.entrySet()) {
			String state = entry.getValue() ? "PASS" : "FAIL";
			Dushiyineng.LOGGER.info("[selftest-all] {} {}", state, entry.getKey());
			if (!entry.getValue()) {
				Dushiyineng.LOGGER.error("[selftest-all] 失败项：{}（明细在上方日志里找对应前缀）",
						entry.getKey());
			}
		}
		if (!run.skipped.isEmpty()) {
			Dushiyineng.LOGGER.info("[selftest-all] SKIP（需要玩家身份）：{}", run.skipped);
		}

		StringBuilder line = new StringBuilder();
		for (Map.Entry<String, Boolean> entry : run.results.entrySet()) {
			if (line.length() > 0) {
				line.append(" / ");
			}
			line.append(entry.getValue() ? "✔" : "✘").append(entry.getKey());
		}
		int skipped = run.skipped.size();
		String summary = "[selftest-all] PASS=" + pass + " FAIL=" + fail + " SKIP=" + skipped;
		run.source.sendSuccess(() -> Component.literal(summary), false);
		run.source.sendSuccess(() -> Component.literal(line.toString()), false);
	}
}
