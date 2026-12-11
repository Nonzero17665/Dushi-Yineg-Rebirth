package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.LoadoutService;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.SkillIds;
import com.dushiyineng.core.SkillTable;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 开发者命令。限 2 级权限 —— 技能表属于"情报"，玩家不能靠命令查清单。
 *
 * <p>{@code selftest} 是验收手段：无客户端、无美术资产，纯服务端跑完整施法，
 * 用目标血量差值证明命中判定与伤害结算真的成立。带 {@code chain} 参数时会模拟连打，
 * 验证三段接续走的是取消窗口而不是任意时刻。
 *
 * <p>计时不用 {@code TickTask}：它在 1.21.1 上会提前执行，导致施法者还没到命中帧就被清理。
 * 这里直接挂服务器 tick 自己数，和技能推进用的是同一个时钟源。
 */
public final class DshCommands {
	private static final int SELFTEST_CHECK_DELAY = 30;
	private static final int CHAIN_CHECK_DELAY = 60;
	private static final int CHAIN_PRESS_INTERVAL = 3;
	private static final double SELFTEST_DISTANCE = 8.0;

	private static final List<Probe> PROBES = new ArrayList<>();

	private DshCommands() {
	}

	private static final class Probe {
		private final long dueTick;
		private final Mob caster;
		private final Mob target;
		private final float healthBefore;
		private final double distance;
		private final boolean chain;
		private final Set<ResourceLocation> seen = new LinkedHashSet<>();
		private long nextPressTick;

