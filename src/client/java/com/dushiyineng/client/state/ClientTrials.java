package com.dushiyineng.client.state;

import com.dushiyineng.net.DshNetworking;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * 试炼板的客户端快照。全部来自服务端 {@code trial_sync}，本地不做任何判定。
 */
public final class ClientTrials {
	private static List<DshNetworking.TrialView> trials = List.of();
	@Nullable
	private static String selectedId;

	private ClientTrials() {
	}

	public static void set(List<DshNetworking.TrialView> views) {
		trials = List.copyOf(views);
		if (selectedId == null || trials.stream().noneMatch(view -> view.id().equals(selectedId))) {
			selectedId = trials.isEmpty() ? null : trials.get(0).id();
		}
	}

	public static List<DshNetworking.TrialView> trials() {
		return trials;
	}

	@Nullable
	public static DshNetworking.TrialView selected() {
		if (selectedId == null) {
			return null;
		}
		for (DshNetworking.TrialView view : trials) {
			if (view.id().equals(selectedId)) {
				return view;
			}
		}
		return null;
	}

	public static void select(String id) {
		selectedId = id;
	}
}
