package com.dushiyineng.client.vfx;

import com.dushiyineng.Dushiyineng;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 空间系屏幕扭曲。不是画一圈贴图，而是把主渲染目标送进自定义 PostChain：
 * 画面中心按空间裂缝的径向波发生位移，并带轻微 RGB 色差。
 *
 * <p>只在空间系技能命中/展开时短暂出现，幅度受上限保护；加载失败会静默降级，
 * 不会因为没有 shader 包把客户端打崩。
 */
public final class SpatialWarpFx {
	private static final ResourceLocation POST =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shaders/post/spatial_warp.json");
	private static PostChain chain;
	private static boolean failed;
	private static float strength;
	private static int ticks;
	private static float time;

	private SpatialWarpFx() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		WorldRenderEvents.LAST.register(SpatialWarpFx::render);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
	}

	public static void trigger(float amount, int duration) {
		if (amount <= 0.0F || duration <= 0 || !VfxQuality.postProcessing()) {
			return;
		}
		ticks = Math.max(ticks, duration);
		strength = Math.max(strength, Mth.clamp(amount * VfxQuality.postScale(), 0.0F, 0.42F));
	}

	private static void tick() {
		time += 1.0F;
		if (ticks > 0) {
			ticks--;
			strength *= 0.90F;
		} else {
			strength = 0.0F;
		}
	}

	private static void render(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
		if (strength <= 0.004F) {
			return;
		}
		PostChain post = chain();
		if (post == null) {
			return;
		}
		try {
			float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(true);
			post.setUniform("Warp", strength);
			post.setUniform("Time", time + partialTick);
			post.process(partialTick);
		} catch (RuntimeException exception) {
			if (!failed) {
				failed = true;
				Dushiyineng.LOGGER.warn("[vfx] 空间屏幕扭曲渲染失败，已关闭", exception);
			}
			clear();
		}
	}

	private static PostChain chain() {
		if (failed) {
			return null;
		}
		if (chain != null) {
			return chain;
		}
		try {
			Minecraft client = Minecraft.getInstance();
			chain = new PostChain(client.getTextureManager(), client.getResourceManager(),
					client.getMainRenderTarget(), POST);
			// PostChain 的构造只建 pass，不把正交矩阵下发；不 resize 的话 ProjMat 是 null。
			chain.resize(client.getMainRenderTarget().width, client.getMainRenderTarget().height);
			return chain;
		} catch (Exception exception) {
			failed = true;
			Dushiyineng.LOGGER.warn("[vfx] 无法加载空间扭曲 shader，已降级为普通粒子表现", exception);
			return null;
		}
	}

	private static void clear() {
		strength = 0.0F;
		ticks = 0;
		if (chain != null) {
			chain.close();
			chain = null;
		}
	}
}
