package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * 极速者的两种开关，都是服务端权威：
 *
 * <ul>
 *   <li><b>时缓</b>（{@code speedster_field}）：以自己为圆心的减速领域。半径 =
 *       min(规则半径, 个人评定的半径上限)，规则开了「全域」就是全世界；领域内的其他实体
 *       跳过 tick、方块计划刻/随机刻推迟、昼夜也跟着变慢。</li>
 *   <li><b>加速</b>（{@code speedster_haste}）：只给自己上移速，倍率来自个人设置；
 *       不影响世界，也不受公平模式约束。</li>
 * </ul>
 *
 * <p>两者的流速/倍率都是每个玩家自己的设置（只影响设置的人），维持靠能量，抽干自动关；
 * 时缓默认自己不吃慢（相对速度 1/flow），公平模式下跟着一起慢。
 *
 * <p>算法（相位推进、方块冻结重排、昼夜回滚）照搬作者自己的 1.20.1「时间零」。
 */
public final class TimeDomain {
	/** 时缓每秒抽掉的能量。 */
	private static final float DRAIN_PER_TICK = 0.5F;
	/** 加速每秒抽掉的能量（比时缓慢一半）。 */
	private static final float HASTE_DRAIN_PER_TICK = 0.25F;

	public static final GameRules.Key<GameRules.IntegerValue> RADIUS_RULE =
			GameRuleRegistry.register("dushiyinengTimeRadius", GameRules.Category.MISC,
					GameRuleFactory.createIntRule(64, 2, 128));
	public static final GameRules.Key<GameRules.BooleanValue> WORLD_RULE =
			GameRuleRegistry.register("dushiyinengTimeWorld", GameRules.Category.MISC,
					GameRuleFactory.createBooleanRule(false));

