package com.dushiyineng.realm;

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
import org.slf4j.Logger;

/**
 * 秘境模板表。{@code data/dushiyineng/realm/*.json}，一个文件一个模板。
 *
 * <p>解析失败只丢那一条并打日志：某个秘境写坏了不该让其它秘境一起消失。
 */
public final class RealmTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "realm";
	private static final RealmTable INSTANCE = new RealmTable();

	private volatile Map<ResourceLocation, RealmTemplate> templates = Map.of();

	private RealmTable() {
		super(GSON, DIRECTORY);
	}

	public static RealmTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "realm_table");
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, RealmTemplate> parsed = new HashMap<>();
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = RealmTemplate.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.warn("秘境模板 {} 解析失败：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.templates = Map.copyOf(parsed);
		LOGGER.info("秘境表重载：{} 条生效，{} 条丢弃", this.templates.size(), rejected);
	}

	public Map<ResourceLocation, RealmTemplate> all() {
		return templates;
	}

	public RealmTemplate get(ResourceLocation id) {
		return templates.get(id);
	}
}
