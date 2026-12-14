package com.dushiyineng.mixin.client;

import com.dushiyineng.client.vfx.CameraShake;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把镜头震动接到主镜头上。
 *
 * <p>Fabric 1.21.1 没有"改镜头"的事件，只能在 {@code Camera#setup} 收尾时补一手。
 * 只挪位置和朝向，不碰玩家实体 —— 抖的是镜头，不是人，准星和实际朝向都不变。
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private float yRot;
	@Shadow
	private float xRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "setup", at = @At("RETURN"))
	private void dushiyineng$applyShake(BlockGetter level, Entity entity, boolean thirdPerson, boolean reducedFog,
			float partialTick, CallbackInfo ci) {
		Camera camera = (Camera) (Object) this;
		float[] shake = CameraShake.offset(camera, partialTick);
		if (shake == null) {
			return;
		}
		// 用还没改过的朝向算三根轴，再分别沿"前/上/右"挪位置
		Vec3 look = new Vec3(camera.getLookVector());
		Vec3 up = new Vec3(camera.getUpVector());
		Vec3 right = look.cross(up);
		Vec3 offset = look.scale(shake[0]).add(up.scale(shake[1])).add(right.scale(shake[2]));
		Vec3 position = camera.getPosition();
		this.setPosition(position.x + offset.x, position.y + offset.y, position.z + offset.z);
		this.setRotation(this.yRot + shake[3], this.xRot + shake[4]);
	}
}
