package com.dushiyineng.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 命中停顿（hitstop）。
 *
 * <p>打中的一瞬间把目标按住 2～4 tick：位移清零、受击闪白保持、AI 停住，
 * 然后才放行击退。这样"打中"与"被打飞"之间隔出一口气，
 * 打击感才会像"这一下真的推到了实体"而不是"数字变了、人飘走了"。
 *
 * <p>为什么按实体做而不是把整个世界减速：全局降 tickrate 在多人服里会连带别人的操作一起变慢，
 * 而出手的那一下只该让挨打的那个人顿住。按住单实体的副作用面最小。
 *
 * <p>三层保护：同一目标 10 tick 内不重复停顿（否则多段技能会把目标永久定住）；
 * 同时最多 8 个目标在停；目标死亡/卸载立刻解除并还原 AI。
 */
public final class HitStop {
	/** 同时最多按住几个目标。 */
	private static final int MAX_HELD = 8;
	/** 同一个目标两次停顿之间至少隔多少 tick。 */
	private static final long VICTIM_COOLDOWN = 10L;
	/** 冷却表里超过这么多 tick 的记录可以清掉。 */
	private static final long COOLDOWN_MEMORY = 100L;
	/** 停顿期间每 tick 把受击闪白顶到最亮。 */
	private static final int HURT_FLASH = 10;

	private static final List<Hold> HELD = new ArrayList<>();
	private static final Map<UUID, Long> LAST = new HashMap<>();

	private static final class Hold {
		private final LivingEntity victim;
		private final boolean hadNoAi;
		private final ImpactFeedback.Impact impact;
		private int left;

		private Hold(LivingEntity victim, boolean hadNoAi, ImpactFeedback.Impact impact, int ticks) {
			this.victim = victim;
			this.hadNoAi = hadNoAi;
			this.impact = impact;
			this.left = ticks;
		}
	}

	private HitStop() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(HitStop::tick);
	}

	/**
	 * 结算一次命中：播命中音，规划击退，按伤害决定停顿，然后要么立刻推、要么按住再推。
	 */
	public static void punch(ServerLevel level, LivingEntity caster, LivingEntity victim, SkillType type,
			double damage, double knockbackMultiplier, double launchMultiplier, int requestedTicks) {
		type.fx().sound(level, victim, damage);
		ImpactFeedback.Impact impact = ImpactFeedback.plan(caster, victim, type, knockbackMultiplier,
				launchMultiplier);

		int ticks = Math.min(stunTicks(damage), Math.max(0, requestedTicks));
		long now = level.getGameTime();
		if (ticks <= 0 || !victim.isAlive() || victim.isRemoved() || coolingDown(victim, now)
				|| HELD.size() >= MAX_HELD) {
			ImpactFeedback.apply(victim, impact);
			return;
		}

		boolean hadNoAi = false;
		if (victim instanceof Mob mob) {
			hadNoAi = mob.isNoAi();
			mob.setNoAi(true);
		}
		LAST.put(victim.getUUID(), now);
		hold(victim);
		HELD.add(new Hold(victim, hadNoAi, impact, ticks));
	}

	/** 伤害换算停顿长度：轻 2 tick、重 3 tick、终结 4 tick。0 伤害（位移技）不停顿。 */
	private static int stunTicks(double damage) {
		if (damage <= 0.0) {
			return 0;
		}
		if (damage >= 9.0) {
			return 4;
		}
		if (damage >= 5.0) {
			return 3;
		}
		return 2;
	}

	private static boolean coolingDown(LivingEntity victim, long now) {
		Long last = LAST.get(victim.getUUID());
		return last != null && now - last < VICTIM_COOLDOWN;
	}

	/** 按住：位移清零 + 受击闪白保持。视觉上就是"顿住"的那一瞬间。 */
	private static void hold(LivingEntity victim) {
		victim.setDeltaMovement(Vec3.ZERO);
		victim.hurtTime = HURT_FLASH;
		victim.hurtDuration = HURT_FLASH;
	}

	private static void restore(Hold hold) {
		if (hold.victim instanceof Mob mob && hold.victim.isAlive() && !hold.hadNoAi) {
			mob.setNoAi(false);
		}
	}

	private static void tick(MinecraftServer server) {
		if (!HELD.isEmpty()) {
			Iterator<Hold> iterator = HELD.iterator();
			while (iterator.hasNext()) {
				Hold hold = iterator.next();
				if (!hold.victim.isAlive() || hold.victim.isRemoved()) {
					restore(hold);
					iterator.remove();
					continue;
				}
				hold(hold.victim);
				if (--hold.left <= 0) {
					restore(hold);
					ImpactFeedback.apply(hold.victim, hold.impact);
					iterator.remove();
				}
			}
		}
		if (server.getTickCount() % 200 == 0) {
			expireCooldowns(server);
		}
	}

	/** 冷却表会按受击者 UUID 增长，定期把已经过了冷却窗口的记录清掉。 */
	private static void expireCooldowns(MinecraftServer server) {
		if (LAST.isEmpty()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		if (overworld == null) {
			LAST.clear();
			return;
		}
		long now = overworld.getGameTime();
		LAST.values().removeIf(at -> now - at > COOLDOWN_MEMORY);
	}
}
