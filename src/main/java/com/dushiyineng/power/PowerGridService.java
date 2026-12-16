package com.dushiyineng.power;

import com.dushiyineng.core.DevelopmentService;
import com.dushiyineng.net.DshNetworking;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Wireless city power grid. Every facility links locally; relay towers extend the
 * link range. Energy is settled every five ticks in one pass, then written back
 * to batteries, relays and generator buffers. The Ability Developer consumes
 * power and turns it into research; players can extract a bounded amount of DP.
 */
public final class PowerGridService {
	public static final int STEP = 5;
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final Map<ServerLevel, Set<PowerBlockEntity>> NODES = new IdentityHashMap<>();
	private static long tickCounter;

	private PowerGridService() {
	}

	public static void register(ServerLevel level, PowerBlockEntity node) {
		NODES.computeIfAbsent(level, key -> new LinkedHashSet<>()).add(node);
	}

	public static void unregister(ServerLevel level, PowerBlockEntity node) {
		Set<PowerBlockEntity> set = NODES.get(level);
		if (set != null) {
			set.remove(node);
		}
	}

	public static void clear() {
		NODES.clear();
	}

	public static void tickAll(MinecraftServer server) {
		if (++tickCounter % STEP != 0L) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			simulate(level);
		}
	}

	private static void simulate(ServerLevel level) {
		Set<PowerBlockEntity> registered = NODES.get(level);
		if (registered == null || registered.isEmpty()) {
			return;
		}
		List<PowerBlockEntity> all = new ArrayList<>();
		for (PowerBlockEntity node : registered) {
			if (!node.isRemoved() && node.getLevel() == level) {
				all.add(node);
			}
		}
		registered.retainAll(all);
		Set<PowerBlockEntity> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		for (PowerBlockEntity start : all) {
			if (!visited.add(start)) {
				continue;
			}
			List<PowerBlockEntity> cluster = new ArrayList<>();
			ArrayDeque<PowerBlockEntity> queue = new ArrayDeque<>();
			queue.add(start);
			while (!queue.isEmpty()) {
				PowerBlockEntity current = queue.poll();
				cluster.add(current);
				for (PowerBlockEntity candidate : all) {
					if (!visited.contains(candidate) && linked(current, candidate)) {
						visited.add(candidate);
						queue.add(candidate);
					}
				}
			}
			settle(level, cluster);
		}
	}

	private static boolean linked(PowerBlockEntity a, PowerBlockEntity b) {
		double max = Math.max(a.kind().linkRange, b.kind().linkRange);
		BlockPos pa = a.getBlockPos();
		BlockPos pb = b.getBlockPos();
		double dx = pa.getX() - pb.getX();
		double dy = pa.getY() - pb.getY();
		double dz = pa.getZ() - pb.getZ();
		return dx * dx + dy * dy + dz * dz <= max * max;
	}

	private static void settle(ServerLevel level, List<PowerBlockEntity> cluster) {
		long totalCapacity = 0L;
		long totalStored = 0L;
		double generationRate = 0.0D;
		double demandRate = 0.0D;
		List<PowerBlockEntity> batteries = new ArrayList<>();
		List<PowerBlockEntity> relays = new ArrayList<>();
		List<PowerBlockEntity> generators = new ArrayList<>();
		List<PowerBlockEntity> consumers = new ArrayList<>();
		for (PowerBlockEntity node : cluster) {
			PowerKind kind = node.kind();
			totalCapacity += kind.capacity;
			totalStored += node.stored();
			switch (kind.role) {
				case GENERATOR -> {
					generationRate += node.generationRate(level);
					generators.add(node);
				}
				case BATTERY -> batteries.add(node);
				case RELAY -> relays.add(node);
				case CONSUMER -> {
					double demand = node.demandRate(level);
					if (demand > 0.0D) {
						demandRate += demand;
						consumers.add(node);
					}
				}
			}
		}
		long available = totalStored + Math.round(generationRate * STEP);
		long demandEnergy = Math.round(demandRate * STEP);
		long suppliedEnergy = Math.min(demandEnergy, available);
		long remaining = Math.max(0L, Math.min(totalCapacity, available - suppliedEnergy));
		long left = remaining;
		for (PowerBlockEntity battery : batteries) {
			long add = Math.min(left, battery.kind().capacity - battery.stored());
			battery.setStored(battery.stored() + add);
			left -= add;
		}
		for (PowerBlockEntity relay : relays) {
			long add = Math.min(left, relay.kind().capacity - relay.stored());
			relay.setStored(relay.stored() + add);
			left -= add;
		}
		for (PowerBlockEntity generator : generators) {
			long add = Math.min(left, generator.kind().capacity - generator.stored());
			generator.setStored(generator.stored() + add);
			left -= add;
		}
		Map<PowerBlockEntity, Double> ownSupply = new IdentityHashMap<>();
		long supplyLeft = suppliedEnergy;
		for (int i = 0; i < consumers.size(); i++) {
			long share = supplyLeft / (consumers.size() - i);
			supplyLeft -= share;
			PowerBlockEntity consumer = consumers.get(i);
			consumer.addResearch(share);
			ownSupply.put(consumer, share / (double) STEP);
		}
		double supplyRate = suppliedEnergy / (double) STEP;
		boolean active = remaining > 0L || suppliedEnergy > 0L || generationRate > 0.0D;
		for (PowerBlockEntity node : cluster) {
			double own = ownSupply.getOrDefault(node, 0.0D);
			node.applyNetwork(remaining, totalCapacity, cluster.size(), generationRate, demandRate,
					supplyRate, own, active);
		}
	}

	private static double distanceSq(ServerPlayer player, BlockPos pos) {
		double dx = player.getX() - (pos.getX() + 0.5D);
		double dy = player.getY() - (pos.getY() + 0.5D);
		double dz = player.getZ() - (pos.getZ() + 0.5D);
		return dx * dx + dy * dy + dz * dz;
	}

	public static void openTerminal(ServerPlayer player, BlockPos pos) {
		if (player.level().getBlockEntity(pos) instanceof PowerBlockEntity node && distanceSq(player, pos) <= 256.0D) {
			DshNetworking.sendPower(player, snapshot(node, player), true);
		}
	}

	/** 测试/调试命令：打开离玩家最近的电力设施终端。 */
	public static boolean openNearest(ServerPlayer player) {
		Set<PowerBlockEntity> set = NODES.get(player.serverLevel());
		if (set == null) {
			return false;
		}
		PowerBlockEntity best = null;
		double bestDistance = 256.0D;
		for (PowerBlockEntity node : set) {
			double distance = distanceSq(player, node.getBlockPos());
			if (distance <= bestDistance) {
				bestDistance = distance;
				best = node;
			}
		}
		if (best == null) {
			return false;
		}
		DshNetworking.sendPower(player, snapshot(best, player), true);
		return true;
	}

	/** Debug/testing: open the nearest Ability Developer specifically. */
	public static boolean openNearestDeveloper(ServerPlayer player) {
		Set<PowerBlockEntity> set = NODES.get(player.serverLevel());
		if (set == null) {
			return false;
		}
		PowerBlockEntity best = null;
		double bestDistance = 256.0D;
		for (PowerBlockEntity node : set) {
			if (node.kind() != PowerKind.DEVELOPER) {
				continue;
			}
			double distance = distanceSq(player, node.getBlockPos());
			if (distance <= bestDistance) {
				bestDistance = distance;
				best = node;
			}
		}
		if (best == null) {
			return false;
		}
		DshNetworking.sendPower(player, snapshot(best, player), true);
		return true;
	}

	public static void handleAction(ServerPlayer player, int action, long packedPos) {
		if (action == 3) {
			openNearest(player);
			return;
		}
		if (action == 4) {
			openNearestDeveloper(player);
			return;
		}
		BlockPos pos = BlockPos.of(packedPos);
		if (!(player.level().getBlockEntity(pos) instanceof PowerBlockEntity node)
				|| distanceSq(player, pos) > 256.0D) {
			return;
		}
		if (action == 0) {
			DshNetworking.sendPower(player, snapshot(node, player), false);
			return;
		}
		if (action == 1 && node.kind() == PowerKind.DEVELOPER) {
			int granted = DevelopmentService.claimLabDp(player, node.research());
			if (granted > 0) {
				node.consumeResearch(granted * DevelopmentService.RESEARCH_COST);
			}
			DshNetworking.sendPower(player, snapshot(node, player), false);
		}
	}

	/** Debug/testing hook: adds energy to the closest battery, then relay, then any node. */
	public static long debugCharge(ServerPlayer player, long amount) {
		Set<PowerBlockEntity> set = NODES.get(player.serverLevel());
		if (set == null) {
			return 0L;
		}
		PowerBlockEntity best = null;
		double bestDistance = 64.0D * 64.0D;
		for (PowerBlockEntity node : set) {
			double distance = distanceSq(player, node.getBlockPos());
			if (distance < bestDistance && node.kind().capacity > 0L) {
				bestDistance = distance;
				best = node;
			}
		}
		if (best == null) {
			return 0L;
		}
		long add = Math.min(amount, best.kind().capacity - best.stored());
		best.setStored(best.stored() + add);
		return add;
	}

	public static String snapshot(PowerBlockEntity node, ServerPlayer player) {
		JsonObject json = new JsonObject();
		PowerKind kind = node.kind();
		BlockPos pos = node.getBlockPos();
		json.addProperty("kind", kind.id);
		json.addProperty("name", kind.displayName);
		json.addProperty("role", kind.role.name());
		json.addProperty("pos", pos.asLong());
		json.addProperty("stored", node.stored());
		json.addProperty("capacity", kind.capacity);
		json.addProperty("networkStored", node.networkStored());
		json.addProperty("networkCapacity", node.networkCapacity());
		json.addProperty("networkNodes", node.networkNodes());
		json.addProperty("generation", node.networkGeneration());
		json.addProperty("demand", node.networkDemand());
		json.addProperty("supply", node.networkSupply());
		json.addProperty("active", node.active());
		json.addProperty("research", node.research());
		json.addProperty("researchCap", node.researchCap());
		json.addProperty("researchCost", DevelopmentService.RESEARCH_COST);
		json.addProperty("labDp", DevelopmentService.labDpCount(player));
		json.addProperty("labCap", DevelopmentService.LAB_DP_CAP);
		return GSON.toJson(json);
	}
}
