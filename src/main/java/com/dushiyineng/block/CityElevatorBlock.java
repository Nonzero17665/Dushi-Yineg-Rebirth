package com.dushiyineng.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 城市电梯面板。右键上层，Shift+右键下层；按 4 格楼层高度移动。
 * 第一版不建立电梯井/楼层数据库，只做可用的垂直移动点。
 */
public class CityElevatorBlock extends Block {
	public CityElevatorBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hitResult) {
		if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
				&& level instanceof ServerLevel serverLevel) {
			double direction = serverPlayer.isShiftKeyDown() ? -4.0 : 4.0;
			double targetY = serverPlayer.getY() + direction;
			if (!standable(level, serverPlayer.getX(), targetY, serverPlayer.getZ())) {
				targetY = serverPlayer.getY() - direction;
			}
			if (standable(level, serverPlayer.getX(), targetY, serverPlayer.getZ())) {
				serverPlayer.teleportTo(serverLevel, serverPlayer.getX(), targetY, serverPlayer.getZ(),
						serverPlayer.getYRot(), serverPlayer.getXRot());
				serverPlayer.displayClientMessage(net.minecraft.network.chat.Component.literal(
						direction > 0 ? "电梯：上行" : "电梯：下行"), true);
			}
			return InteractionResult.CONSUME;
		}
		return InteractionResult.SUCCESS;
	}

	private static boolean standable(Level level, double x, double y, double z) {
		BlockPos feet = BlockPos.containing(x, y, z);
		return level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above())
				&& !level.isEmptyBlock(feet.below());
	}
}
