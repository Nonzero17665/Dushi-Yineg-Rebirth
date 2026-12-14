package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家阵营快照。只读服务端下发的内容，客户端不自行推断关系。
 */
public final class ClientFactions {
	private static String primaryFaction = "";
	private static List<String> memberships = List.of();
	private static List<DshNetworking.FactionView> factions = List.of();

	private ClientFactions() {
	}

	public static void apply(DshNetworking.FactionSyncPayload payload) {
		primaryFaction = payload.primaryFaction();
		memberships = List.copyOf(payload.memberships());
		factions = List.copyOf(payload.factions());
	}

	public static String primaryFaction() {
		return primaryFaction;
	}

	public static List<String> memberships() {
		return memberships;
	}

	public static List<DshNetworking.FactionView> factions() {
		return factions;
	}

	@Nullable
	public static DshNetworking.FactionView faction(String id) {
		for (DshNetworking.FactionView view : factions) {
			if (view.id().equals(id)) {
				return view;
			}
		}
		return null;
	}

	public static void clear() {
		primaryFaction = "";
		memberships = List.of();
		factions = List.of();
	}
}
