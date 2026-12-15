package com.dushiyineng.party;

import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * 队伍的会话层：邀请、加入、离开、踢人、解散，以及掉线宽限。
 *
 * <p>机制形状参考了几个公开的 Fabric 队伍模组（FTB Teams 的「上限 + 邀请制」、
 * Nova's Teams 的「没有队时邀请自动建队」），实现是本项目自己的：
 * 成员与角色以 {@link PartyData} 落盘为准，这里只负责流程与通知。
 *
 * <p>硬约束：队伍不产生任何数值加成、不共享能量、不合并本源。
 */
public final class PartyService {
	/** 一条邀请 30 秒内有效。 */
	public static final int INVITE_TIMEOUT_TICKS = 20 * 30;
	/** 掉线成员保留 5 分钟，回来还在队里。 */
	public static final long OFFLINE_GRACE_MILLIS = 5L * 60L * 1000L;
	/** 邀请的距离上限。 */
	public static final double INVITE_RANGE = 24.0D;

	private record Invite(UUID partyId, String inviterName, long expireTick) {
	}

	/** 目标玩家 UUID → 收到的邀请。 */
	private static final Map<UUID, Invite> INVITES = new HashMap<>();
	private static long lastPruneTick = -1L;

	private PartyService() {
	}

	public static int pendingInviteCount() {
		return INVITES.size();
	}

	@Nullable
	public static Party partyOf(ServerPlayer player) {
		return PartyData.of(player.serverLevel()).ofPlayer(player.getUUID());
	}

	// ---- 邀请 ----

	/**
	 * 邀请一名玩家。
	 *
	 * <p>发起者还没有队伍时会自动建队（借 Nova's Teams 的做法：少一步操作，
	 * 也避免「先建队再邀请」这种没人愿意点的前置）。
	 *
	 * @return 是否成功发出
	 */
	public static boolean invite(ServerPlayer inviter, ServerPlayer target) {
		if (inviter == target) {
			return false;
		}
		if (inviter.distanceToSqr(target) > INVITE_RANGE * INVITE_RANGE) {
			inviter.displayClientMessage(Component.literal("对方太远了，走近 24 格内再邀请"), true);
			return false;
		}
		PartyData data = PartyData.of(inviter.serverLevel());
		Party mine = data.ofPlayer(inviter.getUUID());
		if (mine == null) {
			mine = data.create(inviter.getUUID(), System.currentTimeMillis());
		}
		if (mine.isFull()) {
			inviter.displayClientMessage(Component.literal("队伍已满（4 人）"), true);
			return false;
		}
		if (data.ofPlayer(target.getUUID()) != null) {
			inviter.displayClientMessage(Component.literal(
					target.getName().getString() + " 已在别的队伍里"), true);
			return false;
		}
		long now = inviter.serverLevel().getGameTime();
		INVITES.put(target.getUUID(), new Invite(mine.id(), inviter.getName().getString(),
				now + INVITE_TIMEOUT_TICKS));
		target.displayClientMessage(Component.literal(
				inviter.getName().getString() + " 邀请你加入队伍（30 秒内有效）"), false);
		sync(inviter);
		sync(target);
		return true;
	}

	/** 邀请 24 格内最近的一名未组队玩家；面板按钮用这个。 */
	public static boolean inviteNearest(ServerPlayer inviter) {
		ServerPlayer best = null;
		double bestDistance = INVITE_RANGE * INVITE_RANGE;
		Party mine = partyOf(inviter);
		for (ServerPlayer candidate : inviter.serverLevel().players()) {
			if (candidate == inviter || !candidate.isAlive()) {
				continue;
			}
			if (mine != null && mine.contains(candidate.getUUID())) {
				continue;
			}
			double distance = inviter.distanceToSqr(candidate);
			if (distance <= bestDistance) {
				best = candidate;
				bestDistance = distance;
			}
		}
		if (best == null) {
			inviter.displayClientMessage(Component.literal("附近没有可以邀请的玩家"), true);
			return false;
		}
		return invite(inviter, best);
	}

