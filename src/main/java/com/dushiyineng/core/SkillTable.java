package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.SkillType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/**
 * 技能表。数据包驱动，{@code /reload} 热更新。
 *
 * <p>文件位置：{@code data/<命名空间>/skill/<id>.json}，id 即 {@code <命名空间>:<id>}。
 * 任何模组往这个目录丢 JSON 都能扩技能，不需要改核心代码。
 *
 * <p>为什么不用 Minecraft 自带的 {@code Registry}：
 * <ul>
 *   <li>自定义 Registry 无法被数据包填充，条目只能在代码里硬写，与本项目"数据包优先"的约束冲突；</li>
 *   <li>空注册表会触发原版 ERROR（{@code was empty after loading}），而技能表在开局本就该是空的，
 *       玩家得自己从世界里摸出来；</li>
 *   <li>这张表<b>不进客户端</b>。客户端只知道"某实体在播哪段动画"，读不到技能清单 ——
 *       正是为此，情报才需要靠试错与交易获得。</li>
 * </ul>
 */
public final class SkillTable extends SimpleJsonResourceReloadListener implements IdentifiableResourceReloadListener {
	private static final Gson GSON = new GsonBuilder().setLenient().create();
	private static final Logger LOGGER = LogUtils.getLogger();
	/** 数据包目录（相对 {@code data/<命名空间>/}）。任何命名空间写 {@code skill/*.json} 都会进来。 */
	private static final String DIRECTORY = "skill";
	private static final SkillTable INSTANCE = new SkillTable();

	private volatile Map<ResourceLocation, SkillType> skills = Map.of();

	private SkillTable() {
		super(GSON, DIRECTORY);
	}

	public static SkillTable get() {
		return INSTANCE;
	}

	public static void register() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
	}

	@Override
	protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, SkillType> parsed = new HashMap<>(files.size());
		int rejected = 0;

		for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
			var result = SkillType.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
			if (result.error().isPresent()) {
				rejected++;
				LOGGER.error("技能 {} 解析失败，已丢弃：{}", entry.getKey(), result.error().get().message());
				continue;
			}
			parsed.put(entry.getKey(), result.result().orElseThrow());
		}

		this.skills = Map.copyOf(parsed);
		LOGGER.info("技能表重载：{} 条生效，{} 条丢弃", this.skills.size(), rejected);
	}

	/** 查表。未注册返回 null —— 数据包被改坏时会出现，调用方必须处理。 */
	/** 全部技能的只读视图。自测与调试命令用，面板不允许拿它。 */
	public Map<ResourceLocation, SkillType> all() {
		return Map.copyOf(skills);
	}

	public SkillType get(ResourceLocation id) {
		return skills.get(id);
	}

	public int size() {
		return skills.size();
	}

	/** 全部技能 id。仅供开发者命令与调试使用，不下发客户端。 */
	public Set<ResourceLocation> ids() {
		return skills.keySet();
	}

	@Override
	public ResourceLocation getFabricId() {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "skill_table");
	}
}
