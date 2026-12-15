package com.dushiyineng.buffer;

import com.dushiyineng.Dushiyineng;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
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

/** 缓冲区裂隙配置表。解析失败保留上一份（或 null），不拦整张表。 */
public final class BufferTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "buffer";
	private static final BufferTable INSTANCE = new BufferTable();

	@Nullable
	private volatile BufferConfig config;

	private BufferTable() {
		super(GSON, DIRECTORY);
	}

	public static BufferTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "buffer_table");
	}

	@Nullable
	public BufferConfig config() {
		return config;
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		JsonElement raw = files.get(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "rift"));
		if (raw == null) {
			LOGGER.warn("缓冲区配置缺失：data/dushiyineng/buffer/rift.json");
			config = null;
			return;
		}
		var result = BufferConfig.CODEC.parse(JsonOps.INSTANCE, raw);
		if (result.error().isPresent()) {
			LOGGER.error("缓冲区配置解析失败：{}", result.error().get().message());
			config = null;
			return;
		}
		BufferConfig parsed = result.result().orElseThrow();
		this.config = parsed;
		LOGGER.info("缓冲区配置重载：{} 个渗出口，阈值 {}，每 {} 秒一次",
				parsed.sites().size(), parsed.pressureThreshold(), parsed.intervalSeconds());
	}
}
