package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityRarity;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.npc.enemy.EnemyDefinition;
import com.dushiyineng.npc.enemy.EnemyTable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 数值平衡自测（P0）。
 *
 * <p>只读表和算数，不碰世界、不改玩家。它先把「现在这套数值长什么样」固定成可复现的报表：
 * 同阶/跨阶 TTK、能量可放次数与回能时间、技能整招伤害/费用比、玩家与 E~S 敌人的双向 TTK。
 *
 * <p><b>口径必须写在结果旁边</b>，否则调完数之后没人知道差在哪：
 * <ul>
 *   <li>四维全用初始 20，无装备、无蓄力、无任何状态；</li>
 *   <li>玩家挨打按「评定减伤 → 能量护盾」且<b>假设满能量可挡</b>（所以 TTK 是乐观下界）；</li>
 *   <li>玩家打玩家用同一份 {@link GradeDefense}；玩家打敌人按原版护甲公式（toughness=0），
 *       敌人不吃评定减伤与能量护盾——这正是当前实现的口径；</li>
 *   <li>多段技能按「每段 damage × hit_ticks 段数」算整招伤害；</li>
 *   <li>回能时间含停手 3 秒延迟，不含负荷属性、装备与防御中不回能。</li>
 * </ul>
 *
 * <p>这些矩阵是给人看的。结构性检查只拦「坏了」（NaN、非正、表倒退、空表），
 * 不对平衡目标下断言——目标带由设计决定，等 P1 定了再往这里加阈值。
 */
public final class BalanceAudit {
	private static final int GRADES = AbilityState.MAX_GRADE + 1;
	private static final double REGEN_DELAY_SECONDS = EnergyPool.regenDelayTicks() / 20.0;
	private static final double STANDARD_COST = 50.0;

	/** 固定探针：不随技能表变化，方便改数值后跨版本比较。 */
	private static final Probe[] PROBES = {
			new Probe("12伤/25费", 12.0, 25.0),
			new Probe("26伤/50费", 26.0, 50.0),
	};

	private BalanceAudit() {
	}

	private record Probe(String name, double damage, double cost) {
	}

	private record Ratio(ResourceLocation id, double total, double cost, double ratio) {
	}

