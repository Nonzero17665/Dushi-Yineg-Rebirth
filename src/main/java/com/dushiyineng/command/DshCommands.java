package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.core.SkillIds;
import com.dushiyineng.core.SkillTable;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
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
 * <p>{@code selftest} 是 S1 的验收手段：无客户端、无美术资产，纯服务端跑一次完整施法，
 * 用目标血量差值证明命中判定与伤害结算真的成立。
 *
 * <p>计时不用 {@code TickTask}：它在 1.21.1 上会提前执行，导致施法者还没到命中帧就被清理。
 * 这里直接挂服务器 tick 自己数，和技能推进用的是同一个时钟源。
 */
public final class DshCommands {
	private static final int SELFTEST_CHECK_DELAY = 30;
	private static final double SELFTEST_DISTANCE = 8.0;

	private static final List<Probe> PROBES = new ArrayList<>();

	private DshCommands() {
	}

	private record Probe(long dueTick, Mob caster, Mob target, float healthBefore, double distance) {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickProbes);
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dsh")
				.requires(source -> source.hasPermission(2))
				.then(Commands.literal("cast")
						.then(Commands.argument("skill", StringArgumentType.string())
								.executes(DshCommands::cast)))
				.then(Commands.literal("skills").executes(DshCommands::listSkills))
				.then(Commands.literal("selftest")
						.executes(ctx -> selftest(ctx, SELFTEST_DISTANCE))
						.then(Commands.argument("distance", DoubleArgumentType.doubleArg(1.0, 24.0))
								.executes(ctx -> selftest(ctx, DoubleArgumentType.getDouble(ctx, "distance"))))));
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

	private static int selftest(CommandContext<CommandSourceStack> ctx, double distance) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		MinecraftServer server = source.getServer();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawn(level, EntityType.ZOMBIE, origin);
		Mob target = spawn(level, EntityType.CREEPER, origin.add(0.0, 0.0, distance));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		float before = target.getHealth();
		boolean started = SkillCaster.cast(level, caster, SkillIds.BASIC_STRIKE);
		PROBES.add(new Probe(server.getTickCount() + SELFTEST_CHECK_DELAY, caster, target, before, distance));
		Dushiyineng.LOGGER.info("[selftest] 已布置 起手={} 距离={} 起手tick={}",
				started ? "成功" : "失败", distance, server.getTickCount());
		return started ? 1 : 0;
	}

	private static void tickProbes(MinecraftServer server) {
		if (PROBES.isEmpty()) {
			return;
		}
		long now = server.getTickCount();
		Iterator<Probe> it = PROBES.iterator();
		while (it.hasNext()) {
			Probe probe = it.next();
			if (now < probe.dueTick()) {
				continue;
			}
			float after = probe.target().getHealth();
			Dushiyineng.LOGGER.info(
					"[selftest] 距离={} 目标血量 {} -> {} 伤害={} 起手tick={} 检查tick={}",
					probe.distance(), probe.healthBefore(), after, probe.healthBefore() - after,
					probe.dueTick() - SELFTEST_CHECK_DELAY, now);
			probe.caster().discard();
			probe.target().discard();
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
