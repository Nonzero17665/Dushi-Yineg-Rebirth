package com.dushiyineng.block;

import com.dushiyineng.city.CityTransitService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 城市公交/地铁站牌。右键按当前线路前往下一站。 */
public class CityTransitBlock extends Block {
	public CityTransitBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hitResult) {
		if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
			CityTransitService.ride(serverPlayer, pos);
			return InteractionResult.CONSUME;
		}
		return InteractionResult.SUCCESS;
	}
}
