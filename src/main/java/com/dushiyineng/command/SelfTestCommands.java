package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.city.CityService;
import com.dushiyineng.city.CityGridFeature;
import com.dushiyineng.city.BayfrontPlan;
import com.dushiyineng.city.CityPedestrianManager;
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
import com.dushiyineng.combat.SkillAnimationCatalog;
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
import com.dushiyineng.core.DevelopmentTree;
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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import net.minecraft.core.registries.BuiltInRegistries;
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
 * `/dsh selftest` 的全部命令与探针。
 *
 * <p>从 DshCommands 抽出来：那边管游戏内命令，这边只管验收。
 * 异步项要等 tick，探针状态与 tick 入口都留在本类。
 */
public final class SelfTestCommands {

	private SelfTestCommands() {
	}

	private static final int SELFTEST_CHECK_DELAY = 30;

	private static final int CHAIN_CHECK_DELAY = 60;

	private static final int CHAIN_PRESS_INTERVAL = 3;

	/** 基础招式已收回到近战距离（轻击 3.0 + 命中盒 1.0），自检靶位随之取 3 格。 */
	private static final double SELFTEST_DISTANCE = 3.0;

	private static final List<Probe> PROBES = new ArrayList<>();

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

	private enum SpecialKind {
		LAUNCH,
		COMBO,
		CD_INDEPENDENCE,
		CHARGE
	}

	private static final List<SpecialProbe> SPECIAL_PROBES = new ArrayList<>();

	private static final List<FxProbe> FX_PROBES = new ArrayList<>();

	private static final List<MotionProbe> MOTION_PROBES = new ArrayList<>();

	private static final List<HurtProbe> HURT_PROBES = new ArrayList<>();

	private static final List<TimeProbe> TIME_PROBES = new ArrayList<>();

	private static final List<SkillFxPayload> FX_EVENTS = new ArrayList<>();

	private static final List<Long> FX_TICKS = new ArrayList<>();

	private record TimeProbe(long dueTick, Mob inside, Mob outside, int inTicks, int outTicks,
			double flow, double radius, long dayTime, float energy) {
	}

	private record HurtProbe(long dueTick, LivingEntity victim, LivingEntity caster) {
	}

	private record MotionProbe(long dueTick, Mob mob, Vec3 start) {
	}

	private record FxProbe(long dueTick, Mob caster, Mob target, Vec3 targetAt, String skill, long startTick) {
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

	private static int selftest(CommandContext<CommandSourceStack> ctx, double distance, boolean chain) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		MinecraftServer server = source.getServer();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
		// 连段测试用铁傀儡：100 点血，三段全中不会一击致死。
		Mob target = chain
				? CommandSupport.spawn(level, EntityType.IRON_GOLEM, origin.add(0.0, 0.0, distance))
				: CommandSupport.spawn(level, EntityType.CREEPER, origin.add(0.0, 0.0, distance));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		// 靶子不跑 AI：技能命中判定用 3 格站位，铁傀儡/苦力怕的随机闲逛会把距离带歪。
		target.setNoAi(true);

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

	private static int damageTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
		return DamagePipelineTest.start(level, origin);
	}

	private static int loadoutTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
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

