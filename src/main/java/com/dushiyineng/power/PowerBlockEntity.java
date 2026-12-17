package com.dushiyineng.power;

import com.dushiyineng.block.DshBlockEntities;
import com.dushiyineng.core.DevelopmentService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 所有电力设施共用的方块实体：发电机、电池、中继塔、能力开发机。
 *
 * <p>能量只在服务端结算；客户端通过 {@link PowerGridService} 的快照读取，不直接读 BE 字段。
 * 发电机/电池的能量各自存入本 BE 的 {@code stored}；电网每个模拟步把它们汇总、结算、再写回。
 *
 * <p>同时实现 {@link GeoBlockEntity}：客户端由 {@code PowerGeoRenderer}（GeckoLib
 * GeoBlockRenderer）按 {@link #kind()} 读取各自的 geo / 图集 / idle 动画。
 */
public final class PowerBlockEntity extends BlockEntity implements GeoBlockEntity {
	/** 开发机最多积攒 4 个 DP 的研究进度，再满就停机省电。 */
	public static final long RESEARCH_CAP = DevelopmentService.RESEARCH_COST * 4L;
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

	private long stored;
	private long research;
	private long networkStored;
	private long networkCapacity;
	private int networkNodes;
	private double networkGeneration;
	private double networkDemand;
	private double networkSupply;
	private double lastSupply;
	private boolean active;

	public PowerBlockEntity(BlockPos pos, BlockState state) {
		super(DshBlockEntities.POWER_NODE, pos, state);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "idle", 0, state -> state.setAndContinue(IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animatableCache;
	}

	public PowerKind kind() {
		return getBlockState().getBlock() instanceof PowerBlock power ? power.kind() : PowerKind.BATTERY;
	}

	public long stored() {
		return stored;
	}

	public void setStored(long value) {
		long clamped = Math.max(0L, Math.min(kind().capacity, value));
		if (clamped != stored) {
			stored = clamped;
			setChanged();
		}
	}

	public long research() {
		return research;
	}

	public long researchCap() {
		return RESEARCH_CAP;
	}

	public void addResearch(long amount) {
		if (amount <= 0) {
			return;
		}
		long next = Math.min(RESEARCH_CAP, research + amount);
		if (next != research) {
			research = next;
			setChanged();
		}
	}

	public long consumeResearch(long amount) {
		long take = Math.min(research, Math.max(0L, amount));
		if (take > 0) {
			research -= take;
			setChanged();
		}
		return take;
	}

	/** 当前每 tick 发电量；只在电网模拟时由服务端调用。 */
	public double generationRate(ServerLevel level) {
		PowerKind kind = kind();
		if (kind == PowerKind.WIND) {
			double base = kind.nominalRate;
			if (!level.canSeeSky(worldPosition.above())) {
				return base * 0.22D;
			}
			double altitude = 0.72D + Math.min(0.90D, Math.max(0, worldPosition.getY() - 60) / 160.0D * 0.90D);
			double weather = level.isThundering() ? 1.75D : (level.isRaining() ? 1.25D : 1.0D);
			return base * altitude * weather;
		}
		if (kind == PowerKind.SOLAR) {
			if (!level.canSeeSky(worldPosition.above())) {
				return 0.0D;
			}
			long time = level.getDayTime() % 24_000L;
			if (time >= 12_000L) {
				return 0.0D;
			}
			double weather = level.isThundering() ? 0.12D : (level.isRaining() ? 0.30D : 1.0D);
			return kind.nominalRate * weather;
		}
		return 0.0D;
	}

	/** 当前每 tick 需求量；只在电网模拟时由服务端调用。 */
	public double demandRate(ServerLevel level) {
		if (kind() == PowerKind.DEVELOPER && research < RESEARCH_CAP) {
			return kind().nominalRate;
		}
		return 0.0D;
	}

	public void applyNetwork(long totalStored, long totalCapacity, int nodes, double generation,
			double demand, double supply, double ownSupply, boolean active) {
		this.networkStored = Math.max(0L, totalStored);
		this.networkCapacity = Math.max(0L, totalCapacity);
		this.networkNodes = Math.max(1, nodes);
		this.networkGeneration = Math.max(0.0D, generation);
		this.networkDemand = Math.max(0.0D, demand);
		this.networkSupply = Math.max(0.0D, supply);
		this.lastSupply = Math.max(0.0D, ownSupply);
		this.active = active;
	}

	public long networkStored() {
		return networkStored;
	}

	public long networkCapacity() {
		return networkCapacity;
	}

	public int networkNodes() {
		return networkNodes;
	}

	public double networkGeneration() {
		return networkGeneration;
	}

	public double networkDemand() {
		return networkDemand;
	}

	public double networkSupply() {
		return networkSupply;
	}

	public double lastSupply() {
		return lastSupply;
	}

	public boolean active() {
		return active;
	}

	@Override
	public void setLevel(Level level) {
		// 旧 level 先注销，防止 /reload 或跨维度搬运后在旧网络的注册表里留下悬空节点。
		if (this.level instanceof ServerLevel oldLevel) {
			PowerGridService.unregister(oldLevel, this);
		}
		super.setLevel(level);
		if (level instanceof ServerLevel serverLevel) {
			PowerGridService.register(serverLevel, this);
		}
	}

	@Override
	public void setRemoved() {
		if (this.level instanceof ServerLevel serverLevel) {
			PowerGridService.unregister(serverLevel, this);
		}
		super.setRemoved();
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putLong("stored", stored);
		tag.putLong("research", research);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		stored = Math.max(0L, Math.min(kind().capacity, tag.getLong("stored")));
		research = Math.max(0L, Math.min(RESEARCH_CAP, tag.getLong("research")));
	}
}
