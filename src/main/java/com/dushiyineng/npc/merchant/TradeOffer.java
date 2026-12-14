package com.dushiyineng.npc.merchant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 一条货架。价格在服务端按声望重算，客户端看到的只是展示用价格。
 */
public record TradeOffer(
		List<TradeItem> cost,
		List<TradeItem> result,
		int stock,
		int repMin,
		String faction,
		double repPriceFactor
) {
	public static final Codec<TradeOffer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			TradeItem.CODEC.listOf().fieldOf("cost").forGetter(TradeOffer::cost),
			TradeItem.CODEC.listOf().fieldOf("result").forGetter(TradeOffer::result),
			Codec.intRange(1, 9999).optionalFieldOf("stock", 1).forGetter(TradeOffer::stock),
			Codec.intRange(-1000, 1000).optionalFieldOf("rep_min", -1000).forGetter(TradeOffer::repMin),
			Codec.STRING.optionalFieldOf("faction", "").forGetter(TradeOffer::faction),
			Codec.doubleRange(0.1, 2.0).optionalFieldOf("rep_price_factor", 0.9)
					.forGetter(TradeOffer::repPriceFactor)
	).apply(instance, TradeOffer::new));

	public TradeOffer {
		cost = cost == null ? List.of() : List.copyOf(cost);
		result = result == null ? List.of() : List.copyOf(result);
		faction = faction == null ? "" : faction.trim();
		if (cost.isEmpty() || result.isEmpty()) {
			throw new IllegalArgumentException("交易必须同时有 cost 与 result");
		}
		if (stock <= 0) {
			throw new IllegalArgumentException("交易 stock 必须大于 0");
		}
	}
}
