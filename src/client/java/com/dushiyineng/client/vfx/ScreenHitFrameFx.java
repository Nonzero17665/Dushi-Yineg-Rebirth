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
 * 命中冲击帧：白闪 + 从命中点往外冲的放射速度线 + 一帧色散。
 *
 * <p>和 {@link ScreenImpactFx} 分工：那个是"波前经过画面的位移"（空间感），
 * 这个是"画面被这一下打亮了"（重量感）。两个叠在一起，命中才有"又重又实"的读感。
 *
 * <p>只在镜头附近、且真的打中时才触发 —— 远处别人打架不该推本地玩家的屏幕。
 */
public final class ScreenHitFrameFx {
	private static final ResourceLocation POST =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "shaders/post/hit_frame.json");
	private static PostChain chain;
	private static boolean failed;
	private static float strength;
	private static int ticks;
	private static int total;

	private ScreenHitFrameFx() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		WorldRenderEvents.LAST.register(ScreenHitFrameFx::render);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
	}

	/**
	 * 叠一次冲击帧。
	 *
	 * @param amount 0～1，越重白闪越狠、速度线越亮
	 * @param durationTicks 持续 tick，建议 2～4
	 */
	public static void trigger(float amount, int durationTicks) {
		if (amount <= 0.0F || durationTicks <= 0 || !VfxQuality.postProcessing()) {
			return;
		}
		int duration = Mth.clamp(durationTicks, 1, 6);
		// 连击时保留最长的一段，并从新的这一下重新开始；短促连打不会把前一次拦腰截断
		total = Math.max(total, duration);
		ticks = total;
		strength = Math.max(strength, Mth.clamp(amount * VfxQuality.postScale(), 0.0F, 0.90F));
	}

	private static void tick() {
		if (ticks > 0) {
			ticks--;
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
			post.setUniform("Strength", strength * (1.0F - 0.30F * phase));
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
			// PostChain 构造只建 pass，不下发正交矩阵；不 resize 的话 ProjMat 是 null
			chain.resize(client.getMainRenderTarget().width, client.getMainRenderTarget().height);
			return chain;
		} catch (Exception exception) {
			failed = true;
			Dushiyineng.LOGGER.warn("[vfx] 无法加载冲击帧 shader，已降级", exception);
			return null;
		}
	}

	static void clear() {
		strength = 0.0F;
		ticks = 0;
		total = 0;
		if (chain != null) {
			chain.close();
			chain = null;
		}
	}
}
