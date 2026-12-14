package com.dushiyineng.mixin;

import com.dushiyineng.combat.TimeDomain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 极速者「时感」的实体减速入口。
 *
 * <p>做法不是改速度，而是<b>跳过某些 tick</b>：按相位推进，流速 30% 就是每 10 tick 跑 3 次。
 * 这样怪物连 AI、寻路、挥爪动作一起变慢，而不只是"走得慢"。
 *
 * <p>玩家不在这里跳过（玩家的位置由客户端算），他们的减速走移速属性修饰符，见 TimeDomain。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
	private void dushiyineng$timeSlow(Entity entity, CallbackInfo callback) {
		if (TimeDomain.shouldSkipTick((ServerLevel) (Object) this, entity)) {
			callback.cancel();
		}
	}
}
