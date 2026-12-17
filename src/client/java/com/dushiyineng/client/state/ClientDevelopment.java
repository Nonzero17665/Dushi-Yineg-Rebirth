package com.dushiyineng.client.state;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端能力开发快照。只读服务端下发的树与状态；能不能点仍由服务端裁定。
 */
public final class ClientDevelopment {
	public record Node(String id, String kind, String skill, String name, String desc,
			int tier, float x, float y, int cost, boolean free, String group,
			List<String> requires, boolean learned, String page) {
		public boolean active() {
			return "active".equals(kind);
		}

		public boolean passive() {
			return "passive".equals(kind) || "capstone".equals(kind);
		}

		public boolean common() {
			return "common".equals(page);
		}

		public String displayName() {
			if (active() && !skill.isBlank()) {
				ResourceLocation id = ResourceLocation.tryParse(skill);
				if (id == null) {
					return skill;
				}
				String localized = ClientLoadout.name(id);
				// 数据包新增技能但还没补 lang 时，不把 "skill.namespace.path" 这种原始键甩给玩家。
				String key = "skill." + id.getNamespace() + "." + id.getPath();
				if (localized == null || localized.isBlank() || localized.equals(key)) {
					return id.getPath();
				}
				return localized;
			}
			return name;
		}
	}

	private static List<Node> nodes = List.of();
	private static Map<String, Double> mastery = Map.of();
	private static String abilityId = "";
	private static int grade;
	private static int dp;
	private static int spent;
	private static long respecReadyAt;

	private ClientDevelopment() {
	}

	public static void apply(String json) {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			abilityId = root.has("abilityId") ? root.get("abilityId").getAsString() : "";
			grade = root.has("grade") ? root.get("grade").getAsInt() : 0;
			dp = root.has("dp") ? root.get("dp").getAsInt() : 0;
			spent = root.has("spent") ? root.get("spent").getAsInt() : 0;
			respecReadyAt = root.has("respecReadyAt") ? root.get("respecReadyAt").getAsLong() : 0L;
			Map<String, Double> nextMastery = new HashMap<>();
			if (root.has("mastery") && root.get("mastery").isJsonObject()) {
				for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("mastery").entrySet()) {
					nextMastery.put(entry.getKey(), entry.getValue().getAsDouble());
				}
			}
			mastery = Map.copyOf(nextMastery);
			List<Node> next = new ArrayList<>();
			if (root.has("nodes") && root.get("nodes").isJsonArray()) {
				JsonArray array = root.getAsJsonArray("nodes");
				for (JsonElement element : array) {
					JsonObject node = element.getAsJsonObject();
					List<String> requires = new ArrayList<>();
					if (node.has("requires")) {
						for (JsonElement requirement : node.getAsJsonArray("requires")) {
							requires.add(requirement.getAsString());
						}
					}
					next.add(new Node(
							node.get("id").getAsString(),
							node.get("kind").getAsString(),
							node.has("skill") ? node.get("skill").getAsString() : "",
							node.has("name") ? node.get("name").getAsString() : "",
							node.has("desc") ? node.get("desc").getAsString() : "",
							node.has("tier") ? node.get("tier").getAsInt() : 0,
							node.has("x") ? node.get("x").getAsFloat() : 0.0F,
							node.has("y") ? node.get("y").getAsFloat() : 0.0F,
							node.has("cost") ? node.get("cost").getAsInt() : 0,
							node.has("free") && node.get("free").getAsBoolean(),
							node.has("group") ? node.get("group").getAsString() : "",
							List.copyOf(requires),
							node.has("learned") && node.get("learned").getAsBoolean(),
							node.has("page") ? node.get("page").getAsString() : "ability"));
				}
			}
			nodes = List.copyOf(next);
		} catch (RuntimeException ignored) {
			nodes = List.of();
			mastery = Map.of();
			abilityId = "";
		}
	}

	public static void clear() {
		nodes = List.of();
		mastery = Map.of();
		abilityId = "";
		dp = 0;
		spent = 0;
		grade = 0;
		respecReadyAt = 0L;
	}

	public static boolean available() {
		return !abilityId.isBlank() && !nodes.isEmpty();
	}

	public static String abilityId() {
		return abilityId;
	}

	public static int grade() {
		return grade;
	}

	public static int dp() {
		return dp;
	}

	public static int spent() {
		return spent;
	}

	public static List<Node> nodes() {
		return nodes;
	}

	@Nullable
	public static Node node(String id) {
		for (Node node : nodes) {
			if (node.id().equals(id)) {
				return node;
			}
		}
		return null;
	}

	public static double mastery(ResourceLocation skill) {
		return mastery.getOrDefault(skill.toString(), 0.0D);
	}

	public static int rank(ResourceLocation skill) {
		return Math.max(0, Math.min(4, (int) Math.floor(mastery(skill) / 25.0D)));
	}

	public static boolean learned(String nodeId) {
		Node node = node(nodeId);
		return node != null && node.learned();
	}

	public static boolean canLearn(Node node) {
		if (node == null || node.learned() || !available()) {
			return false;
		}
		if (grade < node.tier() || dp < node.cost()) {
			return false;
		}
		for (String requirement : node.requires()) {
			if (!learned(requirement)) {
				return false;
			}
		}
		if (!node.group().isBlank()) {
			for (Node other : nodes) {
				if (!other.id().equals(node.id()) && node.group().equals(other.group()) && other.learned()) {
					return false;
				}
			}
		}
		return true;
	}

	public static long respecReadyAt() {
		return respecReadyAt;
	}
}