	private static int contentTest(CommandContext<CommandSourceStack> ctx) {
		ServerLevel level = ctx.getSource().getLevel();
		BlockPos base = BlockPos.containing(ctx.getSource().getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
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
		boolean castOk = bruteOk == 6 && hardenOk == 6 && resistance && absorption;

		// 内容结构验收：这些是把"远程不足"从设计稿变成可判定事实的部分。
		int structureErrors = 0;
		int rangedAbilities = 0;
		int midAbilities = 0;
		int damagingSkills = 0;
		java.util.Map<com.dushiyineng.combat.SkillShape, Integer> shapes = new java.util.EnumMap<>(
				com.dushiyineng.combat.SkillShape.class);
		for (Map.Entry<ResourceLocation, com.dushiyineng.combat.SkillType> entry
				: SkillTable.get().all().entrySet()) {
			var type = entry.getValue();
			shapes.merge(type.shape(), 1, Integer::sum);
			if (type.damage() <= 0.0D) {
				continue;
			}
			damagingSkills++;
		}
		for (Map.Entry<ResourceLocation, com.dushiyineng.core.AbilityType> entry
				: com.dushiyineng.core.AbilityTable.get().snapshot().entrySet()) {
			var ability = entry.getValue();
			if (!ability.selectable()) {
				continue;
			}
			var ids = ability.allSkillsThrough(com.dushiyineng.core.AbilityState.MAX_GRADE);
			if (ids.size() < 6) {
				Dushiyineng.LOGGER.error("[contenttest] {} 只有 {} 个技能（装填槽 6 格填不满）",
						entry.getKey(), ids.size());
				structureErrors++;
			}
			int damaging = 0;
			int far = 0;
			int mid = 0;
			for (ResourceLocation id : ids) {
				var type = SkillTable.get().get(id);
				if (type == null || type.damage() <= 0.0D) {
					continue;
				}
				damaging++;
				if (type.range() >= 8.0D) {
					far++;
				}
				if (type.range() >= 6.0D) {
					mid++;
				}
			}
			// 纯机动型本源（极速者）以贴身为主是设计选择，所以只统计、不逐本源强求远程。
			if (mid >= 1) {
				midAbilities++;
			}
			if (far >= 2) {
				rangedAbilities++;
			}
		}
		int rangedDamaging = 0;
		for (var type : SkillTable.get().all().values()) {
			if (type.damage() > 0.0D && type.range() > 9.0D) {
				rangedDamaging++;
			}
		}
		boolean shapesCovered = shapes.size() >= 4;
		boolean rangedEnough = rangedDamaging >= 8;
		boolean abilitiesEnough = rangedAbilities >= 5 && midAbilities >= 8;
		boolean skillCountOk = damagingSkills >= 40;
		int structure = structureErrors + (shapesCovered ? 0 : 1) + (rangedEnough ? 0 : 1)
				+ (abilitiesEnough ? 0 : 1) + (skillCountOk ? 0 : 1);
		boolean pass = castOk && structure == 0;

		Dushiyineng.LOGGER.info(
				"[contenttest] 蛮力={}/6 硬化={}/6 硬化抗性={} 伤害吸收={} | 结构 技能={} 有伤={} "
						+ "射程>9={} 覆盖形状={} 两招远程的本源={} 有中距的本源={} 结构错误={} 结论={}",
				bruteOk, hardenOk, resistance, absorption, SkillTable.get().all().size(),
				damagingSkills, rangedDamaging, shapes, rangedAbilities, midAbilities, structure,
				pass ? "通过" : "失败");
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

		Vec3 origin = CommandSupport.originOf(source, level);
		FX_EVENTS.clear();
		FX_TICKS.clear();
		long startTick = level.getGameTime();
		SkillFxBroadcast.probe(event -> {
			FX_EVENTS.add(event);
			FX_TICKS.add(level.getGameTime());
		});
		// 一组周身（震地，起手后第 5 tick 出手）、一组定向（冲拳，第 2 tick）
		boolean quake = fxProbe(level, origin, "brute_quake", startTick);
		boolean jab = fxProbe(level, CommandSupport.surfaceAt(level, origin, 6.0, 0.0), "brute_jab", startTick);
		Dushiyineng.LOGGER.info("[fxtest] 编解码往返={} 震地起手={} 冲拳起手={}", roundTrip, quake, jab);
		source.sendSuccess(() -> Component.literal("fxtest 已布置，结果见日志"), false);
		return roundTrip && quake && jab ? 1 : 0;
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
		Vec3 insideAt = CommandSupport.surfaceAt(level, base.x + Math.min(2.0D, radius - 0.5D), base.z);
		Vec3 outsideAt = CommandSupport.surfaceAt(level, base.x + radius + 4.0D, base.z);
		Mob inside = CommandSupport.spawn(level, EntityType.HUSK, insideAt);
		Mob outside = CommandSupport.spawn(level, EntityType.HUSK, outsideAt);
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
		Vec3 origin = CommandSupport.originOf(source, level);
		boolean griefing = level.getGameRules().getBoolean(Craters.SKILL_GRIEFING);
		SkillDestruction spec = new SkillDestruction(2.0D, SkillDestruction.Shape.SPHERE, 2.5D, false, 0.6D);
		// 每次换个空地挖：老在同一处测，第二次就已经是坑了，方块数会变成 0
		Vec3 hole = CommandSupport.surfaceAt(level, origin, 10.0 + level.getRandom().nextInt(14), 10.0 + level.getRandom().nextInt(14));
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

		Vec3 start = CommandSupport.surfaceAt(level, origin, 8.0, 8.0);
		Mob runner = CommandSupport.spawnCaster(level, EntityType.HUSK, start);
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
		Mob dummy = CommandSupport.spawnCaster(level, EntityType.HUSK, CommandSupport.surfaceAt(level, origin, -3.0, 3.0));
		boolean iframeWorks = false;
		if (dummy != null) {
			DodgeState.grant(dummy, 6);
			float before = dummy.getHealth();
			dummy.hurt(level.damageSources().generic(), 20.0F);
			iframeWorks = dummy.getHealth() >= before;
			dummy.discard();
		}

		// 闪避不该带伤害：靶子站在施法者正前方一步，放完后不该有受击闪烁
		Mob flipCaster = CommandSupport.spawnCaster(level, EntityType.HUSK, CommandSupport.surfaceAt(level, origin, 4.0, 3.2));
		Mob flipVictim = CommandSupport.spawnCaster(level, EntityType.HUSK, CommandSupport.surfaceAt(level, origin, 4.0, 2.0));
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

	private static int balanceTest(CommandContext<CommandSourceStack> ctx) {
		int ok = BalanceAudit.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[balance-test] 结构性检查通过，明细见日志"
				: "[balance-test] 失败，看日志"), false);
		return ok;
	}

