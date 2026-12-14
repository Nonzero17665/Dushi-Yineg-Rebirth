package com.dushiyineng.npc.merchant;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcDefinition;
import com.dushiyineng.npc.NpcMerchant;
import com.dushiyineng.npc.NpcPlayerState;
import com.dushiyineng.npc.faction.FactionDefinition;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.npc.faction.NpcAttitude;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * 商人交易。所有价格、库存、阵营/声望校验与扣除都在服务端完成；
 * 客户端只发“第几条、买几个”，不能改价格，也不能凭空加物品。
 */
public final class MerchantService {
	private static final double MAX_DISTANCE_SQR = 8.0 * 8.0;
	private static final int MAX_QUANTITY = 16;

	private MerchantService() {
	}

	public static boolean open(ServerPlayer player, DshNpcEntity npc) {
		if (player.isSpectator() || player.distanceToSqr(npc) > MAX_DISTANCE_SQR) {
			return false;
		}
		NpcDefinition definition = npc.definition();
		if (definition == null || !definition.merchant().hasTrade()) {
			return false;
		}
		ResourceLocation tradeId = resolve(definition.merchant().trade());
		TradeDefinition trade = tradeId == null ? null : TradeTable.get().get(tradeId);
		if (trade == null) {
			player.displayClientMessage(net.minecraft.network.chat.Component.literal(
					"货架不存在：" + definition.merchant().trade()), true);
			return false;
		}
		if (FactionService.attitude(player, npc) == NpcAttitude.HOSTILE) {
			player.displayClientMessage(net.minecraft.network.chat.Component.literal(
					"对方不打算和你做买卖。"), true);
			return false;
		}
		send(player, npc, tradeId, trade, "", false);
		return true;
	}

	public static void buy(ServerPlayer player, int entityId, int offerIndex, int quantity) {
		if (!(player.level().getEntity(entityId) instanceof DshNpcEntity npc)) {
			return;
		}
		if (player.distanceToSqr(npc) > MAX_DISTANCE_SQR) {
			return;
		}
		NpcDefinition definition = npc.definition();
		if (definition == null || !definition.merchant().hasTrade()) {
			return;
		}
		ResourceLocation tradeId = resolve(definition.merchant().trade());
		TradeDefinition trade = tradeId == null ? null : TradeTable.get().get(tradeId);
		if (trade == null || offerIndex < 0 || offerIndex >= trade.offers().size()) {
			return;
		}
		if (FactionService.attitude(player, npc) == NpcAttitude.HOSTILE) {
			send(player, npc, tradeId, trade, "对方拒绝与你交易。", false);
			return;
		}
		int count = Math.max(1, Math.min(MAX_QUANTITY, quantity));
		TradeOffer offer = trade.offers().get(offerIndex);
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		String primary = npc.primaryFaction();
		String locked = lockReason(player, npc, offer, state, primary);
		if (!locked.isBlank()) {
			send(player, npc, tradeId, trade, locked, false);
			return;
		}
		List<ShopItem> cost = effectiveCost(player, npc, offer);
		if (!canPay(player, cost, count)) {
			send(player, npc, tradeId, trade, "物品不足。", false);
			return;
		}
		String stockKey = tradeId + "#" + offerIndex;
		int restock = Math.max(0, definition.merchant().restockSeconds());
		if (!npc.consumeShopStock(stockKey, count, offer.stock(),
				player.level().getGameTime(), restock)) {
			send(player, npc, tradeId, trade, "库存不足。", false);
			return;
		}
		// 先扣钱，再发货；两项都已在前面的检查里确认可行。
		pay(player, cost, count);
		for (TradeItem item : offer.result()) {
			give(player, item.item(), item.count() * count);
		}
		FactionService.addReputation(player, primary, 1);
		send(player, npc, tradeId, trade,
				"购买成功：" + itemName(offer.result().get(0).item()) + " ×" + count, true);
	}

	private static String lockReason(ServerPlayer player, DshNpcEntity npc, TradeOffer offer,
			NpcPlayerState state, String primary) {
		if (!offer.faction().isBlank()) {
			boolean member = offer.faction().equals(state.primaryFaction())
					|| state.memberships().contains(offer.faction());
			if (!member) {
				FactionDefinition faction = FactionTable.get().get(offer.faction());
				return "需要加入阵营：" + (faction == null ? offer.faction() : faction.display());
			}
		}
		if (state.reputation(primary) < offer.repMin()) {
			return "声望不足（需要 " + offer.repMin() + "）";
		}
		return "";
	}

