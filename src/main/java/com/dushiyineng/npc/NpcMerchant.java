package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * NPC 的商人声明。货架内容放在独立的 trade 表，不在 NPC 定义里重复。
 */
public record NpcMerchant(String trade, int restockSeconds) {
	public static final NpcMerchant EMPTY = new NpcMerchant("", 0);

	public static final Codec<NpcMerchant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("trade", "").forGetter(NpcMerchant::trade),
			Codec.intRange(0, 86400).optionalFieldOf("restock_seconds", 0)
					.forGetter(NpcMerchant::restockSeconds)
	).apply(instance, NpcMerchant::new));

	public NpcMerchant {
		trade = trade == null ? "" : trade.trim();
	}

	public boolean hasTrade() {
		return !trade.isBlank();
	}
}
