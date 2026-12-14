package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

/**
 * 一个正在播放的特效。
 *
 * <p>状态在客户端 tick 推进，渲染帧按 partialTick 在上一 tick 与当前 tick 之间插值 ——
 * 这样 20 tick/s 的模拟在 120 帧的屏幕上也是连续的，不会一格一格跳。
 *
 * <p>坐标一律是世界坐标（double），写顶点时才减去镜头位置：远离原点时 float 会丢精度，
 * 原版地形和粒子也都是相机相对的。
 */
abstract class Effect {
	/** 全亮的光照贴图坐标（天光 240、方块光 240）。发光体用它，不跟着环境变暗。 */
	static final int FULL_BRIGHT = 0xF000F0;

	/** 当前 tick 与上一 tick 的位置。 */
	double x;
	double y;
	double z;
	double px;
	double py;
	double pz;
	int age;
	int life;
	int light = FULL_BRIGHT;
	boolean dead;

	Effect(double x, double y, double z, int life) {
		this.x = this.px = x;
		this.y = this.py = y;
		this.z = this.pz = z;
		this.life = Math.max(1, life);
	}

	/** 已经播放的比例，0 → 1。 */
	float progress(float partialTick) {
		return Math.min(1.0F, (age + partialTick) / life);
	}

	/** 自出生起经过的时间（tick，含小数）。 */
	float time(float partialTick) {
		return age + partialTick;
	}

	double lerpX(float partialTick) {
		return px + (x - px) * partialTick;
	}

	double lerpY(float partialTick) {
		return py + (y - py) * partialTick;
	}

	double lerpZ(float partialTick) {
		return pz + (z - pz) * partialTick;
	}

	/** 推进一 tick。 */
	abstract void tick(ClientLevel level);

	/** 把顶点写进批次。引擎保证调用时已经绑好了这张特效的贴图与混合方式。 */
	abstract void write(BufferBuilder buffer, Frame frame, float partialTick);

	/** 加法混合与绘制顺序无关；普通透明混合要从远到近。 */
	abstract boolean additive();

	abstract ResourceLocation texture();
}
