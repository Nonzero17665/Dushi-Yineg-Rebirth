package com.dushiyineng.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

/** 特效质量分级：低粒子设置时关掉全屏后处理，避免低配机被 shader 拖垮。 */
public final class VfxQuality {
	private VfxQuality() {
	}

	public static boolean postProcessing() {
		Minecraft client = Minecraft.getInstance();
		if (client.options == null) {
			return true;
		}
		return client.options.particles().get() != ParticleStatus.MINIMAL;
	}

	public static float postScale() {
		Minecraft client = Minecraft.getInstance();
		if (client.options == null) {
			return 1.0F;
		}
		return switch (client.options.particles().get()) {
			case MINIMAL -> 0.0F;
			case DECREASED -> 0.55F;
			case ALL -> 1.0F;
		};
	}

	/** 网格/序列帧的顶点密度：最低档保留轮廓，不保留细分。 */
	public static int meshSegments(int full) {
		Minecraft client = Minecraft.getInstance();
		if (client.options == null) {
			return full;
		}
		return switch (client.options.particles().get()) {
			case MINIMAL -> Math.min(full, 4);
			case DECREASED -> Math.min(full, 7);
			case ALL -> full;
		};
	}

	/** 挥击抹痕是额外几张面片，粒子设为最低时自动关，避免低配机/晕 3D 玩家负担。 */
	public static boolean slashSmear() {
		Minecraft client = Minecraft.getInstance();
		return client.options == null || client.options.particles().get() != ParticleStatus.MINIMAL;
	}
}
