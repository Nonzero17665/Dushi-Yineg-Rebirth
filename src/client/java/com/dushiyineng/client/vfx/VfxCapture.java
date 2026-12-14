package com.dushiyineng.client.vfx;

import com.dushiyineng.Dushiyineng;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.io.IOException;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * 排查用自动截图。环境变量 {@code DSH_VFX_SHOT_DIR} 指定输出目录后，
 * 每隔几个客户端 tick 把游戏自己的画面存一张（{@code DSH_VFX_SHOT_EVERY} 控制间隔，默认 4）。
 *
 * <p>为什么不让外部工具去抓窗口：特效只持续两三 tick，外部截图的时机对不上；
 * 而且这里读的是游戏自己的帧缓冲，看到的就是玩家真正看到的那一帧，连 HUD 都在。
 * 不设环境变量时这个类什么都不做。
 */
final class VfxCapture {
	private static final File DIRECTORY = directory();
	private static final int INTERVAL = interval();
	private static long ticks;
	private static boolean failed;

	private VfxCapture() {
	}

	static void tick(Minecraft client) {
		if (DIRECTORY == null || failed || client.level == null || client.player == null) {
			return;
		}
		if (ticks++ % INTERVAL != 0) {
			return;
		}
		// 和原版 F2 同一个时机：帧缓冲里还留着上一帧，主渲染目标要到下一帧开头才清
		RenderTarget target = client.getMainRenderTarget();
		NativeImage image = Screenshot.takeScreenshot(target);
		File file = new File(DIRECTORY, String.format("%06d.png", ticks));
		Util.ioPool().execute(() -> {
			try {
				image.writeToFile(file);
			} catch (IOException exception) {
				failed = true;
				Dushiyineng.LOGGER.warn("[vfx] 自动截图写入失败，已停止", exception);
			} finally {
				image.close();
			}
		});
	}

	private static File directory() {
		String raw = System.getenv("DSH_VFX_SHOT_DIR");
		if (raw == null || raw.isBlank()) {
			return null;
		}
		File directory = new File(raw);
		return directory.isDirectory() || directory.mkdirs() ? directory : null;
	}

	private static int interval() {
		String raw = System.getenv("DSH_VFX_SHOT_EVERY");
		if (raw == null) {
			return 4;
		}
		try {
			return Math.max(1, Integer.parseInt(raw.trim()));
		} catch (NumberFormatException exception) {
			return 4;
		}
	}
}
