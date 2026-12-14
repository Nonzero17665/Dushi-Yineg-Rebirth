package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;

/**
 * 客户端持有的身体数据快照。
 *
 * <p>只读缓存，不参与任何计算 —— 能不能施法由服务端裁定，这里只是把服务端算好的结果画出来。
 */
public final class ClientProfile {
	private static float energy;
	private static float max = 100.0F;
	private static int physique = 20;
	private static int reaction = 20;
	private static int load = 20;
	private static int potency = 20;
	private static int freePoints;
	private static int statCap = 100;
	private static boolean guarding;

	private ClientProfile() {
	}

	public static void apply(DshNetworking.ProfileSyncPayload payload) {
		energy = payload.energy();
		max = Math.max(1.0F, payload.max());
		physique = payload.physique();
		reaction = payload.reaction();
		load = payload.load();
		potency = payload.potency();
		freePoints = payload.freePoints();
		statCap = payload.statCap();
		guarding = payload.guarding();
	}

	public static float energy() {
		return energy;
	}

	public static float max() {
		return max;
	}

	public static float energyRatio() {
		return Math.max(0.0F, Math.min(1.0F, energy / max));
	}

	public static int physique() {
		return physique;
	}

	public static int reaction() {
		return reaction;
	}

	public static int load() {
		return load;
	}

	public static int potency() {
		return potency;
	}

	public static int freePoints() {
		return freePoints;
	}

	public static int statCap() {
		return statCap;
	}

	public static boolean guarding() {
		return guarding;
	}
}
