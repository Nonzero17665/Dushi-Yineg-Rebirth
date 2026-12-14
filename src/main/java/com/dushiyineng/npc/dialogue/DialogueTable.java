package com.dushiyineng.npc.dialogue;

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
 * 对话表。目录 {@code data/<命名空间>/dialogue/*.json}，id 来自文件名。
 *
 * <p>NPC 定义只引用对话 id；同一份对话可以被多个 NPC 复用（例如连锁便利店店员）。
 */
public final class DialogueTable extends SimpleJsonResourceReloadListener
		implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DIRECTORY = "dialogue";
	private static final DialogueTable INSTANCE = new DialogueTable();

	private volatile Map<ResourceLocation, DialogueDefinition> dialogues = Map.of();

	private DialogueTable() {
		super(GSON, DIRECTORY);
	}

	public static DialogueTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, DialogueDefinition> parsed = new HashMap<>(files.size());
		int rejected = 0;
		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = DialogueDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("对话 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}
		this.dialogues = Map.copyOf(parsed);
		LOGGER.info("对话表重载：{} 条生效，{} 条丢弃", this.dialogues.size(), rejected);
	}

	@Nullable
	public DialogueDefinition get(ResourceLocation id) {
		return dialogues.get(id);
	}

	public Map<ResourceLocation, DialogueDefinition> snapshot() {
		return dialogues;
	}

	public int size() {
		return dialogues.size();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "dialogue_table");
	}
}
