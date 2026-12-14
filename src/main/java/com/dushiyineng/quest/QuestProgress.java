package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * 单个玩家对一条委托的进度。不可变，更新时整体替换 —— 存档结构简单，读档不会出现半更新态。
 */
public record QuestProgress(List<Integer> objectiveProgress, boolean completed, boolean claimed,
		long acceptedGameTime, long lastCompletedGameTime, int timesCompleted, String acceptedDimension) {

	public static final Codec<QuestProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.listOf().optionalFieldOf("progress", List.of())
					.forGetter(QuestProgress::objectiveProgress),
			Codec.BOOL.optionalFieldOf("completed", false).forGetter(QuestProgress::completed),
			Codec.BOOL.optionalFieldOf("claimed", false).forGetter(QuestProgress::claimed),
			Codec.LONG.optionalFieldOf("accepted_at", 0L).forGetter(QuestProgress::acceptedGameTime),
			Codec.LONG.optionalFieldOf("completed_at", 0L).forGetter(QuestProgress::lastCompletedGameTime),
			Codec.INT.optionalFieldOf("times_completed", 0).forGetter(QuestProgress::timesCompleted),
			Codec.STRING.optionalFieldOf("dimension", "").forGetter(QuestProgress::acceptedDimension)
	).apply(instance, QuestProgress::new));

	public QuestProgress {
		objectiveProgress = objectiveProgress == null ? List.of() : List.copyOf(objectiveProgress);
		acceptedDimension = acceptedDimension == null ? "" : acceptedDimension;
	}

	/** 新接取：目标进度全部归零。 */
	public static QuestProgress fresh(QuestDefinition definition, long now, String dimension) {
		List<Integer> zeros = new ArrayList<>(definition.objectives().size());
		for (int i = 0; i < definition.objectives().size(); i++) {
			zeros.add(0);
		}
		return new QuestProgress(zeros, false, false, now, 0L, 0, dimension);
	}

	public int progressAt(int index) {
		return index >= 0 && index < objectiveProgress.size() ? objectiveProgress.get(index) : 0;
	}

	public QuestProgress withProgress(int index, int value) {
		List<Integer> copy = new ArrayList<>(objectiveProgress);
		while (copy.size() <= index) {
			copy.add(0);
		}
		copy.set(index, Math.max(0, value));
		return new QuestProgress(copy, completed, claimed, acceptedGameTime, lastCompletedGameTime,
				timesCompleted, acceptedDimension);
	}

}
