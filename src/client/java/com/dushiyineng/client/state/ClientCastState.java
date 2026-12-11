package com.dushiyineng.client.state;

/**
 * 本地玩家是否正在放技能。
 *
 * <p>只由服务端的起手/结束包驱动 —— 客户端不预测，避免出现"客户端以为在打、服务端已经中断"时
 * 面板被锁住却没人解释的情况。
 */
public final class ClientCastState {
	private static boolean casting;

	private ClientCastState() {
	}

	public static void set(boolean value) {
		casting = value;
	}

	public static boolean isCasting() {
		return casting;
	}
}
