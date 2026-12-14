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
 * 命中冲击帧：波前从屏幕中心向外推、带一点色散、中心留一帧亮核。
 *
 * <p>它不是简单地把画面染白，而是让冲击波"经过"画面 —— 击中目标的那一瞬间，
 * 视觉上会有一帧被拳风推开的错觉。持续只有 2～4 tick，不会糊住连招的视线。
 */
public final class ScreenImpactFx {
	private static final ResourceLocation POST =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shaders/post/impact_wave.json");
	private static PostChain chain;
	private static boolean failed;
	private static float strength;
	private static int ticks;
	private static int total;

	private ScreenImpactFx() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		WorldRenderEvents.LAST.register(ScreenImpactFx::render);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
	}

	/**
	 * 叠一次冲击。
	 *
	 * @param amount 0～1，越大波前越明显
	 * @param durationTicks 持续 tick，建议 2～4
	 */
	public static void trigger(float amount, int durationTicks) {
		if (amount <= 0.0F || durationTicks <= 0 || !VfxQuality.postProcessing()) {
			return;
		}
		int duration = Mth.clamp(durationTicks, 1, 8);
		// 连续命中时保留最长的那一段，并从新的波前重新开始；短促连击不会把前一次拦腰截断。
		total = Math.max(total, duration);
		ticks = total;
		strength = Math.max(strength, Mth.clamp(amount * VfxQuality.postScale(), 0.0F, 0.42F));
	}

	private static void tick() {
		if (ticks > 0) {
			ticks--;
			strength *= 0.86F;
		} else {
			strength = 0.0F;
			total = 0;
		}
	}

	private static void render(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
		if (strength <= 0.004F || total <= 0) {
			return;
		}
		PostChain post = chain();
		if (post == null) {
			return;
		}
		try {
			float phase = Mth.clamp(1.0F - (float) ticks / total, 0.0F, 1.0F);
			float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(true);
			post.setUniform("Strength", strength * (0.45F + 0.55F * (1.0F - phase)));
			post.setUniform("Time", Mth.clamp(phase + partialTick / total, 0.0F, 1.0F));
			post.process(partialTick);
		} catch (RuntimeException exception) {
			if (!failed) {
				failed = true;
				Dushiyineng.LOGGER.warn("[vfx] 冲击帧 shader 渲染失败，已降级", exception);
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
			Dushiyineng.LOGGER.warn("[vfx] 无法加载冲击帧 shader，已降级", exception);
			return null;
		}
	}

	private static void clear() {
		strength = 0.0F;
		ticks = 0;
		total = 0;
		if (chain != null) {
			chain.close();
			chain = null;
		}
	}
}