	// ---- 应答 ----

	public static boolean accept(ServerPlayer player) {
		Invite invite = INVITES.remove(player.getUUID());
		if (invite == null) {
			player.displayClientMessage(Component.literal("没有待处理的邀请"), true);
			return false;
		}
		PartyData data = PartyData.of(player.serverLevel());
		Party party = data.byId(invite.partyId());
		if (party == null) {
			player.displayClientMessage(Component.literal("那个队伍已经解散了"), true);
			return false;
		}
		if (party.isFull()) {
			player.displayClientMessage(Component.literal("队伍已满"), true);
			return false;
		}
		if (data.ofPlayer(player.getUUID()) != null) {
			player.displayClientMessage(Component.literal("你已经在一个队伍里了"), true);
			return false;
		}
		party.add(player.getUUID());
		data.setDirty();
		player.displayClientMessage(Component.literal(
				"已加入 " + invite.inviterName() + " 的队伍"), false);
		notifyParty(party, player.getName().getString() + " 加入了队伍", player.getServer());
		syncAll(party, player.serverLevel());
		return true;
	}

	public static boolean decline(ServerPlayer player) {
		if (INVITES.remove(player.getUUID()) == null) {
			player.displayClientMessage(Component.literal("没有待处理的邀请"), true);
			return false;
		}
		player.displayClientMessage(Component.literal("已拒绝邀请"), true);
		sync(player);
		return true;
	}

	// ---- 离开 / 踢人 / 解散 ----

	public static boolean leave(ServerPlayer player) {
		PartyData data = PartyData.of(player.serverLevel());
		Party party = data.ofPlayer(player.getUUID());
		if (party == null) {
			player.displayClientMessage(Component.literal("你还没有队伍"), true);
			return false;
		}
		data.detach(player.getUUID());
		player.displayClientMessage(Component.literal("已离开队伍"), false);
		notifyParty(party, player.getName().getString() + " 离开了队伍", player.getServer());
		sync(player);
		syncAll(party, player.serverLevel());
		return true;
	}

	public static boolean kick(ServerPlayer leader, UUID target) {
		PartyData data = PartyData.of(leader.serverLevel());
		Party party = data.ofPlayer(leader.getUUID());
		if (party == null || !party.leader().equals(leader.getUUID())) {
			leader.displayClientMessage(Component.literal("只有队长能踢人"), true);
			return false;
		}
		if (target.equals(leader.getUUID()) || !party.contains(target)) {
			leader.displayClientMessage(Component.literal("对方不在队伍里"), true);
			return false;
		}
		data.detach(target);
		notifyParty(party, "一名成员被移出队伍", leader.getServer());
		ServerPlayer kicked = leader.getServer() == null ? null
				: leader.getServer().getPlayerList().getPlayer(target);
		if (kicked != null) {
			kicked.displayClientMessage(Component.literal("你被移出了队伍"), false);
			sync(kicked);
		}
		syncAll(party, leader.serverLevel());
		sync(leader);
		return true;
	}

	public static boolean disband(ServerPlayer leader) {
		PartyData data = PartyData.of(leader.serverLevel());
		Party party = data.ofPlayer(leader.getUUID());
		if (party == null || !party.leader().equals(leader.getUUID())) {
			leader.displayClientMessage(Component.literal("只有队长能解散队伍"), true);
			return false;
		}
		data.remove(party);
		notifyParty(party, "队伍已解散", leader.getServer());
		syncAll(party, leader.serverLevel());
		sync(leader);
		return true;
	}

	// ---- 生命周期 ----

	public static void onJoin(ServerPlayer player) {
		PartyData data = PartyData.of(player.serverLevel());
		Party party = data.ofPlayer(player.getUUID());
		if (party != null) {
			party.markOnline(player.getUUID());
			data.setDirty();
			notifyParty(party, player.getName().getString() + " 回到了队伍", player.getServer());
			syncAll(party, player.serverLevel());
		}
		sync(player);
	}

