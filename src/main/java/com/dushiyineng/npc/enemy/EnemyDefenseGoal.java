package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import java.util.EnumSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import org.jetbrains.annotations.Nullable;

/**
 * 敌人的危险反应：读取 {@link EnemyThreat}，按 profile 选择用无敌帧技能闪避或普通防御。
 *
 * <p>只对「敌方正在起手、伤害技能射程够得到、朝向大致对着自己」的施法者反应，
 * 不防环境伤害、不防已经命中的窗口。防御和闪避都会占用 MOVE/LOOK，施法/近战在
 * 这一小段时间里让位。Evade 技能优先；没有可用闪避时才自动防御。
 */
public class EnemyDefenseGoal extends Goal {
	private enum Mode {
		NONE, GUARD, EVADE
	}

	private final DshHostileNpcEntity enemy;
	private Mode mode = Mode.NONE;
	@Nullable
	private EnemyThreat.Threat pendingThreat;
	@Nullable
	private ResourceLocation pendingSkill;
	private long guardUntil;
	private long nextGuardAt;
	private int scanCooldown;

	public EnemyDefenseGoal(DshHostileNpcEntity enemy) {
		this.enemy = enemy;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (this.enemy.level().isClientSide || !this.enemy.isAlive()
				|| SkillCaster.isCasting(this.enemy)) {
			return false;
		}
		EnemyDefinition definition = this.enemy.enemyDefinition();
		if (definition == null) {
			return false;
		}
		EnemyAiProfile profile = definition.ai();
		if (!profile.guard() && !profile.evade()) {
			return false;
		}
		CombatState combat = this.enemy.getAttached(DshAttachments.COMBAT);
		if (combat != null && !combat.isIdle()) {
			return false;
		}
		// 24 格全实体扫描不便宜：每 5 tick 扫一次，与参考项目的防御扫描节奏一致。
		if (this.scanCooldown > 0) {
			this.scanCooldown--;
			return this.reactToHurt(definition, profile, combat);
		}
		this.scanCooldown = 5;
		EnemyThreat.Threat threat = EnemyThreat.find(this.enemy);
		if (!(this.enemy.level() instanceof ServerLevel level)) {
			return false;
		}
		if (threat == null) {
			return this.reactToHurt(definition, profile, combat);
		}
		long now = level.getGameTime();
		if (profile.evade()) {
			ResourceLocation evade = this.findEvadeSkill(definition, combat, threat, now);
			if (evade != null) {
				this.mode = Mode.EVADE;
				this.pendingThreat = threat;
				this.pendingSkill = evade;
				return true;
			}
		}
		// 刚挨打时豁免一次冷却：被围住的时候"还没冷却好"不该等于站着挨打。
		boolean emergency = this.enemy.hurtWithin(10);
		if (profile.guard() && (now >= this.nextGuardAt || emergency)
				&& threat.ticksToImpact() < profile.guardTicks()) {
			EnergyPool energy = this.enemy.getAttachedOrCreate(DshAttachments.ENERGY);
			if (energy.current() > 0.0F && GuardController.canStart(level, this.enemy)) {
				this.mode = Mode.GUARD;
				this.pendingThreat = threat;
				this.pendingSkill = null;
				this.nextGuardAt = now + (emergency ? 20L : 0L);
				return true;
			}
		}
		return false;
	}

	/**
	 * 没有可识别的威胁时，若刚挨过打且能防，就立刻架一次盾。
	 *
	 * <p>近战敌人打过来没有"起手"可扫，{@code hurt} 是唯一信号。这里只做一次短防，
	 * 冷却按普通规则走，避免变成"挨打就无限格挡"。
	 */
	private boolean reactToHurt(EnemyDefinition definition, EnemyAiProfile profile,
			@Nullable CombatState combat) {
		if (!profile.guard() || !this.enemy.hurtWithin(5) || !(this.enemy.level() instanceof ServerLevel level)) {
			return false;
		}
		if (level.getGameTime() < this.nextGuardAt) {
			return false;
		}
		EnergyPool energy = this.enemy.getAttachedOrCreate(DshAttachments.ENERGY);
		if (energy.current() <= 0.0F || !GuardController.canStart(level, this.enemy)) {
			return false;
		}
		this.mode = Mode.GUARD;
		this.pendingThreat = null;
		this.pendingSkill = null;
		return true;
	}

