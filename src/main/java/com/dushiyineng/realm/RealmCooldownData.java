package com.dushiyineng.realm;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 秘境冷却的世界级持久存档。
 *
 * <p>不能只放玩家 Attachment：下界秘境结束/玩家死亡会复制 attachment，断线/重启也可能
 * 把时间戳复制到旧玩家实例。这里以 UUID + 模板 id 记真实时间，随世界保存，
 * 才能保证"每个裂隙自己的冷却"不能靠重进、换维度、死亡或重启洗掉。
 */
public final class RealmCooldownData extends SavedData {
	private static final String FILE = "dushiyineng_realm_cooldowns";
	private static final Factory<RealmCooldownData> FACTORY = new Factory<>(
			RealmCooldownData::new, RealmCooldownData::load, null);

	/** UUID 文本 ->（realm id -> Unix millis 截止） */
	private final Map<String, Map<String, Long>> values = new HashMap<>();

	private RealmCooldownData() {
	}

	public static RealmCooldownData of(ServerLevel world) {
		return world.getDataStorage().computeIfAbsent(FACTORY, FILE);
	}

	public long until(UUID player, String realmId) {
		return values.getOrDefault(player.toString(), Map.of()).getOrDefault(realmId, 0L);
	}

	public void set(UUID player, String realmId, long untilMillis) {
		String uuid = player.toString();
		if (untilMillis <= 0L) {
			Map<String, Long> realms = values.get(uuid);
			if (realms != null) {
				realms.remove(realmId);
				if (realms.isEmpty()) {
					values.remove(uuid);
				}
			}
		} else {
			values.computeIfAbsent(uuid, ignored -> new HashMap<>()).put(realmId, untilMillis);
		}
		setDirty();
	}

	/** 每隔一段时间清一次过期档，世界存档不会无限长。 */
	public void prune(long nowMillis) {
		boolean changed = false;
		for (var iterator = values.entrySet().iterator(); iterator.hasNext();) {
			var player = iterator.next();
			changed |= player.getValue().entrySet().removeIf(entry -> entry.getValue() <= nowMillis);
			if (player.getValue().isEmpty()) {
				iterator.remove();
				changed = true;
			}
		}
		if (changed) {
			setDirty();
		}
	}

	@Override
	public CompoundTag save(CompoundTag root, net.minecraft.core.HolderLookup.Provider registries) {
		CompoundTag players = new CompoundTag();
		for (var player : values.entrySet()) {
			CompoundTag realms = new CompoundTag();
			for (var entry : player.getValue().entrySet()) {
				realms.putLong(entry.getKey(), entry.getValue());
			}
			players.put(player.getKey(), realms);
		}
		root.put("players", players);
		return root;
	}

	private static RealmCooldownData load(CompoundTag root, net.minecraft.core.HolderLookup.Provider registries) {
		RealmCooldownData data = new RealmCooldownData();
		CompoundTag players = root.getCompound("players");
		for (String uuid : players.getAllKeys()) {
			CompoundTag realms = players.getCompound(uuid);
			Map<String, Long> values = new HashMap<>();
			for (String realm : realms.getAllKeys()) {
				long until = realms.getLong(realm);
				if (until > 0L) {
					values.put(realm, until);
				}
			}
			if (!values.isEmpty()) {
				data.values.put(uuid, values);
			}
		}
		return data;
	}
}
