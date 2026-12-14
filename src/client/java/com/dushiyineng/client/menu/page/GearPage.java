package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.gear.GearBonus;
import com.dushiyineng.gear.GearProfile;
import com.dushiyineng.gear.GearService;
import com.dushiyineng.gear.GearSets;
import com.dushiyineng.gear.GearStats;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 装备总览。随身槽本身由 Trinkets 的背包 UI 管理，这里只汇总数值与套装。 */
public class GearPage implements Page {
	@Override
	public String tabLabel() {
		return "装备";
	}

	@Override
	public String hint() {
		return "装备总览：武器、四件服装与随身饰品；随身槽在 Trinkets 背包中切换。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "穿戴 · WORN";
			case 1 -> "套装 · SET";
			default -> "加成 · BONUS";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		Player player = Minecraft.getInstance().player;
		if (player == null) {
			Txt.draw(graphics, "不在世界内。", x, y, Palette.GRAY);
			return;
		}
		GearBonus bonus = GearService.bonus(player);
		switch (column) {
			case 0 -> renderWorn(graphics, player, x, y, width);
			case 1 -> renderSets(graphics, bonus, x, y, width);
			default -> renderBonus(graphics, bonus, x, y, width);
		}
	}

	private void renderWorn(GuiGraphics graphics, Player player, int x, int y, int width) {
		int cursor = y;
		cursor = row(graphics, x, cursor, width, "主手", itemName(player.getMainHandItem()));
		cursor = row(graphics, x, cursor, width, "头盔", itemName(player.getItemBySlot(EquipmentSlot.HEAD)));
		cursor = row(graphics, x, cursor, width, "上装", itemName(player.getItemBySlot(EquipmentSlot.CHEST)));
		cursor = row(graphics, x, cursor, width, "下装", itemName(player.getItemBySlot(EquipmentSlot.LEGS)));
		cursor = row(graphics, x, cursor, width, "鞋", itemName(player.getItemBySlot(EquipmentSlot.FEET)));
		int trinkets = 0;
		var component = TrinketsApi.getTrinketComponent(player);
		if (component.isPresent()) {
			var equipped = component.get().getAllEquipped();
			for (var entry : equipped) {
				GearProfile profile = GearStats.of(entry.getB());
				if (profile == null) {
					continue;
				}
				cursor = row(graphics, x, cursor, width, slotName(profile.slot()),
						itemName(entry.getB()));
				trinkets++;
			}
		}
		if (trinkets == 0) {
			cursor = row(graphics, x, cursor, width, "随身", "未佩戴");
		}
		Txt.draw(graphics, "套装件数只算四件服装，饰品不凑套。", x, y + 150, Palette.DIM);
	}

	private void renderSets(GuiGraphics graphics, GearBonus bonus, int x, int y, int width) {
		int cursor = y;
		boolean any = false;
		for (String id : bonus.setCounts().keySet()) {
			GearSets.SetInfo info = GearSets.get(id);
			if (info == null) {
				continue;
			}
			int count = bonus.setCounts().getOrDefault(id, 0);
			if (count <= 0) {
				continue;
			}
			any = true;
			cursor = row(graphics, x, cursor, width, info.display(), count + " / 4",
					count >= 4 ? Palette.BLOOD : Palette.PAPER);
			cursor = row(graphics, x, cursor, width, "  2 件", info.twoPiece(),
					count >= 2 ? Palette.CYAN : Palette.DIM);
			cursor = row(graphics, x, cursor, width, "  4 件", info.fourPiece(),
					count >= 4 ? Palette.CYAN : Palette.DIM);
			cursor += 2;
		}
		if (!any) {
			Txt.draw(graphics, "未集齐套装。", x, y, Palette.GRAY);
			Txt.draw(graphics, "在学院、商场或军需官处凑齐同一套四件。", x, y + 14, Palette.DIM);
		}
	}

	private void renderBonus(GuiGraphics graphics, GearBonus bonus, int x, int y, int width) {
		int cursor = y;
		cursor = row(graphics, x, cursor, width, "技能伤害", pct(bonus.skillPower()), Palette.CYAN);
		cursor = row(graphics, x, cursor, width, "技能能耗", pct(-bonus.costReduction()), Palette.CYAN);
		cursor = row(graphics, x, cursor, width, "技能冷却", pct(-bonus.cooldownReduction()), Palette.CYAN);
		cursor = row(graphics, x, cursor, width, "能量上限", pct(bonus.energyMax()), Palette.PAPER);
		cursor = row(graphics, x, cursor, width, "能量回复", pct(bonus.energyRegen()), Palette.PAPER);
		cursor = row(graphics, x, cursor, width, "格挡体力", pct(-bonus.guardCostReduction()), Palette.PAPER);
		cursor = row(graphics, x, cursor, width, "完美防御", "+" + bonus.guardWindow() + " tick", Palette.PAPER);
		cursor = row(graphics, x, cursor, width, "闪避距离", "+" + bonus.dodge() + " 格", Palette.PAPER);
		cursor = row(graphics, x, cursor, width, "受到伤害", pct(-bonus.damageReduction()), Palette.CYAN);
		cursor = row(graphics, x, cursor, width, "移动速度", pct(bonus.movement()), Palette.PAPER);
		row(graphics, x, cursor, width, "声望获取", pct(bonus.reputation()), Palette.PAPER);
		Txt.draw(graphics, "数值已经夹在上限内，不会无限叠。", x, y + 154, Palette.DIM);
	}

	private int row(GuiGraphics graphics, int x, int y, int width, String key, String value) {
		return row(graphics, x, y, width, key, value, Palette.PAPER);
	}

	private int row(GuiGraphics graphics, int x, int y, int width, String key, String value, int color) {
		return Content.row(graphics, x, y, width, key, Txt.clip(value, width - 42), color);
	}

	private static String itemName(ItemStack stack) {
		return stack.isEmpty() ? "—" : stack.getHoverName().getString();
	}

	private static String slotName(String slot) {
		if (slot == null) {
			return "随身";
		}
		return switch (slot) {
			case "chest/necklace" -> "证件";
			case "hand/ring" -> "腕带";
			case "head/face" -> "耳机";
			case "legs/belt" -> "挂饰";
			default -> "随身";
		};
	}

	private static String pct(float value) {
		return (value > 0 ? "+" : "") + Math.round(value * 100) + "%";
	}
}