	/**
	 * 跑完整报表。
	 *
	 * @return 结构检查通过返回 1，否则 0
	 */
	public static int selftest() {
		boolean ok = true;
		int warnings = 0;
		Dushiyineng.LOGGER.info("[balance] 口径：四维全20、无装备、无蓄力、无状态；护盾按满能量可用估算；"
				+ "玩家打敌人按原版护甲公式(toughness=0)；回能含停手 {} 秒延迟，不含负荷加成", REGEN_DELAY_SECONDS);

		double[] health = new double[GRADES];
		double[] energy = new double[GRADES];
		double[] regen = new double[GRADES];
		double[] damage = new double[GRADES];
		for (int grade = 0; grade < GRADES; grade++) {
			health[grade] = StageStats.maxHealth(grade);
			energy[grade] = StageStats.energyMax(grade);
			regen[grade] = StageStats.regenPer10(grade) / 10.0;
			damage[grade] = StageStats.damageMultiplier(grade);
			if (!positive(health[grade]) || !positive(energy[grade])
					|| !positive(regen[grade]) || !positive(damage[grade])) {
				ok = false;
			}
			if (grade > 0 && (health[grade] < health[grade - 1]
					|| energy[grade] < energy[grade - 1]
					|| regen[grade] < regen[grade - 1]
					|| damage[grade] < damage[grade - 1])) {
				ok = false;
			}
			int casts25 = (int) Math.floor(energy[grade] / PROBES[0].cost());
			int casts50 = (int) Math.floor(energy[grade] / STANDARD_COST);
			double regain50 = STANDARD_COST / regen[grade] + REGEN_DELAY_SECONDS;
			double fullBar = energy[grade] / regen[grade] + REGEN_DELAY_SECONDS;
			Dushiyineng.LOGGER.info(
					"[balance] {} 生命={} 能量={} 回能={}/s 伤害x={} 可放(25/50)={}/{} 回50费={}s 满条={}s",
					label(grade), fmt(health[grade], 0), fmt(energy[grade], 0), fmt(regen[grade], 2),
					fmt(damage[grade], 2), casts25, casts50, fmt(regain50, 1), fmt(fullBar, 1));
		}

		for (Probe probe : PROBES) {
			StringBuilder matrix = new StringBuilder();
			for (int attacker = 0; attacker < GRADES; attacker++) {
				matrix.append(label(attacker)).append('[');
				for (int defender = 0; defender < GRADES; defender++) {
					double perHit = probe.damage() * damage[attacker]
							* (1.0 - GradeDefense.mitigation(defender))
							* (1.0 - GradeDefense.shieldRatio(defender));
					if (!positive(perHit)) {
						ok = false;
					}
					long hits = hits(health[defender], perHit);
					if (hits >= Integer.MAX_VALUE) {
						ok = false;
					}
					matrix.append(hits).append(defender == GRADES - 1 ? "]" : " ");
				}
				if (attacker < GRADES - 1) {
					matrix.append(' ');
				}
			}
			Dushiyineng.LOGGER.info("[balance] TTK({}) 行=攻方,列=守方 E..S，含评定减伤+护盾: {}",
					probe.name(), matrix);
		}

		int hierarchyErrors = auditHierarchy(health, energy, damage);
		if (hierarchyErrors > 0) {
			ok = false;
		}
		warnings = hierarchyErrors;

		boolean prOk = auditPowerRating();
		if (!prOk) {
			ok = false;
		}
		boolean skillsOk = auditSkills();
		boolean enemiesOk = auditEnemies(health, damage);
		if (!skillsOk || !enemiesOk) {
			ok = false;
		}

		Dushiyineng.LOGGER.info("[balance-test] 结构检查={} 等级序错误={}", ok ? "通过" : "失败", warnings);
		return ok ? 1 : 0;
	}

