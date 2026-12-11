package com.dushiyineng.mixin;

import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 防御与打断的伤害入口。
 *
 * <p>为什么非要用 mixin：Fabric 的 {@code ServerLivingEntityEvents.ALLOW_DAMAGE} 只能返回
 * "挡或不挡"，做不出一百点的伤害被削到四点这种连续减伤。这里只改伤害数值，
 * 不取消事件、不改结算流程 —— 是对原版侵入最小的位置。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@ModifyVariable(
			method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"),
			argsOnly = true,
			ordinal = 0)
	private float dushiyineng$guardIncoming(float amount, DamageSource source) {
		return GuardController.modifyIncoming((LivingEntity) (Object) this, source, amount);
	}

	/**
	 * 受伤打断：出招期间被任何伤害打中，立刻结束这段动作。
	 *
	 * <p>在 HEAD 注入而不是 TAIL —— 只要伤害事件发生就打断，不等它结算完。
	 * 否则打了又被打断，会出现"这一下既打出去又中断了"的中间态。
	 */
	@Inject(
			method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"))
	private void dushiyineng$interruptOnHurt(DamageSource source, float amount,
			CallbackInfoReturnable<Boolean> callback) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level() instanceof ServerLevel serverLevel && SkillCaster.isCasting(self)) {
			SkillCaster.interrupt(serverLevel, self);
		}
	}
}