	private static final ResourceLocation SLOW_MODIFIER =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_slow");
	/** 时缓主人的相对加速：1/flow（不开公平模式时）。 */
	private static final ResourceLocation SELF_MODIFIER =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_self");
	/** 加速技能的移速倍率。 */
	private static final ResourceLocation HASTE_MODIFIER =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "time_haste");

	private static final class Domain {
		private final ServerPlayer owner;
		private double flow;
		private double radius;

		private Domain(ServerPlayer owner) {
			this.owner = owner;
		}

		private boolean covers(Vec3 pos) {
			double r = radius;
			if (r > 1.0E8D) {
				return true;
			}
			return owner.position().distanceToSqr(pos) <= r * r;
		}
	}

	private record Haste(ServerPlayer owner) {
	}

	/** 时停：限时完全冻结，flow 视作 0。 */
	private static final class Stop {
		private final ServerPlayer owner;
		private long until;
		private double radius;

		private Stop(ServerPlayer owner) {
			this.owner = owner;
		}

		private boolean covers(Vec3 pos) {
			double r = radius;
			if (r > 1.0E8D) {
				return true;
			}
			return owner.position().distanceToSqr(pos) <= r * r;
		}
	}

	/** 正在开的时缓领域，按主人 UUID。 */
	private static final Map<UUID, Domain> DOMAINS = new ConcurrentHashMap<>();
	/** 正在开加速的玩家，按 UUID。 */
	private static final Map<UUID, Haste> HASTES = new ConcurrentHashMap<>();
	/** 正在生效的时停，按主人 UUID。 */
	private static final Map<UUID, Stop> STOPS = new ConcurrentHashMap<>();

	/** 被冻结、等着重新排期的方块计划刻。 */
	private record Deferred(ServerLevel level, BlockPos pos, Block block, Fluid fluid, long dueTick) {
	}

	private static final List<Deferred> DEFERRED = new ArrayList<>();
	/** 重排自己触发的那次 scheduleTick 不能被拦，否则会无限递归。 */
	private static boolean rescheduling;

	private static final Map<ServerLevel, long[]> CLOCKS = new ConcurrentHashMap<>();

	private TimeDomain() {
	}

	public static void init() {
		// 旧版本把默认半径写成了 10，已存档的世界会一直保留这个值。
		// 启动时把"还是旧默认值"的世界抬到新默认值；管理员手动改过的其他值不动。
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			for (ServerLevel level : server.getAllLevels()) {
				if (level.getGameRules().getInt(RADIUS_RULE) == 10) {
					level.getGameRules().getRule(RADIUS_RULE).set(64, server);
					Dushiyineng.LOGGER.info("[time] 旧默认半径 10 → 64（{}）", level.dimension().location());
				}
			}
		});
	}

	// ------------------------------------------------------------------
	// 开关
	// ------------------------------------------------------------------

	public static boolean active(ServerPlayer owner) {
		return DOMAINS.containsKey(owner.getUUID());
	}

	public static boolean hasting(ServerPlayer owner) {
		return HASTES.containsKey(owner.getUUID());
	}

	public static boolean stopping(ServerPlayer owner) {
		return STOPS.containsKey(owner.getUUID());
	}

	/** 时停起手：冻结 {@code ticks} 个 tick。同一主人重复触发时取更晚的结束时间。 */
	public static void triggerStop(ServerLevel level, ServerPlayer owner, int ticks,
			ResourceLocation skill, SkillType type) {
		if (ticks <= 0) {
			return;
		}
		long until = level.getGameTime() + ticks;
		Stop stop = STOPS.get(owner.getUUID());
		if (stop == null) {
			stop = new Stop(owner);
			STOPS.put(owner.getUUID(), stop);
		}
		stop.until = Math.max(stop.until, until);
		stop.radius = radiusFor(level, owner);
		applyFactor(owner, SLOW_MODIFIER, 1.0D);
		SkillFxBroadcast.stop(level, owner, skill, type, stop.radius, ticks);
	}

	/** 时缓开/关切换。返回 true 表示切换成功（关掉也算成功）。 */
	public static boolean toggle(ServerLevel level, ServerPlayer owner) {
		if (DOMAINS.remove(owner.getUUID()) != null) {
			resetSpeed(owner);
			applyHaste(owner);
			sync(owner);
			return true;
		}
		EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
		// 起手至少要有能撑几 tick 的量，免得开了就立刻灭
		if (!energy.has(DRAIN_PER_TICK * 4.0F)) {
			return false;
		}
		SpeedsterSettings settings = effective(owner);
		Domain domain = new Domain(owner);
		domain.flow = settings.flow();
		domain.radius = radiusFor(level, owner);
		DOMAINS.put(owner.getUUID(), domain);
		// 主人不吃别人的领域减速，自己按 1/flow 提速；公平模式则跟着一起慢
		applyFactor(owner, SLOW_MODIFIER, 1.0D);
		applySelf(owner, settings, domain.flow);
		sync(owner);
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				com.dushiyineng.core.DshSounds.DOMAIN_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 0.85F, 0.92F);
		return true;
	}

	/** 加速开/关切换。返回 true 表示切换成功（关掉也算成功）。 */
	public static boolean toggleHaste(ServerLevel level, ServerPlayer owner) {
		if (HASTES.remove(owner.getUUID()) != null) {
			applyFactor(owner, HASTE_MODIFIER, 1.0D);
			sync(owner);
			return true;
		}
		EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(HASTE_DRAIN_PER_TICK * 4.0F)) {
			return false;
		}
		HASTES.put(owner.getUUID(), new Haste(owner));
		applyHaste(owner);
		sync(owner);
		return true;
	}

	/** 关掉某个玩家的所有持续状态（死亡、掉线都走这里）。 */
	public static void stop(LivingEntity owner) {
		DOMAINS.remove(owner.getUUID());
		HASTES.remove(owner.getUUID());
		STOPS.remove(owner.getUUID());
		if (!(owner instanceof ServerPlayer player)) {
			return;
		}
		resetSpeed(player);
		if (!player.isRemoved()) {
			sync(player);
		}
	}

	public static void clear() {
		for (Domain domain : DOMAINS.values()) {
			resetSpeed(domain.owner);
		}
		for (Haste haste : HASTES.values()) {
			applyFactor(haste.owner(), HASTE_MODIFIER, 1.0D);
		}
		DOMAINS.clear();
		HASTES.clear();
		STOPS.clear();
		DEFERRED.clear();
		CLOCKS.clear();
	}

	/** 正在开的领域的半径（没开就是 0）。自测与 UI 用。 */
	public static double activeRadius(ServerPlayer owner) {
		Domain domain = DOMAINS.get(owner.getUUID());
		return domain == null ? 0.0D : domain.radius;
	}

	/** 正在开的领域的流速（没开就是 1.0）。 */
	public static double activeFlow(ServerPlayer owner) {
		Domain domain = DOMAINS.get(owner.getUUID());
		return domain == null ? 1.0D : domain.flow;
	}

	public static SpeedsterSettings settings(LivingEntity owner) {
		SpeedsterSettings stored = owner.getAttached(DshAttachments.TIME_SETTINGS);
		return stored != null ? stored : SpeedsterSettings.DEFAULT;
	}

	public static void setSettings(ServerPlayer owner, int flowPercent, boolean selfSlowed, int hastePercent) {
		SpeedsterSettings settings = new SpeedsterSettings(flowPercent, selfSlowed, hastePercent);
		owner.setAttached(DshAttachments.TIME_SETTINGS, settings);
		SpeedsterSettings effective = effective(owner);
		Domain domain = DOMAINS.get(owner.getUUID());
		if (domain != null) {
			domain.flow = effective.flow();
			applySelf(owner, effective, domain.flow);
		}
		applyHaste(owner);
		sync(owner);
	}

	// ------------------------------------------------------------------
	// 每 tick
	// ------------------------------------------------------------------

	public static void tickLevel(ServerLevel level) {
		if (!STOPS.isEmpty()) {
			long now = level.getGameTime();
			Iterator<Map.Entry<UUID, Stop>> iterator = STOPS.entrySet().iterator();
			while (iterator.hasNext()) {
				Stop stop = iterator.next().getValue();
				if (stop.owner.level() != level) {
					continue;
				}
				if (stop.owner.isRemoved() || !stop.owner.isAlive() || now >= stop.until) {
					iterator.remove();
				}
			}
		}
		if (!DOMAINS.isEmpty() || !STOPS.isEmpty()) {
			Iterator<Map.Entry<UUID, Domain>> iterator = DOMAINS.entrySet().iterator();
			while (iterator.hasNext()) {
				Domain domain = iterator.next().getValue();
				ServerPlayer owner = domain.owner;
				if (owner.level() != level) {
					continue;
				}
				if (owner.isRemoved() || !owner.isAlive()) {
					iterator.remove();
					resetSpeed(owner);
					applyHaste(owner);
					if (!owner.isRemoved()) {
						sync(owner);
					}
					continue;
				}
				EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
				if (!energy.spend(DRAIN_PER_TICK, level.getGameTime())) {
					// 抽干了：自动关，避免把玩家锁在"开了但没效果"的状态里
					iterator.remove();
					resetSpeed(owner);
					applyHaste(owner);
					sync(owner);
					continue;
				}
				SpeedsterSettings settings = effective(owner);
				domain.flow = settings.flow();
				domain.radius = radiusFor(level, owner);
			}
		}
		// 每 tick 对齐一次：领域/时停结束后，其他玩家要立刻恢复原速
		applyOthers(level);
		if (!HASTES.isEmpty()) {
			tickHaste(level);
		}
		flushDeferred(level);
		tickClock(level);
	}

	private static void tickHaste(ServerLevel level) {
		Iterator<Map.Entry<UUID, Haste>> iterator = HASTES.entrySet().iterator();
		while (iterator.hasNext()) {
			Haste haste = iterator.next().getValue();
			ServerPlayer owner = haste.owner();
			if (owner.level() != level) {
				continue;
			}
			if (owner.isRemoved() || !owner.isAlive()) {
				iterator.remove();
				applyFactor(owner, HASTE_MODIFIER, 1.0D);
				if (!owner.isRemoved()) {
					sync(owner);
				}
				continue;
			}
			EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
			if (!energy.spend(HASTE_DRAIN_PER_TICK, level.getGameTime())) {
				iterator.remove();
				applyFactor(owner, HASTE_MODIFIER, 1.0D);
				sync(owner);
				continue;
			}
			applyHaste(owner);
		}
	}

	/** 让非主人的玩家也跟着慢：他们的位置由客户端算，只能靠移速属性。 */
	private static void applyOthers(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (DOMAINS.containsKey(player.getUUID()) || STOPS.containsKey(player.getUUID())) {
				continue;
			}
			applyFactor(player, SLOW_MODIFIER, flowAt(level, player.position()));
		}
	}

	/** 这一 tick 这个非玩家实体要不要跳过。 */
	public static boolean shouldSkipTick(ServerLevel level, Entity entity) {
		if (entity instanceof ServerPlayer) {
			return false;
		}
		double flow = flowAt(level, entity.position());
		if (flow >= 0.999D) {
			return false;
		}
		return !TimePacing.shouldTick(level.getGameTime(), TimePacing.seed(entity), flow);
	}

	/** 方块随机刻要不要停。 */
	public static boolean shouldFreezeRandom(LevelAccessor accessor, BlockPos pos) {
		if (!(accessor instanceof ServerLevel level)) {
			return false;
		}
		double flow = flowAt(level, Vec3.atCenterOf(pos));
		if (flow >= 0.999D) {
			return false;
		}
		return !TimePacing.shouldTick(level.getGameTime(),
				TimePacing.seed(pos.getX(), pos.getY(), pos.getZ()), flow);
	}

	/**
	 * 方块计划刻要不要推迟。返回 true = 调用方应当取消这次排期（我们已经把它放进了重排队列）。
	 */
	public static boolean deferBlockTick(LevelAccessor accessor, BlockPos pos, Block block, Fluid fluid) {
		if (rescheduling || !(accessor instanceof ServerLevel level)) {
			return false;
		}
		if (!shouldFreezeRandom(level, pos)) {
			return false;
		}
		double flow = flowAt(level, Vec3.atCenterOf(pos));
		DEFERRED.add(new Deferred(level, pos.immutable(), block, fluid,
				level.getGameTime() + TimePacing.retryDelay(flow)));
		return true;
	}

	private static void flushDeferred(ServerLevel level) {
		if (DEFERRED.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Iterator<Deferred> iterator = DEFERRED.iterator();
		while (iterator.hasNext()) {
			Deferred deferred = iterator.next();
			if (deferred.level() != level) {
				continue;
			}
			// 时停期间不再重排：留在队列里，等时间恢复后再补
			if (flowAt(level, Vec3.atCenterOf(deferred.pos())) <= 0.0D) {
				continue;
			}
			if (deferred.dueTick() > now) {
				continue;
			}
			iterator.remove();
			rescheduling = true;
			try {
				if (deferred.block() != null) {
					level.scheduleTick(deferred.pos(), deferred.block(), 0);
				} else if (deferred.fluid() != null) {
					level.scheduleTick(deferred.pos(), deferred.fluid(), 0);
				}
			} finally {
				rescheduling = false;
			}
		}
	}

	/** 昼夜也跟着流速走：每 tick 结束后把多走的那几格退回去。 */
	private static void tickClock(ServerLevel level) {
		double flow = minFlowIn(level);
		long[] clock = CLOCKS.computeIfAbsent(level, key -> new long[] {level.getDayTime(), 0L});
		long now = level.getDayTime();
		long delta = now - clock[0];
		if (flow >= 0.999D || delta < 0L || delta > 40L) {
			// 流速正常 / 刚进世界 / 有人 /time set：这一 tick 不干预
			clock[0] = now;
			clock[1] = 0L;
			return;
		}
		clock[1] += Math.round(flow * 1000.0D);
		if (clock[1] > 1000L) {
			clock[1] = 1000L;
		}
		long allowed = clock[1] / 1000L;
		clock[1] -= allowed * 1000L;
		long keep = Math.min(allowed, delta);
		if (keep < delta) {
			level.setDayTime(now - (delta - keep));
		}
		clock[0] = level.getDayTime();
	}

	// ------------------------------------------------------------------
	// 查询
	// ------------------------------------------------------------------

	/** 这个位置的流速（覆盖领域中取最小，没覆盖就是 1.0）。 */
	public static double flowAt(ServerLevel level, Vec3 pos) {
		double best = 1.0D;
		for (Stop stop : STOPS.values()) {
			if (stop.owner.level() == level && stop.covers(pos)) {
				return 0.0D;
			}
		}
		for (Domain domain : DOMAINS.values()) {
			if (domain.owner.level() != level || !domain.covers(pos)) {
				continue;
			}
			best = Math.min(best, domain.flow);
		}
		return best;
	}

	private static double minFlowIn(ServerLevel level) {
		double best = 1.0D;
		for (Stop stop : STOPS.values()) {
			if (stop.owner.level() == level) {
				return 0.0D;
			}
		}
		for (Domain domain : DOMAINS.values()) {
			if (domain.owner.level() == level) {
				best = Math.min(best, domain.flow);
			}
		}
		return best;
	}

	private static double radiusFor(ServerLevel level, ServerPlayer owner) {
		if (level.getGameRules().getBoolean(WORLD_RULE)) {
			return 1.0E9D;
		}
		int rule = level.getGameRules().getInt(RADIUS_RULE);
		return Math.min(rule, SpeedsterSettings.radiusCap(gradeOf(owner)));
	}

	private static int gradeOf(LivingEntity owner) {
		AbilityState ability = owner.getAttached(DshAttachments.ABILITY);
		return ability == null ? 0 : ability.grade();
	}

	/** 合上当前个人评定的下限之后的设置。 */
	private static SpeedsterSettings effective(LivingEntity owner) {
		return settings(owner).forGrade(gradeOf(owner));
	}

	/** 主人：不开公平模式时相对速度 1/flow；开了就跟着领域一起慢。 */
	private static void applySelf(ServerPlayer player, SpeedsterSettings settings, double flow) {
		double factor = settings.selfSlowed() ? flow : (flow < 0.999D ? 1.0D / flow : 1.0D);
		applyFactor(player, SELF_MODIFIER, factor);
	}

	private static void applyHaste(ServerPlayer player) {
		if (!hasting(player)) {
			return;
		}
		applyFactor(player, HASTE_MODIFIER, effective(player).haste());
	}

	private static void resetSpeed(ServerPlayer player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		speed.removeModifier(SELF_MODIFIER);
		speed.removeModifier(SLOW_MODIFIER);
		speed.removeModifier(HASTE_MODIFIER);
	}

	/** 服务端 → 本人客户端：两种开关的状态，用来启停跑动残影。 */
	private static void sync(ServerPlayer owner) {
		if (owner.isRemoved()) {
			return;
		}
		DshNetworking.sendTimeState(owner, active(owner), hasting(owner),
				effective(owner).flowPercent());
	}

	/** 每 tick 都调用不能重复改属性（会一直发包），所以值没变就什么都不做。 */
	private static void applyFactor(ServerPlayer player, ResourceLocation id, double factor) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		double amount = factor - 1.0D;
		AttributeModifier existing = speed.getModifier(id);
		if (Math.abs(amount) < 1.0E-4D) {
			if (existing != null) {
				speed.removeModifier(id);
			}
			return;
		}
		if (existing != null && Math.abs(existing.amount() - amount) < 1.0E-4D) {
			return;
		}
		if (existing != null) {
			speed.removeModifier(id);
		}
		speed.addTransientModifier(new AttributeModifier(id, amount,
				AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
	}
}
