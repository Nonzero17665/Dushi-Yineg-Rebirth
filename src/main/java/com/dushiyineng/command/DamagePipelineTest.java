package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.core.DshAttachments;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 入伤钩子的时序验收：被原版忽略的伤害（无敌帧）不能扣格挡能量，也不能改血量。
 *
 * <p>为什么用格挡而不是评定减伤：评定减伤只对 ServerPlayer 生效，服务端自测没有玩家；
 * 格挡对任意 LivingEntity 生效，同样在 {@code actuallyHurt} 里被改写，能验证钩子位置。
 *
 * <p>为什么必须等 30 tick：格挡开头 20 tick（加装备最多 6 tick）是完美防御，不扣能量；
 * 等过窗口后才是普通防御，才有可观测的扣能。
 */
public final class DamagePipelineTest {
	/** 等过完美防御窗口（20 + 装备最多 6）再动手。 */
	private static final int WAIT_TICKS = 30;

	private static final List<Run> RUNS = new ArrayList<>();

	private DamagePipelineTest() {
	}

	private static final class Run {
		private final ServerLevel level;
		private final Mob target;
		private final Mob attacker;
		private final long startTick;

		private Run(ServerLevel level, Mob target, Mob attacker, long startTick) {
			this.level = level;
			this.target = target;
			this.attacker = attacker;
			this.startTick = startTick;
		}
	}

	public static int start(ServerLevel level, Vec3 origin) {
		Mob target = spawn(level, EntityType.IRON_GOLEM, origin);
		Mob attacker = spawn(level, EntityType.ZOMBIE, origin.add(1.5, 0.0, 0.0));
		if (target == null || attacker == null) {
			return 0;
		}
		EnergyPool energy = target.getAttachedOrCreate(DshAttachments.ENERGY);
		energy.setMax(100.0F);
		energy.setCurrent(100.0F);
		GuardController.start(level, target);
		RUNS.add(new Run(level, target, attacker, level.getGameTime()));
		Dushiyineng.LOGGER.info("[damagetest] 开始：等过完美防御窗口后，同一 tick 连打两下（无 bypasses_cooldown）");
		return 1;
	}

	public static void tick(MinecraftServer server) {
		if (RUNS.isEmpty()) {
			return;
		}
		Iterator<Run> iterator = RUNS.iterator();
		while (iterator.hasNext()) {
			Run run = iterator.next();
			if (run.level.getGameTime() - run.startTick < WAIT_TICKS) {
				continue;
			}
			EnergyPool energy = run.target.getAttachedOrCreate(DshAttachments.ENERGY);
			float energyBefore = energy.current();
			float healthBefore = run.target.getHealth();
			DamageSource source = run.level.damageSources().mobAttack(run.attacker);

			boolean first = run.target.hurt(source, 10.0F);
			float energyAfterFirst = energy.current();
			float healthAfterFirst = run.target.getHealth();
			boolean second = run.target.hurt(source, 10.0F);
			float energyAfterSecond = energy.current();
			float healthAfterSecond = run.target.getHealth();

			float spentFirst = energyBefore - energyAfterFirst;
			float spentSecond = energyAfterFirst - energyAfterSecond;
			float damageFirst = healthBefore - healthAfterFirst;
			float damageSecond = healthAfterFirst - healthAfterSecond;
			boolean pass = first && !second
					&& Math.abs(spentFirst - 20.0F) < 0.01F
					&& Math.abs(spentSecond) < 0.01F
					&& Math.abs(damageFirst - 4.0F) < 0.01F
					&& Math.abs(damageSecond) < 0.01F;

			Dushiyineng.LOGGER.info(
					"[damagetest] 普通防御第一下={} 扣能={} 掉血={} | 无敌帧内第二下={} 扣能={} 掉血={} | {}",
					first, spentFirst, damageFirst, second, spentSecond, damageSecond, pass ? "通过" : "失败");
			SelfTestResults.record("damage", pass);
			GuardController.stop(run.target);
			run.target.discard();
			run.attacker.discard();
			iterator.remove();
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