	private static void send(ServerPlayer player, DshNpcEntity npc, ResourceLocation tradeId,
			TradeDefinition trade, String notice, boolean success) {
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		String primary = npc.primaryFaction();
		FactionDefinition faction = FactionTable.get().get(primary);
		List<DshNetworking.ShopOfferView> offers = new ArrayList<>();
		for (int i = 0; i < trade.offers().size(); i++) {
			TradeOffer offer = trade.offers().get(i);
			String lock = lockReason(player, npc, offer, state, primary);
			String stockKey = tradeId + "#" + i;
			int restock = Math.max(0, npc.definition() == null ? 0
					: npc.definition().merchant().restockSeconds());
			int stock = npc.shopStock(stockKey, offer.stock(), player.level().getGameTime(), restock);
			boolean discounted = isDiscounted(player, npc, offer, state, primary);
			List<DshNetworking.ShopItemView> costs = new ArrayList<>();
			for (ShopItem item : effectiveCost(player, npc, offer)) {
				costs.add(new DshNetworking.ShopItemView(item.item().toString(), item.count()));
			}
			List<DshNetworking.ShopItemView> results = new ArrayList<>();
			for (TradeItem item : offer.result()) {
				results.add(new DshNetworking.ShopItemView(item.item().toString(), item.count()));
			}
			if (stock <= 0 && lock.isBlank()) {
				lock = "售罄";
			}
			offers.add(new DshNetworking.ShopOfferView(costs, results, stock, lock, discounted));
		}
		DshNetworking.sendShopOpen(player, new DshNetworking.ShopOpenPayload(
				npc.getId(), trade.title(),
				faction == null ? primary : faction.display(),
				faction == null ? "B8C8B8" : faction.color(),
				FactionService.attitude(player, npc).getSerializedName(),
				state.reputation(primary), offers, notice, success));
	}

	private static boolean isDiscounted(ServerPlayer player, DshNpcEntity npc, TradeOffer offer,
			NpcPlayerState state, String primary) {
		FactionDefinition faction = FactionTable.get().get(primary);
		int friendlyAt = faction == null ? 20 : faction.friendlyAt();
		return state.reputation(primary) >= friendlyAt;
	}

	private static List<ShopItem> effectiveCost(ServerPlayer player, DshNpcEntity npc, TradeOffer offer) {
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		String primary = npc.primaryFaction();
		boolean discounted = isDiscounted(player, npc, offer, state, primary);
		List<ShopItem> costs = new ArrayList<>();
		for (TradeItem item : offer.cost()) {
			int count = item.count();
			if (discounted) {
				count = Math.max(1, (int) Math.round(count * offer.repPriceFactor()));
			}
			costs.add(new ShopItem(item.item(), count));
		}
		return costs;
	}

	private static boolean canPay(ServerPlayer player, List<ShopItem> costs, int multiplier) {
		for (ShopItem cost : costs) {
			if (countItem(player, cost.item()) < cost.count() * multiplier) {
				return false;
			}
		}
		return true;
	}

	private static void pay(ServerPlayer player, List<ShopItem> costs, int multiplier) {
		for (ShopItem cost : costs) {
			removeItem(player, cost.item(), cost.count() * multiplier);
		}
	}

	private static int countItem(ServerPlayer player, ResourceLocation itemId) {
		int count = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(itemId)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void removeItem(ServerPlayer player, ResourceLocation itemId, int amount) {
		int remaining = amount;
		for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.isEmpty() || !BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(itemId)) {
				continue;
			}
			int take = Math.min(remaining, stack.getCount());
			stack.shrink(take);
			remaining -= take;
			if (stack.isEmpty()) {
				player.getInventory().setItem(i, ItemStack.EMPTY);
			}
		}
	}

	private static void give(ServerPlayer player, ResourceLocation itemId, int count) {
		Item item = BuiltInRegistries.ITEM.get(itemId);
		int remaining = count;
		while (remaining > 0 && item != Items.AIR) {
			int size = Math.min(remaining, new ItemStack(item).getMaxStackSize());
			ItemStack stack = new ItemStack(item, size);
			if (!player.getInventory().add(stack)) {
				player.drop(stack, false);
			}
			remaining -= size;
		}
	}

	private static String itemName(ResourceLocation id) {
		Item item = BuiltInRegistries.ITEM.get(id);
		return item == Items.AIR ? id.toString() : item.getDescription().getString();
	}

	@Nullable
	private static ResourceLocation resolve(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		return raw.contains(":")
				? ResourceLocation.tryParse(raw)
				: ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, raw);
	}

	public static int selftest() {
		int errors = 0;
		for (var entry : TradeTable.get().snapshot().entrySet()) {
			ResourceLocation tradeId = entry.getKey();
			TradeDefinition trade = entry.getValue();
			var encoded = TradeDefinition.CODEC.encodeStart(
					com.mojang.serialization.JsonOps.INSTANCE, trade);
			if (encoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[shop-test] {} 编码失败：{}", tradeId,
						encoded.error().get().message());
			} else if (TradeDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					encoded.result().orElseThrow()).error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[shop-test] {} 回读失败", tradeId);
			}
			for (TradeOffer offer : trade.offers()) {
				for (TradeItem item : offer.cost()) {
					if (BuiltInRegistries.ITEM.get(item.item()) == Items.AIR) {
						errors++;
						Dushiyineng.LOGGER.error("[shop-test] {} cost 物品不存在：{}", tradeId, item.item());
					}
				}
				for (TradeItem item : offer.result()) {
					if (BuiltInRegistries.ITEM.get(item.item()) == Items.AIR) {
						errors++;
						Dushiyineng.LOGGER.error("[shop-test] {} result 物品不存在：{}", tradeId, item.item());
					}
				}
				if (!offer.faction().isBlank() && FactionTable.get().get(offer.faction()) == null) {
					errors++;
					Dushiyineng.LOGGER.error("[shop-test] {} 交易阵营不存在：{}", tradeId, offer.faction());
				}
			}
		}
		return errors;
	}

	private record ShopItem(ResourceLocation item, int count) {
	}
}
