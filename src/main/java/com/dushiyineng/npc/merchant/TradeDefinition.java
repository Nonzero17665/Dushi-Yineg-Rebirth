package com.dushiyineng.npc.merchant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/** 一张货架。id 来自数据文件名。 */
public record TradeDefinition(String title, List<TradeOffer> offers) {
	public static final Codec<TradeDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("title", "货架").forGetter(TradeDefinition::title),
			TradeOffer.CODEC.listOf().fieldOf("offers").forGetter(TradeDefinition::offers)
	).apply(instance, TradeDefinition::new));

	public TradeDefinition {
		title = title == null || title.isBlank() ? "货架" : title.trim();
		offers = offers == null ? List.of() : List.copyOf(offers);
		if (offers.isEmpty()) {
			throw new IllegalArgumentException("货架至少需要一个 offer");
		}
	}
}
