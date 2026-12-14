package com.dushiyineng.client.vfx;

import com.dushiyineng.Dushiyineng;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 发光层：亮部提取 → 模糊 → 加法回合成，给大范围技能一层真正的画面辉光。 */
public final class ScreenBloomFx {
	private static final ResourceLocation POST =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shaders/post/vfx_bloom.json");
	private static PostChain chain;
	private static boolean failed;
	private static float strength;
	private static int ticks;

	private ScreenBloomFx() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		WorldRenderEvents.LAST.register(ScreenBloomFx::render);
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
		if (ticks > 0) {
			ticks--;
			strength *= 0.92F;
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
			post.setUniform("Strength", strength);
			post.process(partialTick);
		} catch (RuntimeException exception) {
			if (!failed) {
				failed = true;
				Dushiyineng.LOGGER.warn("[vfx] Bloom shader 渲染失败，已降级", exception);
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
			Dushiyineng.LOGGER.warn("[vfx] 无法加载 Bloom shader，已降级", exception);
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
