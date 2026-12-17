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
import com.dushiyineng.core.DevelopmentService;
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
import com.dushiyineng.npc.enemy.EnemyDefinition;
import com.dushiyineng.npc.enemy.ThreatLevel;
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
import net.minecraft.commands.arguments.EntityArgument;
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


	private DshCommands() {
	}


	/** 基础三招的专项验收：重击击飞、连击多段。 */


	/** 位移验收：过几 tick 量一下施法者实际挪了多远。 */
	/** 无伤验收：闪避类技能放完之后，旁边的靶子不该有受击状态。 */
	/** 时感验收：过 40 tick 比较域内/域外实体实际 tick 次数。 */
	/** 探针抄送到的全部事件，以及每一条发生时的世界 tick。两条平铺的表按下标对应。 */
	private static final List<Demo> DEMOS = new ArrayList<>();

	/** 时感探针。 */

	/** 无伤探针：记录靶子放完后还有没有受击闪烁。 */

	/** 位移验收探针。 */

	/** 表现事件验收：布置后等几个 tick，再把抄送到的事件数一遍。 */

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


	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
		SelfTestCommands.registerTicks();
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
				.then(Commands.literal("dev")
						.executes(DshCommands::devInfo)
						.then(Commands.literal("sync").executes(DshCommands::devSync))
						.then(Commands.literal("reset").executes(DshCommands::devReset))
						.then(Commands.literal("grant")
								.then(Commands.argument("points", IntegerArgumentType.integer(1, 100))
										.executes(DshCommands::devGrant)))
						.then(Commands.literal("learn")
								.then(Commands.argument("node", StringArgumentType.greedyString())
										.executes(DshCommands::devLearn))))
				.then(Commands.literal("power")
						.executes(DshCommands::powerInfo)
						.then(Commands.literal("open").executes(DshCommands::powerOpen))
						.then(Commands.literal("charge")
								.then(Commands.argument("amount", IntegerArgumentType.integer(1, 1_000_000))
										.executes(DshCommands::powerCharge))))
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
				.then(partyCommand())
				.then(trialCommand())
				.then(SelfTestCommands.subtree()));
	}

	/** 队伍命令树。面板按钮走同一套服务端接口。 */
	private static LiteralArgumentBuilder<CommandSourceStack> partyCommand() {
		var party = Commands.literal("party");
		party.then(Commands.literal("list").executes(DshCommands::partyList));
		party.then(Commands.literal("invite").executes(DshCommands::partyInviteNearest)
				.then(Commands.argument("player", EntityArgument.player())
						.executes(DshCommands::partyInvite)));
		party.then(Commands.literal("accept").executes(DshCommands::partyAccept));
		party.then(Commands.literal("decline").executes(DshCommands::partyDecline));
		party.then(Commands.literal("leave").executes(DshCommands::partyLeave));
		party.then(Commands.literal("kick")
				.then(Commands.argument("player", EntityArgument.player())
						.executes(DshCommands::partyKick)));
		party.then(Commands.literal("disband").executes(DshCommands::partyDisband));
		return party;
	}

	private static int partyList(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		var data = com.dushiyineng.party.PartyData.of(player.serverLevel());
		var party = data.ofPlayer(player.getUUID());
		if (party == null) {
			ctx.getSource().sendSuccess(() -> Component.literal("你还没有队伍"), false);
			return 1;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("队伍 " + party.size()
				+ "/" + com.dushiyineng.party.Party.MAX_MEMBERS
				+ (party.leader().equals(player.getUUID()) ? "（你是队长）" : "")), false);
		for (var member : party.members()) {
			var online = player.getServer() == null ? null
					: player.getServer().getPlayerList().getPlayer(member);
			String name = online != null ? online.getName().getString() : member.toString().substring(0, 6) + "…";
			ctx.getSource().sendSuccess(() -> Component.literal("· " + name
					+ (party.leader().equals(member) ? " · 队长" : "")
					+ (online == null ? " · 离线" : "")), false);
		}
		return 1;
	}

	private static int partyInvite(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ServerPlayer target;
		try {
			target = EntityArgument.getPlayer(ctx, "player");
		} catch (Exception error) {
			ctx.getSource().sendFailure(Component.literal("找不到该玩家"));
			return 0;
		}
		return com.dushiyineng.party.PartyService.invite(player, target) ? 1 : 0;
	}

	private static int partyInviteNearest(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		return player != null && com.dushiyineng.party.PartyService.inviteNearest(player) ? 1 : 0;
	}

	private static int partyAccept(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		return player != null && com.dushiyineng.party.PartyService.accept(player) ? 1 : 0;
	}

	private static int partyDecline(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		return player != null && com.dushiyineng.party.PartyService.decline(player) ? 1 : 0;
	}

	private static int partyLeave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		return player != null && com.dushiyineng.party.PartyService.leave(player) ? 1 : 0;
	}

	private static int partyKick(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ServerPlayer target;
		try {
			target = EntityArgument.getPlayer(ctx, "player");
		} catch (Exception error) {
			ctx.getSource().sendFailure(Component.literal("找不到该玩家"));
			return 0;
		}
		return com.dushiyineng.party.PartyService.kick(player, target.getUUID()) ? 1 : 0;
	}

	private static int partyDisband(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		return player != null && com.dushiyineng.party.PartyService.disband(player) ? 1 : 0;
	}
	/** 试炼命令树：列表、开始、停止。面板按钮走同一套服务端接口。 */
	private static LiteralArgumentBuilder<CommandSourceStack> trialCommand() {
		var trial = Commands.literal("trial");
		trial.then(Commands.literal("list").executes(DshCommands::trialList));
		trial.then(Commands.literal("start")
				.then(Commands.argument("id", StringArgumentType.string())
						.executes(DshCommands::trialStart)));
		trial.then(Commands.literal("stop").executes(DshCommands::trialStop));
		return trial;
	}

	private static int trialList(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		var records = com.dushiyineng.trial.TrialRecords.of(player.serverLevel());
		var run = com.dushiyineng.trial.TrialService.runOf(player.getUUID());
		for (var entry : com.dushiyineng.trial.TrialTable.get().snapshot().entrySet()) {
			var definition = entry.getValue();
			var record = records.entry(player.getUUID(), entry.getKey().toString());
			boolean active = run != null && run.id().equals(entry.getKey());
			ctx.getSource().sendSuccess(() -> Component.literal("· " + definition.name()
					+ "（" + entry.getKey().getPath() + "）最好 " + record.best()
					+ definition.unit() + " / 尝试 " + record.attempts() + " 次"
					+ (active ? " / 进行中" : "")), false);
		}
		return 1;
	}

	private static int trialStart(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ResourceLocation id = NpcService.resolve(StringArgumentType.getString(ctx, "id"));
		if (id == null) {
			ctx.getSource().sendFailure(Component.literal("试炼 id 非法"));
			return 0;
		}
		return com.dushiyineng.trial.TrialService.start(player, id) ? 1 : 0;
	}

	private static int trialStop(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int score = com.dushiyineng.trial.TrialService.stop(player);
		if (score < 0) {
			ctx.getSource().sendFailure(Component.literal("没有进行中的试炼"));
			return 0;
		}
		return 1;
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		AwakeningService.Result result = AwakeningService.awaken(player, null, true);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == AwakeningService.Result.OK ? 1 : 0;
	}

	private static int awakenChosen(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		AwakeningService.reset(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已重置觉醒，可重新选择或随机"), false);
		return 1;
	}

	private static int gradeQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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

	private static int devInfo(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		var state = DevelopmentService.ensureInitialized(player);
		var source = ctx.getSource();
		source.sendSuccess(() -> Component.literal(String.format(
				"开发：DP=%d 已用=%d 已点节点=%d 重置次数=%d",
				state.dp(), state.spent(), state.learned().size(), state.respecCount())), false);
		DevelopmentService.sync(player);
		return 1;
	}

	private static int devSync(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player != null) {
			DevelopmentService.sync(player);
		}
		return 1;
	}

	private static int devGrant(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int points = IntegerArgumentType.getInteger(ctx, "points");
		DevelopmentService.debugGrantDp(player, points);
		ctx.getSource().sendSuccess(() -> Component.literal("已发放开发点 " + points), false);
		return 1;
	}

	private static int devLearn(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		String node = StringArgumentType.getString(ctx, "node");
		DevelopmentService.Result result = DevelopmentService.learn(player, node);
		if (result == DevelopmentService.Result.OK) {
			ctx.getSource().sendSuccess(() -> Component.literal("已学习节点 " + node), false);
			LoadoutService.sync(player);
			return 1;
		}
		ctx.getSource().sendFailure(Component.literal("学习失败：" + result));
		return 0;
	}

	private static int devReset(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		DevelopmentService.Result result = DevelopmentService.respec(player);
		if (result == DevelopmentService.Result.OK) {
			ctx.getSource().sendSuccess(() -> Component.literal("开发已重置，开发点已返还"), false);
			LoadoutService.sync(player);
			return 1;
		}
		ctx.getSource().sendFailure(Component.literal("重置失败：" + result));
		return 0;
	}

	private static int powerInfo(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal(
				"城市电网：右键任意电力设施打开终端；/dsh power open 最近设施；/dsh power charge <IF> 充能"), false);
		return 1;
	}

	private static int powerOpen(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		if (!com.dushiyineng.power.PowerGridService.openNearest(player)) {
			ctx.getSource().sendFailure(Component.literal("16 格内没有电力设施"));
			return 0;
		}
		return 1;
	}

	private static int powerCharge(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		long added = com.dushiyineng.power.PowerGridService.debugCharge(player, amount);
		if (added <= 0L) {
			ctx.getSource().sendFailure(Component.literal("附近没有可充电的电力设施"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("已注入 " + added + " IF"), false);
		return 1;
	}

	private static int statsQuery(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		// 战力 PR 影子模式：只显示，不参与任何结算。
		ctx.getSource().sendSuccess(() -> Component.literal(
				"战力 " + com.dushiyineng.core.PowerRating.describeOf(player)
						+ "（白板=1.00，当前仅展示）"), false);
		return profile.freePoints();
	}

	private static int allocateStat(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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



	/** 入伤钩子时序自测：被无敌帧忽略的伤害不扣格挡能量、不改血量。 */

	/** 装填与切槽的三条校验规则：未拥有不能装、越界槽不能装、空槽不能选中。 */

	/**
	 * 第一批实装内容的服务端验收：12 个技能逐个起手，确认数据、能量、动作引用和硬化效果都通。
	 * 用生物当施法者：没有装载状态的实体不受"必须已拥有"限制，适合纯服务端自测。
	 */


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


	/** 摆一对施法者/靶子并起手。靶子在施法者正南 2 格，施法者的默认朝向也是正南。 */





	/**
	 * 特效预览。在执行者的视野里横着摆一个施法者和一个靶子，让施法者真放一次技能 ——
	 * 走的是和正常施法完全相同的服务端路径，所以看到的就是实战里的样子。
	 * {@code all} 把整套技能每隔两秒依次放一遍。
	 */
	private static int fxDemo(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		Vec3 casterAt = CommandSupport.surfaceAt(level, center.x - right.x * 1.2, center.z - right.z * 1.2);
		Vec3 targetAt = CommandSupport.surfaceAt(level, center.x + right.x * 1.2, center.z + right.z * 1.2);
		// 用尸壳而不是僵尸：僵尸在太阳底下会着火，一团火苗会把特效盖住
		Mob caster = CommandSupport.spawnCaster(level, EntityType.HUSK, casterAt);
		Mob target = CommandSupport.spawn(level, EntityType.IRON_GOLEM, targetAt);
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


	/** 高武阶段与四维公式的无客户端验收。 */

	/** 数值平衡自测：打印 TTK/能量/技能/敌人报表；结构性检查，不改变任何手感。 */

	/** AI 自测：射程过滤、施法态、目标规则；不需要玩家。 */

	/** 全量回归：同步项当场跑完，异步项排队等结果，最后打一张 PASS/FAIL 表。 */

	/** 只跑同步项的快速回归，提交前用。 */


	/**
	 * 异能表/随机/成长的无客户端验收。
	 * 随机抽 6000 次看稀有度分布，再对新状态跑一遍 0→1→满 的成长路径。
	 */

	/** 动作变体：轻击/重击按武器类各抽 300 次，确认每个候选都能被随机抽到、每一类都有动作。 */

	/** 对某一武器类采样；返回"{完整/缺动作} 候选=… 命中=… 分布"。 */

	/** CD：三招各起一次手，读 CombatState 的冷却截止，验证轻 < 重 < 连。 */


	/** 独立冷却：轻击进 CD 时，重击应该还能起手；轻击自己应该被拦住。 */

	/** 蓄力：用满档轻击验证伤害与消耗倍率（8×2.4 / 20×1.5）。 */

	/** 重击击飞：4 格外放一个目标，命中后记录它的高度差，证明竖直上挑真的生效。 */

	/** 连击：单发命中窗口内按 [0,4,8] 打三下，铁傀儡应正好掉 18 点血（6×3）。 */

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
		city.then(Commands.literal("terminal").executes(DshCommands::cityTerminal));
		city.then(Commands.literal("info").executes(DshCommands::cityInfo));
		city.then(Commands.literal("build").executes(DshCommands::cityBuild));
		city.then(Commands.literal("transit").executes(DshCommands::cityTransit));
		city.then(Commands.literal("oldtown").executes(DshCommands::cityOldTown));
		city.then(Commands.literal("gate").executes(DshCommands::cityGate));
		return city;
	}

	private static int cityEnter(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		boolean ok = com.dushiyineng.city.CityTravelService.enter(player);
		ctx.getSource().sendSuccess(() -> Component.literal(ok ? "已进入城市维度" : "城市维度不可用或通勤冷却中"), false);
		return ok ? 1 : 0;
	}

	private static int cityLeave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		boolean ok = com.dushiyineng.city.CityTravelService.leave(player, false);
		ctx.getSource().sendSuccess(() -> Component.literal(ok ? "已返回主世界" : "当前不在城市或通勤冷却中"), false);
		return ok ? 1 : 0;
	}

	private static int cityTerminal(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		com.dushiyineng.city.CityTravelService.ensureTerminal(player);
		ctx.getSource().sendSuccess(() -> Component.literal("已补发城市通勤终端"), false);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		enemy.then(Commands.literal("info")
				.then(Commands.argument("definition", StringArgumentType.string())
						.executes(DshCommands::enemyInfo)));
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

	/** 怪人 / 怪物图鉴：等阶、灾害等级、面板与一句设定。 */
	private static int enemyInfo(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ResourceLocation id = NpcService.resolve(StringArgumentType.getString(ctx, "definition"));
		EnemyDefinition definition = id == null ? null : EnemyTable.get().get(id);
		if (definition == null) {
			source.sendFailure(Component.literal("敌人定义不存在："
					+ StringArgumentType.getString(ctx, "definition")));
			return 0;
		}
		String kind = switch (definition.factions().primary()) {
			case "kaijin" -> "怪人";
			case "mutant" -> "怪物";
			default -> "失控觉醒者";
		};
		String threat = definition.threat() == ThreatLevel.NONE
				? "灾害等级未登记" : "灾害等级 " + definition.threat().display() + "级";
		source.sendSuccess(() -> Component.literal("【" + definition.name() + "】 "
				+ definition.rank().getSerializedName() + " 级 · " + kind + " · " + threat), false);
		source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
				"生命 %.0f · 护甲 %.1f · 伤害 %.1f · 能量 %.0f · 经验 %d · 管理局赏金 %d",
				definition.scaledHealth(), definition.scaledArmor(), definition.scaledDamage(),
				definition.scaledEnergy(), definition.xp(), definition.bountyRep())), false);
		if (!definition.lore().isBlank()) {
			source.sendSuccess(() -> Component.literal(definition.lore()), false);
		}
		return 1;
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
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
		ServerPlayer player = CommandSupport.playerOrFail(ctx);
		if (player == null) {
			return 0;
		}
		int slot = IntegerArgumentType.getInteger(ctx, "slot");
		LoadoutService.Result result = LoadoutService.select(player, slot);
		LoadoutService.sync(player);
		ctx.getSource().sendSuccess(() -> Component.literal(result.name()), false);
		return result == LoadoutService.Result.OK ? 1 : 0;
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



	/** 命令执行点的地面坐标。 */

	/** 按目标列自己的地表高度落点，避免平地测试被地形高差干扰。 */

	/** 世界坐标 (x, z) 处的地面高度。 */

	/** 测试施法者不参与受伤打断，并给足高武测试所需的能量。 */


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

	/** 通缉自测：三个阈值各触发一次、上限封顶、衰减确实逐次 -1。 */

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

}
