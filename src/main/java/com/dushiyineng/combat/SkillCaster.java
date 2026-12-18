package com.dushiyineng.combat;

import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DevelopmentService;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.gear.GearService;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 技能通道的入口与推进器。
 *
 * <p>它与原版战斗完全并行：不接管左键、不改攻速、不挂原版伤害事件。
 * 技能只在服务端结算，客户端收到的只有"开始播这段动作"和"这段结束了"两个包。
 */
public final class SkillCaster {
	/** 动作同步的广播半径。 */
	private static final double BROADCAST_RANGE = 64.0;

	/** 正在施法的实体。只放活跃者，空表即零开销。 */
	private static final Map<UUID, LivingEntity> ACTIVE = new ConcurrentHashMap<>();

	/** 当前这段动作用的阶段/四维/蓄力修正；链式接续会重新计算，蓄力档位重置为 NONE。 */
	private static final Map<UUID, CastContext> ACTIVE_CONTEXT = new ConcurrentHashMap<>();

	/** 伤害、击退、上挑倍率与射程加成，起手时算一次，命中帧直接用。 */
	private record CastContext(double damageMultiplier, double knockbackMultiplier,
			double launchMultiplier, int rangeBonus) {
	}

	private static final CastContext DEFAULT_CONTEXT = new CastContext(1.0, 1.0, 1.0, 0);

	/** 提前按下的接续意图。玩家在起手/命中段就按下，到取消窗口自动接上。 */
	private static final Map<UUID, Queued> QUEUED = new ConcurrentHashMap<>();

	/** 输入缓冲有效期。太短则按键在取消窗口前过期，太长则松手后还会接出一段。 */
	private static final int BUFFER_TICKS = 16;

	private record Queued(ResourceLocation skill, long deadline) {
	}

	private SkillCaster() {
	}

	@Nullable
	private static ProfileState profileOf(LivingEntity caster) {
		return caster.getAttached(DshAttachments.PROFILE);
	}

	/** 玩家吃个人评定；E～S 敌人吃自己的等阶；普通生物保持基础值。 */
	private static int stageGrade(LivingEntity caster) {
		if (caster instanceof SkillGradeProvider provider) {
			return provider.skillGrade();
		}
		AbilityState ability = caster.getAttached(DshAttachments.ABILITY);
		return ability != null && ability.isAwakened() && caster instanceof ServerPlayer ? ability.grade() : -1;
	}

	/** 供 AI 预判对手射程：与 contextFor 共用同一个等阶来源。 */
	public static int stageGradeOf(LivingEntity caster) {
		return stageGrade(caster);
	}

	static float costFor(LivingEntity caster, SkillType type, ChargeTier tier) {
		ProfileState profile = profileOf(caster);
		double factor = profile == null ? 1.0 : StageStats.costFactor(profile);
		return (float) (type.cost() * tier.costMultiplier() * factor
				* GearService.costMultiplier(caster) * DevelopmentService.costMultiplier(caster));
	}

