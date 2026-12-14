package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

/**
 * 时间轴占位：先等待若干 tick，再把子特效放进引擎。
 * 用来把“主爆点 → 余波 → 残留”拆成真正的先后层，而不是全部在同一帧出生。
 */
final class ScheduledFx extends Effect {
	private final int delay;
	private final Supplier<Effect> child;

	ScheduledFx(double x, double y, double z, int delay, Supplier<Effect> child) {
		super(x, y, z, Math.max(1, delay));
		this.delay = Math.max(1, delay);
		this.child = child;
	}

	@Override
	void tick(ClientLevel level) {
		px = x;
		py = y;
		pz = z;
		if (age++ >= delay) {
			Effect effect = child.get();
			if (effect != null) {
				SkillFxEngine.add(effect);
			}
			dead = true;
		}
	}

	@Override
	void write(BufferBuilder buffer, Frame frame, float partialTick) {
		// 不自己画，只负责在时间轴到点时创建子特效。
	}

	@Override
	boolean additive() {
		return true;
	}

	@Override
	ResourceLocation texture() {
		return VfxTextures.SOFT_GLOW;
	}
}
