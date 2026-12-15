package com.dushiyineng.party;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * 队伍的世界级存档。服务端唯一权威。
 *
 * <p>为什么不用玩家 Attachment：队伍是<b>多人共享</b>的状态，放进单个玩家的附件后，
 * 谁掉线、谁换维度都会拿到不同的副本 —— 这正是参考项目里反复踩的坑。
 * 固定写主世界，跨维度共用同一份。
 */
public final class PartyData extends SavedData {
	private static final String FILE = "dushiyineng_parties";
	private static final Factory<PartyData> FACTORY =
			new Factory<>(PartyData::new, PartyData::load, null);

	private final Map<UUID, Party> parties = new HashMap<>();

	private PartyData() {
	}

	public static PartyData of(ServerLevel level) {
		ServerLevel storage = level.getServer() == null ? level : level.getServer().overworld();
		if (storage == null) {
			storage = level;
		}
		return storage.getDataStorage().computeIfAbsent(FACTORY, FILE);
	}

	@Nullable
	public Party ofPlayer(UUID player) {
		for (Party party : parties.values()) {
			if (party.contains(player)) {
				return party;
			}
		}
		return null;
	}

	@Nullable
	public Party byId(UUID id) {
		return parties.get(id);
	}

	public Party create(UUID leader, long now) {
		Party party = new Party(UUID.randomUUID(), leader, now);
		parties.put(party.id(), party);
		setDirty();
		return party;
	}

	/** 把成员从原队伍移除；原队伍空了就整体删除。 */
	public void detach(UUID player) {
		Party party = ofPlayer(player);
		if (party == null) {
			return;
		}
		party.remove(player);
		if (party.isEmpty()) {
			parties.remove(party.id());
		}
		setDirty();
	}

	public void remove(Party party) {
		parties.remove(party.id());
		setDirty();
	}

	/**
	 * 清理掉线超过宽限期的成员。
	 *
	 * @return 被移出的成员，调用方据此通知在线队友
	 */
	public List<UUID> pruneOffline(long nowMillis, long graceMillis) {
		List<UUID> removed = new ArrayList<>();
		for (Party party : new ArrayList<>(parties.values())) {
			for (UUID member : party.members()) {
				Long since = party.offlineSince(member);
				if (since != null && nowMillis - since > graceMillis) {
					party.remove(member);
					removed.add(member);
				}
			}
			if (party.isEmpty()) {
				parties.remove(party.id());
			}
		}
		if (!removed.isEmpty()) {
			setDirty();
		}
		return removed;
	}

	public int partyCount() {
		return parties.size();
	}

	@Override
	public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		for (Party party : parties.values()) {
			CompoundTag tag = new CompoundTag();
			tag.putUUID("id", party.id());
			if (party.leader() != null) {
				tag.putUUID("leader", party.leader());
			}
			tag.putLong("created_at", party.createdAt());
			ListTag members = new ListTag();
			for (UUID member : party.members()) {
				CompoundTag entry = new CompoundTag();
				entry.putUUID("uuid", member);
				Long since = party.offlineSince(member);
				if (since != null) {
					entry.putLong("offline_since", since);
				}
				members.add(entry);
			}
			tag.put("members", members);
			list.add(tag);
		}
		root.put("parties", list);
		return root;
	}

	private static PartyData load(CompoundTag root, HolderLookup.Provider registries) {
		PartyData data = new PartyData();
		ListTag list = root.getList("parties", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = list.getCompound(i);
			UUID id = tag.hasUUID("id") ? tag.getUUID("id") : UUID.randomUUID();
			UUID leader = tag.hasUUID("leader") ? tag.getUUID("leader") : null;
			CompoundTag members = tag.getCompound("members");
			if (leader == null) {
				continue;
			}
			Party party = new Party(id, leader, tag.getLong("created_at"));
			ListTag memberList = tag.getList("members", Tag.TAG_COMPOUND);
			for (int j = 0; j < memberList.size(); j++) {
				CompoundTag entry = memberList.getCompound(j);
				if (!entry.hasUUID("uuid")) {
					continue;
				}
				UUID member = entry.getUUID("uuid");
				if (member.equals(leader)) {
					if (entry.contains("offline_since")) {
						party.markOffline(member, entry.getLong("offline_since"));
					}
					continue;
				}
				if (party.add(member) && entry.contains("offline_since")) {
					party.markOffline(member, entry.getLong("offline_since"));
				}
			}
			data.parties.put(party.id(), party);
		}
		return data;
	}
}
