package com.dushiyineng.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 客户端设置。
 *
 * <p>只存开关，不存数值 —— 数值会让玩家调出"最优解"，而这套战斗的前提是没有最优解。
 *
 * <p>写盘失败不弹窗、不抛异常，只记一条日志：设置丢了是小事，进不去游戏是大事。
 */
public final class DshClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "dushiyineng-client.json";

	private static boolean guardSpark = true;
	private static boolean hitStop = true;
	private static boolean screenShake = false;
	private static boolean lockPanelInCombat = true;

	private DshClientConfig() {
	}

	public static void load() {
		Path path = path();
		if (!Files.exists(path)) {
			return;
		}
		try {
			JsonObject root = GSON.fromJson(Files.readString(path), JsonObject.class);
			if (root == null) {
				return;
			}
			guardSpark = read(root, "guardSpark", guardSpark);
			hitStop = read(root, "hitStop", hitStop);
			screenShake = read(root, "screenShake", screenShake);
			lockPanelInCombat = read(root, "lockPanelInCombat", lockPanelInCombat);
		} catch (Exception exception) {
			// 文件坏了就用默认值，不要因为一份配置让客户端起不来
			System.err.println("[dushiyineng] 读取客户端设置失败，使用默认值: " + exception.getMessage());
		}
	}

	public static void save() {
		JsonObject root = new JsonObject();
		root.addProperty("guardSpark", guardSpark);
		root.addProperty("hitStop", hitStop);
		root.addProperty("screenShake", screenShake);
		root.addProperty("lockPanelInCombat", lockPanelInCombat);
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(root));
		} catch (IOException exception) {
			System.err.println("[dushiyineng] 写入客户端设置失败: " + exception.getMessage());
		}
	}

	private static boolean read(JsonObject root, String key, boolean fallback) {
		return root.has(key) ? root.get(key).getAsBoolean() : fallback;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
	}

	public static boolean guardSpark() {
		return guardSpark;
	}

	public static boolean hitStop() {
		return hitStop;
	}

	public static boolean screenShake() {
		return screenShake;
	}

	public static boolean lockPanelInCombat() {
		return lockPanelInCombat;
	}

	public static void toggleGuardSpark() {
		guardSpark = !guardSpark;
		save();
	}

	public static void toggleHitStop() {
		hitStop = !hitStop;
		save();
	}

	public static void toggleScreenShake() {
		screenShake = !screenShake;
		save();
	}

	public static void toggleLockPanel() {
		lockPanelInCombat = !lockPanelInCombat;
		save();
	}
}
