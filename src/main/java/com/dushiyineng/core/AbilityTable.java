package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * 异能表。数据包驱动，{@code /reload} 热更新，目录 {@code data/<命名空间>/ability/*.json}。
 *
 * <p>与技能表一样<b>不下发客户端</b>。觉醒选择界面只拿到候选的 id 与稀有度，
 * 具体技能清单留在服务端。
 */
public final class AbilityTable extends SimpleJsonResourceReloadListener implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "ability";
	private static final AbilityTable INSTANCE = new AbilityTable();

	private volatile Map<ResourceLocation, AbilityType> abilities = Map.of();

	private AbilityTable() {
		super(GSON, DIRECTORY);
	}

	public static AbilityTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, AbilityType> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = AbilityType.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("异能 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.abilities = Map.copyOf(parsed);
		LOGGER.info("异能表重载：{} 条生效，{} 条丢弃", this.abilities.size(), rejected);
	}

	@Nullable
	public AbilityType get(ResourceLocation id) {
		return abilities.get(id);
	}

	public int size() {
		return abilities.size();
	}

	/** 全部条目快照，供觉醒选项与开发者命令使用。 */
	public Map<ResourceLocation, AbilityType> snapshot() {
		return abilities;
	}

	public Set<ResourceLocation> ids() {
		return abilities.keySet();
	}

	/**
	 * 按稀有度权重抽一个异能。表为空返回 null。
	 *
	 * <p>先抽稀有度、再在该稀有度池里等概率抽一个：这样 S 级的稀有度只由权重决定，
	 * 不会因为"S 级条目多"而被稀释。不可选的样本（{@code selectable=false}）不参与。
	 */
	@Nullable
	public ResourceLocation random(RandomSource random) {
		Map<AbilityRarity, List<ResourceLocation>> pools = new EnumMap<>(AbilityRarity.class);
		for (Map.Entry<ResourceLocation, AbilityType> entry : abilities.entrySet()) {
			if (!entry.getValue().selectable()) {
				continue;
			}
			pools.computeIfAbsent(entry.getValue().rarity(), key -> new ArrayList<>()).add(entry.getKey());
		}
		int total = 0;
		for (AbilityRarity rarity : pools.keySet()) {
			total += rarity.weight();
		}
		if (total <= 0) {
			return null;
		}
		int pick = random.nextInt(total);
		AbilityRarity chosen = null;
		for (AbilityRarity rarity : pools.keySet()) {
			pick -= rarity.weight();
			if (pick < 0) {
				chosen = rarity;
				break;
			}
		}
		if (chosen == null) {
			return null;
		}
		List<ResourceLocation> pool = pools.get(chosen);
		return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "ability_table");
	}
}
