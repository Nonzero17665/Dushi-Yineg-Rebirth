package com.dushiyineng.mixin;

import com.dushiyineng.combat.TimeDomain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块随机刻的冻结入口（作物生长、草蔓延、雪融化都走随机刻）。
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V",
			at = @At("HEAD"), cancellable = true)
	private void dushiyineng$freezeRandomTick(ServerLevel level, BlockPos pos, RandomSource random,
			CallbackInfo callback) {
		if (TimeDomain.shouldFreezeRandom(level, pos)) {
			callback.cancel();
		}
	}
}
