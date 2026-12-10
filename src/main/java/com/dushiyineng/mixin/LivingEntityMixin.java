package com.dushiyineng.mixin;

import com.dushiyineng.combat.GuardController;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 防御的伤害入口。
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
}
