package com.dushiyineng.block;

import com.dushiyineng.item.DshItems;
import com.dushiyineng.power.PowerBlock;
import com.dushiyineng.power.PowerGridService;
import com.dushiyineng.power.PowerKind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 风力涡轮机的上部结构方块（3 节塔杆 + 1 节顶舱）。
 *
 * <p>对标 AcademyCraft-Reborn 的 WindGenBase / Pillar / Top 多块结构：整台风机共 5 格高，
 * 只有最底下的 {@link DshBlocks#WIND_TURBINE} 是电网节点、持有方块实体与 GeckoLib 渲染；
 * 上面 4 格是不可见的碰撞/占位方块，模型由底座 BER 一次画完。
 *
 * <p>不能单独合成/放置；由底座放置时自动补齐（{@link PowerBlock#setPlacedBy}）。
 * 拆掉任意一节都会整座回收，并掉落一个「风力涡轮机」物品。
 */
public final class WindPartBlock extends Block {
	public static final int HEIGHT = 5; // 底座 + 3 节塔杆 + 顶舱
	public static final int TOWER_COUNT = 3;
	private static final VoxelShape SHAFT_SHAPE = Shapes.box(6.5 / 16.0, 0.0, 6.5 / 16.0,
			9.5 / 16.0, 1.0, 9.5 / 16.0);
	private static final VoxelShape TOP_SHAPE = Shapes.box(4.0 / 16.0, 0.0, 4.0 / 16.0,
			12.0 / 16.0, 1.0, 12.0 / 16.0);
	/** 防止「底座 onRemove → 拆子块 → 子块 onRemove → 再拆底座」的递归。 */
	private static boolean cleaning;

	private final boolean top;

	public WindPartBlock(boolean top, BlockBehaviour.Properties properties) {
		super(properties);
		this.top = top;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return null; // 只能随底座自动生成
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return top ? TOP_SHAPE : SHAFT_SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return getShape(state, level, pos, context);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
			BlockPos base = findBase(level, pos);
			if (base != null) {
				PowerGridService.openTerminal(serverPlayer, base);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (!state.is(newState.getBlock()) && !level.isClientSide && !cleaning) {
			BlockPos base = findBase(level, pos);
			if (base != null) {
				removeTower(level, base, true);
			}
		}
		super.onRemove(state, level, pos, newState, movedByPiston);
	}

	/** 从任意一节塔杆 / 顶舱向下找底座（最多 4 格）。 */
	@Nullable
	public static BlockPos findBase(Level level, BlockPos pos) {
		for (int i = 1; i <= 4; i++) {
			BlockPos candidate = pos.below(i);
			if (level.getBlockState(candidate).getBlock() instanceof PowerBlock power
					&& power.kind() == PowerKind.WIND) {
				return candidate;
			}
		}
		return null;
	}

	public static boolean isTowerBlock(Block block) {
		return block == DshBlocks.WIND_TURBINE || block == DshBlocks.WIND_TOWER || block == DshBlocks.WIND_TOP;
	}

	/**
	 * 拆除整座风机：底座 + 全部占位块；可选掉落一个底座物品。
	 * 供底座 {@code onRemove} 和塔杆 {@code onRemove} 共用，内部带递归守卫。
	 */
	public static void removeTower(Level level, BlockPos base, boolean drop) {
		if (cleaning) {
			return;
		}
		cleaning = true;
		try {
			for (int i = 0; i < HEIGHT; i++) {
				BlockPos p = base.above(i);
				if (isTowerBlock(level.getBlockState(p).getBlock())) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
			if (drop) {
				Block.popResource(level, base, new ItemStack(DshItems.WIND_TURBINE));
			}
		} finally {
			cleaning = false;
		}
	}
}
