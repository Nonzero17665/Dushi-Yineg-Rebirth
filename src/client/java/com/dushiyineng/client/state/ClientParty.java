package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;
import java.util.List;

/**
 * 队伍板的客户端快照。队伍关系由服务端裁决，这里只缓存最后一次同步。
 */
public final class ClientParty {
	private static DshNetworking.PartyInfo info =
			new DshNetworking.PartyInfo(List.of(), List.of(), false, 0, 4);

	private ClientParty() {
	}

	public static void set(DshNetworking.PartyInfo value) {
		info = value;
	}

	public static DshNetworking.PartyInfo info() {
		return info;
	}

	public static boolean inParty() {
		return info.size() > 0;
	}

	public static List<DshNetworking.PartyMemberView> members() {
		return info.members();
	}

	public static List<DshNetworking.PartyInviteView> invites() {
		return info.invites();
	}

	public static boolean isLeader() {
		return info.leader();
	}

	public static int size() {
		return info.size();
	}

	public static int maxSize() {
		return info.maxSize();
	}
}
