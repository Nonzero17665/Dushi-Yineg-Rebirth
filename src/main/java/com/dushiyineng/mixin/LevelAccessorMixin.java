package com.dushiyineng.mixin;

import com.dushiyineng.combat.TimeDomain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块计划刻的冻结入口（水、岩浆、红石、作物都靠计划刻推进）。
 *
 * <p>{@code scheduleTick} 是 {@link LevelAccessor} 上的默认方法，所以 mixin 打在接口上。
 * 冻结时把这次排期取消、记进重排队列；{@code TimeDomain} 会在相位放行后重新排一次
 * （重排时用 {@code rescheduling} 标志绕过这里，否则会无限递归）。
 */
@Mixin(LevelAccessor.class)
public interface LevelAccessorMixin {
	@Inject(method = "scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;I)V",
			at = @At("HEAD"), cancellable = true)
	default void dushiyineng$freezeBlockTick(BlockPos pos, Block block, int delay, CallbackInfo callback) {
		if (TimeDomain.deferBlockTick((LevelAccessor) (Object) this, pos, block, null)) {
			callback.cancel();
		}
	}

	@Inject(method = "scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;I)V",
			at = @At("HEAD"), cancellable = true)
	default void dushiyineng$freezeFluidTick(BlockPos pos, Fluid fluid, int delay, CallbackInfo callback) {
		if (TimeDomain.deferBlockTick((LevelAccessor) (Object) this, pos, null, fluid)) {
			callback.cancel();
		}
	}
}
