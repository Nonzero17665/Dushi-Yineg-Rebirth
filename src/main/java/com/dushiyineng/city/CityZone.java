package com.dushiyineng.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.AABB;

/**
 * 一个管制区：一片坐标范围 + 进入所需的登记等级。
 *
 * <p>为什么用数据表而不是写死在代码里：城市分区是会变的（"B 区"今天封锁，明天开放），
 * 而且玩家/数据包作者应该能在不碰代码的情况下加自己的管制区。
 *
 * <p>越界的表现是"被推回去"，不是"伤害"—— 这是制度拦人，不是怪物打人。
 */
public record CityZone(
		String name,
		int minAssessed,
		double minX,
		double minY,
		double minZ,
		double maxX,
		double maxY,
		double maxZ,
		String message
) {
	public static final Codec<CityZone> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(CityZone::name),
			Codec.intRange(0, 5).optionalFieldOf("min_assessed", 0).forGetter(CityZone::minAssessed),
			Codec.DOUBLE.fieldOf("min_x").forGetter(CityZone::minX),
			Codec.DOUBLE.fieldOf("min_y").forGetter(CityZone::minY),
			Codec.DOUBLE.fieldOf("min_z").forGetter(CityZone::minZ),
			Codec.DOUBLE.fieldOf("max_x").forGetter(CityZone::maxX),
			Codec.DOUBLE.fieldOf("max_y").forGetter(CityZone::maxY),
			Codec.DOUBLE.fieldOf("max_z").forGetter(CityZone::maxZ),
			Codec.STRING.optionalFieldOf("message", "")
					.forGetter(CityZone::message)
	).apply(instance, CityZone::new));

	public CityZone {
		name = name == null || name.isBlank() ? "管制区" : name.trim();
		message = message == null ? "" : message.trim();
	}

	public AABB box() {
		return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
	}

	public boolean contains(double x, double y, double z) {
		return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
	}

	/** 玩家当众该看到的话。没写 message 时给一句通用的。 */
	public String notice() {
		if (!message.isBlank()) {
			return message;
		}
		return name + "：需要 " + label(minAssessed) + " 登记。";
	}

	private static String label(int grade) {
		return switch (grade) {
			case 0 -> "E 级";
			case 1 -> "D 级";
			case 2 -> "C 级";
			case 3 -> "B 级";
			case 4 -> "A 级";
			default -> "S 级";
		};
	}
}
