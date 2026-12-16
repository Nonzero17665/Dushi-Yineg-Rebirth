package com.dushiyineng.client.state;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 客户端看到的一个电力节点及其所在电网的实时快照。 */
public final class ClientPower {
	private static boolean available;
	private static String kind = "";
	private static String name = "";
	private static String role = "";
	private static long pos;
	private static long stored;
	private static long capacity;
	private static long networkStored;
	private static long networkCapacity;
	private static int networkNodes;
	private static double generation;
	private static double demand;
	private static double supply;
	private static boolean active;
	private static long research;
	private static long researchCap;
	private static long researchCost;
	private static int labDp;
	private static int labCap;

	private ClientPower() {
	}

	public static void apply(String json) {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			kind = root.get("kind").getAsString();
			name = root.get("name").getAsString();
			role = root.get("role").getAsString();
			pos = root.get("pos").getAsLong();
			stored = root.get("stored").getAsLong();
			capacity = root.get("capacity").getAsLong();
			networkStored = root.get("networkStored").getAsLong();
			networkCapacity = root.get("networkCapacity").getAsLong();
			networkNodes = root.get("networkNodes").getAsInt();
			generation = root.get("generation").getAsDouble();
			demand = root.get("demand").getAsDouble();
			supply = root.get("supply").getAsDouble();
			active = root.get("active").getAsBoolean();
			research = root.get("research").getAsLong();
			researchCap = root.get("researchCap").getAsLong();
			researchCost = root.get("researchCost").getAsLong();
			labDp = root.get("labDp").getAsInt();
			labCap = root.get("labCap").getAsInt();
			available = true;
		} catch (RuntimeException ignored) {
			available = false;
		}
	}

	public static void clear() {
		available = false;
	}

	public static boolean available() {
		return available;
	}

	public static String kind() {
		return kind;
	}

	public static String name() {
		return name;
	}

	public static String role() {
		return role;
	}

	public static long pos() {
		return pos;
	}

	public static long stored() {
		return stored;
	}

	public static long capacity() {
		return capacity;
	}

	public static long networkStored() {
		return networkStored;
	}

	public static long networkCapacity() {
		return networkCapacity;
	}

	public static int networkNodes() {
		return networkNodes;
	}

	public static double generation() {
		return generation;
	}

	public static double demand() {
		return demand;
	}

	public static double supply() {
		return supply;
	}

	public static boolean active() {
		return active;
	}

	public static long research() {
		return research;
	}

	public static long researchCap() {
		return researchCap;
	}

	public static long researchCost() {
		return researchCost;
	}

	public static int labDp() {
		return labDp;
	}

	public static int labCap() {
		return labCap;
	}

	public static int extractable() {
		if (researchCost <= 0L) {
			return 0;
		}
		int affordable = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, research) / researchCost);
		return Math.min(Math.max(0, labCap - labDp), affordable);
	}
}
