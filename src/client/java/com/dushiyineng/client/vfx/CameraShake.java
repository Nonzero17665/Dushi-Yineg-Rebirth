package com.dushiyineng.client.vfx;

import com.dushiyineng.client.config.DshClientConfig;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 镜头震动。只动镜头，不动玩家 —— 视角晃一下，准星和实际朝向都不变。
 *
 * <p>幅度随离震源的距离衰减，随时间平方衰减；抖动用几个不通约的正弦叠加，
 * 而不是每帧随机：随机的抖法在帧率高低不一时观感完全不同，正弦叠出来永远是顺的。
 *
 * <p>受设置页的"屏幕晃动"开关控制。
 */
public final class CameraShake {
	/** 震动能传多远（格）。 */
	private static final double RANGE = 18.0;
	private static final int MAX_SHAKES = 8;
	private static final List<Shake> ACTIVE = new ArrayList<>();
	private static long ticks;

	private static final class Shake {
		private final double x;
		private final double y;
		private final double z;
		private final float strength;
		private final int total;
		private final float seed;
		private final double dx;
		private final double dy;
		private final double dz;
		private final boolean directional;
		private float left;

		private Shake(double x, double y, double z, float strength, int total, float seed,
				double dx, double dy, double dz, boolean directional) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.strength = strength;
			this.total = total;
			this.left = total;
			this.seed = seed;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.directional = directional;
		}
	}

	private CameraShake() {
	}

	/**
	 * 在某个位置放一次震动。离本地玩家越远越轻，超出范围的没有感觉。
	 *
	 * @param strength 0～1，震源处的强度
	 * @param durationTicks 持续 tick
	 */
	public static void add(Vec3 at, float strength, int durationTicks) {
		add(at, strength, durationTicks, null);
	}

	/**
	 * 带方向的冲击：除了随机震颤，再让镜头沿受击方向被推一下。
	 * 命中时用这个版本，才像一拳真的落在目标身上，而不是在原地抖。
	 */
	public static void add(Vec3 at, float strength, int durationTicks, @Nullable Vec3 direction) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || strength <= 0.0F || durationTicks <= 0) {
			return;
		}
		double distance = client.player.position().distanceTo(at);
		float falloff = Mth.clamp(1.0F - (float) (distance / RANGE), 0.0F, 1.0F);
		if (falloff <= 0.0F) {
			return;
		}
		if (ACTIVE.size() >= MAX_SHAKES) {
			ACTIVE.remove(0);
		}
		boolean directional = direction != null && direction.lengthSqr() > 1.0E-8;
		Vec3 dir = directional ? direction.normalize() : Vec3.ZERO;
		ACTIVE.add(new Shake(at.x, at.y, at.z, strength * falloff, durationTicks,
				(float) (Math.random() * 1000.0), dir.x, dir.y, dir.z, directional));
	}

	/**
	 * 当前帧的镜头偏移。
	 *
	 * @return {@code {前, 上, 右, 偏航角(度), 俯仰角(度)}}；没有震动时返回 null
	 */
	public static float[] offset(Camera camera, float partialTick) {
		if (ACTIVE.isEmpty() || !DshClientConfig.screenShake()) {
			return null;
		}
		// 只晃主镜头：别的模组拿来截图、渲染界面的镜头不该跟着抖
		if (camera != Minecraft.getInstance().gameRenderer.getMainCamera()) {
			return null;
		}
		double time = (ticks + partialTick) * 0.13D;
		Vec3 look = new Vec3(camera.getLookVector());
		Vec3 camUp = new Vec3(camera.getUpVector());
		Vec3 camRight = look.cross(camUp);
		float forward = 0.0F;
		float up = 0.0F;
		float right = 0.0F;
		float yaw = 0.0F;
		float pitch = 0.0F;
		for (Shake shake : ACTIVE) {
			float envelope = shake.left / shake.total;
			float amount = shake.strength * envelope * envelope;
			forward += (float) noise(time, shake.seed) * amount * 0.06D;
			up += (float) noise(time, shake.seed + 11.3F) * amount * 0.12D;
			right += (float) noise(time, shake.seed + 23.7F) * amount * 0.10D;
			// 角度给得比位移大方：隔着二十格的一记震地也要"传到"眼睛里，
			// 但峰值也就一两度，不会晃到晕
			yaw += (float) noise(time, shake.seed + 37.1F) * amount * 3.0D;
			pitch += (float) noise(time, shake.seed + 51.9F) * amount * 2.2D;
			if (shake.directional) {
				// 受击方向投影到镜头三轴：正面吃拳时镜头往后缩，侧向命中时左右顶一下。
				double along = shake.dx * look.x + shake.dy * look.y + shake.dz * look.z;
				double lateral = shake.dx * camRight.x + shake.dy * camRight.y + shake.dz * camRight.z;
				double vertical = shake.dx * camUp.x + shake.dy * camUp.y + shake.dz * camUp.z;
				// 首帧最先感觉到的是"被推"，随后才交给随机噪声收尾。
				float kick = shake.strength * envelope * envelope * 0.16F;
				kick *= (float) (0.55D + 0.45D * Math.max(0.0D, along));
				forward -= (float) (along * kick);
				right += (float) (lateral * kick);
				up += (float) (vertical * kick * 0.30D);
			}
		}
		return new float[] {forward, up, right, yaw, pitch};
	}

	/** -1 ～ 1 的平滑伪噪声。三个频率不通约，不会出现明显的重复节拍。 */
	private static double noise(double time, float seed) {
		return Math.sin(time * 23.7D + seed) * 0.5D
				+ Math.sin(time * 41.3D + seed * 1.7D) * 0.35D
				+ Math.sin(time * 67.9D + seed * 2.9D) * 0.15D;
	}

	static void tick() {
		ticks++;
		Iterator<Shake> iterator = ACTIVE.iterator();
		while (iterator.hasNext()) {
			Shake shake = iterator.next();
			if (--shake.left <= 0.0F) {
				iterator.remove();
			}
		}
	}

	static void clear() {
		ACTIVE.clear();
	}
}
