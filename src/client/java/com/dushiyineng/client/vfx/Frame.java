package com.dushiyineng.client.vfx;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 一帧的镜头状态。每帧捕获一次，所有特效共用，省掉逐特效重复算镜头朝向。
 *
 * <p>{@code right}/{@code up} 是"镜头空间的 x/y 轴"在世界里的方向 ——
 * 面向镜头的方片就是沿这两根轴铺开的，和原版粒子的算法一致。
 */
final class Frame {
	final double camX;
	final double camY;
	final double camZ;
	final Vector3f right = new Vector3f();
	final Vector3f up = new Vector3f();
	/** 镜头旋转的逆：把世界方向变回镜头空间。 */
	final Quaternionf inverse = new Quaternionf();

	Frame(Camera camera) {
		Vec3 position = camera.getPosition();
		this.camX = position.x;
		this.camY = position.y;
		this.camZ = position.z;
		Quaternionf rotation = camera.rotation();
		this.right.set(1.0F, 0.0F, 0.0F).rotate(rotation);
		this.up.set(0.0F, 1.0F, 0.0F).rotate(rotation);
		this.inverse.set(rotation).invert();
	}
}
