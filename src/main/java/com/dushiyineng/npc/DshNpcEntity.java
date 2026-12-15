package com.dushiyineng.npc;

import com.dushiyineng.npc.ai.NpcWanderGoal;
import com.dushiyineng.npc.ai.NpcPatrolGoal;
import com.dushiyineng.npc.ai.NpcHostileTargetGoal;
import com.dushiyineng.npc.ai.NpcTargetWatcher;
import com.dushiyineng.npc.dialogue.DialogueService;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.faction.FactionMember;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.NpcAttitude;
import com.dushiyineng.npc.skin.ResolvedSkin;
import com.dushiyineng.npc.skin.SkinResolver;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 城市 NPC。一个实体类型承载所有服务角色，差异全部来自数据定义：
 * 名字、皮肤、阵营、职能、活动方式、对话、任务标签、基础属性。
 *
 * <p>为什么不用村民：村民的交易/繁殖/恐慌 AI 与这套“任务发布者 + 对话”的语义冲突，
 * 而且村民模型无法直接套玩家皮肤。用 {@link PathfinderMob} + 原版玩家模型，
 * 既省一个 GeckoLib 模型，又能让城市里的人看起来确实是人。
 *
 * <p>服务端权威：客户端只收到名字/皮肤/职能的同步字段，右键对话由服务端开启。
 */
