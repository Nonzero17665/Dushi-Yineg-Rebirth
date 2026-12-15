package com.dushiyineng.city;

import com.dushiyineng.core.DshAttachments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 管制区准入：登记等级不够的人进不去。
 *
 * <p>三层处理，从轻到重：
 * <ol>
 *   <li>刚踏进来：行动栏一句提示 + 一声闷响，人还能自己退回去；</li>
 *   <li>还在里面：每个 tick 朝"最后一个安全位置"推一下；</li>
 *   <li>赖着不走（超过 2 秒）：直接送回安全位置。</li>
 * </ol>
 *
 * <p>为什么不直接取消伤害/传送：直接弹回去会让人不知道自己为什么被弹。
 * 先说话，再推，最后才请回去 —— 每一步都让玩家知道是"等级不够"，不是"游戏坏了"。
 *
 * <p>OP 放行：服主/开发者需要能进去查问题，这层不拦。
 */
public final class ZoneAccessService {
	/** 行动栏提示的最小间隔。 */
	private static final int WARN_GAP = 25;
	/** 被推多久之后强制送回。 */
	private static final int MAX_VIOLATION_TICKS = 45;
	/** 推的力度。大了像被弹飞，小了推不动。 */
	private static final double PUSH_STRENGTH = 0.55;

	private static final Map<UUID, Vec3> LAST_SAFE = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> WARNED_AT = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> VIOLATION = new ConcurrentHashMap<>();

	private ZoneAccessService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(ZoneAccessService::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID id = handler.getPlayer().getUUID();
			LAST_SAFE.remove(id);
			WARNED_AT.remove(id);
			VIOLATION.remove(id);
		});
	}

	/**
	 * 这个玩家此刻被哪个区拦住了。null = 能进（或者不在任何管制区里）。
	 *
	 * <p>把判定单独拆出来，命令与自测都能直接问"我现在能不能进"，不用真去走一遍。
	 */
	public static CityZone blocking(ServerPlayer player) {
		if (!(player.level() instanceof ServerLevel level) || !level.dimension().equals(CityService.CITY_KEY)) {
			return null;
		}
		// 服主/开发者放行：查问题时得能进去。
		if (player.hasPermissions(2)) {
			return null;
		}
		CityZone zone = CityZoneTable.get().zoneAt(player.getX(), player.getY(), player.getZ());
		if (zone == null) {
			return null;
		}
		int assessed = player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade();
		// 未测定(-2)、无能力者(-1)都低于任何门槛：先去做测定。
		return assessed < zone.minAssessed() ? zone : null;
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 2 != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!(player.level() instanceof ServerLevel level)
					|| !level.dimension().equals(CityService.CITY_KEY)) {
				continue;
			}
			CityZone zone = blocking(player);
			if (zone == null) {
				// 不在管制区里（或够格了）：当前位置就是可以撤退回去的安全点。
				LAST_SAFE.put(player.getUUID(), player.position());
				VIOLATION.remove(player.getUUID());
				continue;
			}
			handleBlocked(level, player, zone);
		}
	}

	private static void handleBlocked(ServerLevel level, ServerPlayer player, CityZone zone) {
		long now = level.getGameTime();
		Long warnedAt = WARNED_AT.get(player.getUUID());
		if (warnedAt == null || now - warnedAt >= WARN_GAP) {
			WARNED_AT.put(player.getUUID(), now);
			player.displayClientMessage(Component.literal(zone.notice()), true);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_BASS.value(),
					SoundSource.PLAYERS, 0.7F, 0.6F);
		}

		Vec3 safe = LAST_SAFE.get(player.getUUID());
		if (safe == null) {
			// 从没在安全点站过（比如直接传送进来）：往城市原点方向退。
			safe = new Vec3(CityService.CITY_SPAWN.x, player.getY(), CityService.CITY_SPAWN.z);
		}
		Vec3 pos = player.position();
		double dx = safe.x - pos.x;
		double dz = safe.z - pos.z;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len > 1.0E-4) {
			// 传参是"被减数"：想要朝 safe 推，就得传反方向（见 ImpactFeedback 里的同一处坑）。
			player.knockback(PUSH_STRENGTH, -dx / len, -dz / len);
		}
		int ticks = VIOLATION.merge(player.getUUID(), 1, Integer::sum);
		if (ticks >= MAX_VIOLATION_TICKS) {
			VIOLATION.remove(player.getUUID());
			player.teleportTo(safe.x, safe.y, safe.z);
			player.setDeltaMovement(Vec3.ZERO);
		}
	}

	/** 清掉所有玩家缓存（换世界/重载用）。 */
	public static void clear() {
		LAST_SAFE.clear();
		WARNED_AT.clear();
		VIOLATION.clear();
	}
}
