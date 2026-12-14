package com.dushiyineng.mixin;

import com.dushiyineng.combat.ChargeController;
import com.dushiyineng.combat.DodgeState;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SpeedsterDodge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
		LivingEntity self = (LivingEntity) (Object) this;
		// 闪避的无敌帧：整段动作里完全不吃伤害
		if (DodgeState.isDodging(self)) {
			return 0.0F;
		}
		float guarded = GuardController.modifyIncoming(self, source, amount);
		if (guarded <= 0.0F) {
			return guarded;
		}
		// 评定减伤 + 能量护盾：放在格挡之后，格挡挡掉的部分不再扣能量
		if (self instanceof ServerPlayer player) {
			return com.dushiyineng.combat.GradeDefense.modify(player, source, guarded);
		}
		return guarded;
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
		if (self.level() instanceof ServerLevel serverLevel) {
			// 被动闪避先抢一手：闪掉了就不吃伤害、也不打断正在出的招。
			// 这个入口与 ALLOW_DAMAGE 事件谁先跑都不影响结果：先闪掉就有无敌帧，
			// 后到的那条路径看到无敌帧会直接放行/取消伤害。
			if (self instanceof ServerPlayer player && SpeedsterDodge.tryDodge(player, source)) {
				return;
			}
			// 无敌帧里挨打不算打断：后空翻不能被蹭一下就白给
			if (DodgeState.isDodging(self)) {
				return;
			}
			// 蓄力与出招互斥，但两个入口都走同一个"受伤即断"。
			ChargeController.interrupt(serverLevel, self);
			if (SkillCaster.isCasting(self)) {
				SkillCaster.interrupt(serverLevel, self);
			}
		}
	}
}
