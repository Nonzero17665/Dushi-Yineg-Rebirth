package com.dushiyineng.npc.merchant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** 一笔交易里的单种物品与数量。 */
public record TradeItem(ResourceLocation item, int count) {
	public static final Codec<TradeItem> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.fieldOf("item").forGetter(TradeItem::item),
			Codec.intRange(1, 9999).optionalFieldOf("count", 1).forGetter(TradeItem::count)
	).apply(instance, TradeItem::new));
}
