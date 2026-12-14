package com.dushiyineng.city;

import com.dushiyineng.Dushiyineng;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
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
 * 城市建筑布局表。玩家/数据包可以在 {@code data/dushiyineng/city/layout.json}
 * 里登记建筑模板和地块坐标；CityGridFeature 在世界生成时读取这张表。
 */
public final class CityLayoutTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "city";
	private static final CityLayoutTable INSTANCE = new CityLayoutTable();

	private volatile List<CityBuildingSpec> buildings = List.of();

	public static final Codec<List<CityBuildingSpec>> LIST_CODEC = CityBuildingSpec.CODEC.listOf();

	private record Layout(List<CityBuildingSpec> buildings) {
		private static final Codec<Layout> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				CityBuildingSpec.CODEC.listOf().fieldOf("buildings").forGetter(Layout::buildings)
		).apply(instance, Layout::new));
	}

	private CityLayoutTable() {
		super(GSON, DIRECTORY);
	}

	public static CityLayoutTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		List<CityBuildingSpec> parsed = List.of();
		int rejected = 0;
		JsonElement layout = files.get(ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "layout"));
		if (layout == null) {
			// 兜底：没有 layout.json 时保留内置核心城，避免城市完全空白。
			parsed = defaultBuildings();
		} else {
			var result = Layout.CODEC.parse(JsonOps.INSTANCE, layout);
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("城市布局解析失败：{}", result.error().get().message());
				parsed = defaultBuildings();
			} else {
				parsed = result.result().orElseThrow().buildings();
			}
		}
		this.buildings = List.copyOf(parsed);
		LOGGER.info("城市布局重载：{} 栋建筑，{} 条丢弃", this.buildings.size(), rejected);
	}

	private static List<CityBuildingSpec> defaultBuildings() {
		return List.of(
				new CityBuildingSpec(id("bureau_hq"), -2, -5),
				new CityBuildingSpec(id("police_station"), 0, -5),
				new CityBuildingSpec(id("hospital"), 2, -5),
				new CityBuildingSpec(id("fire_station"), 4, -5),
				new CityBuildingSpec(id("bank"), -5, -5),
				new CityBuildingSpec(id("academy"), -5, -2),
				new CityBuildingSpec(id("library"), -5, 0),
				new CityBuildingSpec(id("training_hall"), -5, 2),
				new CityBuildingSpec(id("dormitory"), -5, 4),
				new CityBuildingSpec(id("cafeteria"), -5, -4),
				new CityBuildingSpec(id("market"), 4, 0),
				new CityBuildingSpec(id("mall"), 4, -2, 2),
				new CityBuildingSpec(id("hotel"), 4, 2),
				new CityBuildingSpec(id("office_a"), 2, -2),
				new CityBuildingSpec(id("office_b"), 6, 0),
				new CityBuildingSpec(id("apartment"), -2, 3),
				new CityBuildingSpec(id("apartment_b"), -4, 3),
				new CityBuildingSpec(id("apartment_c"), 0, 3),
				new CityBuildingSpec(id("convenience"), 2, 3),
				new CityBuildingSpec(id("community_center"), -2, 4),
				new CityBuildingSpec(id("bus_terminal"), 0, 1),
				new CityBuildingSpec(id("subway"), 2, 1, 1, 46),
				new CityBuildingSpec(id("power_station"), 5, 3),
				new CityBuildingSpec(id("water_tower"), -5, 6),
				new CityBuildingSpec(id("warehouse"), 2, 5),
				new CityBuildingSpec(id("tower_a"), 2, 0),
				new CityBuildingSpec(id("tower_b"), -4, -2),
				new CityBuildingSpec(id("shop"), 0, -1),
				new CityBuildingSpec(id("gateway"), 0, 0),
				new CityBuildingSpec(id("clinic"), 6, 2),
				new CityBuildingSpec(id("ruin_a"), 3, 6),
				new CityBuildingSpec(id("ruin_b"), 4, 6),
				new CityBuildingSpec(id("ruin_c"), 5, 6));
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city/" + path);
	}

	public List<CityBuildingSpec> buildings() {
		return buildings;
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "city_layout_table");
	}
}
