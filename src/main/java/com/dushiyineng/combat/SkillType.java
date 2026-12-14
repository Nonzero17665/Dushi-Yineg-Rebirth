package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

/**
 * 一个技能的全部定义。数据包驱动，改 JSON 不需要重编译。
 *
 * <p>id 由数据包文件路径决定（{@code data/<命名空间>/skill/<id>.json}），不写在 JSON 里。
 *
 * <p>时序单位是 tick（20 tick = 1 秒）。命中帧由 windup 决定，动画片段只是表现——
 * 两者通过 {@code animations} 关联，但判定不依赖动画是否已加载。
 *
 * <p>{@code animations} 是一组候选动作，服务端每次起手随机挑一个再广播。
 * 轻击/重击靠这个集合避免每一下都长同一张脸；只写一个就是固定动作。
 *
 * <p>{@code cooldown} 是<b>收招结束后</b>的额外冷却 tick，不是总时长。默认 6。
 * 重击写得更长，轻击写得短，连击最长。
 *
 * <p>{@code hit_ticks} 是命中窗口内的伤害 tick，默认 {@code [0]}（只结算一次）。
 * 连击类技能可以写 {@code [0, 4, 8]} 在一段动作里打三下，{@code damage} 是<b>每一下</b>的伤害。
 *
 * <p>{@code hitstop} 控制命中停顿长度（0 = 关闭，最多 6 tick）；{@code fx} 只决定音色与客户端的家族外观，
 * 不影响判定；{@code effects} 挂原版状态效果。
 *
 * <p>刻意不含任何"战力"字段：同一个技能可以被多类本源学会，但每类本源用自己的计量扣费，
 * 换算是不存在的。
 */
