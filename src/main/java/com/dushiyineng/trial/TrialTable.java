package com.dushiyineng.trial;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.Dushiyineng;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * 试炼表。与技能表/委托表同一套：数据包驱动、{@code /reload} 热更新。
 */
public final class TrialTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "trial";
	private static final TrialTable INSTANCE = new TrialTable();

	private volatile Map<ResourceLocation, TrialDefinition> trials = Map.of();

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "trial_table");
	}

	private TrialTable() {
		super(GSON, DIRECTORY);
	}

	public static TrialTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, TrialDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = TrialDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("试炼 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.trials = Map.copyOf(parsed);
		LOGGER.info("试炼表重载：{} 条生效，{} 条丢弃", this.trials.size(), rejected);
	}

	@Nullable
	public TrialDefinition get(ResourceLocation id) {
		return trials.get(id);
	}

	public Map<ResourceLocation, TrialDefinition> snapshot() {
		return trials;
	}

	public int size() {
		return trials.size();
	}
}
