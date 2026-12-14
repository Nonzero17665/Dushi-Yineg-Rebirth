package com.dushiyineng.npc.merchant;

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

/** 交易表。{@code data/<命名空间>/trade/*.json}。 */
public final class TradeTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "trade";
	private static final TradeTable INSTANCE = new TradeTable();

	private volatile Map<ResourceLocation, TradeDefinition> trades = Map.of();

	private TradeTable() {
		super(GSON, DIRECTORY);
	}

	public static TradeTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, TradeDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = TradeDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("交易表 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.trades = Map.copyOf(parsed);
		LOGGER.info("交易表重载：{} 条生效，{} 条丢弃", this.trades.size(), rejected);
	}

	@Nullable
	public TradeDefinition get(ResourceLocation id) {
		return trades.get(id);
	}

	public Map<ResourceLocation, TradeDefinition> snapshot() {
		return trades;
	}

	public int size() {
		return trades.size();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "trade_table");
	}
}
