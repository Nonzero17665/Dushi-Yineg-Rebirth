package com.dushiyineng.npc.enemy;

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

/** E～S 敌人表。{@code data/<命名空间>/enemy/*.json}。 */
public final class EnemyTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "enemy";
	private static final EnemyTable INSTANCE = new EnemyTable();

	private volatile Map<ResourceLocation, EnemyDefinition> enemies = Map.of();

	private EnemyTable() {
		super(GSON, DIRECTORY);
	}

	public static EnemyTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, EnemyDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = EnemyDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("敌人 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.enemies = Map.copyOf(parsed);
		LOGGER.info("敌人表重载：{} 条生效，{} 条丢弃", this.enemies.size(), rejected);
	}

	@Nullable
	public EnemyDefinition get(ResourceLocation id) {
		return enemies.get(id);
	}

	public Map<ResourceLocation, EnemyDefinition> snapshot() {
		return enemies;
	}

	public int size() {
		return enemies.size();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "enemy_table");
	}
}