	private static CastContext contextFor(LivingEntity caster, ChargeTier tier) {
		ProfileState profile = profileOf(caster);
		int grade = stageGrade(caster);
		double stageDamage = grade >= 0 ? StageStats.damageMultiplier(grade) : 1.0;
		double potencyDamage = profile == null ? 1.0 : StageStats.damageFactor(profile);
		double potencyKnockback = profile == null ? 1.0 : StageStats.knockbackFactor(profile);
		return new CastContext(
				stageDamage * potencyDamage * tier.damageMultiplier()
						* GearService.skillMultiplier(caster) * DevelopmentService.damageMultiplier(caster),
				potencyKnockback * tier.knockbackMultiplier(),
				potencyKnockback * tier.launchMultiplier(),
				grade >= 0 ? StageStats.rangeBonus(grade) : 0);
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
		// 非蓄力通道的施法（命令/旧入口/链式）要先把蓄力姿态收掉。
		ChargeController.cancel(level, caster);
		clearIfStale(caster, state);

		if (!state.isIdle()) {
			SkillType current = SkillTable.get().get(state.skillId());
			if (current == null) {
				state.stop();
			} else if (current.next() == null) {
				// 末段：收招期间不接受任何接续。
				return false;
			} else if (state.onCooldown(current.next(), level.getGameTime())) {
				// 下一段自己还在冷却时，不接也不缓存。
				return false;
			} else if (current.inCancelWindow(state.tick())) {
				QUEUED.remove(caster.getUUID());
				startSegment(level, caster, state, current.next(), ChargeTier.NONE);
				return true;
			} else {
				QUEUED.put(caster.getUUID(), new Queued(current.next(), level.getGameTime() + BUFFER_TICKS));
				return true;
			}
		}

		// 每条技能独立冷却：轻击没好只挡轻击，不挡重击/连击。
		if (state.onCooldown(id, level.getGameTime())) {
			return false;
		}
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(costFor(caster, type, ChargeTier.NONE))) {
			// 能量不足：拒绝起手，而不是欠费施法。
			return false;
		}
		// 起手即放下防御：一手举盾一手出拳会让三态判定失去意义。
		GuardController.stop(caster);
		return startSegment(level, caster, state, id, ChargeTier.NONE);
	}

	/**
	 * 蓄力释放。档位放大伤害/消耗/击退/上挑；其余校验与普通起手一致。
	 * 只对伤害技能开放 —— 治疗/位移类没有可放大的战斗数值。
	 */
	public static boolean castCharged(ServerLevel level, LivingEntity caster, ResourceLocation id, ChargeTier tier) {
		SkillType type = SkillTable.get().get(id);
		if (type == null || type.damage() <= 0.0) {
			return false;
		}
		LoadoutState loadout = caster.getAttached(DshAttachments.LOADOUT);
		if (loadout != null && !loadout.knows(id)) {
			return false;
		}
		CombatState state = caster.getAttachedOrCreate(DshAttachments.COMBAT);
		clearIfStale(caster, state);
		if (!state.isIdle() || state.onCooldown(id, level.getGameTime())) {
			return false;
		}
		float cost = costFor(caster, type, tier);
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(cost)) {
			return false;
		}
		GuardController.stop(caster);
		return startSegment(level, caster, state, id, tier);
	}

	/** 起手或接续一段。扣费在这里做，链式接续与独立起手走同一条扣费路径。 */
	private static boolean startSegment(ServerLevel level, LivingEntity caster, CombatState state,
			ResourceLocation id, ChargeTier tier) {
		SkillType type = SkillTable.get().get(id);
		if (type == null) {
			return false;
		}
		if (state.onCooldown(id, level.getGameTime())) {
			return false;
		}
		float cost = costFor(caster, type, tier);
		EnergyPool energy = caster.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.spend(cost, level.getGameTime())) {
			return false;
		}
		// 起手自带的状态（硬化抗性、疾风速度等）。效果只挂给自己，不需要额外同步。
		SkillEffectApplier.applySelf(caster, type.effects().self());
		type.fx().cast(level, caster);
		// 委托进度：技能成功起手后计数（链式接续的每一段也算一次）
		if (caster instanceof ServerPlayer questPlayer) {
			com.dushiyineng.quest.QuestService.onSkillUsed(questPlayer, id);
			// 社会观感：在城区公开用异能会被记录。荒野里放开打是允许的，所以判定放在服务层。
			com.dushiyineng.core.WantedService.onPublicCast(level, questPlayer, type);
		}
		// 表现事件紧跟音效：客户端收到才开始画蓄势，出手时再补第二包。
		SkillFxBroadcast.cast(level, caster, id, type);
		// 无敌帧：闪避类技能起手就生效，覆盖整段动作
		DodgeState.grant(caster, type.iframeTicks());
		// 领域类技能：起手即切换（开 → 关，关 → 开），维持靠能量，不占命中逻辑
		if (type.domain()) {
			if (caster instanceof ServerPlayer player) {
				TimeDomain.toggle(level, player);
			}
		}
		// 加速类技能：同样起手即切换，只改自己的移速
		if (type.haste()) {
			if (caster instanceof ServerPlayer player) {
				TimeDomain.toggleHaste(level, player);
			}
		}
		// 时停：起手触发一次限时完全冻结，不属于持续开关，结束后自己恢复
		if (type.stopTicks() > 0) {
			if (caster instanceof ServerPlayer player) {
				TimeDomain.triggerStop(level, player, type.stopTicks(), id, type);
			}
		}
		// 被动闪避：起手只切换开/关，真正触发在挨打时
		if (type.dodge()) {
			if (caster instanceof ServerPlayer player) {
				SpeedsterDodge.toggle(player);
			}
		}
		// 重力井：开关型持续引力场；事件视界：限时坍缩
		if (type.gravityWell()) {
			if (caster instanceof ServerPlayer player) {
				GravityField.toggleWell(level, player, type, id);
			}
		}
		if (type.gravityCollapse()) {
			if (caster instanceof ServerPlayer player) {
				GravityField.triggerCollapse(level, player, type, id);
			}
		}
		// 共振爆破：起手引爆以自己为圆心、射程内的所有标记
		if (type.sonicBurst()) {
			if (caster instanceof ServerPlayer player) {
				ResonanceMark.detonate(level, player, type, id);
			}
		}
		// 暗域：开关型 debuff 领域
		if (type.shadowField()) {
			if (caster instanceof ServerPlayer player) {
				ShadowField.toggle(level, player, type, id);
			}
		}
		// 矢量操作：两张常驻矢量场（偏移 / 反射）按技能 id 触发，不额外占 SkillType 字段，
		// 与空间系 swap / 空间域同一套写法。见 VectorFieldService。
		if (caster instanceof ServerPlayer vectorPlayer) {
			if (VectorFieldService.DEVIATION_SKILL.equals(id)) {
				VectorFieldService.toggleDeviation(level, vectorPlayer, type, id);
			} else if (VectorFieldService.REFLECTION_SKILL.equals(id)) {
				VectorFieldService.toggleReflection(level, vectorPlayer, type, id);
			}
		}
		// 空间系：换位与空间域按技能 id 触发，不额外占数据字段
		if (caster instanceof ServerPlayer player) {
			if (SpatialSkills.SWAP.equals(id)) {
				SpatialSkills.swap(level, player, id, type);
			} else if (SpatialSkills.DOMAIN.equals(id)) {
				SpatialField.toggle(level, player, type, id);
			}
		}
		// 位移：写在 during=windup 的技能在起手瞬间就动（先贴上去再出手）
		if (type.motion().active() && type.motion().atWindup()) {
			MotionController.start(level, caster, type.motion(), id, type);
		}
		// 成长只给玩家；世界生物用同一套起手路径但不吃个人评定。
		AwakeningService.onSkillUsed(caster, cost);
		ProfileState profile = profileOf(caster);
		double cooldownFactor = profile == null ? 1.0 : StageStats.cooldownFactor(profile);
		int cooldown = (int) Math.round(type.cooldown() * cooldownFactor
								* GearService.cooldownMultiplier(caster)
								* DevelopmentService.cooldownMultiplier(caster, id));
		state.start(id);
		// 试炼记分：链式接续与独立起手都走这里，连段统计只需要一个入口。
		com.dushiyineng.trial.TrialService.onSkillStart(caster);
		state.setCooldown(id, level.getGameTime() + type.total() + cooldown);
		CastContext context = contextFor(caster, tier);
		ACTIVE.put(caster.getUUID(), caster);
		ACTIVE_CONTEXT.put(caster.getUUID(), context);
		// 动作变体在服务端随机挑选：同一次出手，附近所有玩家看到的是同一帧。
		// 手持武器决定从哪一组候选里挑 —— 空手是拳法，持刃是挥砍，持柄是刺击。
		broadcast(level, caster, new DshNetworking.SkillStartPayload(
				caster.getId(), id, type.total(), type.total() + cooldown,
				type.pickAnimation(WeaponStyle.of(caster.getMainHandItem()), level.getRandom())));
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

	/**
	 * 如果状态非 idle 但实体不在活跃施法者表里，说明这是上次退出/重启残留的动作。
	 * 不清掉的话，所有施法都会因为"正在施法"被拒绝。
	 */
	public static void clearIfStale(LivingEntity entity, CombatState state) {
		if (state != null && !state.isIdle() && !ACTIVE.containsKey(entity.getUUID())) {
			state.stop();
		}
	}

	/**
	 * 上线时清掉上次退出残留的动作。冷却保留，动作本身不应该跨存档继续。
	 * 双保险：即使数据包把 skill/tick 读进来了，这里也会把它归零。
	 */
	public static void clearStaleState(LivingEntity entity) {
		CombatState state = entity.getAttached(DshAttachments.COMBAT);
		if (state == null || state.isIdle()) {
			return;
		}
		state.stop();
		ACTIVE.remove(entity.getUUID());
		ACTIVE_CONTEXT.remove(entity.getUUID());
		QUEUED.remove(entity.getUUID());
	}

	/** 硬控打断：立即结束，不进入收招。 */
	public static void interrupt(ServerLevel level, LivingEntity caster) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.isIdle()) {
			return;
		}
		state.interrupt();
		MotionController.stop(caster);
		ACTIVE.remove(caster.getUUID());
		ACTIVE_CONTEXT.remove(caster.getUUID());
		QUEUED.remove(caster.getUUID());
		broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), true));
	}

	/** 每 tick 推进所有活跃施法者。空表时开销为零，与在线玩家数无关。 */
	public static void tickLevel(ServerLevel level) {
		// 冲刺可能比起手段活得久，先推进位移，再推进施法状态
		MotionController.tick(level);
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
				ACTIVE_CONTEXT.remove(caster.getUUID());
				continue;
			}
			tickEntity(level, caster);
			CombatState state = caster.getAttached(DshAttachments.COMBAT);
			if (state == null || state.isIdle()) {
				it.remove();
				ACTIVE_CONTEXT.remove(caster.getUUID());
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
			ACTIVE_CONTEXT.remove(caster.getUUID());
			QUEUED.remove(caster.getUUID());
			broadcast(level, caster, new DshNetworking.SkillEndPayload(caster.getId(), true));
			return;
		}
		CombatStateMachine.tick(level, caster, null, state, type,
				new ImpactBehavior(state.skillId(), type, ACTIVE_CONTEXT.getOrDefault(caster.getUUID(), DEFAULT_CONTEXT)));

		if (!state.isIdle() && type.next() != null && type.inCancelWindow(state.tick())) {
			Queued queued = QUEUED.get(caster.getUUID());
			if (queued != null
					&& queued.skill().equals(type.next())
					&& level.getGameTime() <= queued.deadline()) {
				QUEUED.remove(caster.getUUID());
				startSegment(level, caster, state, queued.skill(), ChargeTier.NONE);
				return;
			}
		}

		if (state.isIdle()) {
			QUEUED.remove(caster.getUUID());
			ACTIVE_CONTEXT.remove(caster.getUUID());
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

	/** 命中窗内按 {@code hit_ticks} 结算。默认只有第 0 帧；连击技能可以在窗口内多次结算。 */
	private record ImpactBehavior(ResourceLocation id, SkillType type, CastContext context) implements SkillBehavior {
		@Override
		public void onImpactTick(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target, int impactTick) {
			if (!type.isHitTick(impactTick)) {
				return;
			}
			double damage = type.damage() * context.damageMultiplier();
			// 等离子体：不走通用近身判定 —— 蓄力结束后把头顶的等离子核心「扔」向视线目标，
			// 飞行与落点爆炸由 PlasmaStrike 调度（爆炸中心是目标点，不是施术者脚下）。
			if (PlasmaStrike.SKILL.equals(id)) {
				if (impactTick == 0) {
					PlasmaStrike.launch(level, caster, id, type, damage,
							context.knockbackMultiplier(), context.launchMultiplier(),
							context.rangeBonus());
				}
				return;
			}
			// 每个命中帧都报一次出手：连击、三连震这类技能的第二、三下要各有各的那一下动静。
			// 单段技能只有第 0 帧命中，行为不变。
			// 伤害为 0 的位移/闪避（后空翻、瞬移）不报"出手"事件 —— 它们没有攻击性，
			// 报了会让客户端画冲击环、落地尘、屏幕反馈，看起来像带伤害的闪避。
			if (damage > 0.0) {
				SkillFxBroadcast.strike(level, caster, id, type, damage, context.rangeBonus());
			}
			// 位移：during=impact 的技能在命中第一帧冲出去（比如突刺本身在往前送）
			if (impactTick == type.hitTicks().get(0)) {
				if (type.motion().active() && !type.motion().atWindup()) {
					MotionController.start(level, caster, type.motion(), id, type);
				}
				// 破坏地形：每次出手只挖一次，与命中多少个目标无关
				if (type.destruction().active()) {
					Vec3 center = type.isSpin() ? caster.position()
							: caster.getEyePosition().add(caster.getLookAngle().scale(
									Math.min(type.range() * 0.75D, 6.0D)));
					int destroyed = Craters.carve(level, center, type.destruction());
					if (destroyed > 0) {
						SkillFxBroadcast.crater(level, caster, id, type, center, type.destruction().radius());
					}
				}
			}
			// 伤害为 0 的技能（后空翻这类闪避/位移）根本不找目标：
			// 原来这里照样把附近的实体 hurt 一遍（0 伤害也会触发受击闪烁、受击音和命中特效，
			// 看起来就像"闪避带了伤害"）。
			if (damage <= 0.0) {
				return;
			}
			for (LivingEntity victim : SkillHitbox.findTargets(level, caster, type, context.rangeBonus())) {
				strike(level, caster, victim, (float) damage);
			}
		}

		private void strike(ServerLevel level, LivingEntity caster, LivingEntity victim, float damage) {
			damage *= 1.0F + GearService.suppressorBonus(caster, victim);
			// 空间斩走单独的伤害类型：额外带 bypasses_armor，护甲减伤对它无效
			var source = SpatialSkills.CUT.equals(id)
					? DshDamageTypes.spaceCut(level, caster)
					: DshDamageTypes.skillImpact(level, caster);
		boolean applied = victim.hurt(source, damage);
		if (applied) {
			com.dushiyineng.trial.TrialService.onHit(caster, victim);
			// 异能掌握度：命中才涨；基础每下 0.08，受开发被动“掌握度获取”加成。
			if (caster instanceof ServerPlayer masteryPlayer) {
				var masteryAbility = masteryPlayer.getAttached(DshAttachments.ABILITY);
				if (masteryAbility != null) {
					masteryAbility.addMastery(id,
							0.08D * DevelopmentService.masteryGainMultiplier(masteryPlayer));
					DevelopmentService.onMasteryGain(masteryPlayer, id);
				}
			}
		}
			// 共振标记：打中才叠层，没打中（无敌帧/免伤）不叠
			if (applied && type.sonicMark()) {
				ResonanceMark.apply(level, caster, victim, type, id);
			}
			// 命中附带状态（灼烧、缓慢等）先挂再推，视觉上"打中就烧起来"。
			SkillEffectApplier.applyHit(victim, type.effects().hit());
			// 伤害之后再推：先结算伤害，被击退的位置不会影响这次的命中判定。
			// 只有真的造成伤害才触发停顿；无敌帧/免伤不能制造"假命中"。
			// 命中停顿只由技能 JSON 决定；服务端不读取客户端配置，也不让客户端选停顿长度。
			if (applied) {
				HitStop.punch(level, caster, victim, type, damage,
						context.knockbackMultiplier(), context.launchMultiplier(), type.hitStopTicks());
			} else {
				ImpactFeedback.onHit(level, caster, victim, type, damage,
						context.knockbackMultiplier(), context.launchMultiplier());
			}
			if (applied) {
				SkillFxBroadcast.hit(level, caster, victim, id, type, damage);
			}
		}
	}
}
