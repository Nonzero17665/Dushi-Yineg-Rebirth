package com.dushiyineng.npc.faction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 阵营定义。id 来自 {@code data/dushiyineng/faction/*.json} 的文件名。
 *
 * <p>色值使用 {@code RRGGBB}，客户端自己转 ARGB；不用 ChatFormatting 的 16 色，
 * 否则管理局和学院的视觉区分会被压成“青色/金色”两档，太像仪表盘。
 */
public record FactionDefinition(
		String display,
		String color,
		NpcAttitude defaultAttitude,
		boolean joinable,
		int hostileBelow,
		int friendlyAt,
		Map<String, NpcAttitude> relations,
		List<String> tags
) {
	public static final Codec<FactionDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("display").forGetter(FactionDefinition::display),
			Codec.STRING.optionalFieldOf("color", "B8C8B8").forGetter(FactionDefinition::color),
			NpcAttitude.CODEC.optionalFieldOf("default_attitude", NpcAttitude.NEUTRAL)
					.forGetter(FactionDefinition::defaultAttitude),
			Codec.BOOL.optionalFieldOf("joinable", false).forGetter(FactionDefinition::joinable),
			Codec.intRange(-1000, 1000).optionalFieldOf("hostile_below", -20)
					.forGetter(FactionDefinition::hostileBelow),
			Codec.intRange(-1000, 1000).optionalFieldOf("friendly_at", 20)
					.forGetter(FactionDefinition::friendlyAt),
			Codec.unboundedMap(Codec.STRING, NpcAttitude.CODEC)
					.optionalFieldOf("relations", Map.of()).forGetter(FactionDefinition::relations),
			Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(FactionDefinition::tags)
	).apply(instance, FactionDefinition::new));

	public FactionDefinition {
		display = display == null || display.isBlank() ? "无名阵营" : display.trim();
		color = color == null || color.isBlank() ? "B8C8B8" : color.trim();
		defaultAttitude = defaultAttitude == null ? NpcAttitude.NEUTRAL : defaultAttitude;
		relations = relations == null ? Map.of() : Map.copyOf(relations);
		List<String> normalizedTags = new ArrayList<>();
		if (tags != null) {
			for (String tag : tags) {
				if (tag != null && !tag.isBlank()) {
					normalizedTags.add(tag.trim());
				}
			}
		}
		tags = List.copyOf(normalizedTags);
	}

	public NpcAttitude relationTo(String otherFaction) {
		return relations.getOrDefault(otherFaction, NpcAttitude.NEUTRAL);
	}
}
