package com.dushiyineng.mixin.client;

import com.dushiyineng.client.vfx.FovPunch;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 把命中镜头推拉接到 {@code GameRenderer#getFov} 的返回值上。
 *
 * <p>Fabric 1.21.1 没有"改 FOV"的事件，而视场角每帧都在这里算出来。
 * 只在返回值上乘一个倍率：不动设置项、不动玩家实体，也不和别的模组的 FOV 修改打架
 * （它们改的是同一个返回值，乘法天然可叠加）。
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void dushiyineng$fovPunch(Camera camera, float partialTick, boolean useFovSetting,
			CallbackInfoReturnable<Double> cir) {
		float factor = FovPunch.factor(partialTick);
		if (factor == 1.0F) {
			return;
		}
		cir.setReturnValue(cir.getReturnValueD() * factor);
	}
}