	public static void onDisconnect(ServerPlayer player) {
		INVITES.remove(player.getUUID());
		PartyData data = PartyData.of(player.serverLevel());
		Party party = data.ofPlayer(player.getUUID());
		if (party == null) {
			return;
		}
		party.markOffline(player.getUUID(), System.currentTimeMillis());
		data.setDirty();
		notifyParty(party, player.getName().getString() + " 掉线了（保留 5 分钟）", player.getServer());
		syncAll(party, player.serverLevel());
	}

	/** 每 5 秒整理一次：过期邀请、超时成员。 */
	public static void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (lastPruneTick >= 0 && now - lastPruneTick < 100L) {
			return;
		}
		lastPruneTick = now;
		boolean changed = false;
		for (var iterator = INVITES.entrySet().iterator(); iterator.hasNext();) {
			var entry = iterator.next();
			if (now > entry.getValue().expireTick()) {
				iterator.remove();
				changed = true;
			}
		}
		List<UUID> pruned = PartyData.of(level).pruneOffline(
				System.currentTimeMillis(), OFFLINE_GRACE_MILLIS);
		if (!pruned.isEmpty()) {
			changed = true;
		}
		if (changed) {
			for (ServerPlayer player : level.players()) {
				sync(player);
			}
		}
	}

	// ---- 同步 ----

	private static void notifyParty(Party party, String message, MinecraftServer server) {
		if (server == null) {
			return;
		}
		for (UUID member : party.members()) {
			ServerPlayer online = online(server, member);
			if (online != null) {
				online.displayClientMessage(Component.literal(message), false);
			}
		}
	}

	private static void syncAll(Party party, ServerLevel level) {
		MinecraftServer server = level.getServer();
		if (server == null) {
			return;
		}
		for (UUID member : party.members()) {
			ServerPlayer online = online(server, member);
			if (online != null) {
				sync(online);
			}
		}
	}

	@Nullable
	private static ServerPlayer online(MinecraftServer server, UUID uuid) {
		return server == null ? null : server.getPlayerList().getPlayer(uuid);
	}

	public static void sync(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		level.getServer().execute(() -> DshNetworking.sendPartySync(player, view(player)));
	}

	private static DshNetworking.PartyInfo view(ServerPlayer player) {
		PartyData data = PartyData.of(player.serverLevel());
		Party party = data.ofPlayer(player.getUUID());
		List<DshNetworking.PartyMemberView> members = new ArrayList<>();
		if (party != null) {
			for (UUID member : party.members()) {
				ServerPlayer online = player.getServer() == null ? null
						: player.getServer().getPlayerList().getPlayer(member);
				String name = online != null ? online.getName().getString() : shortName(member);
				float health = online != null
						? online.getHealth() / Math.max(1.0F, online.getMaxHealth()) : 0.0F;
				String dimension = online != null
						? online.level().dimension().location().getPath() : "离线";
				members.add(new DshNetworking.PartyMemberView(name, online != null,
						party.leader().equals(member), health, dimension));
			}
		}
		List<DshNetworking.PartyInviteView> invites = new ArrayList<>();
		Invite invite = INVITES.get(player.getUUID());
		if (invite != null) {
			long left = Math.max(0L, invite.expireTick() - player.serverLevel().getGameTime());
			Party invited = data.byId(invite.partyId());
			invites.add(new DshNetworking.PartyInviteView(invite.inviterName(),
					invited == null ? 1 : invited.size(), (int) (left / 20L)));
		}
		boolean leader = party != null && party.leader().equals(player.getUUID());
		return new DshNetworking.PartyInfo(members, invites, leader,
				party == null ? 0 : party.size(), Party.MAX_MEMBERS);
	}

	/** 离线成员只显示 UUID 前 6 位，不把完整 UUID 铺到面板上。 */
	private static String shortName(UUID uuid) {
		String raw = uuid.toString();
		return raw.substring(0, 6) + "…";
	}
}
