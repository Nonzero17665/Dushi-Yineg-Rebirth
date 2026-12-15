package com.dushiyineng.party;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/**
 * 一个队伍。纯数据对象，所有变更都走这里的方法，保证不变量：
 * 成员唯一、队长必在成员里、人数不超过 {@link #MAX_MEMBERS}。
 *
 * <p>队伍**不产生任何数值加成**，不共享能量，也不合并本源 —— 它只决定"谁能看见谁"。
 */
public final class Party {
	/** 上限 4 人。和面板文案一致。 */
	public static final int MAX_MEMBERS = 4;

	private final UUID id;
	private final long createdAt;
	private final List<UUID> members = new ArrayList<>();
	private UUID leader;
	/** 成员 → 掉线时刻（毫秒）。在线成员不在表里。 */
	private final java.util.Map<UUID, Long> offlineSince = new java.util.HashMap<>();

	public Party(UUID id, UUID leader, long createdAt) {
		this.id = id;
		this.createdAt = createdAt;
		this.leader = leader;
		this.members.add(leader);
	}

	public UUID id() {
		return id;
	}

	public long createdAt() {
		return createdAt;
	}

	public UUID leader() {
		return leader;
	}

	public List<UUID> members() {
		return List.copyOf(members);
	}

	public int size() {
		return members.size();
	}

	public boolean isFull() {
		return members.size() >= MAX_MEMBERS;
	}

	public boolean contains(UUID player) {
		return members.contains(player);
	}

	/** @return 是否加入成功；满员或已在队里返回 false */
	public boolean add(UUID player) {
		if (player == null || contains(player) || isFull()) {
			return false;
		}
		members.add(player);
		offlineSince.remove(player);
		return true;
	}

	/**
	 * 移除成员。队长离开时把队长顺延给最早的剩余成员；最后一人离开时队伍应当被删除，
	 * 由 {@link PartyData} 负责。
	 *
	 * @return 是否确实移除
	 */
	public boolean remove(UUID player) {
		if (player == null || !members.remove(player)) {
			return false;
		}
		offlineSince.remove(player);
		if (leader.equals(player)) {
			leader = members.isEmpty() ? null : members.get(0);
		}
		return true;
	}

	/** 换队长；新队长必须是当前成员。 */
	public boolean transfer(UUID player) {
		if (!contains(player)) {
			return false;
		}
		this.leader = player;
		return true;
	}

	public boolean isEmpty() {
		return members.isEmpty();
	}

	public void markOffline(UUID player, long millis) {
		if (contains(player)) {
			offlineSince.put(player, millis);
		}
	}

	public void markOnline(UUID player) {
		offlineSince.remove(player);
	}

	@Nullable
	public Long offlineSince(UUID player) {
		return offlineSince.get(player);
	}
}