public class DshNpcEntity extends PathfinderMob implements FactionMember {
	private static final EntityDataAccessor<String> DATA_DEFINITION =
			SynchedEntityData.defineId(DshNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_SKIN =
			SynchedEntityData.defineId(DshNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Boolean> DATA_SLIM =
			SynchedEntityData.defineId(DshNpcEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<String> DATA_ROLE =
			SynchedEntityData.defineId(DshNpcEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> DATA_FACTION =
			SynchedEntityData.defineId(DshNpcEntity.class, EntityDataSerializers.STRING);

	@Nullable
	private NpcDefinition definition;
	@Nullable
	private ResourceLocation definitionId;
	@Nullable
	private BlockPos homePos;
	@Nullable
	private String skinValue;
	@Nullable
	private String skinSignature;
	private String skinFallback = "dushiyineng:textures/npc/default.png";
	private final Map<String, Integer> shopStock = new HashMap<>();
	private long shopRestockAt;
	private final NpcTargetWatcher targetWatcher = new NpcTargetWatcher();

	public DshNpcEntity(EntityType<? extends DshNpcEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
		this.setCanPickUpLoot(false);
		this.xpReward = 0;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.ARMOR, 4.0)
				.add(Attributes.ATTACK_DAMAGE, 3.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.FOLLOW_RANGE, 16.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
		this.goalSelector.addGoal(2, new NpcWanderGoal(this));
		this.goalSelector.addGoal(3, new NpcPatrolGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NpcHostileTargetGoal(this));
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.tickCount % 5 == 0) {
			this.targetWatcher.tick(this);
		}
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		if (!(target instanceof LivingEntity living) || !FactionService.canHarm(this, living)) {
			return false;
		}
		return super.doHurtTarget(target);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DEFINITION, "");
		builder.define(DATA_SKIN, "");
		builder.define(DATA_SLIM, false);
		builder.define(DATA_ROLE, NpcRole.CIVILIAN.getSerializedName());
		builder.define(DATA_FACTION, "civilian");
	}

	/**
	 * 把数据定义落到实体上。{@code heal} 只在首次生成时置 true；
	 * 读档时保留存档里的当前血量，避免每次加载都回满。
	 */
	public void applyDefinition(NpcDefinition definition, ResourceLocation definitionId, boolean heal) {
		this.definition = definition;
		this.definitionId = definitionId;
		this.entityData.set(DATA_DEFINITION, definitionId.toString());
		this.skinFallback = definition.skin().fallbackTexture();
		this.entityData.set(DATA_SKIN, this.skinFallback);
		this.entityData.set(DATA_SLIM, definition.skin().slim());
		this.entityData.set(DATA_ROLE, definition.role().getSerializedName());
		this.entityData.set(DATA_FACTION, FactionService.primary(definition));

		this.setCustomName(FactionService.colorName(Component.literal(definition.name()),
				FactionService.primary(definition)));
		this.setCustomNameVisible(definition.nameVisible());
		this.setPersistenceRequired();
		this.setInvulnerable(definition.protectedNpc()
				&& FactionService.forcedAttitude(definition) != NpcAttitude.HOSTILE);

		NpcStats stats = definition.stats();
		setBase(Attributes.MAX_HEALTH, stats.health());
		setBase(Attributes.ARMOR, stats.armor());
		setBase(Attributes.ATTACK_DAMAGE, stats.damage());
		setBase(Attributes.MOVEMENT_SPEED, stats.speed());
		setBase(Attributes.FOLLOW_RANGE, stats.followRange());
		if (heal) {
			this.setHealth(this.getMaxHealth());
		} else if (this.getHealth() > this.getMaxHealth()) {
			this.setHealth(this.getMaxHealth());
		}
		if (this.homePos == null) {
			this.homePos = this.blockPosition();
		}
		SkinResolver.resolve(this, definition.skin());
	}

	/**
	 * 服务端异步解析完成后落到实体。fallback 已经写进 DATA_SKIN，
	 * 正版属性走独立 payload；客户端解码失败就退回 fallback。
	 */
	public void applyResolvedSkin(ResolvedSkin resolved) {
		this.skinValue = resolved.value();
		this.skinSignature = resolved.signature();
		this.entityData.set(DATA_SLIM, resolved.slim());
		this.broadcastSkin();
	}

	public void broadcastSkin() {
		if (this.skinValue == null || this.level().isClientSide) {
			return;
		}
		DshNetworking.NpcSkinPayload payload = new DshNetworking.NpcSkinPayload(
				this.getId(), this.skinValue, this.skinSignature == null ? "" : this.skinSignature,
				this.slim(), this.skinFallback);
		for (var candidate : this.level().players()) {
			if (candidate instanceof ServerPlayer player && player.distanceToSqr(this) <= 160.0 * 160.0) {
				DshNetworking.sendNpcSkin(player, payload);
			}
		}
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		if (this.skinValue != null) {
			DshNetworking.sendNpcSkin(player, new DshNetworking.NpcSkinPayload(
					this.getId(), this.skinValue, this.skinSignature == null ? "" : this.skinSignature,
					this.slim(), this.skinFallback));
		}
	}

	private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			double value) {
		var instance = this.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	@Nullable
	public NpcDefinition definition() {
		if (this.definition == null && this.definitionId != null) {
			this.definition = NpcTable.get().get(this.definitionId);
		}
		return this.definition;
	}

	@Nullable
	public ResourceLocation definitionId() {
		if (this.definitionId == null) {
			String raw = this.entityData.get(DATA_DEFINITION);
			if (!raw.isBlank()) {
				this.definitionId = ResourceLocation.tryParse(raw);
			}
		}
		return this.definitionId;
	}

	public String skinTexture() {
		return this.entityData.get(DATA_SKIN);
	}

	public boolean slim() {
		return this.entityData.get(DATA_SLIM);
	}

	public String roleKey() {
		return this.entityData.get(DATA_ROLE);
	}

	public String factionKey() {
		return this.entityData.get(DATA_FACTION);
	}

	public NpcMovement movement() {
		NpcDefinition def = definition();
		return def == null ? NpcMovement.STATIONARY : def.movement();
	}

	public double wanderRadius() {
		NpcDefinition def = definition();
		return def == null ? 8.0 : def.wanderRadius();
	}

	public BlockPos homePosition() {
		return this.homePos == null ? this.blockPosition() : this.homePos;
	}

	public void setHomePosition(BlockPos pos) {
		this.homePos = pos.immutable();
	}

	/** 货架库存。key 是 tradeId#offerIndex；首次访问补足默认库存。 */
	public int shopStock(String key, int defaultStock, long gameTime, int restockSeconds) {
		if (restockSeconds > 0 && gameTime >= this.shopRestockAt) {
			this.shopStock.clear();
			this.shopRestockAt = gameTime + restockSeconds * 20L;
		}
		return this.shopStock.computeIfAbsent(key, ignored -> Math.max(0, defaultStock));
	}

	public boolean consumeShopStock(String key, int amount, int defaultStock, long gameTime,
			int restockSeconds) {
		int stock = shopStock(key, defaultStock, gameTime, restockSeconds);
		if (stock < amount) {
			return false;
		}
		this.shopStock.put(key, stock - amount);
		return true;
	}

	/** 解析数据里的 `x,y,z` 巡逻点；坏点直接跳过，不让一个笔误拖垮整个 NPC。 */
	public List<Vec3> patrolPoints() {
		NpcDefinition def = definition();
		if (def == null || def.patrol().isEmpty()) {
			return List.of();
		}
		List<Vec3> points = new ArrayList<>(def.patrol().size());
		for (String raw : def.patrol()) {
			String[] parts = raw.split(",");
			if (parts.length != 3) {
				continue;
			}
			try {
				points.add(new Vec3(Double.parseDouble(parts[0].trim()),
						Double.parseDouble(parts[1].trim()),
						Double.parseDouble(parts[2].trim())));
			} catch (NumberFormatException ignored) {
				// 数据自检会在加载阶段报出来；这里保持实体可用。
			}
		}
		return List.copyOf(points);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide && player instanceof ServerPlayer serverPlayer) {
			if (FactionService.attitude(serverPlayer, this) == NpcAttitude.HOSTILE) {
				serverPlayer.displayClientMessage(Component.literal("对方明显不打算和你交谈。"), true);
				return InteractionResult.CONSUME;
			}
			this.getLookControl().setLookAt(player, 30.0F, 30.0F);
			this.getNavigation().stop();
			DialogueService.open(serverPlayer, this);
			return InteractionResult.CONSUME;
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public String primaryFaction() {
		NpcDefinition def = definition();
		return def == null ? "civilian" : FactionService.primary(def);
	}

	@Override
	public List<String> factionIds() {
		NpcDefinition def = definition();
		return def == null ? List.of("civilian") : FactionService.members(def);
	}

	@Override
	@Nullable
	public NpcAttitude forcedAttitude() {
		NpcDefinition def = definition();
		return def == null ? null : FactionService.forcedAttitude(def);
	}

	public NpcAttitude attitude(ServerPlayer player) {
		return FactionService.attitude(player, this);
	}

	/** 敌对/中立 NPC 需要能被伤害；服务 NPC 仍然保护。 */
	public boolean isProtectedNpc() {
		NpcDefinition def = definition();
		return def != null && def.protectedNpc()
				&& FactionService.forcedAttitude(def) != NpcAttitude.HOSTILE;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		if (this.definitionId != null) {
			tag.putString("Definition", this.definitionId.toString());
		}
		tag.putString("Skin", this.skinTexture());
		tag.putBoolean("Slim", this.slim());
		BlockPos home = this.homePosition();
		tag.putDouble("HomeX", home.getX());
		tag.putDouble("HomeY", home.getY());
		tag.putDouble("HomeZ", home.getZ());
		CompoundTag stockTag = new CompoundTag();
		for (Map.Entry<String, Integer> entry : this.shopStock.entrySet()) {
			stockTag.putInt(entry.getKey(), entry.getValue());
		}
		tag.put("ShopStock", stockTag);
		tag.putLong("ShopRestockAt", this.shopRestockAt);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.definitionId = ResourceLocation.tryParse(tag.getString("Definition"));
		if (this.definitionId != null) {
			NpcDefinition def = NpcTable.get().get(this.definitionId);
			if (def != null) {
				this.applyDefinition(def, this.definitionId, false);
			}
		}
		if (tag.contains("Skin")) {
			this.entityData.set(DATA_SKIN, tag.getString("Skin"));
		}
		if (tag.contains("Slim")) {
			this.entityData.set(DATA_SLIM, tag.getBoolean("Slim"));
		}
		if (tag.contains("HomeX")) {
			this.homePos = BlockPos.containing(tag.getDouble("HomeX"), tag.getDouble("HomeY"),
					tag.getDouble("HomeZ"));
		}
		this.shopStock.clear();
		if (tag.contains("ShopStock")) {
			CompoundTag stockTag = tag.getCompound("ShopStock");
			for (String key : stockTag.getAllKeys()) {
				this.shopStock.put(key, stockTag.getInt(key));
			}
		}
		this.shopRestockAt = tag.getLong("ShopRestockAt");
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}
}