		private Probe(long dueTick, Mob caster, Mob target, float healthBefore, double distance, boolean chain) {
			this.dueTick = dueTick;
			this.caster = caster;
			this.target = target;
			this.healthBefore = healthBefore;
			this.distance = distance;
			this.chain = chain;
			this.nextPressTick = dueTick - (chain ? CHAIN_CHECK_DELAY : 0) + CHAIN_PRESS_INTERVAL;
		}
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickProbes);
		ServerTickEvents.END_SERVER_TICK.register(GuardSelfTest::tick);
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dsh")
				.requires(source -> source.hasPermission(2))
				.then(Commands.literal("cast")
						.then(Commands.argument("skill", StringArgumentType.greedyString())
								.executes(DshCommands::cast)))
				.then(Commands.literal("skills").executes(DshCommands::listSkills))
				.then(Commands.literal("energy").executes(DshCommands::energyQuery))
				.then(Commands.literal("learn")
						.then(Commands.argument("skill", StringArgumentType.greedyString())
								.executes(DshCommands::learn)))
				.then(Commands.literal("loadout")
						.then(Commands.argument("slot", IntegerArgumentType.integer(0, LoadoutState.SLOTS - 1))
								.then(Commands.argument("skill", StringArgumentType.greedyString())
										.executes(DshCommands::equip))))
				.then(Commands.literal("active")
						.then(Commands.argument("slot", IntegerArgumentType.integer(0, LoadoutState.SLOTS - 1))
								.executes(DshCommands::selectSlot)))
				.then(Commands.literal("selftest")
						.executes(ctx -> selftest(ctx, SELFTEST_DISTANCE, false))
						.then(Commands.literal("guard").executes(DshCommands::guardTest))
						.then(Commands.literal("energy").executes(DshCommands::energyTest))
						.then(Commands.literal("loadout").executes(DshCommands::loadoutTest))
						.then(Commands.argument("distance", DoubleArgumentType.doubleArg(1.0, 24.0))
								.executes(ctx -> selftest(ctx, DoubleArgumentType.getDouble(ctx, "distance"), false))
								.then(Commands.literal("chain")
										.executes(ctx -> selftest(ctx,
												DoubleArgumentType.getDouble(ctx, "distance"), true))))));
	}

	private static int cast(CommandContext<CommandSourceStack> ctx) {
		ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "skill"));
		if (id == null) {
			ctx.getSource().sendFailure(Component.literal("技能 id 非法"));
			return 0;
		}
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		if (!SkillCaster.cast(player.serverLevel(), player, id)) {
			ctx.getSource().sendFailure(Component.literal("起手失败：技能不存在、冷却中或正在施法"));
			return 0;
		}
		return 1;
	}

	private static int listSkills(CommandContext<CommandSourceStack> ctx) {
		SkillTable table = SkillTable.get();
		ctx.getSource().sendSuccess(() -> Component.literal(table.ids().toString()), false);
		return table.size();
	}

	private static int selftest(CommandContext<CommandSourceStack> ctx, double distance, boolean chain) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		MinecraftServer server = source.getServer();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawn(level, EntityType.ZOMBIE, origin);
		// 连段测试用铁傀儡：100 点血，三段全中不会一击致死。
		Mob target = chain
				? spawn(level, EntityType.IRON_GOLEM, origin.add(0.0, 0.0, distance))
				: spawn(level, EntityType.CREEPER, origin.add(0.0, 0.0, distance));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		float before = target.getHealth();
		boolean started = SkillCaster.cast(level, caster, SkillIds.BASIC_STRIKE);
		long dueTick = server.getTickCount() + (chain ? CHAIN_CHECK_DELAY : SELFTEST_CHECK_DELAY);
		PROBES.add(new Probe(dueTick, caster, target, before, distance, chain));
		Dushiyineng.LOGGER.info("[selftest] 已布置 起手={} 距离={} 连段={} 起手tick={}",
				started ? "成功" : "失败", distance, chain, server.getTickCount());
		return started ? 1 : 0;
	}

	private static int guardTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
		return GuardSelfTest.start(level, origin);
	}

	/** 装填与切槽的三条校验规则：未拥有不能装、越界槽不能装、空槽不能选中。 */
	private static int loadoutTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawn(level, EntityType.ZOMBIE, origin);
		if (caster == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		LoadoutService.Result learn = LoadoutService.learn(caster, SkillIds.BASIC_STRIKE);
		LoadoutService.Result learnAgain = LoadoutService.learn(caster, SkillIds.BASIC_STRIKE);
		LoadoutService.Result equip = LoadoutService.equip(caster, 0, SkillIds.BASIC_STRIKE);
		LoadoutService.Result equipUnknown = LoadoutService.equip(caster, 1, SkillIds.HEAVY_STRIKE);
		LoadoutService.Result equipBadSlot = LoadoutService.equip(caster, 9, SkillIds.BASIC_STRIKE);
		LoadoutService.Result select = LoadoutService.select(caster, 0);
		LoadoutService.Result selectEmpty = LoadoutService.select(caster, 3);
		boolean castUnknown = SkillCaster.cast(level, caster, SkillIds.COMBO_FINISH);
		boolean castActive = SkillCaster.castActive(level, caster);

		Dushiyineng.LOGGER.info(
				"[loadouttest] learn={} learn2={} equip0={} equip1未拥有={} equip9越界={} "
						+ "select0={} select3空槽={} 放未拥有技能={} 放选中槽={}",
				learn, learnAgain, equip, equipUnknown, equipBadSlot,
				select, selectEmpty, castUnknown, castActive);
		caster.discard();
		return 1;
	}

	private static int learn(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = skillOrFail(ctx);
		if (id == null) {
			return 0;
		}
		LoadoutService.Result result = LoadoutService.learn(player, id);
		LoadoutService.sync(player);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == LoadoutService.Result.OK ? 1 : 0;
	}

	private static int equip(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int slot = IntegerArgumentType.getInteger(ctx, "slot");
		String raw = StringArgumentType.getString(ctx, "skill");
		ResourceLocation id = "clear".equals(raw) ? null : ResourceLocation.tryParse(raw);
		if (id == null && !"clear".equals(raw)) {
			ctx.getSource().sendFailure(Component.literal("技能 id 非法（用 clear 清空）"));
			return 0;
		}
		LoadoutService.Result result = LoadoutService.equip(player, slot, id);
		LoadoutService.sync(player);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == LoadoutService.Result.OK ? 1 : 0;
	}

	private static int selectSlot(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int slot = IntegerArgumentType.getInteger(ctx, "slot");
		LoadoutService.Result result = LoadoutService.select(player, slot);
		LoadoutService.sync(player);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == LoadoutService.Result.OK ? 1 : 0;
	}

	private static ServerPlayer playerOrFail(CommandContext<CommandSourceStack> ctx) {
		try {
			return ctx.getSource().getPlayerOrException();
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return null;
		}
	}

	private static ResourceLocation skillOrFail(CommandContext<CommandSourceStack> ctx) {
		ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "skill"));
		if (id == null) {
			ctx.getSource().sendFailure(Component.literal("技能 id 非法"));
		}
		return id;
	}

	private static int energyQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		EnergyPool pool = player.getAttachedOrCreate(DshAttachments.ENERGY);
		ctx.getSource().sendSuccess(
				() -> Component.literal(String.format("能量 %.1f / %.1f", pool.current(), pool.max())), false);
		return (int) pool.current();
	}

	/** 能量不足时必须拒绝起手，而不是欠费施法。这是唯一可自动化的验证点。 */
	private static int energyTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawn(level, EntityType.ZOMBIE, origin);
		if (caster == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		EnergyPool pool = caster.getAttachedOrCreate(DshAttachments.ENERGY);

		pool.setCurrent(5.0F);
		boolean poor = SkillCaster.cast(level, caster, SkillIds.BASIC_STRIKE);
		float poorLeft = pool.current();

		pool.setCurrent(100.0F);
		boolean rich = SkillCaster.cast(level, caster, SkillIds.BASIC_STRIKE);
		float richLeft = pool.current();

		Dushiyineng.LOGGER.info(
				"[energytest] 能量5起手={} 余量={} | 能量100起手={} 余量={}（技能消耗=8）",
				poor, poorLeft, rich, richLeft);
		caster.discard();
		return rich && !poor ? 1 : 0;
	}

	private static void tickProbes(MinecraftServer server) {
		if (PROBES.isEmpty()) {
			return;
		}
		long now = server.getTickCount();
		Iterator<Probe> it = PROBES.iterator();
		while (it.hasNext()) {
			Probe probe = it.next();

			if (probe.chain) {
				CombatState state = probe.caster.getAttached(DshAttachments.COMBAT);
				if (state != null && !state.isIdle()) {
					probe.seen.add(state.skillId());
				}
				// 接满三段就停手，避免冷却结束后又起第二轮污染总伤害。
				if (probe.seen.size() < 3 && now >= probe.nextPressTick) {
					SkillCaster.cast((ServerLevel) probe.caster.level(), probe.caster, SkillIds.BASIC_STRIKE);
					probe.nextPressTick = now + CHAIN_PRESS_INTERVAL;
				}
			}

			if (now < probe.dueTick) {
				continue;
			}

			float after = probe.target.getHealth();
			if (probe.chain) {
				Dushiyineng.LOGGER.info(
						"[selftest] 连段 距离={} 接出段数={} 序列={} 目标血量 {} -> {} 总伤害={}",
						probe.distance, probe.seen.size(), probe.seen,
						probe.healthBefore, after, probe.healthBefore - after);
			} else {
				Dushiyineng.LOGGER.info(
						"[selftest] 单段 距离={} 目标血量 {} -> {} 伤害={}",
						probe.distance, probe.healthBefore, after, probe.healthBefore - after);
			}
			probe.caster.discard();
			probe.target.discard();
			it.remove();
		}
	}

	private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, Vec3 at) {
		T entity = type.create(level);
		if (entity == null) {
			return null;
		}
		entity.moveTo(at.x, at.y, at.z, 0.0f, 0.0f);
		entity.setNoAi(true);
		entity.setPersistenceRequired();
		level.addFreshEntity(entity);
		return entity;
	}
}
