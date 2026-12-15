package com.dushiyineng.mixin;

import com.dushiyineng.combat.DamagePolicy;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Player 覆写了 {@code actuallyHurt} 且不调用 super，所以入伤入口必须在 Player 上再挂一次；
 * LivingEntity 上那一份只负责非玩家实体。两处都进 {@link DamagePolicy}。
 */
@Mixin(Player.class)
public abstract class PlayerDamageMixin {
	@ModifyVariable(
			method = "actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V",
			at = @At("HEAD"),
			argsOnly = true,
			ordinal = 0)
	private float dushiyineng$guardIncoming(float amount, DamageSource source) {
		return DamagePolicy.modifyIncoming((Player) (Object) this, source, amount);
	}
}
