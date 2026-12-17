package com.dushiyineng.item;

import com.dushiyineng.city.CityTravelService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 城市通勤终端：右键打开城际通勤菜单，替代实体传送门。
 *
 * <p>终端不消耗、不掉落（由 {@link CityTravelService#ensureTerminal} 自动补发）；
 * 传送与落点安全检查全部由服务端完成。
 */
public final class CommuterTerminalItem extends Item {
	public CommuterTerminalItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player instanceof ServerPlayer serverPlayer) {
			CityTravelService.open(serverPlayer);
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}
}
