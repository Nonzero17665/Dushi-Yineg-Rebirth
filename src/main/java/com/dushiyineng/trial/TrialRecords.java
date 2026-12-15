package com.dushiyineng.trial;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 试炼成绩的世界级存档。
 *
 * <p>和秘境冷却同理：成绩必须随世界落盘，不能放玩家 Attachment —— 死亡/换维度/重进
 * 都会复制 attachment，成绩会被旧实例覆盖回去。
 */
public final class TrialRecords extends SavedData {
	private static final String FILE = "dushiyineng_trials";
	private static final Factory<TrialRecords> FACTORY =
			new Factory<>(TrialRecords::new, TrialRecords::load, null);

	/** 玩家 UUID 文本 →（试炼 id → 记录） */
	private final Map<String, Map<String, Entry>> values = new HashMap<>();

	/** 一条记录：最好成绩、尝试次数、最后一次的时间戳。 */
	public record Entry(int best, int attempts, long lastAt) {
	}

	private TrialRecords() {
	}

	public static TrialRecords of(ServerLevel level) {
		// 成绩必须跨维度共享：玩家可能在城市/秘境里跑完再回主世界看记录。
		ServerLevel storage = level.getServer() == null ? level : level.getServer().overworld();
		if (storage == null) {
			storage = level;
		}
		return storage.getDataStorage().computeIfAbsent(FACTORY, FILE);
	}

	public Entry entry(java.util.UUID player, String trialId) {
		Entry entry = values.getOrDefault(player.toString(), Map.of()).get(trialId);
		return entry == null ? new Entry(0, 0, 0L) : entry;
	}

	/** 记一次尝试；只有超过历史最好成绩时才刷新 best。 */
	public Entry record(java.util.UUID player, String trialId, int score, long now) {
		Map<String, Entry> trials = values.computeIfAbsent(player.toString(), ignored -> new HashMap<>());
		Entry previous = trials.getOrDefault(trialId, new Entry(0, 0, 0L));
		Entry updated = new Entry(Math.max(previous.best(), score), previous.attempts() + 1, now);
		trials.put(trialId, updated);
		setDirty();
		return updated;
	}

	/** 抹掉一条记录（验收清理与后台命令用）。 */
	public void forget(java.util.UUID player, String trialId) {
		Map<String, Entry> trials = values.get(player.toString());
		if (trials != null && trials.remove(trialId) != null) {
			if (trials.isEmpty()) {
				values.remove(player.toString());
			}
			setDirty();
		}
	}

	@Override
	public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
		CompoundTag players = new CompoundTag();
		for (Map.Entry<String, Map<String, Entry>> player : values.entrySet()) {
			CompoundTag trials = new CompoundTag();
			for (Map.Entry<String, Entry> trial : player.getValue().entrySet()) {
				CompoundTag entry = new CompoundTag();
				entry.putInt("best", trial.getValue().best());
				entry.putInt("attempts", trial.getValue().attempts());
				entry.putLong("last_at", trial.getValue().lastAt());
				trials.put(trial.getKey(), entry);
			}
			players.put(player.getKey(), trials);
		}
		root.put("players", players);
		return root;
	}

	private static TrialRecords load(CompoundTag root, HolderLookup.Provider registries) {
		TrialRecords data = new TrialRecords();
		CompoundTag players = root.getCompound("players");
		for (String uuid : players.getAllKeys()) {
			CompoundTag trials = players.getCompound(uuid);
			Map<String, Entry> parsed = new HashMap<>();
			for (String trialId : trials.getAllKeys()) {
				CompoundTag entry = trials.getCompound(trialId);
				parsed.put(trialId, new Entry(entry.getInt("best"), entry.getInt("attempts"),
						entry.getLong("last_at")));
			}
			if (!parsed.isEmpty()) {
				data.values.put(uuid, parsed);
			}
		}
		return data;
	}
}
