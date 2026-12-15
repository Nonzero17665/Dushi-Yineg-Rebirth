package com.dushiyineng.buffer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 缓冲区裂隙配置。{@code data/dushiyineng/buffer/rift.json}。
 *
 * <p>设计意图：城市不是永远安全的。缓冲区会周期性渗出异常体，压力累积到阈值就冲击安全区。
 * 玩家清掉裂隙、清掉冲击波，压力就会掉回去 —— 这是"可管理、可预防的威胁循环"，
 * 不是随机惩罚。
 */
public record BufferConfig(
		int intervalSeconds,
		int riftDurationSeconds,
		int pressureThreshold,
		int pressurePerEnemy,
		int defenseSeconds,
		List<String> riftEnemies,
		List<String> defenseEnemies,
		int rewardReputation,
		List<Site> sites
) {
	/**
	 * 一个渗出口。
	 *
	 * @param name 给人看的方向名（"北面缓冲区"）
	 * @param x    裂隙中心 X
	 * @param z    裂隙中心 Z
	 * @param y    生成高度（不写就是地表）
	 */
	public record Site(String name, double x, double z, double y) {
		public static final Codec<Site> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.fieldOf("name").forGetter(Site::name),
				Codec.DOUBLE.fieldOf("x").forGetter(Site::x),
				Codec.DOUBLE.fieldOf("z").forGetter(Site::z),
				Codec.DOUBLE.optionalFieldOf("y", 65.0).forGetter(Site::y)
		).apply(instance, Site::new));
	}

	public static final Codec<BufferConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(20, 600).optionalFieldOf("interval_seconds", 90)
					.forGetter(BufferConfig::intervalSeconds),
			Codec.intRange(10, 600).optionalFieldOf("rift_duration_seconds", 60)
					.forGetter(BufferConfig::riftDurationSeconds),
			Codec.intRange(10, 200).optionalFieldOf("pressure_threshold", 40)
					.forGetter(BufferConfig::pressureThreshold),
			Codec.intRange(1, 50).optionalFieldOf("pressure_per_enemy", 2)
					.forGetter(BufferConfig::pressurePerEnemy),
			Codec.intRange(30, 900).optionalFieldOf("defense_seconds", 150)
					.forGetter(BufferConfig::defenseSeconds),
			Codec.STRING.listOf().optionalFieldOf("rift_enemies", List.of("wild_thug_e"))
					.forGetter(BufferConfig::riftEnemies),
			Codec.STRING.listOf().optionalFieldOf("defense_enemies", List.of("wild_thug_e", "gale_c"))
					.forGetter(BufferConfig::defenseEnemies),
			Codec.intRange(0, 50).optionalFieldOf("reward_reputation", 5)
					.forGetter(BufferConfig::rewardReputation),
			Site.CODEC.listOf().fieldOf("sites").forGetter(BufferConfig::sites)
	).apply(instance, BufferConfig::new));

	public BufferConfig {
		riftEnemies = riftEnemies == null || riftEnemies.isEmpty() ? List.of("wild_thug_e") : List.copyOf(riftEnemies);
		defenseEnemies = defenseEnemies == null || defenseEnemies.isEmpty()
				? List.of("wild_thug_e") : List.copyOf(defenseEnemies);
		sites = sites == null ? List.of() : List.copyOf(sites);
		if (sites.isEmpty()) {
			throw new IllegalArgumentException("sites 至少要有一个渗出口");
		}
	}
}
