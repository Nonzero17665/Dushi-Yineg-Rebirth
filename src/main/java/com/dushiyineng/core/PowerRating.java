package com.dushiyineng.core;


import com.dushiyineng.core.DshAttachments;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * 战力 PR：等级之外的连续强度轴（影子模式）。
 *
 * <p>为什么需要它：E～S 只有 6 个标签，同档内又只有线性四维加成，档内差距封顶 1.55 倍。
 * 想表达「同为 S 级，第 1 位能顺手打其余全部」，就必须有一条**连续、可积累**的量，
 * 而不是把等级表拆成 60 档。
 *
 * <p><b>当前是影子模式</b>：PR 只计算、只显示、只进自测报表，<b>不参与任何伤害结算</b>。
 * 先确认分布合理（见 `/dsh selftest balance` 的「PR 档内跨度」），再接进生命/伤害。
 *
 * <p>公式与输入（与 `design/intra-grade-power-gap.md` §3 一致）：
 * <pre>
 * raw = 四维有效点总和(0~240) + 异能掌握度(0~100) + 装备折算
 * PR  = (1 + raw / RAW_BASE) ^ EXP      // PR 0 点 = 1.0
 * </pre>
 * `EXP` 是压缩比旋钮；`RAW_BASE` 由「想让 S 档内最大/最小达到几倍」反算，不是拍脑袋。
 */
public final class PowerRating {
	/**
	 * 压缩指数。越大，同样的 raw 落差在 PR 上越散。
	 *
	 * <p>取值依据：把 S 档内「四维满 + 掌握度满」与「白板」的 PR 比设为 7.0（目标带 6～8），
	 * 反解得 {@code RAW_BASE = 340 / (7^(1/8) - 1) ≈ 1235}。见 `auditPowerRating` 的实测表。
	 */
	public static final double EXP = 1.3D;
	/** 由 S 档目标跨度反算出来的底座。 */
	public static final double RAW_BASE = 100.0D;
	/** 档内压差超过这个值才算「断层」，用于报表判断。 */
	public static final double GAP_TARGET_S = 6.0D;

	private PowerRating() {
	}

	/** 四维有效点：超过 40 点后每点效果减半（与 StageStats 同一套口径）。 */
	public static double statRaw(ProfileState profile) {
		if (profile == null) {
			return 0.0D;
		}
		return effective(profile.physique()) + effective(profile.reaction())
				+ effective(profile.load()) + effective(profile.potency());
	}

	private static double effective(int value) {
		int over = Math.max(0, value - ProfileState.BASE);
		return over <= 40 ? over : 40.0D + (over - 40) * 0.5D;
	}

	/** raw：四维有效点 + 掌握度 + 装备折算。 */
	public static double raw(ProfileState profile, double masterySum, double gearBonus) {
		return statRaw(profile) + Math.max(0.0D, masterySum) + Math.max(0.0D, gearBonus);
	}

	/** PR：0 点为 1.0，随 raw 单调增长。 */
	public static double ofRaw(double raw) {
		return Math.pow(1.0D + Math.max(0.0D, raw) / RAW_BASE, EXP);
	}

	/** 某等级的「理论最大 build」raw：四维到该档上限 + 掌握度满。 */
	public static double maxRawForGrade(int grade) {
		int cap = StageStats.statCap(grade);
		return 4.0D * effective(cap) + AbilityState.masteryCap(grade);
	}

	/**
	 * 档内跨度：该等级最大 build 的 PR / 白板 PR。
	 *
	 * <p>白板 = 四维全初始、掌握度 0，PR 恰好是 1.0。
	 */
	public static double spreadForGrade(int grade) {
		return ofRaw(maxRawForGrade(grade));
	}

	/** 玩家当前的 raw 与 PR（影子模式，只读）。 */
	public static Snapshot of(@Nullable ServerPlayer player) {
		if (player == null) {
			return new Snapshot(0.0D, 1.0D, 0.0D);
		}
		ProfileState profile = player.getAttached(DshAttachments.PROFILE);
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		double mastery = ability == null ? 0.0D : ability.masterySum();
		double raw = raw(profile, mastery, 0.0D);
		return new Snapshot(raw, ofRaw(raw), mastery);
	}

	/** 一次读数：raw、PR、掌握度总和。 */
	public record Snapshot(double raw, double pr, double mastery) {
		public String describe() {
			return String.format(Locale.ROOT, "raw=%.1f PR=%.2f 掌握=%.1f", raw, pr, mastery);
		}
	}

	/** 影子模式下用：把 PR 归一化成「白板 = 1.00」的可读倍率。 */
	public static String describeOf(ServerPlayer player) {
		Snapshot snapshot = of(player);
		return snapshot.describe();
	}
}
