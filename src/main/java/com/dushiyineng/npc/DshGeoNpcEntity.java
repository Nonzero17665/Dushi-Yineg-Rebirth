package com.dushiyineng.npc;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * GeckoLib 特殊 NPC。继承城市 NPC 的数据/对话/任务/AI，只替换渲染与动作。
 *
 * <p>它不是玩家模型 NPC 的替代品：普通市民继续用 PlayerModel，省模型资产；
 * 只有阵营领袖、剧情角色、E～S 人形敌人才用这个实体。
 */
public class DshGeoNpcEntity extends DshNpcEntity implements GeoEntity, GeoVisual {
	private static final String DEFAULT_MODEL = "dushiyineng:geo/humanoid.geo.json";
	private static final String DEFAULT_ANIMATION = "dushiyineng:animations/humanoid.animation.json";
	private static final String DEFAULT_TEXTURE = "dushiyineng:textures/npc/geo/default.png";

	private static final EntityDataAccessor<String> DATA_GEO_MODEL =
			SynchedEntityData.defineId(DshGeoNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_GEO_TEXTURE =
			SynchedEntityData.defineId(DshGeoNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_GEO_ANIMATION =
			SynchedEntityData.defineId(DshGeoNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> DATA_GEO_SCALE =
			SynchedEntityData.defineId(DshGeoNpcEntity.class, EntityDataSerializers.FLOAT);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public DshGeoNpcEntity(EntityType<? extends DshGeoNpcEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_GEO_MODEL, DEFAULT_MODEL);
		builder.define(DATA_GEO_TEXTURE, DEFAULT_TEXTURE);
		builder.define(DATA_GEO_ANIMATION, DEFAULT_ANIMATION);
		builder.define(DATA_GEO_SCALE, 0.9F);
	}

	@Override
	public void applyDefinition(NpcDefinition definition, ResourceLocation definitionId, boolean heal) {
		super.applyDefinition(definition, definitionId, heal);
		NpcModel model = definition.model();
		this.entityData.set(DATA_GEO_MODEL, model.modelOr(DEFAULT_MODEL));
		this.entityData.set(DATA_GEO_TEXTURE, model.textureOr(DEFAULT_TEXTURE));
		this.entityData.set(DATA_GEO_ANIMATION, model.animationOr(DEFAULT_ANIMATION));
		this.entityData.set(DATA_GEO_SCALE, (float) model.scale());
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putString("GeoModel", geoModelPath());
		tag.putString("GeoTexture", geoTexturePath());
		tag.putString("GeoAnimation", geoAnimationPath());
		tag.putFloat("GeoScale", (float) geoScale());
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("GeoModel")) {
			this.entityData.set(DATA_GEO_MODEL, tag.getString("GeoModel"));
		}
		if (tag.contains("GeoTexture")) {
			this.entityData.set(DATA_GEO_TEXTURE, tag.getString("GeoTexture"));
		}
		if (tag.contains("GeoAnimation")) {
			this.entityData.set(DATA_GEO_ANIMATION, tag.getString("GeoAnimation"));
		}
		if (tag.contains("GeoScale")) {
			this.entityData.set(DATA_GEO_SCALE, tag.getFloat("GeoScale"));
		}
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

	public void playSkillAnimation() {
		triggerAnim("action", "cast");
	}

	public void stopSkillAnimation() {
		stopTriggeredAnim("action", "cast");
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		triggerAnim("action", "attack");
		return super.doHurtTarget(target);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (super.hurt(source, amount)) {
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
}
