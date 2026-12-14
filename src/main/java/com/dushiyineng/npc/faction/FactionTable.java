package com.dushiyineng.npc.faction;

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
 * 阵营表。{@code /reload} 热更新，目录 {@code data/<命名空间>/faction/*.json}。
 */
public final class FactionTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "faction";
	private static final FactionTable INSTANCE = new FactionTable();

	private volatile Map<String, FactionDefinition> factions = Map.of();

	private FactionTable() {
		super(GSON, DIRECTORY);
	}

	public static FactionTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<String, FactionDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = FactionDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("阵营 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey().getPath(), result.result().orElseThrow());
		}
		this.factions = Map.copyOf(parsed);
		LOGGER.info("阵营表重载：{} 条生效，{} 条丢弃", this.factions.size(), rejected);
	}

	@Nullable
	public FactionDefinition get(String id) {
		return id == null ? null : factions.get(id);
	}

	public Map<String, FactionDefinition> snapshot() {
		return factions;
	}

	public int size() {
		return factions.size();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "faction_table");
	}
}
