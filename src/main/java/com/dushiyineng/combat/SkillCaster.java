package com.dushiyineng.combat;

import com.dushiyineng.core.DshAttachments;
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

	private SkillCaster() {
	}

	/**
	 * 起手。
	 *
	 * @return 是否成功起手；失败原因由调用方决定怎么处理（S1 只记日志）
	 */
	public static boolean cast(ServerLevel level, LivingEntity caster, ResourceLocation id) {
		SkillType type = SkillTable.get().get(id);
		if (type == null) {
			return false;
		}
		CombatState state = caster.getAttachedOrCreate(DshAttachments.COMBAT);
		if (!state.isIdle()) {
			if (!ACTIVE.containsKey(caster.getUUID())) {
				// 存档里残留的施法状态（上次关闭服务器时中断）：直接清掉，否则永远无法再起手。
				state.stop();
			} else {
				return false;
			}
		}
		if (state.onCooldown(level.getGameTime())) {
			return false;
		}
		state.start(id);
		state.setCooldownUntil(level.getGameTime() + type.total() + COOLDOWN_AFTER_TICKS);
		ACTIVE.put(caster.getUUID(), caster);
		broadcast(level, caster, new DshNetworking.SkillStartPayload(caster.getId(), id, type.total()));
		return true;
	}

	/** 硬控打断：立即结束，不进入收招。 */
	public static void interrupt(ServerLevel level, LivingEntity caster) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.isIdle()) {
			return;
		}
		state.interrupt();
		ACTIVE.remove(caster.getUUID());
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
			broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), true));
			return;
		}
		CombatStateMachine.tick(level, caster, null, state, type, new ImpactBehavior(type));
		if (state.isIdle()) {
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
			}
		}
	}
}
