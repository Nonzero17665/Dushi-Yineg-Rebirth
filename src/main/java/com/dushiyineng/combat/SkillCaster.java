package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.net.DshNetworking;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 技能通道的入口与推进器。
 *
 * <p>它与原版战斗完全并行：不接管左键、不改攻速、不挂原版伤害事件。
 * 技能只在服务端结算，客户端收到的只有"开始播这段动作"和"这段结束了"两个包。
 */
public final class SkillCaster {
	/** 收招后额外冷却，避免连按跳过收招。 */
	private static final int COOLDOWN_AFTER_TICKS = 6;

	/** 动作同步的广播半径。 */
	private static final double BROADCAST_RANGE = 64.0;

	/** 正在施法的实体。只放活跃者，空表即零开销。 */
	private static final Map<UUID, LivingEntity> ACTIVE = new ConcurrentHashMap<>();

	/** 提前按下的接续意图。玩家在起手/命中段就按下，到取消窗口自动接上。 */
	private static final Map<UUID, Queued> QUEUED = new ConcurrentHashMap<>();

	/** 输入缓冲有效期。太短则按键在取消窗口前过期，太长则松手后还会接出一段。 */
	private static final int BUFFER_TICKS = 16;

	private record Queued(ResourceLocation skill, long deadline) {
	}

	private SkillCaster() {
	}

	/**
	 * 起手或接续。
	 *
	 * <p>同一个键打完三段：段与段之间用 {@code next} 串起来，接续只发生在收招末段的取消窗口。
	 * 窗口之前按下的输入进缓冲，到窗口自动生效 —— 这是"连打能接上"而不需要卡帧的原因。
	 *
	 * @return 是否被接受（起手、接续、或已记录缓冲意图）
	 */
	public static boolean cast(ServerLevel level, LivingEntity caster, ResourceLocation id) {
		SkillType type = SkillTable.get().get(id);
		if (type == null) {
			return false;
		}
		// 有装载状态的实体（玩家）只能放"已拥有"的技能；生物属于世界内容，不受这条约束。
		LoadoutState loadout = caster.getAttached(DshAttachments.LOADOUT);
		if (loadout != null && !loadout.knows(id)) {
			return false;
		}
		CombatState state = caster.getAttachedOrCreate(DshAttachments.COMBAT);

		if (!state.isIdle()) {
			SkillType current = SkillTable.get().get(state.skillId());
			if (current == null) {
				state.stop();
			} else if (current.next() == null) {
				// 末段：收招期间不接受任何接续。
				return false;
			} else if (current.inCancelWindow(state.tick())) {
				QUEUED.remove(caster.getUUID());
				startSegment(level, caster, state, current.next());
				return true;
			} else {
				QUEUED.put(caster.getUUID(), new Queued(current.next(), level.getGameTime() + BUFFER_TICKS));
				return true;
			}
		}

		if (state.onCooldown(level.getGameTime())) {
			return false;
		}
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has((float) type.cost())) {
			// 能量不足：拒绝起手，而不是欠费施法。
			return false;
		}
		// 起手即放下防御：一手举盾一手出拳会让三态判定失去意义。
		GuardController.stop(caster);
		return startSegment(level, caster, state, id);
	}

	/** 起手或接续一段。扣费在这里做，链式接续与独立起手走同一条扣费路径。 */
	private static boolean startSegment(ServerLevel level, LivingEntity caster, CombatState state, ResourceLocation id) {
		SkillType type = SkillTable.get().get(id);
		if (type == null) {
			return false;
		}
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.spend((float) type.cost(), level.getGameTime())) {
			return false;
		}
		state.start(id);
		state.setCooldownUntil(level.getGameTime() + type.total() + COOLDOWN_AFTER_TICKS);
		ACTIVE.put(caster.getUUID(), caster);
		broadcast(level, caster, new DshNetworking.SkillStartPayload(
				caster.getId(), id, type.total(), type.animation()));
		return true;
	}

	/** 施展当前装填槽里的技能。客户端不传 id，由服务端决定你装的是什么。 */
	public static boolean castActive(ServerLevel level, LivingEntity caster) {
		LoadoutState loadout = caster.getAttached(DshAttachments.LOADOUT);
		if (loadout == null) {
			return false;
		}
		ResourceLocation id = loadout.activeSkill();
		return id != null && cast(level, caster, id);
	}

	/** 是否正在施法。用于"受伤打断"这类外部判定。 */
	public static boolean isCasting(LivingEntity entity) {
		return ACTIVE.containsKey(entity.getUUID());
	}

	/** 硬控打断：立即结束，不进入收招。 */
	public static void interrupt(ServerLevel level, LivingEntity caster) {		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.isIdle()) {
			return;
		}
		state.interrupt();
		ACTIVE.remove(caster.getUUID());
		QUEUED.remove(caster.getUUID());
		broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), true));
	}

	/** 每 tick 推进所有活跃施法者。空表时开销为零，与在线玩家数无关。 */
	public static void tickLevel(ServerLevel level) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, LivingEntity>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			LivingEntity caster = it.next().getValue();
			if (caster.level() != level) {
				continue;
			}
			if (!caster.isAlive() || caster.isRemoved()) {
				it.remove();
				continue;
			}
			tickEntity(level, caster);
			CombatState state = caster.getAttached(DshAttachments.COMBAT);
			if (state == null || state.isIdle()) {
				it.remove();
			}
		}
	}

	public static void tickEntity(ServerLevel level, LivingEntity caster) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.isIdle()) {
			return;
		}
		SkillType type = SkillTable.get().get(state.skillId());
		if (type == null) {
			// 数据包被改坏、技能被删：安全退出，不留下卡死状态。
			state.stop();
			ACTIVE.remove(caster.getUUID());
			QUEUED.remove(caster.getUUID());
			broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), true));
			return;
		}
		CombatStateMachine.tick(level, caster, null, state, type, new ImpactBehavior(type));

		if (!state.isIdle() && type.next() != null && type.inCancelWindow(state.tick())) {
			Queued queued = QUEUED.get(caster.getUUID());
			if (queued != null
					&& queued.skill().equals(type.next())
					&& level.getGameTime() <= queued.deadline()) {
				QUEUED.remove(caster.getUUID());
				startSegment(level, caster, state, queued.skill());
				return;
			}
		}

		if (state.isIdle()) {
			QUEUED.remove(caster.getUUID());
			broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), false));
		}
	}

	private static void broadcast(ServerLevel level, LivingEntity caster, CustomPacketPayload payload) {
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(caster) <= BROADCAST_RANGE * BROADCAST_RANGE) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** 命中窗内扫描并结算。伤害只在窗口第一帧结算一次，避免窗口越长伤害越高。 */
	private record ImpactBehavior(SkillType type) implements SkillBehavior {
		@Override
		public void onImpactTick(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, int impactTick) {
			if (impactTick != 0) {
				return;
			}
			List<LivingEntity> victims = SkillHitbox.findTargets(level, caster, type);
			for (LivingEntity victim : victims) {
				victim.hurt(DshDamageTypes.skillImpact(level, caster), (float) type.damage());
				// 伤害之后再推：先结算伤害，被击退的位置不会影响这次的命中判定
				ImpactFeedback.onHit(level, caster, victim, type);
			}
		}
	}
}