	/**
	 * 等级序检查：E～S 是严格阶梯，高段位必须碾压下位，每一档都要比下一档强。
	 *
	 * <p>这是设计定调（「等级森严」），不是可以随手调的平衡旋钮。原先的三条「告警」
	 * 其实是这条定调的三个侧面，现在改成正向断言：谁把曲线改平，这里直接变红。
	 */
	private static int auditHierarchy(double[] health, double[] energy, double[] damage) {
		int errors = 0;

		// 1) 同阶互殴：段位越高越耐打（严格递增）。
		long[] same = new long[GRADES];
		for (int grade = 0; grade < GRADES; grade++) {
			same[grade] = sameGradeHits(PROBES[0], grade, health, damage);
			if (grade > 0 && same[grade] <= same[grade - 1]) {
				errors++;
				Dushiyineng.LOGGER.error("[balance] 等级序: {} 同阶击次 {} 不大于 {} 的 {}",
						label(grade), same[grade], label(grade - 1), same[grade - 1]);
			}
		}

		// 2) 跨阶：高段位打下位必须更快；差两档及以上要求击次 ≤ 0.6 倍。
		Probe probe = PROBES[0];
		for (int attacker = 1; attacker < GRADES; attacker++) {
			for (int defender = 0; defender < attacker; defender++) {
				long fast = hits(health[defender], perHit(probe, attacker, defender, damage));
				long slow = hits(health[attacker], perHit(probe, defender, attacker, damage));
				if (fast >= slow) {
					errors++;
					Dushiyineng.LOGGER.error("[balance] 等级序: {} 打 {} 要 {} 下，{} 打 {} 也要 {} 下",
							label(attacker), label(defender), fast,
							label(defender), label(attacker), slow);
				} else if (attacker - defender >= 2 && fast > slow * 0.6D) {
					errors++;
					Dushiyineng.LOGGER.error("[balance] 等级序: {} 打 {} 只用 {} 下，{} 打 {} 要 {} 下，差距不足",
							label(attacker), label(defender), fast,
							label(defender), label(attacker), slow);
				}
			}
		}

		// 3) 碾压底线：S 打下位 E 不超过 4 下，且 E 打 S 的击次 ≥ 4 倍。
		long sOnE = hits(health[0], perHit(probe, GRADES - 1, 0, damage));
		long eOnS = hits(health[GRADES - 1], perHit(probe, 0, GRADES - 1, damage));
		if (sOnE > 4L) {
			errors++;
			Dushiyineng.LOGGER.error("[balance] 等级序: S 打 E 要 {} 下，超过 4 下", sOnE);
		}
		if (eOnS < sOnE * 4L) {
			errors++;
			Dushiyineng.LOGGER.error("[balance] 等级序: E 打 S {} 下，不到 S 打 E {} 下的 4 倍", eOnS, sOnE);
		}

		// 4) 能量阶梯：满条可放次数严格递增，且 S 至少是 E 的 3 倍。
		int castsE = (int) Math.floor(energy[0] / STANDARD_COST);
		int castsS = (int) Math.floor(energy[GRADES - 1] / STANDARD_COST);
		for (int grade = 1; grade < GRADES; grade++) {
			if (energy[grade] <= energy[grade - 1]) {
				errors++;
				Dushiyineng.LOGGER.error("[balance] 等级序: {} 的能量 {} 不大于 {} 的 {}",
						label(grade), energy[grade], label(grade - 1), energy[grade - 1]);
			}
		}
		if (castsS < castsE * 3) {
			errors++;
			Dushiyineng.LOGGER.error("[balance] 等级序: 满条可放 E={} 次 S={} 次，不到 3 倍", castsE, castsS);
		}

		// 5) 综合实力（生命 × 伤害 × 能量）每档至少 1.5 倍。
		for (int grade = 1; grade < GRADES; grade++) {
			double previous = health[grade - 1] * damage[grade - 1] * energy[grade - 1];
			double current = health[grade] * damage[grade] * energy[grade];
			if (current < previous * 1.5D) {
				errors++;
				Dushiyineng.LOGGER.error("[balance] 等级序: {} 的综合实力只有 {} 的 {} 倍",
						label(grade), label(grade - 1), fmt(current / previous, 2));
			}
		}

		if (errors == 0) {
			Dushiyineng.LOGGER.info(
					"[balance] 等级序=通过：同阶击次 {}→{}，S 打 E {} 下 / E 打 S {} 下，"
							+ "满条可放 {}→{} 次，综合实力每档 ≥1.5×",
					same[0], same[GRADES - 1], sOnE, eOnS, castsE, castsS);
		}
		return errors;
	}