public record SkillType(
		int windup,
		int impactWindow,
		int recovery,
		SkillShape shape,
		double range,
		double angle,
		double damage,
		int hitStopTicks,
		double cost,
		int cooldown,
		double knockback,
		double launch,
		SkillFx fx,
			List<Integer> hitTicks,
			List<ResourceLocation> animations,
			Map<WeaponStyle, List<ResourceLocation>> weaponAnimations,
			SkillMotion motion,
			SkillDestruction destruction,
			int iframeTicks,
			boolean domain,
			boolean haste,
			int stopTicks,
			boolean dodge,
			boolean gravityWell,
			boolean gravityCollapse,
			int gravityTicks,
			boolean sonicMark,
			boolean sonicBurst,
			boolean shadowField,
			@Nullable ResourceLocation next,
			SkillEffectPack effects
	) {
	// 可选的一堆扩展：动作（空手 + 持械）、位移、破坏、hitstop。
	// 这五组 JSON 键由一个扁平 MapCodec 一起读写 —— RecordCodecBuilder.group 最多 16 个字段，
	// 拆成四个独立字段必定超限，所以只能并成一个分组。
	private record Extras(List<ResourceLocation> unarmed, Map<WeaponStyle, List<ResourceLocation>> byWeapon,
			SkillMotion motion, SkillDestruction destruction, int iframe, boolean domain, boolean haste,
			int stopTicks, boolean dodge, boolean gravityWell, boolean gravityCollapse,
			int gravityTicks, boolean sonicMark, boolean sonicBurst, boolean shadowField, int hitstop) {
		private static final MapCodec<Extras> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				ResourceLocation.CODEC.listOf().optionalFieldOf("animations", List.of())
						.forGetter(Extras::unarmed),
				Codec.unboundedMap(WeaponStyle.CODEC, ResourceLocation.CODEC.listOf())
						.optionalFieldOf("weapon_animations", Map.of()).forGetter(Extras::byWeapon),
				SkillMotion.CODEC.optionalFieldOf("motion", SkillMotion.NONE).forGetter(Extras::motion),
				SkillDestruction.CODEC.optionalFieldOf("destruction", SkillDestruction.EMPTY)
						.forGetter(Extras::destruction),
				// 无敌帧 tick：闪避类技能用，0 就是普通技能
				Codec.intRange(0, 100).optionalFieldOf("iframe", 0).forGetter(Extras::iframe),
				// 领域开关：极速者的「时缓」这类对世界生效的持续状态
				Codec.BOOL.optionalFieldOf("domain", false).forGetter(Extras::domain),
				// 自身加速开关：极速者的「加速」，只改自己的移速
				Codec.BOOL.optionalFieldOf("haste", false).forGetter(Extras::haste),
				// 时停持续 tick：极速者的大招，>0 时起手触发一次限时完全冻结
				Codec.intRange(0, 200).optionalFieldOf("stop_ticks", 0).forGetter(Extras::stopTicks),
				// 被动闪避开关：开/关由起手切换，真正触发在挨打时
				Codec.BOOL.optionalFieldOf("dodge", false).forGetter(Extras::dodge),
				// 重力井：开关型持续引力场，半径取 range
				Codec.BOOL.optionalFieldOf("gravity_well", false).forGetter(Extras::gravityWell),
				// 事件视界：限时坍缩，持续 tick 取 gravity_ticks，半径取 range
				Codec.BOOL.optionalFieldOf("gravity_collapse", false).forGetter(Extras::gravityCollapse),
				Codec.intRange(0, 100).optionalFieldOf("gravity_ticks", 0).forGetter(Extras::gravityTicks),
				// 共振标记：命中时给目标叠一层标记
				Codec.BOOL.optionalFieldOf("sonic_mark", false).forGetter(Extras::sonicMark),
				// 共振爆破：起手引爆半径内所有标记
				Codec.BOOL.optionalFieldOf("sonic_burst", false).forGetter(Extras::sonicBurst),
				// 暗域：开关型 debuff 领域，半径取 range
				Codec.BOOL.optionalFieldOf("shadow_domain", false).forGetter(Extras::shadowField),
				Codec.intRange(0, 6).optionalFieldOf("hitstop", 0).forGetter(Extras::hitstop)
		).apply(instance, Extras::new));
	}

	public static final Codec<SkillType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 100).fieldOf("windup").forGetter(SkillType::windup),
			Codec.intRange(1, 100).fieldOf("impact_window").forGetter(SkillType::impactWindow),
			Codec.intRange(0, 100).fieldOf("recovery").forGetter(SkillType::recovery),
			SkillShape.CODEC.optionalFieldOf("shape", SkillShape.FORWARD_BOX).forGetter(SkillType::shape),
		Codec.doubleRange(0.5, 32.0).optionalFieldOf("range", 3.0).forGetter(SkillType::range),
		Codec.doubleRange(1.0, 360.0).optionalFieldOf("angle", 90.0).forGetter(SkillType::angle),
		Codec.doubleRange(0.0, 200.0).optionalFieldOf("damage", 2.0).forGetter(SkillType::damage),
		Codec.doubleRange(0.0, 1000.0).optionalFieldOf("cost", 0.0).forGetter(SkillType::cost),
			Codec.intRange(0, 600).optionalFieldOf("cooldown", 6).forGetter(SkillType::cooldown),
			// <0 表示沿用"按伤害推导"的旧公式；>=0 是精确的水平击退强度。
			Codec.DOUBLE.optionalFieldOf("knockback", -1.0).forGetter(SkillType::knockback),
			// 竖直初速度（格/tick）。玩家跳跃初速约 0.42，0.6 以上就是明显击飞。
			Codec.doubleRange(0.0, 2.0).optionalFieldOf("launch", 0.0).forGetter(SkillType::launch),
			// 表现预设：粒子与音色。只影响"看起来/听起来"，不影响判定。
			SkillFx.CODEC.optionalFieldOf("fx", SkillFx.NONE).forGetter(SkillType::fx),
			Codec.INT.listOf().optionalFieldOf("hit_ticks", List.of(0)).forGetter(SkillType::hitTicks),
			Extras.MAP_CODEC.forGetter(skill -> new Extras(skill.animations(), skill.weaponAnimations(),
					skill.motion(), skill.destruction(), skill.iframeTicks(), skill.domain(), skill.haste(),
					skill.stopTicks(), skill.dodge(), skill.gravityWell(), skill.gravityCollapse(),
					skill.gravityTicks(), skill.sonicMark(), skill.sonicBurst(), skill.shadowField(),
					skill.hitStopTicks())),
			ResourceLocation.CODEC.optionalFieldOf("next")
					.forGetter(s -> Optional.ofNullable(s.next())),
			SkillEffectPack.CODEC.optionalFieldOf("effects", SkillEffectPack.EMPTY)
					.forGetter(SkillType::effects)
	).apply(instance, (windup, impact, recovery, shape, range, angle, damage, cost, cooldown,
			knockback, launch, fx, hitTicks, extras, next, effects) -> new SkillType(
			windup, impact, recovery, shape, range, angle, damage, extras.hitstop(), cost, cooldown,
			knockback, launch, fx, hitTicks, extras.unarmed(), extras.byWeapon(),
			extras.motion(), extras.destruction(), extras.iframe(), extras.domain(), extras.haste(),
			extras.stopTicks(), extras.dodge(), extras.gravityWell(), extras.gravityCollapse(),
			extras.gravityTicks(), extras.sonicMark(), extras.sonicBurst(), extras.shadowField(),
			next.orElse(null), effects)));
	public SkillType {
		if (windup + impactWindow + recovery <= 0) {
			throw new IllegalArgumentException("技能总时长为零");
		}
		if (cooldown < 0) {
			throw new IllegalArgumentException("cooldown 不能为负");
		}
		if (hitStopTicks < 0 || hitStopTicks > 6) {
			throw new IllegalArgumentException("hitstop 必须在 0～6 tick 之间");
		}
		hitTicks = List.copyOf(hitTicks);
		if (hitTicks.isEmpty()) {
			throw new IllegalArgumentException("hit_ticks 不能为空");
		}
		for (int tick : hitTicks) {
			if (tick < 0 || tick >= impactWindow) {
				throw new IllegalArgumentException("hit_ticks 越界: " + tick + "（命中窗口 " + impactWindow + "）");
			}
		}
		animations = List.copyOf(new LinkedHashSet<>(animations));
		Map<WeaponStyle, List<ResourceLocation>> weapons = new LinkedHashMap<>();
		weaponAnimations.forEach((style, list) -> {
			if (style != null && list != null && !list.isEmpty()) {
				weapons.put(style, List.copyOf(new LinkedHashSet<>(list)));
			}
		});
		weaponAnimations = Map.copyOf(weapons);
		motion = motion == null ? SkillMotion.NONE : motion;
		destruction = destruction == null ? SkillDestruction.EMPTY : destruction;
		iframeTicks = Math.max(0, iframeTicks);
		fx = fx == null ? SkillFx.NONE : fx;
		effects = effects == null ? SkillEffectPack.EMPTY : effects;
	}

	/** 总帧数。 */
	public int total() {
		return windup + impactWindow + recovery;
	}

	/** 当前 tick 所处的阶段。 */
	public SkillPhase phaseAt(int tick) {
		if (tick < 0 || tick >= total()) {
			return SkillPhase.IDLE;
		}
		if (tick < windup) {
			return SkillPhase.WINDUP;
		}
		if (tick < windup + impactWindow) {
			return SkillPhase.IMPACT;
		}
		return SkillPhase.RECOVERY;
	}

	/**
	 * 收招末段的取消窗口（tick 数）。
	 *
	 * <p>只允许同层级技能接续，避免"取消收招"变成免费取消全部后摇。
	 */
	public int cancelWindow() {
		return Math.min(4, recovery);
	}

	public boolean inCancelWindow(int tick) {
		return recovery > 0 && tick >= total() - cancelWindow() && tick < total();
	}

	/** 当前命中窗口 tick 是否结算一次伤害。连击就是命中窗口里的多个 tick。 */
	public boolean isHitTick(int tick) {
		return hitTicks.contains(tick);
	}

	/** 从候选动作里随机挑一个。服务端选，保证同一场战斗所有玩家看到同一帧。 */
	@Nullable
	public ResourceLocation pickAnimation(WeaponStyle style, RandomSource random) {
		List<ResourceLocation> candidates = weaponAnimations.get(style);
		if (candidates == null || candidates.isEmpty()) {
			candidates = animations;
		}
		if (candidates.isEmpty()) {
			return null;
		}
		return candidates.get(random.nextInt(candidates.size()));
	}

	/** 空手/未指定武器时的候选。保留给只关心"有没有动作"的调用方（自测、面板）。 */
	@Nullable
	public ResourceLocation pickAnimation(RandomSource random) {
		return pickAnimation(WeaponStyle.UNARMED, random);
	}

	/**
	 * 是否顺发：按下就出，不进蓄力通道。
	 *
	 * <p>闪避（有无敌帧）和跳跃/瞬移类位移都是顺发 —— 按住蓄力再松手意味着
	 * 挨打的时候还要"等松手"，闪避就失去意义了。
	 */
	public boolean isInstant() {
		return iframeTicks > 0
				|| motion.type() == SkillMotion.MotionType.LEAP
				|| motion.type() == SkillMotion.MotionType.TELEPORT;
	}

	/** 是否为旋身类技能（横扫一周）。 */
	public boolean isSpin() {
		return angle >= 180.0;
	}

}
