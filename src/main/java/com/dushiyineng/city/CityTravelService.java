package com.dushiyineng.city;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.item.DshItems;
import com.dushiyineng.net.DshNetworking;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 城际通勤服务：替代实体传送门。
 *
 * <p>进入城市前记录主世界坐标；返回主世界优先回到该坐标的安全落点，找不到则回世界出生点。
 * 所有传送、冷却和安全落点校验都在服务端完成；客户端只发按钮意图。
 */
public final class CityTravelService {
	public static final long COOLDOWN_TICKS = 60L;
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private CityTravelService() {
	}

	public static CityTravelState of(ServerPlayer player) {
		return player.getAttachedOrCreate(DshAttachments.CITY_TRAVEL);
	}

	public static void onJoin(ServerPlayer player) {
		ensureTerminal(player);
	}

	/** 保证玩家拥有通勤终端；丢失、首次登录、重生后都会自动补发。 */
	public static void ensureTerminal(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (player.getInventory().getItem(i).is(DshItems.COMMUTER_TERMINAL)) {
				return;
			}
		}
		ItemStack stack = new ItemStack(DshItems.COMMUTER_TERMINAL);
		if (!player.getInventory().add(stack)) {
			player.drop(stack, false);
		}
	}

	public static void open(ServerPlayer player) {
		DshNetworking.sendCityTravel(player, snapshot(player), true);
	}

	public static void sync(ServerPlayer player) {
		DshNetworking.sendCityTravel(player, snapshot(player), false);
	}

	public static String snapshot(ServerPlayer player) {
		CityTravelState state = of(player);
		boolean inCity = player.level() instanceof ServerLevel level && level.dimension().equals(CityService.CITY_KEY);
		JsonObject json = new JsonObject();
		json.addProperty("inCity", inCity);
		json.addProperty("canEnter", !inCity);
		json.addProperty("canLeave", inCity);
		json.addProperty("hasReturn", state.hasReturn());
		json.addProperty("returnDimension", state.returnDimension());
		json.addProperty("returnX", state.returnX());
		json.addProperty("returnY", state.returnY());
		json.addProperty("returnZ", state.returnZ());
		json.addProperty("cooldown", state.remainingCooldown(now(player)));
		return GSON.toJson(json);
	}

	private static long now(ServerPlayer player) {
		return player.server.overworld().getGameTime();
	}

	/** 进入城市：先记录返回点，再由 CityService 送入城市出生点。 */
	public static boolean enter(ServerPlayer player) {
		if (player.level() instanceof ServerLevel level && level.dimension().equals(CityService.CITY_KEY)) {
			return false;
		}
		CityTravelState state = of(player);
		if (state.remainingCooldown(now(player)) > 0L) {
			return false;
		}
		state.recordReturn(player.level().dimension().location().toString(),
				player.getX(), player.getY(), player.getZ());
		boolean ok = CityService.enter(player);
		if (ok) {
			state.setCooldownUntil(now(player) + COOLDOWN_TICKS);
		}
		return ok;
	}

	/** 返回主世界（或进入城市前所在维度）。toWorldSpawn 为真时回主世界出生点。 */
	public static boolean leave(ServerPlayer player, boolean toWorldSpawn) {
		if (!(player.level() instanceof ServerLevel city) || !city.dimension().equals(CityService.CITY_KEY)) {
			return false;
		}
		CityTravelState state = of(player);
		if (state.remainingCooldown(now(player)) > 0L) {
			return false;
		}
		ServerLevel target = null;
		double x;
		double y;
		double z;
		if (!toWorldSpawn && state.hasReturn()) {
			ResourceLocation dimension = ResourceLocation.tryParse(state.returnDimension());
			ServerLevel candidate = dimension == null ? null
					: player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
			if (candidate != null) {
				target = candidate;
				x = state.returnX();
				y = state.returnY();
				z = state.returnZ();
				y = safeY(target, x, y, z);
				if (teleport(player, target, x, y, z)) {
					state.setCooldownUntil(now(player) + COOLDOWN_TICKS);
					return true;
				}
				target = null;
			}
		}
		target = player.server.overworld();
		BlockPos spawn = target.getSharedSpawnPos();
		x = spawn.getX() + 0.5D;
		z = spawn.getZ() + 0.5D;
		y = target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		if (teleport(player, target, x, y, z)) {
			state.setCooldownUntil(now(player) + COOLDOWN_TICKS);
			return true;
		}
		return false;
	}

	private static boolean teleport(ServerPlayer player, ServerLevel target, double x, double y, double z) {
		player.teleportTo(target, x, y, z, player.getYRot(), player.getXRot());
		player.setDeltaMovement(0.0D, 0.0D, 0.0D);
		player.fallDistance = 0.0F;
		return true;
	}

	/** 找到安全站立高度：优先保留原 y，不行就用地表高度，保证脚下有碰撞、头上两格空气。 */
	private static double safeY(ServerLevel level, double x, double y, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		int by = (int) Math.floor(y);
		if (standable(level, bx, by, bz)) {
			return by;
		}
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
		for (int offset = 0; offset <= 4; offset++) {
			if (standable(level, bx, surface + offset, bz)) {
				return surface + offset;
			}
		}
		return surface;
	}

	private static boolean standable(ServerLevel level, int x, int y, int z) {
		if (y <= level.getMinBuildHeight() + 1 || y >= level.getMaxBuildHeight() - 1) {
			return false;
		}
		BlockPos feet = new BlockPos(x, y, z);
		return level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above())
				&& !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
	}

	/** 客户端按钮：0 进入城市，1 返回记录位置，2 返回世界出生点，3 刷新快照。 */
	public static void handleAction(ServerPlayer player, int action) {
		boolean moved = false;
		if (action == 4) {
			open(player);
			return;
		}
		if (action == 0) {
			moved = enter(player);
		} else if (action == 1) {
			moved = leave(player, false);
		} else if (action == 2) {
			moved = leave(player, true);
		} else if (action == 3) {
			sync(player);
			return;
		}
		DshNetworking.sendCityTravel(player, snapshot(player), !moved);
	}
}
