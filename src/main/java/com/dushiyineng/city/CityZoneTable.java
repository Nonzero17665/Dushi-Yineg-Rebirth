package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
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
 * 管制区表。{@code data/dushiyineng/zone/*.json}，一个文件一个区。
 *
 * <p>解析失败只丢那一条并打日志，不拦整张表：某个区写坏了不该让全城都不设防。
 */
public final class CityZoneTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "zone";
	private static final CityZoneTable INSTANCE = new CityZoneTable();

	private volatile List<CityZone> zones = List.of();

	private CityZoneTable() {
		super(GSON, DIRECTORY);
	}

	public static CityZoneTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_zone_table");
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		List<CityZone> parsed = new ArrayList<>();
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = CityZone.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.warn("管制区 {} 解析失败：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.add(result.result().orElseThrow());
		}
		this.zones = List.copyOf(parsed);
		LOGGER.info("区域管制表重载：{} 条生效，{} 条丢弃", this.zones.size(), rejected);
	}

	public List<CityZone> zones() {
		return zones;
	}

	/** 某点落在哪个区的范围内；只回答"在哪里"，不回答"能不能进"。 */
	public CityZone zoneAt(double x, double y, double z) {
		for (CityZone zone : zones) {
			if (zone.contains(x, y, z)) {
				return zone;
			}
		}
		return null;
	}

	/** 没写 id 也能查：按区名找。 */
	public CityZone byName(String name) {
		for (CityZone zone : zones) {
			if (zone.name().equals(name)) {
				return zone;
			}
		}
		return null;
	}

	static ResourceLocation softId(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		return value.contains(":") ? ResourceLocation.tryParse(value)
				: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, value);
	}
}
