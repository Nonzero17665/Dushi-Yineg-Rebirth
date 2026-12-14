package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家任务状态。按字符串 id 存进度（ResourceLocation 的字符串形式），落盘、死亡保留。
 * 与龙珠模组的 PlayerQuestData 对齐，但先不引入队伍/声望/难度。
 */
public final class QuestState {
	public static final Codec<QuestState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Codec.STRING, QuestProgress.CODEC).optionalFieldOf("quests", Map.of())
					.forGetter(QuestState::asMap),
			// 注意：optionalFieldOf 的 getter 不能返回 null，否则编码时 Optional.of(null) 会 NPE。
			// tracked 允许为 null，这里统一输出空串；读档时构造函数再把空串还原成 null。
			Codec.STRING.optionalFieldOf("tracked", "").forGetter(QuestState::trackedOrEmpty)
	).apply(instance, QuestState::from));

	private final Map<String, QuestProgress> quests;
	@Nullable
	private String tracked;

	private QuestState(Map<String, QuestProgress> quests, @Nullable String tracked) {
		this.quests = new HashMap<>(quests);
		this.tracked = tracked == null || tracked.isBlank() ? null : tracked;
	}

	public QuestState() {
		this(Map.of(), null);
	}

	private static QuestState from(Map<String, QuestProgress> quests, String tracked) {
		return new QuestState(quests, tracked);
	}

	private Map<String, QuestProgress> asMap() {
		return Map.copyOf(quests);
	}

	public Set<String> ids() {
		return Set.copyOf(quests.keySet());
	}

	@Nullable
	public QuestProgress progress(ResourceLocation id) {
		return quests.get(id.toString());
	}

	public void put(ResourceLocation id, QuestProgress progress) {
		quests.put(id.toString(), progress);
	}

	public void remove(ResourceLocation id) {
		quests.remove(id.toString());
	}

	/** 已接取、还没交付的状态。 */
	public boolean isActive(ResourceLocation id) {
		QuestProgress progress = progress(id);
		return progress != null && progress.acceptedGameTime() > 0 && !progress.completed();
	}

	public boolean isCompleted(ResourceLocation id) {
		QuestProgress progress = progress(id);
		return progress != null && progress.completed();
	}

	/** 正在进行的委托数量（已接未交，含目标已完成待领取）。 */
	public int activeCount() {
		int active = 0;
		for (QuestProgress progress : quests.values()) {
			if (progress.acceptedGameTime() > 0 && !progress.completed()) {
				active++;
			}
		}
		return active;
	}

	@Nullable
	public String tracked() {
		return tracked;
	}

	private String trackedOrEmpty() {
		return tracked == null ? "" : tracked;
	}

	public void setTracked(@Nullable String id) {
		this.tracked = id;
	}

	public void clear() {
		quests.clear();
		tracked = null;
	}
}
