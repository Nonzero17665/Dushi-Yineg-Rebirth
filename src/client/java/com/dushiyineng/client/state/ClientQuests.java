package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;
import java.util.List;
import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端持有的委托板快照。只由服务端同步驱动，客户端不预测任何进度。
 * 选中项与提示信息是纯本地 UI 状态，不参与判定。
 */
public final class ClientQuests {
	private static List<DshNetworking.QuestView> quests = List.of();
	private static String selectedId = "";
	private static String message = "";
	private static boolean success;
	private static long messageUntil;

	private ClientQuests() {
	}

	public static void set(List<DshNetworking.QuestView> views) {
		quests = List.copyOf(views);
		if (selectedId.isBlank() || find(selectedId) == null) {
			selectedId = quests.isEmpty() ? "" : quests.get(0).id();
		}
	}

	public static List<DshNetworking.QuestView> quests() {
		return quests;
	}

	@Nullable
	public static DshNetworking.QuestView selected() {
		return find(selectedId);
	}

	public static void select(String id) {
		selectedId = id;
	}

	public static void toast(String text, boolean ok) {
		message = text == null ? "" : text;
		success = ok;
		messageUntil = Util.getMillis() + 4000L;
	}

	public static String message() {
		return Util.getMillis() <= messageUntil ? message : "";
	}

	public static boolean success() {
		return success;
	}

	public static void clear() {
		quests = List.of();
		selectedId = "";
		message = "";
		messageUntil = 0L;
	}

	@Nullable
	private static DshNetworking.QuestView find(String id) {
		for (DshNetworking.QuestView view : quests) {
			if (view.id().equals(id)) {
				return view;
			}
		}
		return null;
	}
}