	/** 指定攻守等级下的每击伤害。 */
	private static double perHit(Probe probe, int attacker, int defender, double[] damage) {
		return probe.damage() * damage[attacker]
				* (1.0D - GradeDefense.mitigation(defender))
				* (1.0D - GradeDefense.shieldRatio(defender));
	}
	/**
	 * 战力 PR 的影子模式验收：每档「白板 → 该档满配」的 PR 跨度。
	 *
	 * <p>目标来自 `intra-grade-power-gap.md` §3.2：S 档 6～8 倍（「顺便打」的数值表达），
	 * 低档不能是断层。这里只读公式、不改任何结算。
	 */
	private static boolean auditPowerRating() {
		boolean ok = true;
		double previous = 0.0D;
		for (int grade = 0; grade < GRADES; grade++) {
			double raw = com.dushiyineng.core.PowerRating.maxRawForGrade(grade);
			double spread = com.dushiyineng.core.PowerRating.spreadForGrade(grade);
			Dushiyineng.LOGGER.info("[balance] PR {} 满配 raw={} PR={} 档内跨度={}×",
					label(grade), fmt(raw, 0), fmt(spread, 2), fmt(spread, 2));
			if (grade > 0 && spread <= previous) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] PR: {} 的档内跨度 {} 不大于 {} 的 {}",
						label(grade), fmt(spread, 2), label(grade - 1), fmt(previous, 2));
			}
			if (grade == 0 && (spread < 2.2D || spread > 2.8D)) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] PR: E 档内跨度 {} 不在 2.2～2.8", fmt(spread, 2));
			}
			if (grade == GRADES - 1 && (spread < 6.0D || spread > 8.0D)) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] PR: S 档内跨度 {} 不在 6～8", fmt(spread, 2));
			}
			previous = spread;
		}
		// 公式自身的不变量：白板 PR 必须正好 1.0，且对 raw 严格单调。
		if (Math.abs(com.dushiyineng.core.PowerRating.ofRaw(0.0D) - 1.0D) > 1.0E-9D) {
			ok = false;
			Dushiyineng.LOGGER.error("[balance] PR: 白板 PR 不等于 1.0");
		}
		double last = 0.0D;
		for (double sample : new double[]{0.0D, 60.0D, 120.0D, 200.0D, 300.0D, 340.0D}) {
			double pr = com.dushiyineng.core.PowerRating.ofRaw(sample);
			if (pr <= last) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] PR: raw={} 的 PR {} 不大于前一个 {}",
						fmt(sample, 0), fmt(pr, 3), fmt(last, 3));
			}
			last = pr;
		}
		// 掌握度上限必须逐档递增、S 档封顶 100。
		for (int grade = 0; grade < GRADES; grade++) {
			double cap = com.dushiyineng.core.AbilityState.masteryCap(grade);
			if (grade > 0 && cap <= com.dushiyineng.core.AbilityState.masteryCap(grade - 1)) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] PR: {} 档掌握度上限 {} 不大于上一档", label(grade), fmt(cap, 0));
			}
		}
		if (Math.abs(com.dushiyineng.core.AbilityState.masteryCap(GRADES - 1)
				- com.dushiyineng.core.AbilityState.MASTERY_MAX) > 1.0E-9D) {
			ok = false;
			Dushiyineng.LOGGER.error("[balance] PR: S 档掌握度上限不是 100");
		}
		return ok;
	}
	private static boolean auditSkills() {
		Map<ResourceLocation, SkillType> skills = SkillTable.get().all();
		if (skills.isEmpty()) {
			Dushiyineng.LOGGER.warn("[balance] 技能表为空");
			return false;
		}

		boolean ok = true;
		List<Ratio> ratios = new ArrayList<>();
		int damageSkills = 0;
		int zeroCost = 0;
		int zeroCostDamage = 0;
		double maxCost = 0.0;
		for (Map.Entry<ResourceLocation, SkillType> entry : skills.entrySet()) {
			SkillType type = entry.getValue();
			if (!Double.isFinite(type.cost()) || !Double.isFinite(type.damage())
					|| type.cost() < 0.0 || type.damage() < 0.0) {
				Dushiyineng.LOGGER.warn("[balance] 技能 {} 有非法费用/伤害", entry.getKey());
				ok = false;
				continue;
			}
			int segments = Math.max(1, type.hitTicks().size());
			double total = type.damage() * segments;
			maxCost = Math.max(maxCost, type.cost());
			if (total > 0.0) {
				damageSkills++;
			}
			if (type.cost() <= 0.0) {
				zeroCost++;
				if (total > 0.0) {
					zeroCostDamage++;
				}
				continue;
			}
			if (total > 0.0) {
				ratios.add(new Ratio(entry.getKey(), total, type.cost(), total / type.cost()));
			}
		}

		ratios.sort(Comparator.comparingDouble(Ratio::ratio));
		if (ratios.isEmpty()) {
			Dushiyineng.LOGGER.warn("[balance] 没有可用于伤害/费用比的技能");
			return false;
		}
		double median = ratios.size() % 2 == 1
				? ratios.get(ratios.size() / 2).ratio()
				: (ratios.get(ratios.size() / 2 - 1).ratio() + ratios.get(ratios.size() / 2).ratio()) / 2.0;
		Ratio lowest = ratios.get(0);
		Ratio highest = ratios.get(ratios.size() - 1);
		Dushiyineng.LOGGER.info(
				"[balance] 技能 n={} 有伤={} 零费={} 零费有伤={} 最贵费={} | 整招伤害/费用 n={} min={}({}) median={} max={}({})",
				skills.size(), damageSkills, zeroCost, zeroCostDamage, fmt(maxCost, 0), ratios.size(),
				fmt(lowest.ratio(), 3), lowest.id().getPath(), fmt(median, 3),
				fmt(highest.ratio(), 3), highest.id().getPath());
		Dushiyineng.LOGGER.info("[balance] 技能比最低: {}", extremes(ratios, true));
		Dushiyineng.LOGGER.info("[balance] 技能比最高: {}", extremes(ratios, false));
		return ok;
	}

	/**
	 * 敌人表：按等阶乘数后的真实面板，以及玩家用 26 伤探针打它需要多少下（原版护甲）。
	 */
	private static boolean auditEnemies(double[] playerHealth, double[] playerDamage) {
		Map<ResourceLocation, EnemyDefinition> enemies = EnemyTable.get().snapshot();
		if (enemies.isEmpty()) {
			Dushiyineng.LOGGER.warn("[balance] 敌人表为空");
			return false;
		}
		boolean ok = true;
		List<Map.Entry<ResourceLocation, EnemyDefinition>> sorted = new ArrayList<>(enemies.entrySet());
		sorted.sort(Comparator
				.comparingInt((Map.Entry<ResourceLocation, EnemyDefinition> e) ->
						e.getValue().rank().ordinal())
				.thenComparing(e -> e.getKey().getPath()));
		double probeDamage = PROBES[PROBES.length - 1].damage();
		// 同阶敌人击杀玩家的击次：按等阶累加，最后检查「越高阶越致命」。
		double[] lethalSum = new double[GRADES];
		int[] lethalCount = new int[GRADES];
		for (Map.Entry<ResourceLocation, EnemyDefinition> entry : sorted) {
			EnemyDefinition enemy = entry.getValue();
			double hp = enemy.scaledHealth();
			double armor = enemy.scaledArmor();
			double attack = enemy.scaledDamage();
			double energy = enemy.scaledEnergy();
			if (!positive(hp) || armor < 0.0 || !positive(attack) || !positive(energy)) {
				ok = false;
			}
			StringBuilder normal = new StringBuilder();
			StringBuilder charged = new StringBuilder();
			for (int playerGrade = 0; playerGrade < GRADES; playerGrade++) {
				double base = probeDamage * playerDamage[playerGrade];
				long hits = hits(hp, afterVanillaArmor(base, armor, 0.0));
				long chargedHits = hits(hp,
						afterVanillaArmor(base * ChargeTier.MAJOR.damageMultiplier(), armor, 0.0));
				if (hits >= Integer.MAX_VALUE || chargedHits >= Integer.MAX_VALUE) {
					ok = false;
				}
				normal.append(label(playerGrade)).append('=').append(hits);
				charged.append(label(playerGrade)).append('=').append(chargedHits);
				if (playerGrade < GRADES - 1) {
					normal.append(' ');
					charged.append(' ');
				}
			}
			int rank = enemy.rank().ordinal();
			double enemyHit = attack * (1.0 - GradeDefense.mitigation(rank))
					* (1.0 - GradeDefense.shieldRatio(rank));
			long enemyHits = hits(playerHealth[rank], enemyHit);
			if (enemyHits >= Integer.MAX_VALUE) {
				ok = false;
			}
			lethalSum[rank] += enemyHits;
			lethalCount[rank]++;
			Dushiyineng.LOGGER.info(
					"[balance] 敌 {} {} 生命={} 护甲={} 伤害={} 能量={} | 玩家26伤击次 {} | 满蓄x{}击次 {} | 同阶普攻击杀玩家={}下",
					entry.getKey().getPath(), enemy.rank().getSerializedName(), fmt(hp, 0), fmt(armor, 1),
					fmt(attack, 1), fmt(energy, 0), normal,
					fmt(ChargeTier.MAJOR.damageMultiplier(), 1), charged, enemyHits);
		}
		// 等级序在敌人侧同样成立：E 级敌人要磨很多下，S 级敌人几下就能打死同阶玩家。
		double[] average = new double[GRADES];
		for (int rank = 0; rank < GRADES; rank++) {
			average[rank] = lethalCount[rank] == 0 ? 0.0D : lethalSum[rank] / lethalCount[rank];
			if (rank > 0 && lethalCount[rank] > 0 && lethalCount[rank - 1] > 0
					&& average[rank] > average[rank - 1]) {
				ok = false;
				Dushiyineng.LOGGER.error("[balance] 等级序: {} 级敌人同阶击杀 {} 下，多于 {} 级的 {} 下",
						label(rank), fmt(average[rank], 1), label(rank - 1), fmt(average[rank - 1], 1));
			}
		}
		StringBuilder lethal = new StringBuilder();
		for (int rank = 0; rank < GRADES; rank++) {
			if (lethalCount[rank] > 0) {
				if (lethal.length() > 0) {
					lethal.append(' ');
				}
				lethal.append(label(rank)).append('=').append(fmt(average[rank], 1));
			}
		}
		Dushiyineng.LOGGER.info("[balance] 敌人同阶击杀玩家（按等阶均值）: {}", lethal);
		if (lethalCount[0] > 0 && average[0] < 10.0D) {
			ok = false;
			Dushiyineng.LOGGER.error("[balance] 等级序: E 级敌人同阶只要 {} 下就打死玩家，太致命",
					fmt(average[0], 1));
		}
		if (lethalCount[GRADES - 1] > 0 && average[GRADES - 1] > 6.0D) {
			ok = false;
			Dushiyineng.LOGGER.error("[balance] 等级序: S 级敌人同阶要 {} 下才打死玩家，不够致命",
					fmt(average[GRADES - 1], 1));
		}
		return ok;
	}

	private static long sameGradeHits(Probe probe, int grade, double[] health, double[] damage) {
		double perHit = probe.damage() * damage[grade]
				* (1.0 - GradeDefense.mitigation(grade))
				* (1.0 - GradeDefense.shieldRatio(grade));
		return hits(health[grade], perHit);
	}

	/** 镜像原版 CombatRules.getDamageAfterAbsorb（toughness 传 0）。只用于报表。 */
	private static double afterVanillaArmor(double damage, double armor, double toughness) {
		double factor = 2.0 + toughness / 4.0;
		double effective = Mth.clamp(armor - damage / factor, armor * 0.2, 20.0);
		return damage * (1.0 - effective / 25.0);
	}

	private static long hits(double health, double perHit) {
		if (!positive(health) || !positive(perHit)) {
			return Integer.MAX_VALUE;
		}
		double raw = Math.ceil(health / perHit);
		if (!Double.isFinite(raw) || raw >= Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		return (long) raw;
	}

	private static String extremes(List<Ratio> ratios, boolean lowest) {
		StringBuilder builder = new StringBuilder();
		int count = Math.min(3, ratios.size());
		for (int i = 0; i < count; i++) {
			Ratio ratio = lowest ? ratios.get(i) : ratios.get(ratios.size() - 1 - i);
			if (i > 0) {
				builder.append(", ");
			}
			builder.append(ratio.id().getPath()).append(' ')
					.append(fmt(ratio.total(), 0)).append('/').append(fmt(ratio.cost(), 0))
					.append('=').append(fmt(ratio.ratio(), 3));
		}
		return builder.toString();
	}

	private static boolean positive(double value) {
		return Double.isFinite(value) && value > 0.0;
	}

	private static String label(int grade) {
		return AbilityRarity.byOrdinal(grade).getSerializedName().toUpperCase(Locale.ROOT);
	}

	private static String fmt(double value, int decimals) {
		return String.format(Locale.ROOT, "%." + decimals + "f", value);
	}
}
