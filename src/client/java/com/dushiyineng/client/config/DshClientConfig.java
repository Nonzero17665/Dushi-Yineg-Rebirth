package com.dushiyineng.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.dushiyineng.client.state.ClientAbility;
import com.dushiyineng.combat.SpeedsterSettings;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
	/** 技能命中时的镜头震动。重击的打击感有一半在这里，所以默认开；晕 3D 的玩家可以在设置页关掉。 */
	private static boolean screenShake = true;
	private static boolean lockPanelInCombat = true;
	/** 极速者「时缓」：世界流速百分比。只影响自己；下限随个人评定提升。 */
	private static int timeFlowPercent = 50;
	/** 公平模式：自己的移速也跟着流速变慢。 */
	private static boolean timeSelfSlowed = false;
	/** 「加速」技能倍率百分比：200 = 移速翻倍。 */
	private static int timeHastePercent = 200;
	/** 流速可调档位：直接点一行循环切换；低于当前评定下限的档位会被跳过。 */
	private static final int[] TIME_FLOW_STEPS = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
	/** 加速倍率档位。 */
	private static final int[] TIME_HASTE_STEPS = {150, 175, 200, 250, 300, 350, 400};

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
			if (root.has("timeFlowPercent")) {
				timeFlowPercent = root.get("timeFlowPercent").getAsInt();
			}
			if (root.has("timeSelfSlowed")) {
				timeSelfSlowed = root.get("timeSelfSlowed").getAsBoolean();
			}
			if (root.has("timeHastePercent")) {
				timeHastePercent = root.get("timeHastePercent").getAsInt();
			}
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
		root.addProperty("timeFlowPercent", timeFlowPercent);
		root.addProperty("timeSelfSlowed", timeSelfSlowed);
		root.addProperty("timeHastePercent", timeHastePercent);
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

	/** 把个人 hitstop 设置发给服务端，服务端每次命中时据此决定是否执行停顿。 */
	public static void sendCombatFeedbackSettings() {
		if (ClientPlayNetworking.canSend(DshNetworking.CombatFeedbackSettingsPayload.TYPE)) {
			ClientPlayNetworking.send(new DshNetworking.CombatFeedbackSettingsPayload(hitStop));
		}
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
		sendCombatFeedbackSettings();
	}

	public static void toggleScreenShake() {
		screenShake = !screenShake;
		save();
	}

	public static int timeFlowPercent() {
		return timeFlowPercent;
	}

	public static boolean timeSelfSlowed() {
		return timeSelfSlowed;
	}

	public static int timeHastePercent() {
		return timeHastePercent;
	}

	/** 当前评定的流速下限。 */
	public static int flowFloorPercent() {
		return SpeedsterSettings.minFlowPercent(ClientAbility.grade());
	}

	/** 实际生效的流速（设置低于当前评定下限时抬到下限）。 */
	public static int effectiveFlowPercent() {
		return Math.max(timeFlowPercent, flowFloorPercent());
	}

	/** 循环切换流速档位（跳过当前等级压不到的档），并把新设置同步给服务端。 */
	public static void cycleTimeFlow() {
		int floor = flowFloorPercent();
		int current = effectiveFlowPercent();
		int next = TIME_FLOW_STEPS[0];
		boolean picked = false;
		for (int step : TIME_FLOW_STEPS) {
			if (step < floor) {
				continue;
			}
			if (step > current) {
				next = step;
				picked = true;
				break;
			}
		}
		if (!picked) {
			// 已经是最高档：绕回当前等级能用的最低档
			for (int step : TIME_FLOW_STEPS) {
				if (step >= floor) {
					next = step;
					break;
				}
			}
		}
		timeFlowPercent = next;
		save();
		sendTimeSettings();
	}

	public static void toggleTimeSelfSlowed() {
		timeSelfSlowed = !timeSelfSlowed;
		save();
		sendTimeSettings();
	}

	/** 循环切换加速倍率档位。 */
	public static void cycleTimeHaste() {
		int index = 0;
		for (int i = 0; i < TIME_HASTE_STEPS.length; i++) {
			if (TIME_HASTE_STEPS[i] == timeHastePercent) {
				index = i;
				break;
			}
		}
		timeHastePercent = TIME_HASTE_STEPS[(index + 1) % TIME_HASTE_STEPS.length];
		save();
		sendTimeSettings();
	}

	/** 把设置发给服务端。没有连接时静默失败（单人从标题画面进来时会走到这里）。 */
	public static void sendTimeSettings() {
		if (ClientPlayNetworking.canSend(DshNetworking.TimeSettingsPayload.TYPE)) {
			ClientPlayNetworking.send(new DshNetworking.TimeSettingsPayload(
					timeFlowPercent, timeSelfSlowed, timeHastePercent));
		}
	}

	public static void toggleLockPanel() {
		lockPanelInCombat = !lockPanelInCombat;
		save();
	}
}
