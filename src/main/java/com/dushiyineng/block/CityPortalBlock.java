package com.dushiyineng.block;

import com.dushiyineng.city.CityService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 城市传送门。右键即传送；不要求手持物品，避免玩家还要找钥匙。
 * 服务端决定目的地，客户端只负责显示方块。
 */
public class CityPortalBlock extends Block {
	public CityPortalBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hitResult) {
		if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
			CityService.usePortal(serverPlayer, level.dimension().equals(CityService.CITY_KEY));
			return InteractionResult.CONSUME;
		}
		return InteractionResult.SUCCESS;
	}
}
