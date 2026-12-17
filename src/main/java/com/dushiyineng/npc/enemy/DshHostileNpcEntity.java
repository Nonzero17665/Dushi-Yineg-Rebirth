package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillGradeProvider;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.npc.GeoVisual;
import com.dushiyineng.npc.NpcModel;
import com.dushiyineng.npc.ai.NpcTargetWatcher;
import com.dushiyineng.npc.faction.FactionMember;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.NpcAttitude;
import com.dushiyineng.npc.faction.NpcFactions;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * E～S 人形敌人。独立实体类型，不复用服务 NPC 的保护/对话逻辑；
 * 技能走现有 SkillCaster，等阶通过 SkillGradeProvider 接入伤害/射程缩放。
 */
public class DshHostileNpcEntity extends Monster
		implements GeoEntity, GeoVisual, FactionMember, SkillGradeProvider {
	private static final String DEFAULT_MODEL = "dushiyineng:geo/humanoid.geo.json";
	private static final String DEFAULT_ANIMATION = "dushiyineng:animations/humanoid.animation.json";
	private static final String DEFAULT_TEXTURE = "dushiyineng:textures/npc/geo/default.png";

	private static final EntityDataAccessor<String> DATA_DEFINITION =
			SynchedEntityData.defineId(DshHostileNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_GEO_MODEL =
			SynchedEntityData.defineId(DshHostileNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_GEO_TEXTURE =
			SynchedEntityData.defineId(DshHostileNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_GEO_ANIMATION =
			SynchedEntityData.defineId(DshHostileNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> DATA_GEO_SCALE =
			SynchedEntityData.defineId(DshHostileNpcEntity.class, EntityDataSerializers.FLOAT);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final NpcTargetWatcher targetWatcher = new NpcTargetWatcher();
	/** 最近一次真正受击的 gameTime；受击反应（格挡豁免/立刻架盾）读这个。 */
	private long lastHurtTick = Long.MIN_VALUE;
	@Nullable
	private EnemyDefinition definition;
	@Nullable
	private ResourceLocation definitionId;

	public DshHostileNpcEntity(EntityType<? extends DshHostileNpcEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
		this.setCanPickUpLoot(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 80.0)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.ATTACK_DAMAGE, 8.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.FOLLOW_RANGE, 32.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new EnemyDefenseGoal(this));
		this.goalSelector.addGoal(1, new FloatGoal(this));
		this.goalSelector.addGoal(2, new EnemySkillGoal(this));
		this.goalSelector.addGoal(3, new EnemyMeleeGoal(this, 1.0, true));
		this.goalSelector.addGoal(4, new EnemySpacingGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new EnemyTargetGoal(this));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		if (this.tickCount % 5 == 0) {
			this.targetWatcher.tick(this);
		}
		this.tickEnergyRegen();
	}

	/** 最近 {@code ticks} 内是否真的挨过打；防御反应读这个。 */
	public boolean hurtWithin(int ticks) {
		return this.lastHurtTick != Long.MIN_VALUE
				&& this.level().getGameTime() - this.lastHurtTick <= ticks;
	}

	/** 能量只按定义里的百分比恢复；回能规则是 data 层的 energy_regen。 */
	private void tickEnergyRegen() {
		EnemyDefinition definition = this.enemyDefinition();
		if (definition == null || definition.energyRegenPercent() <= 0.0D) {
			return;
		}
		// 与玩家一致：防御期间不回能，举盾不能同时回气。
		if (GuardController.isGuarding(this)) {
			return;
		}
		EnergyPool energy = this.getAttachedOrCreate(DshAttachments.ENERGY);
		if (energy.current() >= energy.max()) {
			return;
		}
		float gain = EnemyCombatBrain.energyRegenPerTick(energy.max(), definition.energyRegenPercent());
		if (gain > 0.0F) {
			energy.setCurrent(Math.min(energy.max(), energy.current() + gain));
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DEFINITION, "");
		builder.define(DATA_GEO_MODEL, DEFAULT_MODEL);
		builder.define(DATA_GEO_TEXTURE, DEFAULT_TEXTURE);
		builder.define(DATA_GEO_ANIMATION, DEFAULT_ANIMATION);
		builder.define(DATA_GEO_SCALE, 0.95F);
	}

	public void applyDefinition(EnemyDefinition definition, ResourceLocation definitionId, boolean heal) {
		this.definition = definition;
		this.definitionId = definitionId;
		this.entityData.set(DATA_DEFINITION, definitionId.toString());
		NpcModel model = definition.model();
		this.entityData.set(DATA_GEO_MODEL, model.modelOr(DEFAULT_MODEL));
		this.entityData.set(DATA_GEO_TEXTURE, model.textureOr(DEFAULT_TEXTURE));
		this.entityData.set(DATA_GEO_ANIMATION, model.animationOr(DEFAULT_ANIMATION));
		this.entityData.set(DATA_GEO_SCALE, (float) model.scale());

		this.setCustomName(Component.literal(definition.name()));
		this.setCustomNameVisible(true);
		this.setPersistenceRequired();
		this.xpReward = definition.xp();
		applyBase(Attributes.MAX_HEALTH, definition.scaledHealth());
		applyBase(Attributes.ARMOR, definition.scaledArmor());
		applyBase(Attributes.ATTACK_DAMAGE, definition.scaledDamage());
		applyBase(Attributes.MOVEMENT_SPEED, definition.stats().speed());
		applyBase(Attributes.FOLLOW_RANGE, definition.stats().followRange());
		if (heal) {
			this.setHealth(this.getMaxHealth());
		} else if (this.getHealth() > this.getMaxHealth()) {
			this.setHealth(this.getMaxHealth());
		}
		EnergyPool energy = this.getAttachedOrCreate(DshAttachments.ENERGY);
		energy.setMax((float) definition.scaledEnergy());
		if (heal || energy.current() <= 0.0F) {
			energy.setCurrent(energy.max());
		}
	}

	private void applyBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			double value) {
		var instance = this.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	@Nullable
	public EnemyDefinition enemyDefinition() {
		if (this.definition == null && this.definitionId != null) {
			this.definition = EnemyTable.get().get(this.definitionId);
		}
		return this.definition;
	}

	@Nullable
	public ResourceLocation enemyDefinitionId() {
		if (this.definitionId == null) {
			String raw = this.entityData.get(DATA_DEFINITION);
			if (!raw.isBlank()) {
				this.definitionId = ResourceLocation.tryParse(raw);
			}
		}
		return this.definitionId;
	}

	@Override
	public String primaryFaction() {
		EnemyDefinition def = enemyDefinition();
		if (def == null) {
			return "wild";
		}
		String primary = def.factions().primary();
		return primary == null || primary.isBlank() ? "wild" : primary;
	}

	@Override
	public List<String> factionIds() {
		EnemyDefinition def = enemyDefinition();
		NpcFactions factions = def == null ? null : def.factions();
		return factions == null || factions.members().isEmpty() ? List.of("wild") : factions.members();
	}

	@Override
	public @Nullable NpcAttitude forcedAttitude() {
		EnemyDefinition def = enemyDefinition();
		return def == null ? null : def.factions().forcedAttitude();
	}

	@Override
	public int skillGrade() {
		EnemyDefinition def = enemyDefinition();
		return def == null ? 0 : def.rank().skillGrade();
	}

	public void playSkillAnimation() {
		triggerAnim("action", "cast");
	}

	public void stopSkillAnimation() {
		stopTriggeredAnim("action", "cast");
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		if (!(target instanceof LivingEntity living) || !FactionService.canHarm(this, living)) {
			return false;
		}
		return super.doHurtTarget(target);
	}

	/**
	 * 近战挥击在「抬手」而不是「结算伤害」时触发 —— 参考 JujutsuCraft 的人形战斗：
	 * MeleeAttackGoal 先 swing() 再 doHurtTarget()；把 attack 动画挪到 swing() 后，
	 * 出拳/挥砍的动画比伤害数字早半拍，命中才不显得是“站着挨打再突然掉血”。
	 * SkillCaster 的技能起手仍由客户端包触发 cast（与 procedure 动画同一思路）。
	 */
	@Override
	public void swing(InteractionHand hand) {
		super.swing(hand);
		triggerAnim("action", "attack");
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (super.hurt(source, amount)) {
			this.lastHurtTick = this.level().getGameTime();
			triggerAnim("action", "hurt");
			return true;
		}
		return false;
	}

	@Override
	public void die(DamageSource source) {
		triggerAnim("action", "death");
		super.die(source);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 5, state ->
				state.setAndContinue(state.isMoving()
						? RawAnimation.begin().thenLoop("walk")
						: RawAnimation.begin().thenLoop("idle"))));
		controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
				.triggerableAnim("attack", RawAnimation.begin().thenPlay("attack"))
				.triggerableAnim("cast", RawAnimation.begin().thenPlay("cast"))
				.triggerableAnim("hurt", RawAnimation.begin().thenPlay("hurt"))
				.triggerableAnim("death", RawAnimation.begin().thenPlay("death")));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}

	@Override
	public String geoModelPath() {
		return this.entityData.get(DATA_GEO_MODEL);
	}

	@Override
	public String geoTexturePath() {
		return this.entityData.get(DATA_GEO_TEXTURE);
	}

	@Override
	public String geoAnimationPath() {
		return this.entityData.get(DATA_GEO_ANIMATION);
	}

	@Override
	public double geoScale() {
		return this.entityData.get(DATA_GEO_SCALE);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		if (this.definitionId != null) {
			tag.putString("EnemyDefinition", this.definitionId.toString());
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.definitionId = ResourceLocation.tryParse(tag.getString("EnemyDefinition"));
		if (this.definitionId != null) {
			EnemyDefinition def = EnemyTable.get().get(this.definitionId);
			if (def != null) {
				this.applyDefinition(def, this.definitionId, false);
			}
		}
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}
}
