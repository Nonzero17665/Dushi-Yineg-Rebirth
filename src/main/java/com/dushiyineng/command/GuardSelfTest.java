package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.DshDamageTypes;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.core.DshAttachments;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 防御三态的验收：用固定节奏打同一个靶子，逐段记录实际入账伤害。
 *
 * <p>为什么必须实测：减伤是在 {@code actuallyHurt} 里改数值的，任何一处系数写错都不会报错，
 * 只会安静地多减或不少减。这里四个数字对不上，就说明三态有一态是假的。
 */
public final class GuardSelfTest {
	/** 每 12 tick 打一次，避开原版 10 tick 无敌帧。 */
	private static final int STEP = 12;

	private static final List<Run> RUNS = new ArrayList<>();

	private GuardSelfTest() {
	}

	private static final class Run {
		private final ServerLevel level;
		private final Mob target;
		private final Mob attacker;
		private final long startTick;
		private final List<String> results = new ArrayList<>();
		/** 标签 → 实际入账伤害，用来给汇总命令判通过。 */
		private final java.util.Map<String, Double> values = new java.util.HashMap<>();
		private int stage;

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
		Run run = new Run(level, target, attacker, level.getGameTime());
		RUNS.add(run);
		Dushiyineng.LOGGER.info("[guardtest] 开始 目标={} 血量={}", target.getType().toShortString(), target.getHealth());
		return 1;
	}

	public static void tick(MinecraftServer server) {
		if (RUNS.isEmpty()) {
			return;
		}
		Iterator<Run> it = RUNS.iterator();
		while (it.hasNext()) {
			Run run = it.next();
			// 起点与经过时间必须用同一个时钟。世界时间会随存档持续累加，
			// 而 server.getTickCount() 从本次启动算起，混用会让读档后的测试永远差一大截。
			long elapsed = run.level.getGameTime() - run.startTick;
			if (elapsed < (long) run.stage * STEP) {
				continue;
			}
			step(run);
			if (run.target.isRemoved()) {
				it.remove();
			}
		}
	}

	private static void step(Run run) {
		Mob target = run.target;
		Mob attacker = run.attacker;

		switch (run.stage) {
			case 0 -> {
				// 不防御：基准值
				hit(run, "无防御", 10.0F);
			}
			case 1 -> {
				target.setHealth(target.getMaxHealth());
				GuardController.start(run.level, target);
			}
			case 2 -> hit(run, "完美防御", 10.0F);
			case 3 -> hit(run, "普通防御①", 10.0F);
			case 4 -> hit(run, "普通防御②", 10.0F);
			case 5 -> {
				// 高武能量池 + 体力倍率 2.0 后，正常流程不会破防；把体力压到 10 才能测破防。
				EnergyPool energy = target.getAttachedOrCreate(DshAttachments.ENERGY);
				energy.setCurrent(10.0F);
				hit(run, "破防", 10.0F);
			}
			case 6 -> {
				hit(run, "破防后", 10.0F);
				boolean pass = near(run, "无防御", 10.0D) && near(run, "完美防御", 0.8D)
						&& near(run, "普通防御①", 4.0D) && near(run, "普通防御②", 4.0D)
						&& near(run, "破防", 10.0D) && near(run, "破防后", 10.0D);
				SelfTestResults.record("guard", pass);
				Dushiyineng.LOGGER.info("[guardtest] 结果 {} | {}", run.results,
						pass ? "通过" : "失败");
				target.discard();
				attacker.discard();
			}
			default -> {
				target.discard();
				attacker.discard();
			}
		}
		run.stage++;
	}

	/**
	 * 打一次并记录实际入账伤害。
	 *
	 * <p>用带 {@code bypasses_cooldown} 的技能伤害类型，而不是原版 mobAttack —— 测试场地里的实体
	 * 不在 ticking chunk 中，{@code invulnerableTime} 不衰减，用原版伤害源会出现"只有第一次打得中"，
	 * 那会把减伤测试错判成 100% 免伤。
	 */
	private static void hit(Run run, String label, float amount) {
		Mob target = run.target;
		float before = target.getHealth();
		target.hurt(DshDamageTypes.skillImpact(run.level, run.attacker), amount);
		float delta = before - target.getHealth();
		run.results.add(label + "=" + String.format("%.2f", delta));
		run.values.put(label, (double) delta);
	}

	private static boolean near(Run run, String label, double expected) {
		Double value = run.values.get(label);
		return value != null && Math.abs(value - expected) < 0.01D;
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