	@Nullable
	private ResourceLocation findEvadeSkill(EnemyDefinition definition, @Nullable CombatState combat,
			EnemyThreat.Threat threat, long now) {
		EnergyPool energy = this.enemy.getAttachedOrCreate(DshAttachments.ENERGY);
		for (ResourceLocation id : definition.skills()) {
			SkillType type = SkillTable.get().get(id);
			if (type == null || !EnemyCombatBrain.isEvadeSkill(type)) {
				continue;
			}
			// 无敌帧从起手开始计时；位移技则估算能否在命中前拉开足够距离。
			if (threat.ticksToImpact() >= EnemyCombatBrain.evadeCoverTicks(type)) {
				continue;
			}
			if (combat != null && combat.cooldownRemaining(id, now) > 0L) {
				continue;
			}
			if (!energy.has((float) type.cost())) {
				continue;
			}
			return id;
		}
		return null;
	}

	@Override
	public void start() {
		if (!(this.enemy.level() instanceof ServerLevel level)) {
			this.mode = Mode.NONE;
			return;
		}
		if (this.pendingThreat != null && this.pendingThreat.caster().isAlive()) {
			this.enemy.getLookControl().setLookAt(this.pendingThreat.caster(), 180.0F, 180.0F);
		}
		if (this.mode == Mode.EVADE) {
			if (this.pendingSkill == null) {
				this.mode = Mode.NONE;
				return;
			}
			SkillType type = SkillTable.get().get(this.pendingSkill);
			if (type == null) {
				this.mode = Mode.NONE;
				return;
			}
			// 位移型闪避朝远离威胁的方向起手（shadow_step 的瞬移在起手帧就锁定方向）。
			if (type.motion().active() && this.pendingThreat != null) {
				this.faceAwayFrom(this.pendingThreat.caster());
			}
			if (!SkillCaster.cast(level, this.enemy, this.pendingSkill)) {
				this.mode = Mode.NONE;
				return;
			}
			this.enemy.getNavigation().stop();
		} else if (this.mode == Mode.GUARD) {
			EnemyDefinition definition = this.enemy.enemyDefinition();
			if (definition == null) {
				this.mode = Mode.NONE;
				return;
			}
			long now = level.getGameTime();
			if (GuardController.startNormal(level, this.enemy)) {
				this.guardUntil = now + definition.ai().guardTicks();
				this.nextGuardAt = now + definition.ai().guardCooldown();
				this.enemy.getNavigation().stop();
			} else {
				this.mode = Mode.NONE;
				this.nextGuardAt = now + 20L;
			}
		} else {
			this.mode = Mode.NONE;
		}
	}

	private void faceAwayFrom(LivingEntity threat) {
		double dx = this.enemy.getX() - threat.getX();
		double dz = this.enemy.getZ() - threat.getZ();
		if (Math.abs(dx) + Math.abs(dz) < 1.0E-4D) {
			return;
		}
		this.enemy.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
		this.enemy.setXRot(0.0F);
	}

	@Override
	public boolean canContinueToUse() {
		if (this.mode == Mode.EVADE) {
			return SkillCaster.isCasting(this.enemy);
		}
		if (this.mode == Mode.GUARD) {
			return this.enemy.level().getGameTime() < this.guardUntil
					&& GuardController.isGuarding(this.enemy);
		}
		return false;
	}

	@Override
	public void stop() {
		if (this.mode == Mode.GUARD) {
			GuardController.stop(this.enemy);
		}
		this.mode = Mode.NONE;
		this.pendingThreat = null;
		this.pendingSkill = null;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		LivingEntity lookAt = this.pendingThreat == null ? null : this.pendingThreat.caster();
		if ((lookAt == null || !lookAt.isAlive()) && this.enemy.getTarget() != null
				&& this.enemy.getTarget().isAlive()) {
			lookAt = this.enemy.getTarget();
		}
		if (lookAt != null) {
			this.enemy.getLookControl().setLookAt(lookAt, 180.0F, 180.0F);
		}
	}
}