	/**
	 * 城市不变量（v3 湾岸都心 / P4）：蓝图数据、蓝绿比例、绿环步道、关键点位、建筑数量、
	 * 天际线与新模板、行人上限、亮窗、环境音与 4 条轨道线路。
	 * 这些是城市现代化的"地基数据"，改蓝图生成参数时最容易被悄悄改坏。
	 */
	private static int cityTest(CommandContext<CommandSourceStack> ctx) {
		int errors = 0;
		ServerLevel overworld = ctx.getSource().getServer().overworld();
		BayfrontPlan plan = BayfrontPlan.get();
		// 1) 蓝图基本盘：一湾一河 + 中央公园 + 密集路网 + 人行道
		int water = plan.count(BayfrontPlan.S_WATER) + plan.count(BayfrontPlan.S_BRIDGE)
				+ plan.count(BayfrontPlan.S_BRIDGE_RAIL);
		if (water < 450_000) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 水域过小：{} 格（澄湾 + 澄川应 >= 450000）", water);
		}
		int park = plan.count(BayfrontPlan.S_PARK);
		if (park < 600_000) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 公园绿地过小：{} 格（v3 应 >= 600000）", park);
		}
		int blueGreen = water + park;
		long cityArea = (long) BayfrontPlan.SIZE * BayfrontPlan.SIZE;
		if (blueGreen * 10L < cityArea * 3L) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 蓝绿比例不足：{} / {} = {}%（目标 >= 30%）",
					blueGreen, cityArea, String.format(java.util.Locale.ROOT, "%.2f",
							blueGreen * 100.0 / cityArea));
		}
		int greenPath = plan.count(BayfrontPlan.S_PARK_PATH);
		if (greenPath < 20_000) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 绿环/公园步道过少：{} 格（应 >= 20000）", greenPath);
		}
		// 翡翠绿环的骨干节点必须落在可步行面（公园步道 / 人行道 / 桥面 / 路面）。
		int[][] ringWaypoints = {
				{-560, -640}, {-745, -550}, {-680, -270}, {-550, -225}, {-640, 100},
				{-612, 540}, {-640, 895}, {-300, 915}, {150, 860}, {520, 652},
				{640, 640}, {480, 118}, {280, 80}
		};
		int ringHits = 0;
		for (int[] point : ringWaypoints) {
			if (plan.walkable(point[0], point[1])) {
				ringHits++;
			} else {
				Dushiyineng.LOGGER.error("[city-test] 翡翠绿环节点 ({},{}) 不可步行，码={}",
						point[0], point[1], plan.surface(point[0], point[1]));
			}
		}
		if (ringHits != ringWaypoints.length) {
			errors++;
		}
		int sidewalk = plan.count(BayfrontPlan.S_SIDEWALK);
		if (sidewalk < 400_000) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 人行道过少：{} 格（应 >= 400000）", sidewalk);
		}
		int roadCells = 0;
		for (int code = BayfrontPlan.S_ROAD_LOCAL; code <= BayfrontPlan.S_BRIDGE_RAIL; code++) {
			roadCells += plan.count(code);
		}
		if (roadCells < 800_000) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 道路面积过小：{} 格（应 >= 800000）", roadCells);
		}
		// 2) 关键点位：澄湾、学园大道、环海高速、河埠老城
		if (plan.surface(900, -500) != BayfrontPlan.S_WATER) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] (900,-500) 应在澄湾水面上，实际码 {}",
					plan.surface(900, -500));
		}
		if (!plan.isRoad(500, -300) || !plan.isRoad(0, 930)) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 学园大道 (500,-300) 或环海高速 (0,930) 不在路面");
		}
		if (plan.surface(100, 300) != BayfrontPlan.S_OLD_STONE) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 河埠老城 (100,300) 铺地应为石砖，实际码 {}",
					plan.surface(100, 300));
		}
		// 3) 建筑 & 地标：515 栋、12 景里 11 座是建筑 + 中央公园（地形）
		int buildings = plan.buildings().size();
		if (buildings < 520) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 蓝图建筑只有 {} 栋，v3 预期 >= 520", buildings);
		}
		int landmarks = plan.landmarkBuildings();
		if (landmarks < 14) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 建筑型地标只有 {} 座，预期 >= 14（12 景中 11 座 + 3 副塔）",
					landmarks);
		}
		// P4 新模板：3 座副塔 + 客运码头/岸桥 + 小尺度补密必须真的被用上。
		java.util.Set<String> requiredTemplates = java.util.Set.of(
				"aurora_tower", "helios_tower", "terra_tower", "harbor_terminal", "gantry_crane",
				"garden_court", "studio_walkup", "townhouse_c", "small_workshop", "pocket_cafe",
				"brick_walkup", "alley_house", "corner_office", "bookstore", "flower_kiosk",
				"corner_bakery");
		for (String template : requiredTemplates) {
			if (!plan.templates().contains(template)) {
				errors++;
				Dushiyineng.LOGGER.error("[city-test] 缺 P4 模板 {}", template);
			}
		}
		long tallBuildings = plan.buildings().stream().filter(b -> b.h() >= 116).count();
		if (tallBuildings < 5) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 116 格以上高塔只有 {} 座，天际线层级不足", tallBuildings);
		}
		long footprints = plan.buildings().stream().map(b -> b.w() + "x" + b.d()).distinct().count();
		if (footprints < 9) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 建筑占地尺寸只有 {} 种，v3 应 >= 9（32/24/16/48/64…）",
					footprints);
		}
		// 4) 行人、亮窗、环境音
		int pedestrianCap = CityPedestrianManager.pedestrianCap();
		if (pedestrianCap < 40) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 行人上限只有 {}，现代街面至少要 40", pedestrianCap);
		}
		boolean legacyLitWindow = BuiltInRegistries.BLOCK.containsKey(
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_lit_window"));
		boolean ambience = BuiltInRegistries.SOUND_EVENT.containsKey(
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_ambience"));
		if (legacyLitWindow) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 旧 city_lit_window 仍在注册表，建筑装饰方块应已删除");
		}
		if (!ambience) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 城市环境音未注册");
		}
		int exposedWindows = CityGridFeature.exposedWindowCount(overworld,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city/tower_a"));
		if (exposedWindows <= 0) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] tower_a 的朝外玻璃数为 {}，亮窗替换会失效", exposedWindows);
		}
		int templateErrors = CityGridFeature.validateAllTemplates(overworld);
		errors += templateErrors;
		// 5) 交通：4 条线（M1/M2/M3/T1）≥ 30 个站点
		var lines = CityTransitService.lines();
		long distinctLines = lines.stream().map(s -> s.substring(0, s.indexOf(" · "))).distinct().count();
		if (distinctLines < 4 || lines.size() < 30) {
			errors++;
			Dushiyineng.LOGGER.error("[city-test] 交通线路异常：{} 条线 / {} 站（应 >= 4 线 / 30 站）",
					distinctLines, lines.size());
		}
		Dushiyineng.LOGGER.info(
				"[city-test] 水={} 绿地={} 蓝绿={}% 步道={} 绿环节点={}/{} 人行道={} 道路={} 建筑={} 高塔(>=116)={} 占地种类={} 地标={} 线路={}条/{}站 行人上限={} 亮窗={} 环境音={} tower_a 外窗={} 模板错误={} 错误={}",
				water, park, String.format(java.util.Locale.ROOT, "%.2f", blueGreen * 100.0 / cityArea),
				greenPath, ringHits, ringWaypoints.length, sidewalk, roadCells, buildings, tallBuildings,
				footprints, landmarks, distinctLines, lines.size(), pedestrianCap, legacyLitWindow,
				ambience, exposedWindows, templateErrors, errors);
		final int errorCount = errors;
		ctx.getSource().sendSuccess(() -> Component.literal(errorCount == 0
				? "[city-test] 湾岸都心不变量通过" : "[city-test] 失败，看日志"), false);
		return errors == 0 ? 1 : 0;
	}

	/**
	 * 技能动作 / 技能补全不变量：
	 * ① 每个可选本源的树覆盖 allSkillsThrough(S) 且所有主动节点可学；
	 * ② 每个技能有 release 动作且文件存在，92 个技能动作彼此唯一；
	 * ③ 蓄力姿态按本源区分——非体术技能绝不能回退到 charge_stance（蓄拳）；
	 * ④ 每个技能都有 zh_cn / en_us 名称与图标（W3.1 的 12 个技能曾经缺）。
	 */
	private static int skillTest(CommandContext<CommandSourceStack> ctx) {
		int errors = 0;
		int abilities = 0;
		int activeNodes = 0;
		Set<ResourceLocation> ownerSeen = new java.util.HashSet<>();
		for (ResourceLocation aid : AbilityTable.get().ids()) {
			AbilityType type = AbilityTable.get().get(aid);
			if (type == null || !type.selectable()) {
				continue;
			}
			abilities++;
			DevelopmentTree.Tree tree = DevelopmentTree.forAbility(aid);
			if (tree == null) {
				errors++;
				Dushiyineng.LOGGER.error("[skilltest] 本源 {} 没有技能树", aid);
				continue;
			}
			java.util.Set<String> ids = new java.util.HashSet<>();
			java.util.Set<ResourceLocation> nodeSkills = new java.util.HashSet<>();
			for (DevelopmentTree.Node node : tree.nodes()) {
				if (ids.add(node.id()) == false) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] {} 节点 id 重复：{}", aid, node.id());
				}
				if (!node.isActive()) {
					continue;
				}
				activeNodes++;
				ResourceLocation skill = ResourceLocation.tryParse(node.skill());
				if (skill == null || SkillTable.get().get(skill) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] {} 主动节点 {} 引用了不存在的技能 {}", aid,
							node.id(), node.skill());
					continue;
				}
				nodeSkills.add(skill);
				for (String require : node.requires()) {
					if (!ids.contains(require)) {
						errors++;
						Dushiyineng.LOGGER.error("[skilltest] {} 节点 {} 的前置 {} 不存在", aid,
								node.id(), require);
					}
				}
			}
			java.util.Set<ResourceLocation> expected = new java.util.LinkedHashSet<>(
					type.allSkillsThrough(AbilityState.MAX_GRADE));
			if (!nodeSkills.equals(expected)) {
				errors++;
				java.util.Set<ResourceLocation> missing = new java.util.LinkedHashSet<>(expected);
				missing.removeAll(nodeSkills);
				Dushiyineng.LOGGER.error("[skilltest] {} 树里缺技能 {}（期望 {}，实际 {}）", aid,
						missing, expected.size(), nodeSkills.size());
			}
			// 可达性：tier<=S 且所有前置已学 → 每个主动节点都应能一路学到
			java.util.Set<String> learned = new java.util.HashSet<>();
			for (DevelopmentTree.Node node : tree.nodes()) {
				if (node.isActive() && node.free()) {
					learned.add(node.id());
				}
			}
			boolean changed = true;
			while (changed) {
				changed = false;
				for (DevelopmentTree.Node node : tree.nodes()) {
					if (!node.isActive() || learned.contains(node.id())) {
						continue;
					}
					if (learned.containsAll(node.requires())) {
						learned.add(node.id());
						changed = true;
					}
				}
			}
			for (DevelopmentTree.Node node : tree.nodes()) {
				if (node.isActive() && !learned.contains(node.id())) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] {} 主动节点 {} 不可达（前置 {}）", aid,
							node.id(), node.requires());
				}
			}
		}
		// ②③④：全部技能的资源 & 动作唯一性
		int skills = 0;
		int chargeStances = 0;
		java.util.Set<ResourceLocation> distinctChargeStances = new java.util.HashSet<>();
		for (ResourceLocation id : SkillTable.get().ids()) {
			SkillType type = SkillTable.get().get(id);
			if (type == null) {
				continue;
			}
			skills++;
			if (type.animations().isEmpty()) {
				errors++;
				Dushiyineng.LOGGER.error("[skilltest] {} 没有释放动作", id);
			}
			for (ResourceLocation anim : type.animations()) {
				String animText = assetText("/assets/dushiyineng/player_animations/" + anim.getPath() + ".json");
				if (animText == null) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] {} 的动作文件缺失：{}", id, anim);
				} else {
					// 释放动作必须完整覆盖 total（windup + impact + recovery），别在收招前就播完定格。
					try {
						JsonObject animObject = JsonParser.parseString(animText).getAsJsonObject()
								.getAsJsonObject("animations").getAsJsonObject(anim.getPath());
						float length = animObject.get("animation_length").getAsFloat();
						float expected = type.total() / 20.0F;
						if (Math.abs(length - expected) > 0.011F) {
							errors++;
							Dushiyineng.LOGGER.error("[skilltest] {} 的动作 {} 时长 {}s ≠ 技能总时长 {}s",
									id, anim, length, expected);
						}
					} catch (Exception ex) {
						errors++;
						Dushiyineng.LOGGER.error("[skilltest] {} 的动作 {} JSON 无法解析：{}", id, anim,
								ex.toString());
					}
				}
				if (ownerSeen.add(anim) == false) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] 动作 {} 被多个技能共用（应各自专属）", anim);
				}
			}
			String path = id.getPath();
			if (!assetExists("/assets/dushiyineng/textures/gui/skill/" + path + ".png")) {
				errors++;
				Dushiyineng.LOGGER.error("[skilltest] {} 缺少技能图标", id);
			}
			if (!assetContains("/assets/dushiyineng/lang/zh_cn.json", "\"skill.dushiyineng." + path + "\"")
					|| !assetContains("/assets/dushiyineng/lang/en_us.json",
							"\"skill.dushiyineng." + path + "\"")) {
				errors++;
				Dushiyineng.LOGGER.error("[skilltest] {} 缺少中/英技能名", id);
			}
			if (type.damage() > 0.0) {
				ResourceLocation stance = SkillAnimationCatalog.chargeStance(id);
				String stanceText = stance == null ? null
						: assetText("/assets/dushiyineng/player_animations/" + stance.getPath() + ".json");
				if (stance == null || stanceText == null) {
					errors++;
					Dushiyineng.LOGGER.error("[skilltest] {} 的蓄力姿态缺失/资源不存在", id);
				} else {
					chargeStances++;
					distinctChargeStances.add(stance);
					try {
						JsonObject stanceObject = JsonParser.parseString(stanceText).getAsJsonObject()
								.getAsJsonObject("animations").getAsJsonObject(stance.getPath());
						if (!stanceObject.get("loop").getAsBoolean()) {
							errors++;
							Dushiyineng.LOGGER.error("[skilltest] 蓄力姿态 {} 不是循环动作", stance);
						}
					} catch (Exception ex) {
						errors++;
						Dushiyineng.LOGGER.error("[skilltest] 蓄力姿态 {} JSON 无法解析：{}", stance,
								ex.toString());
					}
					boolean taijutsu = path.startsWith("brute_") || path.equals("basic_strike")
							|| path.equals("heavy_strike") || path.equals("combo")
							|| path.equals("basic_flip");
					if (!taijutsu && SkillAnimationCatalog.isTaijutsuStance(stance)) {
						errors++;
						Dushiyineng.LOGGER.error("[skilltest] 非体术技能 {} 仍在用蓄拳姿态 charge_stance", id);
					}
				}
			}
		}
		if (abilities < 13 || activeNodes < 88 || skills < 92 || chargeStances < 70) {
			errors++;
			Dushiyineng.LOGGER.error("[skilltest] 覆盖不足：本源 {} 主动节点 {} 技能 {} 可蓄力 {}",
					abilities, activeNodes, skills, chargeStances);
		}
		if (distinctChargeStances.size() < 13) {
			errors++;
			Dushiyineng.LOGGER.error("[skilltest] 蓄力姿态只有 {} 种（应 >= 13：体术 + 12 系）",
					distinctChargeStances.size());
		}
		Dushiyineng.LOGGER.info(
				"[skilltest] 本源={} 主动节点={} 技能={} 蓄力覆盖={} 蓄力姿态={} 种 错误={}",
				abilities, activeNodes, skills, chargeStances, distinctChargeStances.size(), errors);
		final int errorCount = errors;
		ctx.getSource().sendSuccess(() -> Component.literal(errorCount == 0
				? "[skilltest] 技能树/动作/补全不变量通过" : "[skilltest] 失败，看日志"), false);
		return errors == 0 ? 1 : 0;
	}

	private static boolean assetExists(String path) {
		try (java.io.InputStream in = SelfTestCommands.class.getResourceAsStream(path)) {
			return in != null;
		} catch (Exception ignored) {
			return false;
		}
	}

	private static boolean assetContains(String path, String needle) {
		String text = assetText(path);
		return text != null && text.contains(needle);
	}

	private static String assetText(String path) {
		try (java.io.InputStream in = SelfTestCommands.class.getResourceAsStream(path)) {
			if (in == null) {
				return null;
			}
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception ignored) {
			return null;
		}
	}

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

	private static int selfTestAll(CommandContext<CommandSourceStack> ctx) {
		return selfTestAllRun(ctx, false);
	}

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

	private static int cooldownTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = CommandSupport.originOf(source, level);

		Mob lightCaster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob heavyCaster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin.add(1.0, 0.0, 0.0));
		Mob comboCaster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin.add(2.0, 0.0, 0.0));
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

	private static int cdIndependenceTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = CommandSupport.originOf(source, level);
		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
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

	private static int chargeTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = CommandSupport.originOf(source, level);
		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = CommandSupport.spawn(level, EntityType.CREEPER, CommandSupport.surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		target.setNoAi(true);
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

	private static int heavyTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = CommandSupport.originOf(source, level);

		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = CommandSupport.spawn(level, EntityType.CREEPER, CommandSupport.surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		target.setNoAi(true);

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

	private static int comboTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		Vec3 origin = CommandSupport.originOf(source, level);

		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
		Mob target = CommandSupport.spawn(level, EntityType.IRON_GOLEM, CommandSupport.surfaceAt(level, origin, 0.0, 4.0));
		if (caster == null || target == null) {
			source.sendFailure(Component.literal("实体生成失败"));
			return 0;
		}
		target.setNoAi(true);

		boolean started = SkillCaster.cast(level, caster, SkillIds.COMBO);
		if (started) {
			SPECIAL_PROBES.add(new SpecialProbe(
					source.getServer().getTickCount() + SELFTEST_CHECK_DELAY,
					SpecialKind.COMBO, caster, List.of(target)));
		}
		Dushiyineng.LOGGER.info("[combotest] 已布置 起手={} 距离=4", started);
		return started ? 1 : 0;
	}

	private static int energyTest(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ServerLevel level = source.getLevel();
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		Vec3 origin = new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);

		Mob caster = CommandSupport.spawnCaster(level, EntityType.ZOMBIE, origin);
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

	private static int realmTest(CommandContext<CommandSourceStack> ctx) {
		int ok = RealmService.selftest(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[realm-test] 模板/维度/场地 全部正常"
				: "[realm-test] 失败，看日志"), false);
		return ok;
	}

	private static int bufferTest(CommandContext<CommandSourceStack> ctx) {
		int ok = BufferService.selftest();
		ctx.getSource().sendSuccess(() -> Component.literal(ok == 1
				? "[buffer-test] 配置/方向/压力模型 全部正常"
				: "[buffer-test] 失败，看日志"), false);
		return ok;
	}

	/** 试炼：表结构、四种记分、成绩记录的单调性。 */
	private static int trialTest(CommandContext<CommandSourceStack> ctx) {
		var table = com.dushiyineng.trial.TrialTable.get();
		int errors = 0;
		if (table.size() != 4) {
			Dushiyineng.LOGGER.error("[trialtest] 试炼条数={}（期望 4）", table.size());
			errors++;
		}
		java.util.Set<Integer> kinds = new java.util.HashSet<>();
		for (var entry : table.snapshot().entrySet()) {
			var definition = entry.getValue();
			if (!kinds.add(definition.kind().ordinal())) {
				Dushiyineng.LOGGER.error("[trialtest] 记分方式重复：{}", definition.kind());
				errors++;
			}
			if (definition.duration() <= 0 || definition.target() <= 0) {
				Dushiyineng.LOGGER.error("[trialtest] 时长/目标非法：{}", entry.getKey());
				errors++;
			}
		}

		int eight = com.dushiyineng.trial.TrialService.scoreFor(
				com.dushiyineng.trial.TrialKind.EIGHT_TARGET, 5, 0, 0, 100, false);
		int chain = com.dushiyineng.trial.TrialService.scoreFor(
				com.dushiyineng.trial.TrialKind.COMBO_CHAIN, 0, 4, 0, 100, false);
		int guard = com.dushiyineng.trial.TrialService.scoreFor(
				com.dushiyineng.trial.TrialKind.PERFECT_GUARD, 0, 0, 3, 100, false);
		int survive = com.dushiyineng.trial.TrialService.scoreFor(
				com.dushiyineng.trial.TrialKind.DUEL_SURVIVE, 0, 0, 0, 100, false);
		int died = com.dushiyineng.trial.TrialService.scoreFor(
				com.dushiyineng.trial.TrialKind.DUEL_SURVIVE, 0, 0, 0, 100, true);
		boolean scoreOk = eight == 5 && chain == 4 && guard == 3 && survive == 100 && died == 0;

		ServerLevel level = ctx.getSource().getLevel();
		if (level == null) {
			level = ctx.getSource().getServer().overworld();
		}
		java.util.UUID probe = new java.util.UUID(0L, 0L);
		var records = com.dushiyineng.trial.TrialRecords.of(level);
		String id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "eight_target").toString();
		// 用增量断言：存档里可能已有这轮之前留下的记录，绝对值会随运行次数漂移。
		var before = records.entry(probe, id);
		records.record(probe, id, 5, 0L);
		records.record(probe, id, 8, 0L);
		records.record(probe, id, 3, 0L);
		var entry = records.entry(probe, id);
		boolean recordsOk = entry.attempts() == before.attempts() + 3
				&& entry.best() == Math.max(before.best(), 8);
		if (before.attempts() == 0) {
			// 验收用零 UUID 写的是真实存档；只有本轮新建时才抹掉，别删玩家已有数据。
			records.forget(probe, id);
		}

		boolean pass = errors == 0 && scoreOk && recordsOk;
		Dushiyineng.LOGGER.info("[trialtest] 表={} 记分 八格靶={} 连段={} 格挡={} 存活={} 倒下={} "
				+ "记录 best={} attempts={} | {}",
				table.size(), eight, chain, guard, survive, died,
				entry.best(), entry.attempts(), pass ? "通过" : "失败");
		ctx.getSource().sendSuccess(() -> Component.literal(pass
				? "[trialtest] 试炼表/记分/记录全部正常"
				: "[trialtest] 失败，看日志"), false);
		return pass ? 1 : 0;
	}
	/** 队伍：不变量（唯一成员/队长顺延/满员）、掉线宽限、纯逻辑不产生数值加成。 */
	private static int partyTest(CommandContext<CommandSourceStack> ctx) {
		java.util.UUID leader = new java.util.UUID(1L, 1L);
		java.util.UUID a = new java.util.UUID(2L, 2L);
		java.util.UUID b = new java.util.UUID(3L, 3L);
		java.util.UUID c = new java.util.UUID(4L, 4L);
		var party = new com.dushiyineng.party.Party(java.util.UUID.randomUUID(), leader, 0L);
		boolean limits = party.size() == 1
				&& party.add(a) && party.add(b) && party.add(c)
				&& !party.add(new java.util.UUID(5L, 5L))
				&& party.size() == com.dushiyineng.party.Party.MAX_MEMBERS;
		boolean unique = !party.add(a);
		boolean succession = party.remove(leader) && party.leader().equals(a);
		boolean transfer = party.transfer(b) && party.leader().equals(b);
		boolean removed = party.remove(b) && party.leader().equals(a);

		ServerLevel level = ctx.getSource().getLevel();
		if (level == null) {
			level = ctx.getSource().getServer().overworld();
		}
		java.util.UUID probe = new java.util.UUID(9L, 9L);
		var data = com.dushiyineng.party.PartyData.of(level);
		var saved = data.create(probe, 0L);
		boolean persisted = data.ofPlayer(probe) != null && data.byId(saved.id()) != null;
		data.remove(saved);

		boolean pass = limits && unique && succession && transfer && removed && persisted;
		Dushiyineng.LOGGER.info("[party-test] 满员={} 唯一={} 队长顺延={} 换队长={} 移除={} 落盘={} | {}",
				limits, unique, succession, transfer, removed, persisted, pass ? "通过" : "失败");
		ctx.getSource().sendSuccess(() -> Component.literal(pass
				? "[party-test] 队伍不变量全部成立"
				: "[party-test] 失败，看日志"), false);
		return pass ? 1 : 0;
	}
	public static void registerTicks() {
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickProbes);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickSpecialProbes);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickFxProbes);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickMotionProbes);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickHurtProbes);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestCommands::tickTimeProbes);
		ServerTickEvents.END_SERVER_TICK.register(GuardSelfTest::tick);
		ServerTickEvents.END_SERVER_TICK.register(DamagePipelineTest::tick);
		ServerTickEvents.END_SERVER_TICK.register(SelfTestAll::tick);
	}

	/** `dsh selftest` 子树；由 DshCommands 挂到 `dsh` 根节点上。 */
	public static LiteralArgumentBuilder<CommandSourceStack> subtree() {
		var selftest = Commands.literal("selftest")
				.executes(ctx -> selftest(ctx, SELFTEST_DISTANCE, false))
				.then(Commands.literal("guard").executes(SelfTestCommands::guardTest))
				.then(Commands.literal("damage").executes(SelfTestCommands::damageTest))
				.then(Commands.literal("energy").executes(SelfTestCommands::energyTest))
				.then(Commands.literal("loadout").executes(SelfTestCommands::loadoutTest))
				.then(Commands.literal("ability").executes(SelfTestCommands::abilityTest))
				.then(Commands.literal("animation").executes(SelfTestCommands::animationTest))
				.then(Commands.literal("skill").executes(SelfTestCommands::skillTest))
				.then(Commands.literal("cooldown").executes(SelfTestCommands::cooldownTest))
				.then(Commands.literal("cdind").executes(SelfTestCommands::cdIndependenceTest))
				.then(Commands.literal("charge").executes(SelfTestCommands::chargeTest))
				.then(Commands.literal("stages").executes(SelfTestCommands::stageTest))
				.then(Commands.literal("ai").executes(SelfTestCommands::aiTest))
				.then(Commands.literal("balance").executes(SelfTestCommands::balanceTest))
				.then(Commands.literal("city").executes(SelfTestCommands::cityTest))
				.then(Commands.literal("all").executes(SelfTestCommands::selfTestAll)
						.then(Commands.literal("quick").executes(SelfTestCommands::selfTestAllQuick)))
				.then(Commands.literal("heavy").executes(SelfTestCommands::heavyTest))
				.then(Commands.literal("combo").executes(SelfTestCommands::comboTest))
				.then(Commands.literal("content").executes(SelfTestCommands::contentTest))
				.then(Commands.literal("fx").executes(SelfTestCommands::fxTest))
				.then(Commands.literal("world").executes(SelfTestCommands::worldTest))
				.then(Commands.literal("time").executes(SelfTestCommands::timeTest))
				.then(Commands.literal("assess").executes(SelfTestCommands::assessTest))
				.then(Commands.literal("wanted").executes(SelfTestCommands::wantedTest))
				.then(Commands.literal("zone").executes(SelfTestCommands::zoneTest))
				.then(Commands.literal("realm").executes(SelfTestCommands::realmTest))
				.then(Commands.literal("buffer").executes(SelfTestCommands::bufferTest))
				.then(Commands.literal("trial").executes(SelfTestCommands::trialTest))
						.then(Commands.literal("party").executes(SelfTestCommands::partyTest))
				.then(Commands.argument("distance", DoubleArgumentType.doubleArg(1.0, 24.0))
						.executes(ctx -> selftest(ctx, DoubleArgumentType.getDouble(ctx, "distance"), false))
						.then(Commands.literal("chain").executes(ctx -> selftest(ctx,
								DoubleArgumentType.getDouble(ctx, "distance"), true))));
		return selftest;
	}
	private static boolean fxProbe(ServerLevel level, Vec3 origin, String skill, long startTick) {
		Vec3 targetAt = CommandSupport.surfaceAt(level, origin, 0.0, 2.0);
		// 用尸壳：白天测的时候僵尸会晒着，受伤就把施法打断了（起手有、出手没有）
		Mob caster = CommandSupport.spawnCaster(level, EntityType.HUSK, origin);
		Mob target = CommandSupport.spawn(level, EntityType.CREEPER, targetAt);
		if (caster == null || target == null) {
			return false;
		}
		target.setNoAi(true);
		boolean started = SkillCaster.cast(level, caster,
				ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, skill));
		FX_PROBES.add(new FxProbe(caster.getServer().getTickCount() + 12, caster, target, targetAt,
				skill, startTick));
		return started;
	}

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

	private static long cooldownOf(Mob caster, ServerLevel level, ResourceLocation id) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		return state == null ? -1L : state.cooldownRemaining(id, level.getGameTime());
	}

}
