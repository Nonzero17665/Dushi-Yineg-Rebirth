package com.dushiyineng.npc;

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
 * NPC 定义表。目录 {@code data/<命名空间>/npc/*.json}，id 来自文件名。
 *
 * <p>只在服务端加载：客户端渲染需要的名字/皮肤/体型由实体同步数据携带，
 * 这样服务器数据包覆盖定义时，客户端不会因为本地没有同名 JSON 而显示错皮。
 */
public final class NpcTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "npc";
	private static final NpcTable INSTANCE = new NpcTable();

	private volatile Map<ResourceLocation, NpcDefinition> definitions = Map.of();

	private NpcTable() {
		super(GSON, DIRECTORY);
	}

	public static NpcTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, NpcDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = NpcDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("NPC {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.definitions = Map.copyOf(parsed);
		LOGGER.info("NPC 表重载：{} 条生效，{} 条丢弃", this.definitions.size(), rejected);
	}

	@Nullable
	public NpcDefinition get(ResourceLocation id) {
		return definitions.get(id);
	}

	public Map<ResourceLocation, NpcDefinition> snapshot() {
		return definitions;
	}

	public int size() {
		return definitions.size();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "npc_table");
	}
}
