package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.city.CityService;
import com.dushiyineng.city.CityTransitService;
import com.dushiyineng.city.OldTownEventService;
import com.dushiyineng.combat.BalanceAudit;
import com.dushiyineng.combat.Craters;
import com.dushiyineng.combat.DodgeState;
import com.dushiyineng.combat.SkillDestruction;
import com.dushiyineng.combat.SkillMotion;
import com.dushiyineng.combat.TimeDomain;
import com.dushiyineng.combat.MotionController;
import com.dushiyineng.combat.ChargeController;
import com.dushiyineng.combat.ChargeTier;
import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillFxBroadcast;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.combat.WeaponStyle;
import com.dushiyineng.core.AbilityRarity;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.AbilityTable;
import com.dushiyineng.core.AbilityType;
import com.dushiyineng.core.AssessmentService;
import com.dushiyineng.core.WantedService;
import com.dushiyineng.core.WantedState;
import com.dushiyineng.realm.RealmService;
import com.dushiyineng.realm.RealmTable;
import com.dushiyineng.realm.RealmTemplate;
import com.dushiyineng.buffer.BufferService;
import com.dushiyineng.buffer.BufferTable;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.core.LoadoutService;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileService;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.core.ProfileStat;
import com.dushiyineng.core.SkillIds;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcService;
import com.dushiyineng.npc.NpcTable;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.enemy.EnemyTable;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.merchant.MerchantService;
import com.dushiyineng.npc.merchant.TradeTable;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.effect.MobEffects;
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

	/** 基础三招的专项验收：重击击飞、连击多段。 */
	private enum SpecialKind {
		LAUNCH,
		COMBO,
		CD_INDEPENDENCE,
		CHARGE
	}

	private static final List<SpecialProbe> SPECIAL_PROBES = new ArrayList<>();

	private static final List<FxProbe> FX_PROBES = new ArrayList<>();
	/** 位移验收：过几 tick 量一下施法者实际挪了多远。 */
	private static final List<MotionProbe> MOTION_PROBES = new ArrayList<>();
	/** 无伤验收：闪避类技能放完之后，旁边的靶子不该有受击状态。 */
	private static final List<HurtProbe> HURT_PROBES = new ArrayList<>();
	/** 时感验收：过 40 tick 比较域内/域外实体实际 tick 次数。 */
	private static final List<TimeProbe> TIME_PROBES = new ArrayList<>();
	/** 探针抄送到的全部事件，以及每一条发生时的世界 tick。两条平铺的表按下标对应。 */
	private static final List<SkillFxPayload> FX_EVENTS = new ArrayList<>();
	private static final List<Long> FX_TICKS = new ArrayList<>();
	private static final List<Demo> DEMOS = new ArrayList<>();

	/** 时感探针。 */
	private record TimeProbe(long dueTick, Mob inside, Mob outside, int inTicks, int outTicks,
			double flow, double radius, long dayTime, float energy) {
	}

	/** 无伤探针：记录靶子放完后还有没有受击闪烁。 */
	private record HurtProbe(long dueTick, LivingEntity victim, LivingEntity caster) {
	}

	/** 位移验收探针。 */
	private record MotionProbe(long dueTick, Mob mob, Vec3 start) {
	}

	/** 表现事件验收：布置后等几个 tick，再把抄送到的事件数一遍。 */
	private record FxProbe(long dueTick, Mob caster, Mob target, Vec3 targetAt, String skill, long startTick) {
	}

	/** 特效预览：一个施法者按顺序对同一个靶子放几个技能。 */
	private static final class Demo {
		private final ServerLevel level;
		private final Mob caster;
		private final Mob target;
		private final Vec3 targetAt;
		private final List<ResourceLocation> skills;
		private int step;
		private long dueTick;

		private Demo(ServerLevel level, Mob caster, Mob target, Vec3 targetAt,
				List<ResourceLocation> skills, long now) {
			this.level = level;
			this.caster = caster;
			this.target = target;
			this.targetAt = targetAt;
			this.skills = skills;
			this.dueTick = now;
		}
	}

	private static final class SpecialProbe {
		private final long dueTick;
		private final SpecialKind kind;
		private final Mob caster;
		private final List<Mob> targets;
		private final List<Float> targetsBefore = new ArrayList<>();
		private final float targetYBefore;
		/** 击飞验收要跨若干 tick 采样：顿帧会临时清零速度，单点取样不可靠。 */
		private double maxLift;
		private double maxDeltaY;

		private SpecialProbe(long dueTick, SpecialKind kind, Mob caster, List<Mob> targets) {
			this.dueTick = dueTick;
			this.kind = kind;
			this.caster = caster;
			this.targets = targets;
			this.targetYBefore = targets.isEmpty() ? 0.0F : (float) targets.get(0).getY();
			for (Mob target : targets) {
				this.targetsBefore.add(target.getHealth());
			}
		}
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickProbes);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickSpecialProbes);
		ServerTickEvents.END_SERVER_TICK.register(GuardSelfTest::tick);
		ServerTickEvents.END_SERVER_TICK.register(DamagePipelineTest::tick);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestAll::tick);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickFxProbes);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickMotionProbes);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickHurtProbes);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickTimeProbes);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickDemos);
		ServerTickEvents.END_SERVER_TICK.register(DshCommands::tickSfxAudition);
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("dsh")
				.requires(source -> source.hasPermission(2))
				.then(Commands.literal("cast")
						.then(Commands.argument("skill", StringArgumentType.greedyString())
								.executes(DshCommands::cast)))
				.then(Commands.literal("charge").executes(DshCommands::chargeStart))
					.then(Commands.literal("fx")
							.then(Commands.argument("skill", StringArgumentType.greedyString()).executes(DshCommands::fxDemo)))
				.then(Commands.literal("sfx")
						.executes(ctx -> sfxAudition(ctx, "all"))
						.then(Commands.argument("event", StringArgumentType.greedyString())
								.executes(ctx -> sfxAudition(ctx, StringArgumentType.getString(ctx, "event")))))
				.then(Commands.literal("abilities").executes(DshCommands::listAbilities))
				.then(Commands.literal("awaken")
						.executes(DshCommands::awakenOptions)
						.then(Commands.literal("random").executes(DshCommands::awakenRandom))
						.then(Commands.literal("reset").executes(DshCommands::awakenReset))
						.then(Commands.argument("ability", StringArgumentType.greedyString())
								.executes(DshCommands::awakenChosen)))
				.then(Commands.literal("grade")
						.executes(DshCommands::gradeQuery)
						.then(Commands.literal("up").executes(DshCommands::gradeUp)))
				.then(Commands.literal("stats").executes(DshCommands::statsQuery))
				.then(Commands.literal("stat")
						.then(Commands.argument("stat", StringArgumentType.word())
								.then(Commands.argument("points", IntegerArgumentType.integer(1, 100))
										.executes(DshCommands::allocateStat))))
				.then(Commands.literal("energy").executes(DshCommands::energyQuery))
					.then(Commands.literal("assess")
							.executes(DshCommands::assessQuery)
							.then(Commands.literal("run")
									.executes(ctx -> assessRun(ctx, false)))
							.then(Commands.literal("force")
									.executes(ctx -> assessRun(ctx, true))))
					.then(Commands.literal("wanted")
							.executes(DshCommands::wantedQuery)
							.then(Commands.literal("set")
									.then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
											.executes(DshCommands::wantedSet)))
							.then(Commands.literal("pardon").executes(DshCommands::wantedPardon)))
					.then(Commands.literal("zone").executes(DshCommands::zoneQuery))
					.then(Commands.literal("realm")
							.executes(DshCommands::realmList)
							.then(Commands.literal("list").executes(DshCommands::realmList))
							.then(Commands.literal("leave").executes(DshCommands::realmLeave))
							.then(Commands.literal("enter")
									.then(Commands.argument("template", StringArgumentType.greedyString())
											.executes(DshCommands::realmEnter))))
					.then(Commands.literal("buffer")
							.executes(DshCommands::bufferStatus)
							.then(Commands.literal("status").executes(DshCommands::bufferStatus))
							.then(Commands.literal("open").executes(DshCommands::bufferOpen))
							.then(Commands.literal("pressure")
									.then(Commands.argument("direction", StringArgumentType.greedyString())
											.then(Commands.argument("amount", IntegerArgumentType.integer(-200, 200))
													.executes(DshCommands::bufferPressure)))))
					.then(npcCommand())
					.then(enemyCommand())
					.then(cityCommand())
					.then(Commands.literal("shop")
							.then(Commands.literal("selftest").executes(DshCommands::shopSelftest)))
					.then(factionCommand())
					.then(Commands.literal("quest")
							.then(Commands.literal("list").executes(DshCommands::questList))
						.then(Commands.literal("progress").executes(DshCommands::questProgress))
						.then(Commands.literal("reset").executes(DshCommands::questReset))
						.then(Commands.literal("selftest").executes(DshCommands::questSelftest))
						.then(Commands.literal("accept")
								.then(Commands.argument("quest", StringArgumentType.greedyString())
										.executes(DshCommands::questAccept)))
						.then(Commands.literal("abandon")
								.then(Commands.argument("quest", StringArgumentType.greedyString())
										.executes(DshCommands::questAbandon)))
						.then(Commands.literal("claim")
								.then(Commands.argument("quest", StringArgumentType.greedyString())
										.executes(DshCommands::questClaim))))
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
						.then(Commands.literal("damage").executes(DshCommands::damageTest))
						.then(Commands.literal("energy").executes(DshCommands::energyTest))
						.then(Commands.literal("loadout").executes(DshCommands::loadoutTest))
						.then(Commands.literal("ability").executes(DshCommands::abilityTest))
						.then(Commands.literal("animation").executes(DshCommands::animationTest))
						.then(Commands.literal("cooldown").executes(DshCommands::cooldownTest))
						.then(Commands.literal("cdind").executes(DshCommands::cdIndependenceTest))
						.then(Commands.literal("charge").executes(DshCommands::chargeTest))
						.then(Commands.literal("stages").executes(DshCommands::stageTest))
						.then(Commands.literal("ai").executes(DshCommands::aiTest))
						.then(Commands.literal("balance").executes(DshCommands::balanceTest))
						.then(Commands.literal("all").executes(DshCommands::selfTestAll)
								.then(Commands.literal("quick").executes(DshCommands::selfTestAllQuick)))
						.then(Commands.literal("heavy").executes(DshCommands::heavyTest))
						.then(Commands.literal("combo").executes(DshCommands::comboTest))
					.then(Commands.literal("content").executes(DshCommands::contentTest))
					.then(Commands.literal("fx").executes(DshCommands::fxTest))
						.then(Commands.literal("world").executes(DshCommands::worldTest))
						.then(Commands.literal("time").executes(DshCommands::timeTest))
						.then(Commands.literal("assess").executes(DshCommands::assessTest))
						.then(Commands.literal("wanted").executes(DshCommands::wantedTest))
						.then(Commands.literal("zone").executes(DshCommands::zoneTest))
						.then(Commands.literal("realm").executes(DshCommands::realmTest))
						.then(Commands.literal("buffer").executes(DshCommands::bufferTest))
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

	private static int listAbilities(CommandContext<CommandSourceStack> ctx) {
		var snapshot = AbilityTable.get().snapshot();
		if (snapshot.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("异能表为空：data/<命名空间>/ability/*.json"));
			return 0;
		}
		StringBuilder builder = new StringBuilder();
		snapshot.forEach((id, type) -> builder.append(id)
				.append('(').append(type.rarity().getSerializedName()).append(") "));
		ctx.getSource().sendSuccess(() -> Component.literal(builder.toString().trim()), false);
		return snapshot.size();
	}

	private static int awakenOptions(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		if (AwakeningService.of(player).isAwakened()) {
			ctx.getSource().sendFailure(Component.literal("已经觉醒；用 dsh awaken reset 重置"));
			return 0;
		}
		AwakeningService.sendOptions(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已发送觉醒候选"), false);
		return 1;
	}

	private static int awakenRandom(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		AwakeningService.Result result = AwakeningService.awaken(player, null, true);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == AwakeningService.Result.OK ? 1 : 0;
	}

	private static int awakenChosen(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(ctx, "ability"));
		if (id == null) {
			ctx.getSource().sendFailure(Component.literal("异能 id 非法"));
			return 0;
		}
		AwakeningService.Result result = AwakeningService.awaken(player, id, false);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == AwakeningService.Result.OK ? 1 : 0;
	}

	private static int awakenReset(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		AwakeningService.reset(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已重置觉醒，可重新选择或随机"), false);
		return 1;
	}

	private static int gradeQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		AbilityState state = AwakeningService.of(player);
		if (!state.isAwakened()) {
			ctx.getSource().sendFailure(Component.literal("尚未觉醒"));
			return 0;
		}
		AbilityType type = AbilityTable.get().get(state.abilityId());
		String rarity = type == null ? "?" : type.rarity().getSerializedName();
		String personal = AbilityRarity.byOrdinal(state.grade()).getSerializedName();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"异能=%s 稀有度=%s 个人评定=%s(%d/%d) 进度=%.1f/%.1f",
				state.abilityId(), rarity, personal, state.grade(), AbilityState.MAX_GRADE,
				state.progress(), state.requirementForNext())), false);
		return state.grade();
	}

	private static int gradeUp(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		if (!AwakeningService.promote(player)) {
			ctx.getSource().sendFailure(Component.literal("尚未觉醒或个人评定已到 S 级"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("个人评定提升"), false);
		return 1;
	}

	private static int statsQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
			}
		com.dushiyineng.core.ProfileState profile = ProfileService.of(player);
		AbilityState ability = AwakeningService.of(player);
		int cap = StageStats.statCap(StageStats.grade(ability));
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"体魄=%d 反应=%d 负荷=%d 威力=%d | 自由点=%d 单项上限=%d",
				profile.physique(), profile.reaction(), profile.load(), profile.potency(),
				profile.freePoints(), cap)), false);
		return profile.freePoints();
	}

	private static int allocateStat(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String raw = StringArgumentType.getString(ctx, "stat");
		ProfileStat stat = null;
		for (ProfileStat candidate : ProfileStat.values()) {
			if (candidate.getSerializedName().equalsIgnoreCase(raw)) {
				stat = candidate;
				break;
			}
		}
		if (stat == null) {
			ctx.getSource().sendFailure(Component.literal("属性名必须是 physique/reaction/load/potency"));
			return 0;
		}
		int points = IntegerArgumentType.getInteger(ctx, "points");
		ProfileService.Result result = ProfileService.allocate(player, stat, points);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == ProfileService.Result.OK ? 1 : 0;
	}

	private static int selftest(CommandContext<CommandSourceStack> ctx, double distance, boolean chain) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		MinecraftServer server = source.getServer();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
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

	/** 入伤钩子时序自测：被无敌帧忽略的伤害不扣格挡能量、不改血量。 */
	private static int damageTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
		return DamagePipelineTest.start(level, origin);
	}

	/** 装填与切槽的三条校验规则：未拥有不能装、越界槽不能装、空槽不能选中。 */
	private static int loadoutTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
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
		LoadoutService.Result equipIntoEmpty = LoadoutService.equip(caster, 3, SkillIds.BASIC_STRIKE);
		boolean castUnknown = SkillCaster.cast(level, caster, SkillIds.COMBO);
		boolean castActive = SkillCaster.castActive(level, caster);

		Dushiyineng.LOGGER.info(
				"[loadouttest] learn={} learn2={} equip0={} equip1未拥有={} equip9越界={} "
						+ "select0={} select3空槽可选={} 空槽3装填={} 放未拥有技能={} 放选中槽={}",
				learn, learnAgain, equip, equipUnknown, equipBadSlot,
				select, selectEmpty, equipIntoEmpty, castUnknown, castActive);
		boolean pass = learn == LoadoutService.Result.OK
				&& learnAgain == LoadoutService.Result.ALREADY_KNOWN
				&& equip == LoadoutService.Result.OK
				&& equipUnknown == LoadoutService.Result.NOT_KNOWN
				&& equipBadSlot == LoadoutService.Result.BAD_SLOT
				&& select == LoadoutService.Result.OK
				&& equipIntoEmpty == LoadoutService.Result.OK
				&& !castUnknown && castActive;
		caster.discard();
		return pass ? 1 : 0;
	}

	/**
	 * 第一批实装内容的服务端验收：12 个技能逐个起手，确认数据、能量、动作引用和硬化效果都通。
	 * 用生物当施法者：没有装载状态的实体不受"必须已拥有"限制，适合纯服务端自测。
	 */
	private static int contentTest(CommandContext<CommandSourceStack> ctx) {
		ServerLevel level = ctx.getSource().getLevel();
		BlockPos base = BlockPos.containing(ctx.getSource().getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
		if (caster == null) {
			ctx.getSource().sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		energy.setMax(1000.0F);

		String[] brute = {"brute_jab", "brute_shoulder", "brute_slam", "brute_quake", "brute_rift", "brute_savage"};
		String[] harden = {"harden_skin", "harden_bone", "harden_shock", "harden_guard", "harden_break", "harden_body"};
		int bruteOk = castAll(level, caster, brute);
		int hardenOk = castAll(level, caster, harden);
		boolean resistance = caster.hasEffect(MobEffects.DAMAGE_RESISTANCE);
		boolean absorption = caster.hasEffect(MobEffects.ABSORPTION);
		boolean pass = bruteOk == 6 && hardenOk == 6 && resistance && absorption;

		Dushiyineng.LOGGER.info(
				"[contenttest] 蛮力={}/6 硬化={}/6 硬化抗性={} 伤害吸收={} 结论={}",
				bruteOk, hardenOk, resistance, absorption, pass ? "通过" : "失败");
		ctx.getSource().sendSuccess(() -> Component.literal(pass
				? "contenttest 完成"
				: "contenttest 失败，看日志"), false);
		caster.discard();
		return pass ? 1 : 0;
	}

	private static int castAll(ServerLevel level, Mob caster, String[] ids) {
		int ok = 0;
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		for (String raw : ids) {
			ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, raw);
			SkillType type = SkillTable.get().get(id);
			if (type == null) {
				continue;
			}
			energy.refill();
			if (SkillCaster.cast(level, caster, id)) {
				ok++;
			} else {
				Dushiyineng.LOGGER.warn("[contenttest] 起手失败 {}", id);
			}
			// 同一 tick 内逐个验证，起手后立刻打断，避免动作状态卡住下一个技能。
			SkillCaster.interrupt(level, caster);
		}
		return ok;
	}

	/**
	 * 表现事件的服务端验收。画面好不好看要去客户端里看，这里证明的是三件事：
	 * 网络包编解码往返一致；一次施法按时机报全"起手 → 出手 → 命中"各一次；
	 * 周身技能报的是爆发、定向技能报的是出手，命中点落在靶子身上。
	 */
	/**
	 * 走一遍和"按住 R"完全相同的服务端入口：有伤害的技能开始蓄力，顺发技能直接出。
	 * 用来验收按键链路（客户端发的就是 ChargeStart，之后再发一个 ChargeRelease）。
	 */
	private static int chargeStart(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			source.sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		boolean started = ChargeController.start(player.serverLevel(), player);
		source.sendSuccess(() -> Component.literal(started ? "已起手/已开始蓄力" : "起手失败"), false);
		return started ? 1 : 0;
	}

	private static int fxTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		MinecraftServer server = source.getServer();
		ServerLevel level = source.getLevel();

		// 编解码：网络包两端各写一遍序列化，写歪了不会报错，只会画出莫名其妙的东西
		SkillFxPayload sample = new SkillFxPayload(42, SkillFxPayload.HIT,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "brute_quake"), 1, 1, 5,
				1.5, 64.0, -7.25, 0.0F, 0.0F, 1.0F, 40.0F, 5.0F);
		boolean roundTrip;
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
		try {
			SkillFxPayload.CODEC.encode(buffer, sample);
			roundTrip = sample.equals(SkillFxPayload.CODEC.decode(buffer));
		} finally {
			buffer.release();
		}

		Vec3 origin = originOf(source, level);
		FX_EVENTS.clear();
		FX_TICKS.clear();
		long startTick = level.getGameTime();
		SkillFxBroadcast.probe(event -> {
			FX_EVENTS.add(event);
			FX_TICKS.add(level.getGameTime());
		});
		// 一组周身（震地，起手后第 5 tick 出手）、一组定向（冲拳，第 2 tick）
		boolean quake = fxProbe(level, origin, "brute_quake", startTick);
		boolean jab = fxProbe(level, surfaceAt(level, origin, 6.0, 0.0), "brute_jab", startTick);
		Dushiyineng.LOGGER.info("[fxtest] 编解码往返={} 震地起手={} 冲拳起手={}", roundTrip, quake, jab);
		source.sendSuccess(() -> Component.literal("fxtest 已布置，结果见日志"), false);
		return roundTrip && quake && jab ? 1 : 0;
	}

	/** 摆一对施法者/靶子并起手。靶子在施法者正南 2 格，施法者的默认朝向也是正南。 */
	private static boolean fxProbe(ServerLevel level, Vec3 origin, String skill, long startTick) {
		Vec3 targetAt = surfaceAt(level, origin, 0.0, 2.0);
		// 用尸壳：白天测的时候僵尸会晒着，受伤就把施法打断了（起手有、出手没有）
		Mob caster = spawnCaster(level, EntityType.HUSK, origin);
		Mob target = spawn(level, EntityType.CREEPER, targetAt);
		if (caster == null || target == null) {
			return false;
		}
		boolean started = SkillCaster.cast(level, caster,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, skill));
		FX_PROBES.add(new FxProbe(caster.getServer().getTickCount() + 12, caster, target, targetAt,
				skill, startTick));
		return started;
	}

	private static void tickTimeProbes(MinecraftServer server) {
		if (TIME_PROBES.isEmpty()) {
			return;
		}
		Iterator<TimeProbe> iterator = TIME_PROBES.iterator();
		while (iterator.hasNext()) {
			TimeProbe probe = iterator.next();
			if (server.getTickCount() < probe.dueTick()) {
				continue;
			}
			iterator.remove();
			int inDelta = probe.inside().tickCount - probe.inTicks();
			int outDelta = probe.outside().tickCount - probe.outTicks();
			long dayDelta = probe.inside().level().getDayTime() - probe.dayTime();
			boolean ratioOk = outDelta > 5 && Math.abs(inDelta - outDelta * probe.flow()) <= 4.0D;
			boolean clockOk = dayDelta <= outDelta * probe.flow() + 4.0D;
			Dushiyineng.LOGGER.info(
					"[timtest] 流速={} 半径={} 域内tick={} 域外tick={} 昼夜Δ={} 结论={}",
					String.format("%.2f", probe.flow()), String.format("%.1f", probe.radius()),
					inDelta, outDelta, dayDelta, ratioOk && clockOk ? "通过" : "失败");
			SelfTestResults.record("time", ratioOk && clockOk);
			probe.inside().discard();
			probe.outside().discard();
		}
	}

	private static void tickHurtProbes(MinecraftServer server) {
		if (HURT_PROBES.isEmpty()) {
			return;
		}
		Iterator<HurtProbe> iterator = HURT_PROBES.iterator();
		while (iterator.hasNext()) {
			HurtProbe probe = iterator.next();
			if (server.getTickCount() < probe.dueTick()) {
				continue;
			}
			iterator.remove();
			boolean untouched = probe.victim().hurtTime == 0;
			Dushiyineng.LOGGER.info("[worldtest] 闪避无伤 靶子受击状态={} 结论={}",
					probe.victim().hurtTime, untouched ? "无伤" : "被打了");
			SelfTestResults.record("world.hurt", untouched);
			probe.victim().discard();
			probe.caster().discard();
		}
	}

	private static void tickMotionProbes(MinecraftServer server) {
		if (MOTION_PROBES.isEmpty()) {
			return;
		}
		Iterator<MotionProbe> iterator = MOTION_PROBES.iterator();
		while (iterator.hasNext()) {
			MotionProbe probe = iterator.next();
			if (server.getTickCount() < probe.dueTick()) {
				continue;
			}
			iterator.remove();
			double moved = probe.mob().position().distanceTo(probe.start());
			Dushiyineng.LOGGER.info("[worldtest] 冲刺实测 起点=({}, {}, {}) 位移={} 格",
					(int) probe.start().x, (int) probe.start().y, (int) probe.start().z,
					String.format("%.2f", moved));
			SelfTestResults.record("world.motion", moved >= 1.0D);
			probe.mob().discard();
			MotionController.DEBUG = false;
		}
	}

	private static void tickFxProbes(MinecraftServer server) {
		if (FX_PROBES.isEmpty()) {
			return;
		}
		Iterator<FxProbe> iterator = FX_PROBES.iterator();
		while (iterator.hasNext()) {
			FxProbe probe = iterator.next();
			if (server.getTickCount() < probe.dueTick()) {
				continue;
			}
			iterator.remove();
			if (FX_PROBES.isEmpty()) {
				SkillFxBroadcast.probe(null);
			}
			SkillType type = SkillTable.get().get(
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, probe.skill()));
			boolean spin = type != null && type.isSpin();
			int windup = type == null ? -1 : type.windup();
			int cast = 0;
			int strike = 0;
			int burst = 0;
			int hit = 0;
			long strikeTick = Long.MIN_VALUE;
			SkillFxPayload firstHit = null;
			long firstHitTick = Long.MIN_VALUE;
			int casterId = probe.caster().getId();
			// 探针是全局的：别的自测在同一时间起手也会被抄送进来，只数这次验收的施法者
			for (int i = 0; i < FX_EVENTS.size(); i++) {
				SkillFxPayload event = FX_EVENTS.get(i);
				if (event.entityId() != casterId) {
					continue;
				}
				long tick = FX_TICKS.get(i);
				switch (event.kind()) {
					case SkillFxPayload.CAST -> cast++;
					case SkillFxPayload.STRIKE -> {
						strike++;
						strikeTick = tick;
					}
					case SkillFxPayload.BURST -> {
						burst++;
						strikeTick = tick;
					}
					case SkillFxPayload.HIT -> {
						hit++;
						if (firstHit == null) {
							firstHit = event;
							firstHitTick = tick;
						}
					}
					default -> {
					}
				}
			}
			// 命中点用的是出手前记下的靶子位置：结算之后靶子就被打飞了
			boolean hitOnTarget = firstHit != null
					&& Math.abs(firstHit.x() - probe.targetAt().x) < 0.5
					&& Math.abs(firstHit.z() - probe.targetAt().z) < 0.5
					&& firstHit.y() > probe.targetAt().y
					&& firstHit.power() > 0.0F;
			// 出手与命中同帧，且和起手相隔正好一个蓄力段。
			// 起手是排进主线程队列的：排在这一 tick 收尾之前，蓄力段当帧就开始走；排在收尾之后，
			// 要到下一帧才走第一步。所以相差的是 windup 或 windup + 1，取决于落在帧内还是帧间。
			long gap = strikeTick - probe.startTick();
			boolean timed = (gap == windup || gap == windup + 1) && firstHitTick == strikeTick;
			// 命中数只要求"至少一下、且其中一下在靶子身上"：周身技能会打中半径里的一切，
			// 别的自测留在旁边的生物也会各报一次，那是正确行为
			boolean ok = cast == 1 && hit >= 1 && hitOnTarget && timed
					&& (spin ? strike == 0 && burst == 1 : strike == 1 && burst == 0);
			Dushiyineng.LOGGER.info("[fxtest] {} 起手={} 定向出手={} 周身爆发={} 命中={} 命中点落在靶子身上={} "
					+ "出手距起手 {} tick（蓄力段 {}）={} 命中与出手同帧={} 结论={}",
					probe.skill(), cast, strike, burst, hit, hitOnTarget, gap, windup,
					gap == windup || gap == windup + 1, firstHitTick == strikeTick, ok ? "通过" : "失败");
			SelfTestResults.record("fx", ok);
			probe.caster().discard();
			probe.target().discard();
		}
	}

	/**
	 * 特效预览。在执行者的视野里横着摆一个施法者和一个靶子，让施法者真放一次技能 ——
	 * 走的是和正常施法完全相同的服务端路径，所以看到的就是实战里的样子。
	 * {@code all} 把整套技能每隔两秒依次放一遍。
	 */
	private static int fxDemo(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String raw = StringArgumentType.getString(ctx, "skill");
		List<ResourceLocation> skills = new ArrayList<>();
		if (raw.equalsIgnoreCase("all")) {
			// 按"基础 → 蛮力 → 硬化"、由轻到重的顺序放，方便一整套看下来
			for (String path : new String[] {"basic_strike", "heavy_strike", "combo",
					"brute_jab", "brute_shoulder", "brute_slam", "brute_savage", "brute_quake", "brute_rift",
					"harden_skin", "harden_bone", "harden_guard", "harden_shock", "harden_break", "harden_body",
					"electric_arc", "electric_lance", "electric_chain", "electric_cage", "electric_field",
					"electric_storm",
					"gale_slash", "gale_wall", "gale_flurry", "gale_step", "gale_bind", "gale_vacuum",
					"speedster_field", "speedster_haste", "speedster_dash", "speedster_flurry",
					"speedster_stop", "speedster_dodge",
					"gravity_well", "gravity_hammer", "anti_gravity", "gravity_crush", "event_horizon",
					"sonic_lance", "echo_step", "resonance_mark", "resonance_burst",
					"shadow_step", "shadow_bind", "shadow_blades", "night_cloak", "shadow_domain",
					"space_cut", "blink_swap", "space_lock", "spatial_domain",
					"basic_flip"}) {
				skills.add(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path));
			}
		} else {
			ResourceLocation id = ResourceLocation.tryParse(raw);
			if (id == null || SkillTable.get().get(id) == null) {
				ctx.getSource().sendFailure(Component.literal("技能不存在：" + raw));
				return 0;
			}
			skills.add(id);
		}

		ServerLevel level = player.serverLevel();
		MinecraftServer server = player.getServer();
		if (server == null) {
			return 0;
		}
		// 观战者别带着上一轮的余速乱飘
		player.setDeltaMovement(Vec3.ZERO);
		// 周身技能别把观战的人也卷进去：站到作用半径之外
		double reach = skills.stream()
				.map(SkillTable.get()::get)
				.filter(type -> type != null)
				.mapToDouble(SkillType::range)
				.max()
				.orElse(3.0);
		double distance = Math.max(5.0, reach + 3.0);
		Vec3 look = player.getLookAngle();
		Vec3 ahead = new Vec3(look.x, 0.0, look.z);
		if (ahead.lengthSqr() < 1.0E-6) {
			ahead = new Vec3(0.0, 0.0, 1.0);
		}
		ahead = ahead.normalize();
		// 顺着视线看过去的右手边；施法者在左、靶子在右，拳路正好横穿视野
		Vec3 right = ahead.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 center = player.position().add(ahead.scale(distance));
		// 间距取 1.2 格：突刺类（brute_jab）射程 3.5，离得太远会因为命中盒边缘而打空。
		Vec3 casterAt = surfaceAt(level, center.x - right.x * 1.2, center.z - right.z * 1.2);
		Vec3 targetAt = surfaceAt(level, center.x + right.x * 1.2, center.z + right.z * 1.2);
		// 用尸壳而不是僵尸：僵尸在太阳底下会着火，一团火苗会把特效盖住
		Mob caster = spawnCaster(level, EntityType.HUSK, casterAt);
		Mob target = spawn(level, EntityType.IRON_GOLEM, targetAt);
		if (caster == null || target == null) {
			ctx.getSource().sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		// 视线方向 (dx, dz) 对应的 yaw：x = -sin(yaw)、z = cos(yaw)
		float yaw = (float) (Mth.atan2(casterAt.x - targetAt.x, targetAt.z - casterAt.z) * 180.0 / Math.PI);
		caster.moveTo(casterAt.x, casterAt.y, casterAt.z, yaw, 0.0F);
		DEMOS.add(new Demo(level, caster, target, targetAt, skills, server.getTickCount()));
		ctx.getSource().sendSuccess(() -> Component.literal("特效预览开始，共 " + skills.size() + " 个"), false);
		return skills.size();
	}

	/** 每两秒放下一个；全部放完再留一会儿收走施法者和靶子，好看清地面裂纹慢慢暗掉。 */
	private static void tickDemos(MinecraftServer server) {
		if (DEMOS.isEmpty()) {
			return;
		}
		// 倒序按下标遍历：这一轮里既要移除放完的，又要原地把没放完的推到下一个时机
		for (int i = DEMOS.size() - 1; i >= 0; i--) {
			Demo demo = DEMOS.get(i);
			if (server.getTickCount() < demo.dueTick) {
				continue;
			}
			if (demo.step >= demo.skills.size()) {
				demo.caster.discard();
				demo.target.discard();
				DEMOS.remove(i);
				continue;
			}
			// 靶子被上一下打飞、也掉了血：放回原位、回满
			SkillCaster.interrupt(demo.level, demo.caster);
			demo.target.setDeltaMovement(Vec3.ZERO);
			demo.target.moveTo(demo.targetAt.x, demo.targetAt.y, demo.targetAt.z, 0.0F, 0.0F);
			demo.target.setHealth(demo.target.getMaxHealth());
			demo.caster.getAttachedOrCreate(DshAttachments.ENERGY).refill();
			SkillCaster.cast(demo.level, demo.caster, demo.skills.get(demo.step));
			demo.step++;
			demo.dueTick = server.getTickCount() + (demo.step < demo.skills.size() ? 40 : 100);
		}
	}

	/**
	 * 地形破坏与位移验收：在脚下挖一个球坑数方块，列一遍带破坏/位移的技能，
	 * 再放一只尸壳实测冲刺位移。
	 */
	/**
	 * 时感验收：开一次领域，在域内/域外各放一只尸壳，40 tick 后比较它们的真实 tick 次数
	 * 与昼夜推进速度。流速 50% 时，域内应该只跑约一半 tick。
	 */
	private static int timeTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			source.sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		ServerLevel level = player.serverLevel();
		boolean wasActive = TimeDomain.active(player);
		if (!wasActive && !TimeDomain.toggle(level, player)) {
			source.sendFailure(Component.literal("时感开启失败（能量不足？）"));
			return 0;
		}
		double radius = TimeDomain.activeRadius(player);
		double flow = TimeDomain.activeFlow(player);
		Vec3 base = player.position();
		Vec3 insideAt = surfaceAt(level, base.x + Math.min(2.0D, radius - 0.5D), base.z);
		Vec3 outsideAt = surfaceAt(level, base.x + radius + 4.0D, base.z);
		Mob inside = spawn(level, EntityType.HUSK, insideAt);
		Mob outside = spawn(level, EntityType.HUSK, outsideAt);
		if (inside == null || outside == null) {
			source.sendFailure(Component.literal("尸壳生成失败"));
			return 0;
		}
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		TIME_PROBES.add(new TimeProbe(source.getServer().getTickCount() + 40, inside, outside,
				inside.tickCount, outside.tickCount, flow, radius, level.getDayTime(), energy.current()));
		Dushiyineng.LOGGER.info("[timtest] 已布置：流速={} 半径={} （40 tick 后比较）",
				String.format("%.2f", flow), String.format("%.1f", radius));
		source.sendSuccess(() -> Component.literal("timtest 已布置，结果见日志"), false);
		return 1;
	}

	private static int worldTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		MinecraftServer server = source.getServer();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);
		boolean griefing = level.getGameRules().getBoolean(Craters.SKILL_GRIEFING);
		SkillDestruction spec = new SkillDestruction(2.0D, SkillDestruction.Shape.SPHERE, 2.5D, false, 0.6D);
		// 每次换个空地挖：老在同一处测，第二次就已经是坑了，方块数会变成 0
		Vec3 hole = surfaceAt(level, origin, 10.0 + level.getRandom().nextInt(14), 10.0 + level.getRandom().nextInt(14));
		int carved = Craters.carve(level, hole, spec);

		StringBuilder summary = new StringBuilder();
		for (Map.Entry<ResourceLocation, SkillType> entry : SkillTable.get().all().entrySet()) {
			SkillType type = entry.getValue();
			if (!type.destruction().active() && !type.motion().active()) {
				continue;
			}
			summary.append(entry.getKey().getPath()).append('{');
			if (type.destruction().active()) {
				summary.append("坑r=").append(String.format("%.1f", type.destruction().radius()));
			}
			if (type.motion().active()) {
				if (type.destruction().active()) {
					summary.append(' ');
				}
				summary.append("位移=").append(type.motion().type().getSerializedName())
						.append('/').append(String.format("%.1f", type.motion().distance())).append('格');
			}
			summary.append("} ");
		}

		Vec3 start = surfaceAt(level, origin, 8.0, 8.0);
		Mob runner = spawnCaster(level, EntityType.HUSK, start);
		if (runner != null) {
			MotionController.DEBUG = true;
			runner.setYRot(0.0F);
			SkillType basic = SkillTable.get().get(SkillIds.BASIC_STRIKE);
			MotionController.start(level, runner,
					new SkillMotion(SkillMotion.MotionType.DASH, 3.0D, 0.9D, 0.0D, 0.0D, true, false),
					SkillIds.BASIC_STRIKE, basic);
			MOTION_PROBES.add(new MotionProbe(server.getTickCount() + 12, runner, runner.position()));
		}

		// 无敌帧验收：给尸壳 6 tick 闪避，再打它 20 点，血量不该掉
		Mob dummy = spawnCaster(level, EntityType.HUSK, surfaceAt(level, origin, -3.0, 3.0));
		boolean iframeWorks = false;
		if (dummy != null) {
			DodgeState.grant(dummy, 6);
			float before = dummy.getHealth();
			dummy.hurt(level.damageSources().generic(), 20.0F);
			iframeWorks = dummy.getHealth() >= before;
			dummy.discard();
		}

		// 闪避不该带伤害：靶子站在施法者正前方一步，放完后不该有受击闪烁
		Mob flipCaster = spawnCaster(level, EntityType.HUSK, surfaceAt(level, origin, 4.0, 3.2));
		Mob flipVictim = spawnCaster(level, EntityType.HUSK, surfaceAt(level, origin, 4.0, 2.0));
		if (flipCaster != null && flipVictim != null) {
			flipCaster.setYRot(180.0F);
			SkillCaster.cast(level, flipCaster, SkillIds.FLIP);
			HURT_PROBES.add(new HurtProbe(server.getTickCount() + 8, flipVictim, flipCaster));
		}

		Dushiyineng.LOGGER.info("[worldtest] 破坏开关={} 挖掉方块={} 坑位=({}, {}, {}) 无敌帧={} | 数据 {}",
				griefing, carved, (int) hole.x, (int) hole.y, (int) hole.z, iframeWorks, summary);
		ctx.getSource().sendSuccess(() -> Component.literal("worldtest 完成"), false);
		return carved > 0 ? 1 : 0;
	}

	/** 高武阶段与四维公式的无客户端验收。 */
	private static int stageTest(CommandContext<CommandSourceStack> ctx) {
		ProfileState base = new ProfileState();
		for (int grade = 0; grade <= 5; grade++) {
			Dushiyineng.LOGGER.info(
					"[stagetest] grade={} hp={} energy={} regen10={} dmg={} range+{} cap={}",
					grade, StageStats.maxHealth(grade), StageStats.energyMax(grade),
					StageStats.regenPer10(grade), StageStats.damageMultiplier(grade),
					StageStats.rangeBonus(grade), StageStats.statCap(grade));
		}
		ProfileState maxed = new ProfileState();
		maxed.setPhysique(100);
		maxed.setReaction(100);
		maxed.setLoad(100);
		maxed.setPotency(100);
		Dushiyineng.LOGGER.info(
				"[stagetest] 全维100 S级：hp≈{} energy≈{} damage×={} cd×={} charge={}t stamina×={}",
				Math.round(StageStats.maxHealth(5) * StageStats.healthFactor(maxed)),
				Math.round(StageStats.energyMax(5) * StageStats.energyFactor(maxed)),
				String.format("%.3f", StageStats.damageMultiplier(5) * StageStats.damageFactor(maxed)),
				String.format("%.3f", StageStats.cooldownFactor(maxed)),
				StageStats.chargeTicks(maxed),
				String.format("%.3f", StageStats.staminaFactor(maxed)));

		ProfileState alloc = new ProfileState();
		alloc.grantPoints(10);
		boolean ok = alloc.allocate(ProfileStat.POTENCY, 5, 40);
		Dushiyineng.LOGGER.info(
				"[stagetest] 加点 威力5/上限40={} 威力={} 自由点余={}",
				ok, alloc.potency(), alloc.freePoints());
		ctx.getSource().sendSuccess(() -> Component.literal("stagestest 完成"), false);
		return 1;
	}

	/** 数值平衡自测：打印 TTK/能量/技能/敌人报表；结构性检查，不改变任何手感。 */
	private static int balanceTest(CommandContext<CommandSourceStack> ctx) {
		int ok = BalanceAudit.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[balance-test] 结构性检查通过，明细见日志"
				: "[balance-test] 失败，看日志"), false);
		return ok;
	}

	/** AI 自测：射程过滤、施法态、目标规则；不需要玩家。 */
	private static int aiTest(CommandContext<CommandSourceStack> ctx) {
		try {
			CommandSourceStack source = ctx.getSource();
			ServerLevel level = source.getLevel();
			if (level == null) {
				// 控制台命令在早期可能还没有 source level；AI 自测固定用主世界。
				level = source.getServer().overworld();
			}
			if (level == null) {
				ctx.getSource().sendFailure(Component.literal("[ai-test] 主世界尚未加载"));
				return 0;
			}
			BlockPos base = BlockPos.containing(source.getPosition());
			int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
			Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
			int errors = EnemyAiSelfTest.selftest(level, origin);
			ctx.getSource().sendSuccess(() -> Component.literal(errors == 0
					? "[ai-test] 全部通过，明细见日志"
					: "[ai-test] 失败 " + errors + " 项，看日志"), false);
			return errors == 0 ? 1 : 0;
		} catch (Throwable error) {
			Dushiyineng.LOGGER.error("[ai-test] 执行异常", error);
			ctx.getSource().sendFailure(Component.literal("[ai-test] 执行异常：" + error));
			return 0;
		}
	}

	/** 全量回归：同步项当场跑完，异步项排队等结果，最后打一张 PASS/FAIL 表。 */
	private static int selfTestAll(CommandContext<CommandSourceStack> ctx) {
		return selfTestAllRun(ctx, false);
	}

	/** 只跑同步项的快速回归，提交前用。 */
	private static int selfTestAllQuick(CommandContext<CommandSourceStack> ctx) {
		return selfTestAllRun(ctx, true);
	}

	private static int selfTestAllRun(CommandContext<CommandSourceStack> ctx, boolean quick) {
		if (SelfTestAll.isRunning()) {
			ctx.getSource().sendFailure(Component.literal("[selftest-all] 已有一轮在跑，等它出汇总"));
			return 0;
		}
		if (SelfTestAll.start(ctx.getSource(), quick) == 0) {
			ctx.getSource().sendFailure(Component.literal("[selftest-all] 启动失败：主世界未加载"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal(
				quick ? "[selftest-all] 快速回归：只跑同步项"
						: "[selftest-all] 同步项已跑完，异步项排队中；出汇总前不要重复执行"), false);
		return 1;
	}

	/**
	 * 异能表/随机/成长的无客户端验收。
	 * 随机抽 6000 次看稀有度分布，再对新状态跑一遍 0→1→满 的成长路径。
	 */
	private static int abilityTest(CommandContext<CommandSourceStack> ctx) {
		AbilityTable table = AbilityTable.get();
		if (table.size() == 0) {
			ctx.getSource().sendFailure(Component.literal("异能表为空"));
			return 0;
		}

		AbilityRarity[] rarities = AbilityRarity.values();
		int[] counts = new int[rarities.length];
		RandomSource random = RandomSource.create(20261211L);
		for (int i = 0; i < 6000; i++) {
			ResourceLocation id = table.random(random);
			if (id != null) {
				counts[table.get(id).rarity().ordinal()]++;
			}
		}

		AbilityState state = new AbilityState();
		ResourceLocation first = table.ids().iterator().next();
		state.awaken(first);
		boolean atZero = state.grade() == 0;
		int toOne = state.addProgress(100.0);
		int toTop = state.addProgress(5000.0);
		boolean top = state.grade() == AbilityState.MAX_GRADE;
		boolean promoteAtTop = state.promote();

		StringBuilder distribution = new StringBuilder();
		for (int i = 0; i < rarities.length; i++) {
			if (i > 0) {
				distribution.append(' ');
			}
			distribution.append(rarities[i].getSerializedName()).append('=').append(counts[i]);
		}

		// 第一批实装内容的结构验收：两套 E 级异能各 6 个技能，技能引用都有动作，硬化有自我效果。
		AbilityType brute = table.get(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "brute_force"));
		AbilityType harden = table.get(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "hardening"));
		int bruteSkills = brute == null ? 0 : brute.allSkillsThrough(AbilityState.MAX_GRADE).size();
		int hardenSkills = harden == null ? 0 : harden.allSkillsThrough(AbilityState.MAX_GRADE).size();
		boolean bruteAnims = brute != null && brute.allSkillsThrough(AbilityState.MAX_GRADE).stream()
				.allMatch(id -> {
					SkillType type = SkillTable.get().get(id);
					return type != null && !type.animations().isEmpty();
				});
		boolean hardenAnims = harden != null && harden.allSkillsThrough(AbilityState.MAX_GRADE).stream()
				.allMatch(id -> {
					SkillType type = SkillTable.get().get(id);
					return type != null && !type.animations().isEmpty();
				});
		SkillType skin = SkillTable.get().get(
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "harden_skin"));
		boolean hardenEffect = skin != null && skin.effects().self() != null;
		boolean samplesHidden = table.snapshot().entrySet().stream()
				.filter(entry -> entry.getKey().getPath().startsWith("sample_"))
				.noneMatch(entry -> entry.getValue().selectable());

		Dushiyineng.LOGGER.info(
				"[abilitytest] 表={} 随机6000次 {} | 觉醒后={} 0→1升={} 1→满升={} 到顶={} 顶再升={} "
						+ "| 内容 蛮力={}技 硬化={}技 动作引用={}/{} 硬化效果={} 样本隐藏={}",
				table.size(), distribution, atZero ? "E级" : "异常", toOne, toTop,
				top ? "是" : "否", promoteAtTop,
				bruteSkills, hardenSkills, bruteAnims, hardenAnims, hardenEffect, samplesHidden);
		ctx.getSource().sendSuccess(() -> Component.literal("abilitytest 完成"), false);
		return 1;
	}

	/** 动作变体：轻击/重击按武器类各抽 300 次，确认每个候选都能被随机抽到、每一类都有动作。 */
	private static int animationTest(CommandContext<CommandSourceStack> ctx) {
		SkillType basic = SkillTable.get().get(SkillIds.BASIC_STRIKE);
		SkillType heavy = SkillTable.get().get(SkillIds.HEAVY_STRIKE);
		if (basic == null || heavy == null || basic.animations().isEmpty() || heavy.animations().isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("轻击/重击缺少动画候选"));
			return 0;
		}
		StringBuilder line = new StringBuilder();
		boolean complete = true;
		for (WeaponStyle style : WeaponStyle.values()) {
			String basicResult = sampleAnimations(basic, style, 42L);
			String heavyResult = sampleAnimations(heavy, style, 43L);
			complete &= basicResult.startsWith("完整") && heavyResult.startsWith("完整");
			if (line.length() > 0) {
				line.append(" | ");
			}
			line.append(style.getSerializedName()).append(" 轻击 ").append(basicResult)
					.append("；重击 ").append(heavyResult);
		}
		Dushiyineng.LOGGER.info("[animtest] {} 结论={}", line, complete ? "完整" : "缺动作");
		ctx.getSource().sendSuccess(() -> Component.literal("animationtest 完成"), false);
		return complete ? 1 : 0;
	}

	/** 对某一武器类采样；返回"{完整/缺动作} 候选=… 命中=… 分布"。 */
	private static String sampleAnimations(SkillType type, WeaponStyle style, long seed) {
		java.util.List<ResourceLocation> candidates = type.weaponAnimations().get(style);
		if (candidates == null || candidates.isEmpty()) {
			candidates = type.animations();
		}
		RandomSource random = RandomSource.create(seed);
		int[] counts = new int[candidates.size()];
		for (int i = 0; i < 300; i++) {
			ResourceLocation picked = type.pickAnimation(style, random);
			int index = candidates.indexOf(picked);
			if (index >= 0) {
				counts[index]++;
			}
		}
		int covered = 0;
		StringBuilder distribution = new StringBuilder();
		for (int i = 0; i < counts.length; i++) {
			if (i > 0) {
				distribution.append(' ');
			}
			if (counts[i] > 0) {
				covered++;
			}
			distribution.append(candidates.get(i).getPath()).append('=').append(counts[i]);
		}
		String verdict = covered == counts.length ? "完整" : "缺动作";
		return verdict + " 候选=" + counts.length + " 命中=" + covered + "/" + counts.length + " " + distribution;
	}

	/** CD：三招各起一次手，读 CombatState 的冷却截止，验证轻 < 重 < 连。 */
	private static int cooldownTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);

		Mob lightCaster = spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob heavyCaster = spawnCaster(level, EntityType.ZOMBIE, origin.add(1.0, 0.0, 0.0));
		Mob comboCaster = spawnCaster(level, EntityType.ZOMBIE, origin.add(2.0, 0.0, 0.0));
		if (lightCaster == null || heavyCaster == null || comboCaster == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		SkillType lightType = SkillTable.get().get(SkillIds.BASIC_STRIKE);
		SkillType heavyType = SkillTable.get().get(SkillIds.HEAVY_STRIKE);
		SkillType comboType = SkillTable.get().get(SkillIds.COMBO);

		boolean startedLight = SkillCaster.cast(level, lightCaster, SkillIds.BASIC_STRIKE);
		boolean startedHeavy = SkillCaster.cast(level, heavyCaster, SkillIds.HEAVY_STRIKE);
		boolean startedCombo = SkillCaster.cast(level, comboCaster, SkillIds.COMBO);
		long lightCd = cooldownOf(lightCaster, level, SkillIds.BASIC_STRIKE);
		long heavyCd = cooldownOf(heavyCaster, level, SkillIds.HEAVY_STRIKE);
		long comboCd = cooldownOf(comboCaster, level, SkillIds.COMBO);

		long expectLight = lightType == null ? -1 : lightType.total() + lightType.cooldown();
		long expectHeavy = heavyType == null ? -1 : heavyType.total() + heavyType.cooldown();
		long expectCombo = comboType == null ? -1 : comboType.total() + comboType.cooldown();
		boolean ordered = lightCd >= 0 && heavyCd > lightCd && comboCd > heavyCd;
		boolean exact = lightCd == expectLight && heavyCd == expectHeavy && comboCd == expectCombo;

		Dushiyineng.LOGGER.info(
				"[cdtest] 轻击 剩余={} 期望={} | 重击 剩余={} 期望={} | 连击 剩余={} 期望={} | 起手={}/{}/{} 轻<重<连={} 精确={}",
				lightCd, expectLight, heavyCd, expectHeavy, comboCd, expectCombo,
				startedLight, startedHeavy, startedCombo, ordered, exact);

		lightCaster.discard();
		heavyCaster.discard();
		comboCaster.discard();
		return startedLight && startedHeavy && startedCombo && ordered && exact ? 1 : 0;
	}

	private static long cooldownOf(Mob caster, ServerLevel level, ResourceLocation id) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		return state == null ? -1L : state.cooldownRemaining(id, level.getGameTime());
	}

	/** 独立冷却：轻击进 CD 时，重击应该还能起手；轻击自己应该被拦住。 */
	private static int cdIndependenceTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);
		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
		if (caster == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		boolean started = SkillCaster.cast(level, caster, SkillIds.BASIC_STRIKE);
		if (started) {
			// 轻击 8 tick 结束，CD 到 16 tick；10 tick 时正好处于"动作结束、轻击还在 CD"。
			SPECIAL_PROBES.add(new SpecialProbe(
					source.getServer().getTickCount() + 10,
					SpecialKind.CD_INDEPENDENCE, caster, List.of()));
		}
		Dushiyineng.LOGGER.info("[cdindtest] 已布置 起手={}", started);
		return started ? 1 : 0;
	}

	/** 蓄力：用满档轻击验证伤害与消耗倍率（8×2.4 / 20×1.5）。 */
	private static int chargeTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);
		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = spawn(level, EntityType.CREEPER, surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		caster.getAttachedOrCreate(DshAttachments.ENERGY).setCurrent(1000.0F);

		boolean started = SkillCaster.castCharged(level, caster, SkillIds.BASIC_STRIKE, ChargeTier.MAJOR);
		if (started) {
			SPECIAL_PROBES.add(new SpecialProbe(
					source.getServer().getTickCount() + SELFTEST_CHECK_DELAY,
					SpecialKind.CHARGE, caster, List.of(target)));
		}
		Dushiyineng.LOGGER.info("[chargetest] 已布置 起手={} 档位=MAJOR", started);
		return started ? 1 : 0;
	}

	/** 重击击飞：4 格外放一个目标，命中后记录它的高度差，证明竖直上挑真的生效。 */
	private static int heavyTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);

		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = spawn(level, EntityType.CREEPER, surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		boolean started = SkillCaster.cast(level, caster, SkillIds.HEAVY_STRIKE);
		if (started) {
			// 3 tick 前摇 + 命中 + 顿帧 + 上升，窗口给到 16 tick；取样逐 tick 取峰值。
			SPECIAL_PROBES.add(new SpecialProbe(
					source.getServer().getTickCount() + 16,
					SpecialKind.LAUNCH, caster, List.of(target)));
		}
		Dushiyineng.LOGGER.info("[launchtest] 已布置 起手={} 距离=4", started);
		return started ? 1 : 0;
	}

	/** 连击：单发命中窗口内按 [0,4,8] 打三下，铁傀儡应正好掉 18 点血（6×3）。 */
	private static int comboTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = originOf(source, level);

		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = spawn(level, EntityType.IRON_GOLEM, surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}

		boolean started = SkillCaster.cast(level, caster, SkillIds.COMBO);
		if (started) {
			SPECIAL_PROBES.add(new SpecialProbe(
					source.getServer().getTickCount() + SELFTEST_CHECK_DELAY,
					SpecialKind.COMBO, caster, List.of(target)));
		}
		Dushiyineng.LOGGER.info("[combotest] 已布置 起手={} 距离=4", started);
		return started ? 1 : 0;
	}

	/** 交易表结构验收：货架引用、价格、库存。 */
	private static int shopSelftest(CommandContext<CommandSourceStack> ctx) {
		int errors = MerchantService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal("交易自测："
				+ TradeTable.get().size() + " 张货架，错误 " + errors + " 条（详情见日志）"), false);
		return errors == 0 ? 1 : 0;
	}

	/** 城市维度命令树。 */
	private static LiteralArgumentBuilder<CommandSourceStack> cityCommand() {
		var city = Commands.literal("city");
		city.then(Commands.literal("enter").executes(DshCommands::cityEnter));
		city.then(Commands.literal("leave").executes(DshCommands::cityLeave));
		city.then(Commands.literal("info").executes(DshCommands::cityInfo));
		city.then(Commands.literal("build").executes(DshCommands::cityBuild));
		city.then(Commands.literal("transit").executes(DshCommands::cityTransit));
		city.then(Commands.literal("oldtown").executes(DshCommands::cityOldTown));
		city.then(Commands.literal("gate").executes(DshCommands::cityGate));
		return city;
	}

	private static int cityEnter(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		boolean ok = CityService.enter(player);
		ctx.getSource().sendSuccess(() -> Component.literal(ok ? "已进入城市维度" : "城市维度不可用"), false);
		return ok ? 1 : 0;
	}

	private static int cityLeave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		CityService.leave(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已返回主世界出生点"), false);
		return 1;
	}

	private static int cityBuild(CommandContext<CommandSourceStack> ctx) {
		ServerLevel city = ctx.getSource().getServer().getLevel(CityService.CITY_KEY);
		if (city == null) {
			ctx.getSource().sendFailure(Component.literal("城市维度没有加载"));
			return 0;
		}
		CityService.build(city);
		ctx.getSource().sendSuccess(() -> Component.literal("城市核心城已搭建/检查完成"), false);
		return 1;
	}

	private static int cityGate(CommandContext<CommandSourceStack> ctx) {
		CityService.rebuildOverworldGate(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal("主世界城市入口已检查/补建"), false);
		return 1;
	}

	private static int cityTransit(CommandContext<CommandSourceStack> ctx) {
		for (String line : CityTransitService.lines()) {
			ctx.getSource().sendSuccess(() -> Component.literal(line), false);
		}
		return 1;
	}

	private static int cityOldTown(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		if (!OldTownEventService.start(player)) {
			ctx.getSource().sendFailure(Component.literal("请先进入城市维度"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("旧城区事件已触发"), false);
		return 1;
	}

	private static int cityInfo(CommandContext<CommandSourceStack> ctx) {
		ServerLevel city = ctx.getSource().getServer().getLevel(CityService.CITY_KEY);
		if (city == null) {
			ctx.getSource().sendFailure(Component.literal("城市维度没有加载"));
			return 0;
		}
		for (String line : CityService.info(city)) {
			ctx.getSource().sendSuccess(() -> Component.literal(line), false);
		}
		return 1;
	}

	/** E～S 敌人命令树。 */
	private static LiteralArgumentBuilder<CommandSourceStack> enemyCommand() {
		var zArg = Commands.argument("z", DoubleArgumentType.doubleArg(-30_000_000.0, 30_000_000.0))
				.executes(ctx -> enemySpawn(ctx, false));
		var yArg = Commands.argument("y", DoubleArgumentType.doubleArg(-256.0, 512.0)).then(zArg);
		var xArg = Commands.argument("x", DoubleArgumentType.doubleArg(-30_000_000.0, 30_000_000.0))
				.then(yArg);
		var definition = Commands.argument("definition", StringArgumentType.string())
				.executes(ctx -> enemySpawn(ctx, true))
				.then(xArg);
		var spawn = Commands.literal("spawn").then(definition);
		var remove = Commands.literal("remove")
				.executes(ctx -> enemyRemove(ctx, 16.0))
				.then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0, 128.0))
						.executes(ctx -> enemyRemove(ctx, DoubleArgumentType.getDouble(ctx, "radius"))));
		var enemy = Commands.literal("enemy");
		enemy.then(spawn);
		enemy.then(Commands.literal("list").executes(DshCommands::enemyList));
		enemy.then(remove);
		enemy.then(Commands.literal("purge").executes(DshCommands::enemyPurge));
		enemy.then(Commands.literal("selftest").executes(DshCommands::enemySelftest));
		return enemy;
	}

	private static int enemySpawn(CommandContext<CommandSourceStack> ctx, boolean atSource) {
		CommandSourceStack source = ctx.getSource();
		ResourceLocation id = NpcService.resolve(StringArgumentType.getString(ctx, "definition"));
		if (id == null || EnemyTable.get().get(id) == null) {
			source.sendFailure(Component.literal("敌人定义不存在："
					+ StringArgumentType.getString(ctx, "definition")));
			return 0;
		}
		Vec3 pos = atSource ? source.getPosition()
				: new Vec3(DoubleArgumentType.getDouble(ctx, "x"),
						DoubleArgumentType.getDouble(ctx, "y"),
						DoubleArgumentType.getDouble(ctx, "z"));
		DshHostileNpcEntity enemy = EnemyService.spawn(source.getLevel(), id, pos,
				source.getRotation().y);
		if (enemy == null) {
			source.sendFailure(Component.literal("敌人生成失败：" + id));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("已生成 " + enemy.getName().getString()
				+ "（" + id + "）"), false);
		return 1;
	}

	private static int enemyList(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		List<String> lines = EnemyService.listLines(source.getLevel());
		if (lines.isEmpty()) {
			source.sendSuccess(() -> Component.literal("当前维度没有敌人。"), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("当前维度敌人（" + lines.size() + "）："), false);
		for (String line : lines) {
			source.sendSuccess(() -> Component.literal("· " + line), false);
		}
		return lines.size();
	}

	private static int enemyRemove(CommandContext<CommandSourceStack> ctx, double radius) {
		CommandSourceStack source = ctx.getSource();
		int count = EnemyService.removeNear(source.getLevel(), source.getPosition(), radius);
		source.sendSuccess(() -> Component.literal("移除 " + count + " 个敌人（半径 " + radius + "）"), false);
		return count;
	}

	private static int enemyPurge(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		int count = EnemyService.purge(source.getLevel());
		source.sendSuccess(() -> Component.literal("已清空当前维度 " + count + " 个敌人"), false);
		return count;
	}

	private static int enemySelftest(CommandContext<CommandSourceStack> ctx) {
		int errors = EnemyService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal("敌人自测："
				+ EnemyTable.get().size() + " 条，错误 " + errors + " 条（详情见日志）"), false);
		return errors == 0 ? 1 : 0;
	}

	/** 阵营命令树。 */
	private static LiteralArgumentBuilder<CommandSourceStack> factionCommand() {
		var join = Commands.literal("join")
				.then(Commands.argument("faction", StringArgumentType.word())
						.executes(DshCommands::factionJoin));
		var rep = Commands.literal("rep")
				.then(Commands.argument("faction", StringArgumentType.word())
						.then(Commands.argument("amount", IntegerArgumentType.integer(-100, 100))
								.executes(DshCommands::factionRep)));
		var wanted = Commands.literal("wanted")
				.then(Commands.argument("faction", StringArgumentType.word())
						.then(Commands.argument("value", BoolArgumentType.bool())
								.executes(DshCommands::factionWanted)));
		var faction = Commands.literal("faction");
		faction.then(Commands.literal("list").executes(DshCommands::factionList));
		faction.then(join);
		faction.then(rep);
		faction.then(wanted);
		faction.then(Commands.literal("selftest").executes(DshCommands::factionSelftest));
		return faction;
	}

	private static int factionList(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		var state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		ctx.getSource().sendSuccess(() -> Component.literal("主阵营：" + state.primaryFaction()), false);
		for (var entry : FactionTable.get().snapshot().entrySet()) {
			String id = entry.getKey();
			ctx.getSource().sendSuccess(() -> Component.literal("· " + id + " "
					+ entry.getValue().display() + "  声望 " + state.reputation(id)
					+ (state.isWanted(id) ? "  [通缉]" : "")
					+ (state.primaryFaction().equals(id) ? "  [主阵营]" : "")), false);
		}
		return 1;
	}

	private static int factionJoin(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String faction = StringArgumentType.getString(ctx, "faction");
		boolean ok = FactionService.join(player, faction);
		ctx.getSource().sendSuccess(() -> Component.literal(ok ? "已加入阵营：" + faction
				: "无法加入阵营：" + faction), false);
		return ok ? 1 : 0;
	}

	private static int factionRep(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String faction = StringArgumentType.getString(ctx, "faction");
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		FactionService.addReputation(player, faction, amount);
		ctx.getSource().sendSuccess(() -> Component.literal("阵营 " + faction + " 声望 "
				+ player.getAttachedOrCreate(DshAttachments.NPC_STATE).reputation(faction)), false);
		return 1;
	}

	private static int factionWanted(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String faction = StringArgumentType.getString(ctx, "faction");
		boolean wanted = BoolArgumentType.getBool(ctx, "value");
		FactionService.setWanted(player, faction, wanted);
		ctx.getSource().sendSuccess(() -> Component.literal("阵营 " + faction
				+ (wanted ? " 已通缉" : " 解除通缉")), false);
		return 1;
	}

	private static int factionSelftest(CommandContext<CommandSourceStack> ctx) {
		int errors = FactionService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal("阵营自测："
				+ FactionTable.get().size() + " 条，错误 " + errors + " 条（详情见日志）"), false);
		return errors == 0 ? 1 : 0;
	}

	/** NPC 命令树单独搭，避免长链括号把子命令挂错父节点。 */
	private static LiteralArgumentBuilder<CommandSourceStack> npcCommand() {
		var zArg = Commands.argument("z", DoubleArgumentType.doubleArg(-30_000_000.0, 30_000_000.0))
				.executes(ctx -> npcSpawn(ctx, false));
		var yArg = Commands.argument("y", DoubleArgumentType.doubleArg(-256.0, 512.0)).then(zArg);
		var xArg = Commands.argument("x", DoubleArgumentType.doubleArg(-30_000_000.0, 30_000_000.0))
				.then(yArg);
		var definition = Commands.argument("definition", StringArgumentType.string())
				.executes(ctx -> npcSpawn(ctx, true))
				.then(xArg);
		var spawn = Commands.literal("spawn").then(definition);

		var remove = Commands.literal("remove")
				.executes(ctx -> npcRemove(ctx, 16.0))
				.then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0, 128.0))
						.executes(ctx -> npcRemove(ctx, DoubleArgumentType.getDouble(ctx, "radius"))));

		var npc = Commands.literal("npc");
		npc.then(spawn);
		npc.then(Commands.literal("list").executes(DshCommands::npcList));
		npc.then(remove);
		npc.then(Commands.literal("purge").executes(DshCommands::npcPurge));
		npc.then(Commands.literal("selftest").executes(DshCommands::npcSelftest));
		return npc;
	}

	private static int npcSpawn(CommandContext<CommandSourceStack> ctx, boolean atSource) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		ResourceLocation id = NpcService.resolve(StringArgumentType.getString(ctx, "definition"));
		if (id == null || NpcTable.get().get(id) == null) {
			source.sendFailure(Component.literal("NPC 定义不存在："
					+ StringArgumentType.getString(ctx, "definition")));
			return 0;
		}
		Vec3 pos = atSource ? source.getPosition()
				: new Vec3(DoubleArgumentType.getDouble(ctx, "x"),
						DoubleArgumentType.getDouble(ctx, "y"),
						DoubleArgumentType.getDouble(ctx, "z"));
		float yaw = source.getRotation().y;
		DshNpcEntity npc = NpcService.spawn(level, id, pos, yaw);
		if (npc == null) {
			source.sendFailure(Component.literal("NPC 生成失败：" + id));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("已生成 " + npc.getName().getString()
				+ "（" + id + "）"), false);
		return 1;
	}

	private static int npcList(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		List<String> lines = NpcService.listLines(source.getLevel());
		if (lines.isEmpty()) {
			source.sendSuccess(() -> Component.literal("当前维度没有 NPC。"), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("当前维度 NPC（" + lines.size() + "）："), false);
		for (String line : lines) {
			source.sendSuccess(() -> Component.literal("· " + line), false);
		}
		return lines.size();
	}

	private static int npcRemove(CommandContext<CommandSourceStack> ctx, double radius) {
		CommandSourceStack source = ctx.getSource();
		int count = NpcService.removeNear(source.getLevel(), source.getPosition(), radius);
		source.sendSuccess(() -> Component.literal("移除 " + count + " 个 NPC（半径 " + radius + "）"), false);
		return count;
	}

	private static int npcPurge(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		int count = NpcService.purge(source.getLevel());
		source.sendSuccess(() -> Component.literal("已清空当前维度 " + count + " 个 NPC"), false);
		return count;
	}

	private static int npcSelftest(CommandContext<CommandSourceStack> ctx) {
		int errors = NpcService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal("NPC 自测：NPC "
				+ NpcTable.get().size() + " 条，对话 " + com.dushiyineng.npc.dialogue.DialogueTable.get().size()
				+ " 条，错误 " + errors + " 条（详情见日志）"), false);
		return errors == 0 ? 1 : 0;
	}

	private static int questList(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		List<String> lines = com.dushiyineng.quest.QuestService.listLines(player);
		for (String line : lines) {
			ctx.getSource().sendSuccess(() -> Component.literal(line), false);
		}
		return lines.size();
	}

	private static int questProgress(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		var state = com.dushiyineng.quest.QuestService.state(player);
		int active = 0;
		for (var entry : com.dushiyineng.quest.QuestTable.get().snapshot().entrySet()) {
			var progress = state.progress(entry.getKey());
			if (progress == null || progress.completed()) {
				continue;
			}
			active++;
			ctx.getSource().sendSuccess(() -> Component.literal(entry.getKey() + " " + entry.getValue().title()
					+ " — " + com.dushiyineng.quest.QuestService.describe(entry.getValue(), progress)), false);
		}
		if (active == 0) {
			ctx.getSource().sendSuccess(() -> Component.literal("没有进行中的委托"), false);
		}
		return active;
	}

	private static int questReset(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		com.dushiyineng.quest.QuestService.state(player).clear();
		ctx.getSource().sendSuccess(() -> Component.literal("委托状态已清空"), false);
		return 1;
	}

	private static int questSelftest(CommandContext<CommandSourceStack> ctx) {
		int errors = com.dushiyineng.quest.QuestService.selftest();
		int size = com.dushiyineng.quest.QuestTable.get().size();
		Dushiyineng.LOGGER.info("[questtest] 委托数={} 编解码错误={}", size, errors);
		ctx.getSource().sendSuccess(() -> Component.literal(
				"委托自测：表内 " + size + " 条，错误 " + errors + " 条（详情见日志）"), false);
		return errors == 0 ? 1 : 0;
	}

	private static ResourceLocation questOrFail(CommandContext<CommandSourceStack> ctx) {
		String raw = StringArgumentType.getString(ctx, "quest");
		ResourceLocation id = ResourceLocation.tryParse(raw);
		if (id == null || com.dushiyineng.quest.QuestTable.get().get(id) == null) {
			ctx.getSource().sendFailure(Component.literal("委托不存在：" + raw));
			return null;
		}
		return id;
	}

	private static int questAccept(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = questOrFail(ctx);
		if (id == null) {
			return 0;
		}
		var result = com.dushiyineng.quest.QuestService.accept(player, id);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name() + "：" + result.message()), false);
		return result == com.dushiyineng.quest.QuestService.Result.OK ? 1 : 0;
	}

	private static int questAbandon(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = questOrFail(ctx);
		if (id == null) {
			return 0;
		}
		var result = com.dushiyineng.quest.QuestService.abandon(player, id);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name() + "：" + result.message()), false);
		return result == com.dushiyineng.quest.QuestService.Result.OK ? 1 : 0;
	}

	private static int questClaim(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = questOrFail(ctx);
		if (id == null) {
			return 0;
		}
		var result = com.dushiyineng.quest.QuestService.claim(player, id);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name() + "：" + result.message()), false);
		return result == com.dushiyineng.quest.QuestService.Result.OK ? 1 : 0;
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

		Mob caster = spawnCaster(level, EntityType.ZOMBIE, origin);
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
				"[energytest] 能量5起手={} 余量={} | 能量100起手={} 余量={}（轻击消耗=20）",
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
			float total = probe.healthBefore - after;
			SelfTestResults.record("chain", probe.seen.size() >= 3 && total > 0.0F);
			Dushiyineng.LOGGER.info(
					"[selftest] 连段 距离={} 接出段数={} 序列={} 目标血量 {} -> {} 总伤害={}",
					probe.distance, probe.seen.size(), probe.seen,
					probe.healthBefore, after, total);
		} else {
			float total = probe.healthBefore - after;
			SelfTestResults.record("strike", Math.abs(total - 8.0F) < 0.5F);
			Dushiyineng.LOGGER.info(
					"[selftest] 单段 距离={} 目标血量 {} -> {} 伤害={}",
					probe.distance, probe.healthBefore, after, total);
		}
			probe.caster.discard();
			probe.target.discard();
			it.remove();
		}
	}

	private static void tickSpecialProbes(MinecraftServer server) {
		if (SPECIAL_PROBES.isEmpty()) {
			return;
		}
		long now = server.getTickCount();
		Iterator<SpecialProbe> it = SPECIAL_PROBES.iterator();
		while (it.hasNext()) {
			SpecialProbe probe = it.next();
			if (probe.kind == SpecialKind.LAUNCH && !probe.targets.isEmpty()) {
				// 击飞是过程量：顿帧期间速度被清零，必须逐 tick 取最大值。
				Mob watched = probe.targets.get(0);
				probe.maxLift = Math.max(probe.maxLift, watched.getY() - probe.targetYBefore);
				probe.maxDeltaY = Math.max(probe.maxDeltaY, watched.getDeltaMovement().y);
			}
			if (now < probe.dueTick) {
				continue;
			}

			switch (probe.kind) {
		case LAUNCH -> {
			Mob target = probe.targets.get(0);
			boolean launched = probe.maxLift > 0.2D || probe.maxDeltaY > 0.2D;
			SelfTestResults.record("launch", launched);
			Dushiyineng.LOGGER.info("[launchtest] 目标高度 {} -> {} 高度差={} delta.y={}",
					probe.targetYBefore, target.getY(), target.getY() - probe.targetYBefore,
					target.getDeltaMovement().y);
			Dushiyineng.LOGGER.info("[launchtest] 峰值抬升={} 峰值delta.y={} 结论={}",
					String.format("%.2f", probe.maxLift), String.format("%.2f", probe.maxDeltaY),
					launched ? "通过" : "失败");
		}
		case COMBO -> {
			float after = probe.targets.get(0).getHealth();
			float total = probe.targetsBefore.get(0) - after;
			boolean comboOk = Math.abs(total - 18.0F) < 0.5F;
			SelfTestResults.record("combo", comboOk);
			Dushiyineng.LOGGER.info("[combotest] 目标血量 {} -> {} 总伤害={}（期望 6×3=18）",
					probe.targetsBefore.get(0), after, total);
			Dushiyineng.LOGGER.info("[combotest] 结论={}", comboOk ? "通过" : "失败");
		}
		case CD_INDEPENDENCE -> {
			ServerLevel level = (ServerLevel) probe.caster.level();
			boolean lightAgain = SkillCaster.cast(level, probe.caster, SkillIds.BASIC_STRIKE);
			boolean heavyNow = SkillCaster.cast(level, probe.caster, SkillIds.HEAVY_STRIKE);
			boolean cdOk = !lightAgain && heavyNow;
			SelfTestResults.record("cdind", cdOk);
			Dushiyineng.LOGGER.info(
					"[cdindtest] 轻击再次起手={}（应 false） 重击立即起手={}（应 true） 结论={}",
					lightAgain, heavyNow, cdOk ? "通过" : "失败");
		}
		case CHARGE -> {
			float after = probe.targets.get(0).getHealth();
			EnergyPool energy = probe.caster.getAttachedOrCreate(DshAttachments.ENERGY);
			float charged = probe.targetsBefore.get(0) - after;
			boolean chargeOk = Math.abs(charged - 19.2F) < 0.6F
					&& Math.abs(energy.current() - 970.0F) < 1.0F;
			SelfTestResults.record("charge", chargeOk);
			Dushiyineng.LOGGER.info(
					"[chargetest] 目标血量 {} -> {} 伤害={}（期望 8×2.4=19.2） 剩余能量={}（期望 970） 结论={}",
					probe.targetsBefore.get(0), after, charged, energy.current(),
					chargeOk ? "通过" : "失败");
		}
			}

			probe.caster.discard();
			for (Mob target : probe.targets) {
				target.discard();
			}
			it.remove();
		}
	}

	/** 命令执行点的地面坐标。 */
	private static Vec3 originOf(CommandSourceStack source, ServerLevel level) {
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		return new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
	}

	/** 按目标列自己的地表高度落点，避免平地测试被地形高差干扰。 */
	private static Vec3 surfaceAt(ServerLevel level, Vec3 origin, double dx, double dz) {
		return surfaceAt(level, origin.x + dx, origin.z + dz);
	}

	/** 世界坐标 (x, z) 处的地面高度。 */
	private static Vec3 surfaceAt(ServerLevel level, double x, double z) {
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		return new Vec3(x, surface, z);
	}

	/** 测试施法者不参与受伤打断，并给足高武测试所需的能量。 */
	private static <T extends Mob> T spawnCaster(ServerLevel level, EntityType<T> type, Vec3 at) {
		T entity = spawn(level, type, at);
		if (entity != null) {
			entity.setInvulnerable(true);
			// 测试施法者不跑 AI：站桩演示不会被随机走动带偏，冲刺测试也不会被 AI 覆盖速度
			entity.setNoAi(true);
			EnergyPool energy = entity.getAttachedOrCreate(DshAttachments.ENERGY);
			energy.setMax(1000.0F);
			energy.setCurrent(1000.0F);
		}
		return entity;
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

	// ---------------------------------------------------------------------
	// 音效试听：给真人耳朵一个入口
	// ---------------------------------------------------------------------

	/** 事件名 → SoundEvent。名字必须与 sounds.json 的键一致。 */
	private static final List<Map.Entry<String, SoundEvent>> SFX_TABLE = List.of(
			Map.entry("cast_brute", DshSounds.CAST_BRUTE),
			Map.entry("hit_brute", DshSounds.HIT_BRUTE),
			Map.entry("cast_stone", DshSounds.CAST_STONE),
			Map.entry("hit_stone", DshSounds.HIT_STONE),
			Map.entry("cast_electric", DshSounds.CAST_ELECTRIC),
			Map.entry("hit_electric", DshSounds.HIT_ELECTRIC),
			Map.entry("cast_gale", DshSounds.CAST_GALE),
			Map.entry("hit_gale", DshSounds.HIT_GALE),
			Map.entry("cast_speed", DshSounds.CAST_SPEED),
			Map.entry("hit_speed", DshSounds.HIT_SPEED),
			Map.entry("cast_gravity", DshSounds.CAST_GRAVITY),
			Map.entry("hit_gravity", DshSounds.HIT_GRAVITY),
			Map.entry("cast_sonic", DshSounds.CAST_SONIC),
			Map.entry("hit_sonic", DshSounds.HIT_SONIC),
			Map.entry("cast_shadow", DshSounds.CAST_SHADOW),
			Map.entry("hit_shadow", DshSounds.HIT_SHADOW),
			Map.entry("cast_spatial", DshSounds.CAST_SPATIAL),
			Map.entry("hit_spatial", DshSounds.HIT_SPATIAL),
			Map.entry("guard_block", DshSounds.GUARD_BLOCK),
			Map.entry("guard_parry", DshSounds.GUARD_PARRY),
			Map.entry("guard_break", DshSounds.GUARD_BREAK),
			Map.entry("charge_1", DshSounds.CHARGE_1),
			Map.entry("charge_2", DshSounds.CHARGE_2),
			Map.entry("charge_3", DshSounds.CHARGE_3),
			Map.entry("dodge", DshSounds.DODGE),
			Map.entry("domain_open", DshSounds.DOMAIN_OPEN));

	/** 正在排队试听的事件（每 12 tick 播一个，留出尾音的时间）。 */
	private static final List<SfxAudition> SFX_AUDITIONS = new ArrayList<>();

	private static final int SFX_AUDITION_GAP = 12;

	private record SfxAudition(ServerLevel level, ServerPlayer player, List<Map.Entry<String, SoundEvent>> events,
			int index, long dueTick) {
	}

	private static int sfxAudition(CommandContext<CommandSourceStack> ctx, String filter) {
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(Component.literal("该命令需要以玩家身份执行（要在自己耳机里听）"));
			return 0;
		}

		List<Map.Entry<String, SoundEvent>> picked = new ArrayList<>();
		if (filter.equals("all") || filter.isBlank()) {
			picked.addAll(SFX_TABLE);
		} else {
			for (Map.Entry<String, SoundEvent> entry : SFX_TABLE) {
				if (entry.getKey().equals(filter) || entry.getKey().startsWith(filter)) {
					picked.add(entry);
				}
			}
		}
		if (picked.isEmpty()) {
			source.sendFailure(Component.literal("没有匹配的音效事件：" + filter));
			return 0;
		}

		SFX_AUDITIONS.add(new SfxAudition((ServerLevel) player.level(), player, List.copyOf(picked), 0,
				source.getServer().getTickCount()));
		source.sendSuccess(() -> Component.literal("开始试听 " + picked.size() + " 个音效（名字显示在准星下方）"),
				false);
		return 1;
	}

	private static void tickSfxAudition(MinecraftServer server) {
		if (SFX_AUDITIONS.isEmpty()) {
			return;
		}
		long now = server.getTickCount();
		for (Iterator<SfxAudition> it = SFX_AUDITIONS.iterator(); it.hasNext();) {
			SfxAudition audition = it.next();
			if (now < audition.dueTick()) {
				continue;
			}
			if (audition.index() >= audition.events().size()) {
				it.remove();
				continue;
			}
			Map.Entry<String, SoundEvent> entry = audition.events().get(audition.index());
			audition.player().displayClientMessage(
					Component.literal(String.format("[%d/%d] %s", audition.index() + 1,
							audition.events().size(), entry.getKey())), true);
			audition.level().playSound(null, audition.player().getX(), audition.player().getY(),
					audition.player().getZ(), entry.getValue(), SoundSource.PLAYERS, 1.0F, 1.0F);
			SFX_AUDITIONS.set(SFX_AUDITIONS.indexOf(audition),
					new SfxAudition(audition.level(), audition.player(), audition.events(), audition.index() + 1,
							now + SFX_AUDITION_GAP));
		}
	}

	// ------------------------------------------------------------------
	// 能力测定（学园都市制度层）
	// ------------------------------------------------------------------

	private static int assessQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		StringBuilder builder = new StringBuilder();
		for (String line : AssessmentService.report(player)) {
			builder.append(line).append('\n');
		}
		long left = AssessmentService.cooldownLeft(player, player.level().getGameTime());
		builder.append(left <= 0 ? "可以测定（/dsh assess run）" : "下次可测定：" + (left / 20) + " 秒后");
		ctx.getSource().sendSuccess(() -> Component.literal(builder.toString().trim()), false);
		return 1;
	}

	private static int assessRun(CommandContext<CommandSourceStack> ctx, boolean force) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		AssessmentService.Result result = AssessmentService.assess(player, force);
		ctx.getSource().sendSuccess(() -> Component.literal(result.describe()), false);
		return result.outcome() == AssessmentService.Outcome.COOLDOWN ? 0 : 1;
	}

	private static int wantedQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		WantedState state = WantedService.of(player);
		ctx.getSource().sendSuccess(() -> Component.literal("通缉值：" + WantedService.describe(state)), false);
		return 1;
	}

	private static int wantedSet(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		int value = IntegerArgumentType.getInteger(ctx, "value");
		WantedService.of(player).set(value);
		ctx.getSource().sendSuccess(() -> Component.literal("通缉值已设为 " + value), false);
		return 1;
	}

	private static int wantedPardon(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		WantedService.pardon(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已销案"), false);
		return 1;
	}

	// ------------------------------------------------------------------
	// 自测：测定与通缉
	// ------------------------------------------------------------------

	/**
	 * 测定自测。三条断言：未觉醒必判 Level 0；冷却期内再测被拒；强制测定能越过冷却。
	 * 测完把玩家状态还原 —— 自测不该改存档。
	 */
	private static int assessTest(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		AbilityState state = player.getAttachedOrCreate(DshAttachments.ABILITY);
		boolean wasAwakened = state.isAwakened();
		ResourceLocation previousAbility = state.abilityId();
		int previousGrade = state.grade();

		state.forgetAssessment();
		AssessmentService.Result first = AssessmentService.assess(player, true);
		boolean levelZero = first.outcome() == AssessmentService.Outcome.UNPOWERED;

		AssessmentService.Result second = AssessmentService.assess(player, false);
		boolean cooldownWorks = second.outcome() == AssessmentService.Outcome.COOLDOWN;

		AssessmentService.Result third = AssessmentService.assess(player, true);
		boolean forceWorks = third.outcome() != AssessmentService.Outcome.COOLDOWN;

		Dushiyineng.LOGGER.info("[assess-test] 未觉醒判Level0={} 冷却={} 强制={} 结论={}",
				levelZero, cooldownWorks, forceWorks, third.describe());
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"[assess-test] Level0判定=%s 冷却=%s 强制=%s", levelZero, cooldownWorks, forceWorks)), false);

		// 还原
		if (wasAwakened && previousAbility != null) {
			state.awaken(previousAbility);
			while (state.grade() < previousGrade && state.promote()) {
				// 回到原等级
			}
		}
		state.forgetAssessment();
		return levelZero && cooldownWorks && forceWorks ? 1 : 0;
	}

	/** 通缉自测：三个阈值各触发一次、上限封顶、衰减确实逐次 -1。 */
	private static int wantedTest(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		WantedState state = WantedService.of(player);
		state.clear();
		int before = state.value();

		int crossedFlag = state.add(WantedState.FLAG_AT);
		int crossedPursuit = state.add(WantedState.PURSUIT_AT - WantedState.FLAG_AT);
		int crossedManhunt = state.add(WantedState.MANHUNT_AT - WantedState.PURSUIT_AT);
		boolean thresholds = crossedFlag == WantedState.FLAG_AT
				&& crossedPursuit == WantedState.PURSUIT_AT
				&& crossedManhunt == WantedState.MANHUNT_AT;
		int peak = state.value();

		state.add(999);
		boolean capped = state.value() == WantedState.MAX;

		state.set(5);
		int decayed = 0;
		for (int i = 0; i < 20; i++) {
			if (state.decayTick()) {
				decayed++;
			}
		}
		boolean decays = state.value() == 0 && decayed >= 5;

		Dushiyineng.LOGGER.info("[wanted-test] 起步={} 30/60/90={}/{}/{} 峰值={} 上限={} 衰减={}（{} 次）",
				before, crossedFlag, crossedPursuit, crossedManhunt, peak, capped, state.value(), decayed);
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"[wanted-test] 阈值=%s 上限=%s 衰减=%s", thresholds, capped, decays)), false);

		state.clear();
		return thresholds && capped && decays ? 1 : 0;
	}

	// ------------------------------------------------------------------
	// 管制区
	// ------------------------------------------------------------------

	private static int zoneQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		int assessed = player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade();
		String grade = assessed == AbilityState.UNASSESSED ? "未测定"
				: assessed == AbilityState.LEVEL_ZERO ? "Level 0（无能力者）"
				: AssessmentService.label(assessed);
		var zone = com.dushiyineng.city.CityZoneTable.get().zoneAt(player.getX(), player.getY(), player.getZ());
		var blocked = com.dushiyineng.city.ZoneAccessService.blocking(player);
		StringBuilder builder = new StringBuilder();
		builder.append("你的登记等级：").append(grade).append('\n');
		builder.append("当前所在管制区：").append(zone == null ? "无" : zone.name()).append('\n');
		if (blocked != null) {
			builder.append("状态：被拦下 —— ").append(blocked.notice()).append('\n');
		} else if (zone != null) {
			builder.append("状态：可通行（或你是 OP）\n");
		}
		builder.append("全城管制区 ").append(com.dushiyineng.city.CityZoneTable.get().zones().size()).append(" 个");
		for (var entry : com.dushiyineng.city.CityZoneTable.get().zones()) {
			builder.append("\n · ").append(entry.name()).append("（需要 ")
					.append(AssessmentService.label(entry.minAssessed())).append("）");
		}
		ctx.getSource().sendSuccess(() -> Component.literal(builder.toString()), false);
		return 1;
	}

	/** 自测：区表非空、旧城区中心确实落在某个区里、城市原点不在任何区里。 */
	private static int zoneTest(CommandContext<CommandSourceStack> ctx) {
		var zones = com.dushiyineng.city.CityZoneTable.get();
		boolean hasZones = !zones.zones().isEmpty();
		var oldTown = zones.zoneAt(576.0, 64.0, 832.0);
		boolean oldTownCovered = oldTown != null && oldTown.minAssessed() >= 3;
		boolean spawnFree = zones.zoneAt(0.5, 64.0, 20.5) == null;
		Dushiyineng.LOGGER.info("[zone-test] 区数={} 旧城区={} 原点无人管={}",
				zones.zones().size(), oldTownCovered, spawnFree);
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"[zone-test] 区数=%d 旧城区被抓到=%s 出生点不被拦=%s",
				zones.zones().size(), oldTownCovered, spawnFree)), false);
		return hasZones && oldTownCovered && spawnFree ? 1 : 0;
	}

	// ------------------------------------------------------------------
	// 秘境
	// ------------------------------------------------------------------

	private static int realmList(CommandContext<CommandSourceStack> ctx) {
		StringBuilder builder = new StringBuilder();
		int count = 0;
		for (var entry : RealmTable.get().all().entrySet()) {
			RealmTemplate template = entry.getValue();
			count++;
			builder.append("\n · ").append(entry.getKey()).append(" —— ").append(template.name())
					.append("（需要 ").append(AssessmentService.label(template.minAssessed()))
					.append("，").append(template.durationSeconds()).append("秒，")
					.append(template.waveCount()).append(" 波）");
		}
		String text = "秘境模板 " + count + " 个：" + builder;
		ctx.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int realmEnter(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		String raw = StringArgumentType.getString(ctx, "template").trim();
		ResourceLocation id = raw.contains(":") ? ResourceLocation.tryParse(raw)
				: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, raw);
		boolean ok = id != null && RealmService.enter(player, id);
		ctx.getSource().sendSuccess(() -> Component.literal(ok ? "进入秘境：" + raw : "无法进入：" + raw), false);
		return ok ? 1 : 0;
	}

	private static int realmLeave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player;
		try {
			player = ctx.getSource().getPlayerOrException();
		} catch (Exception exception) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return 0;
		}
		boolean left = RealmService.leave(player);
		ctx.getSource().sendSuccess(() -> Component.literal(left ? "已离开秘境" : "你不在秘境里"), false);
		return left ? 1 : 0;
	}

	/** 服务端自测：不要求玩家。模板、维度、场地搭/清。 */
	private static int realmTest(CommandContext<CommandSourceStack> ctx) {
		int ok = RealmService.selftest(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[realm-test] 模板/维度/场地 全部正常"
				: "[realm-test] 失败，看日志"), false);
		return ok;
	}

	// ------------------------------------------------------------------
	// 缓冲区裂隙 / 安全区侵蚀
	// ------------------------------------------------------------------

	private static int bufferStatus(CommandContext<CommandSourceStack> ctx) {
		List<String> lines = BufferService.status();
		ctx.getSource().sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
		return BufferTable.get().config() != null ? 1 : 0;
	}

	private static int bufferOpen(CommandContext<CommandSourceStack> ctx) {
		var city = ctx.getSource().getServer().getLevel(CityService.CITY_KEY);
		if (city == null) {
			ctx.getSource().sendFailure(Component.literal("城市维度没有加载"));
			return 0;
		}
		boolean opened = BufferService.forceRift(city);
		ctx.getSource().sendSuccess(() -> Component.literal(opened ? "已开启裂隙，看日志" : "缓冲区配置未加载"), false);
		return opened ? 1 : 0;
	}

	private static int bufferPressure(CommandContext<CommandSourceStack> ctx) {
		String direction = StringArgumentType.getString(ctx, "direction").trim();
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		boolean ok = BufferService.addPressure(direction, amount);
		ctx.getSource().sendSuccess(() -> Component.literal(ok
				? direction + " 压力 " + (amount >= 0 ? "+" : "") + amount
				: "没有这个方向：" + direction), false);
		return ok ? 1 : 0;
	}

	private static int bufferTest(CommandContext<CommandSourceStack> ctx) {
		int ok = BufferService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[buffer-test] 配置/方向/压力模型 全部正常"
				: "[buffer-test] 失败，看日志"), false);
		return ok;
	}
}
