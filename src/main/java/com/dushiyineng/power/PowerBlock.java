package com.dushiyineng.power;

import com.mojang.serialization.MapCodec;
import com.dushiyineng.block.DshBlocks;
import com.dushiyineng.block.WindPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 电力设施方块。右键任意一个都会把该节点的实时快照发到客户端，打开统一的「城市电网终端」界面。
 *
 * <p>朝向用于 GeckoLib 方块渲染：风机转子、光伏追踪面、开发机屏幕都朝玩家放置时的正面。
 */
public final class PowerBlock extends BaseEntityBlock {
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

	private final PowerKind kind;

	public PowerBlock(PowerKind kind, BlockBehaviour.Properties properties) {
		super(properties);
		this.kind = kind;
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	public PowerKind kind() {
		return kind;
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(properties -> new PowerBlock(kind, properties));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
		if (kind == PowerKind.WIND) {
			// 5 格高多块结构（底座 + 3 塔杆 + 顶舱）：上方必须留出足够净空。
			BlockPos base = context.getClickedPos();
			for (int i = 1; i < WindPartBlock.HEIGHT; i++) {
				if (!context.getLevel().getBlockState(base.above(i)).canBeReplaced(context)) {
					return null;
				}
			}
		}
		return state;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (kind == PowerKind.WIND && !level.isClientSide) {
			for (int i = 1; i <= WindPartBlock.TOWER_COUNT; i++) {
				level.setBlock(pos.above(i), DshBlocks.WIND_TOWER.defaultBlockState(), 3);
			}
			level.setBlock(pos.above(WindPartBlock.HEIGHT - 1), DshBlocks.WIND_TOP.defaultBlockState(), 3);
		}
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (kind == PowerKind.WIND && !state.is(newState.getBlock()) && !level.isClientSide) {
			WindPartBlock.removeTower(level, pos, false);
		}
		super.onRemove(state, level, pos, newState, movedByPiston);
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PowerBlockEntity(pos, state);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
			Player player, BlockHitResult hit) {
		if (level instanceof net.minecraft.server.level.ServerLevel && player instanceof ServerPlayer serverPlayer) {
			PowerGridService.openTerminal(serverPlayer, pos);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
			Player player, InteractionHand hand, BlockHitResult hit) {
		return useWithoutItem(state, level, pos, player, hit) == InteractionResult.SUCCESS
				? ItemInteractionResult.sidedSuccess(level.isClientSide())
				: ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}
}
