package com.dushiyineng.client.state;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 客户端城际通勤快照，只读服务端下发的状态。 */
public final class ClientTravel {
	private static boolean available;
	private static boolean inCity;
	private static boolean canEnter;
	private static boolean canLeave;
	private static boolean hasReturn;
	private static String returnDimension = "minecraft:overworld";
	private static double returnX;
	private static double returnY;
	private static double returnZ;
	private static long cooldown;

	private ClientTravel() {
	}

	public static void apply(String json) {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			inCity = root.get("inCity").getAsBoolean();
			canEnter = root.get("canEnter").getAsBoolean();
			canLeave = root.get("canLeave").getAsBoolean();
			hasReturn = root.get("hasReturn").getAsBoolean();
			returnDimension = root.get("returnDimension").getAsString();
			returnX = root.get("returnX").getAsDouble();
			returnY = root.get("returnY").getAsDouble();
			returnZ = root.get("returnZ").getAsDouble();
			cooldown = root.get("cooldown").getAsLong();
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

	public static boolean inCity() {
		return inCity;
	}

	public static boolean canEnter() {
		return canEnter;
	}

	public static boolean canLeave() {
		return canLeave;
	}

	public static boolean hasReturn() {
		return hasReturn;
	}

	public static String returnDimension() {
		return returnDimension;
	}

	public static double returnX() {
		return returnX;
	}

	public static double returnY() {
		return returnY;
	}

	public static double returnZ() {
		return returnZ;
	}

	public static long cooldown() {
		return cooldown;
	}
}
