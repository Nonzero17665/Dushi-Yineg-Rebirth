package com.dushiyineng.client.menu.shop;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * 城商货架。沿用档案面板的版式：左侧货架、右侧条目、底部数量与购买。
 *
 * <p>客户端只展示服务端下发的价格与锁定原因；点击购买只发 offer 下标和数量。
 * 所有扣款/发货/库存变化都在 MerchantService 里重算。
 */
public class NpcShopScreen extends Screen {
	private static final int UI_W = 440;
	private static final int UI_H = 292;
	private static final int ROW_H = 32;
	private static final int ROWS = 5;
	private static final int NOTICE_MS = 2600;

	private final DshNetworking.ShopOpenPayload data;
	private float uiScale = 1.0F;
	private int originX;
	private int originY;
	private int scroll;
	private int selected;
	private int quantity = 1;
	private String notice;
	private boolean noticeSuccess;
	private long noticeUntil;
	private int hoverItem = -1;

	public NpcShopScreen(DshNetworking.ShopOpenPayload data) {
		super(Component.literal("交易"));
		this.data = data;
		this.notice = data.notice();
		this.noticeSuccess = data.noticeSuccess();
		this.noticeUntil = data.notice().isBlank() ? 0 : System.currentTimeMillis() + NOTICE_MS;
	}

	public static void show(DshNetworking.ShopOpenPayload data) {
		Minecraft client = Minecraft.getInstance();
		NpcShopScreen next = new NpcShopScreen(data);
		if (client.screen instanceof NpcShopScreen previous) {
			// 服务端新包带 notice 时以新包为准；只有新包没有提示才沿用旧提示。
			if (data.notice().isBlank() && System.currentTimeMillis() < previous.noticeUntil) {
				next.notice = previous.notice;
				next.noticeSuccess = previous.noticeSuccess;
				next.noticeUntil = previous.noticeUntil;
			}
			next.scroll = previous.scroll;
			next.selected = Math.min(previous.selected, next.data.offers().size() - 1);
			next.quantity = previous.quantity;
		}
		client.setScreen(next);
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.5F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
		if (this.selected >= this.data.offers().size()) {
			this.selected = Math.max(0, this.data.offers().size() - 1);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0x8A000000);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);
		int uiX = toUiX(mouseX);
		int uiY = toUiY(mouseY);
		drawScreen(graphics, uiX, uiY);
		graphics.pose().popPose();
	}

	private void drawScreen(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, 0, 0, UI_W, UI_H, Palette.LINE, 0xEE071522);
		Chrome.corner(graphics, 0, 0, Palette.BLOOD);
		Txt.bold(graphics, "交易", 12, 10, Palette.PAPER);
		Txt.draw(graphics, data.title(), 12 + Txt.width("交易") + 10, 13, Palette.GRAY);
		Txt.draw(graphics, data.factionDisplay(), UI_W - Txt.width(data.factionDisplay()) - 14, 10,
				parseColor(data.factionColor(), Palette.GRAY));
		Txt.draw(graphics, "态度 " + attitudeLabel(data.attitude()) + "  声望 " + data.reputation(),
				UI_W - Txt.width("态度 中立  声望 -100") - 14, 22, Palette.DIM);
		Chrome.rule(graphics, 8, 34, UI_W - 16, 0xFF242430);

		int listX = 12;
		int listY = 44;
		int listW = 148;
		int detailX = 174;
		int detailW = UI_W - detailX - 12;
		drawList(graphics, listX, listY, listW, mouseX, mouseY);
		drawDetail(graphics, detailX, 44, detailW, mouseX, mouseY);
		if (notice != null && !notice.isBlank() && System.currentTimeMillis() < noticeUntil) {
			Txt.draw(graphics, Txt.clip(notice, UI_W - 24), 12, UI_H - 20,
					noticeSuccess ? Palette.CYAN : Palette.BLOOD);
		}
		Txt.draw(graphics, "ESC 关闭   ·   滚轮翻页", 12, UI_H - 32, 0xFF555561);
	}

	private void drawList(GuiGraphics graphics, int x, int y, int width, int mouseX, int mouseY) {
		int visible = Math.min(ROWS, data.offers().size());
		for (int row = 0; row < visible; row++) {
			int index = scroll + row;
			if (index >= data.offers().size()) {
				break;
			}
			DshNetworking.ShopOfferView offer = data.offers().get(index);
			int rowY = y + row * ROW_H;
			boolean hover = mouseX >= x && mouseX <= x + width && mouseY >= rowY && mouseY < rowY + ROW_H - 2;
			if (hover) {
				this.hoverItem = index;
			}
			if (index == selected) {
				graphics.fill(x - 2, rowY - 1, x + width + 2, rowY + ROW_H - 2, 0x18F3EFE6);
				Chrome.corner(graphics, x - 2, rowY - 1, Palette.BLOOD);
			}
			graphics.fill(x, rowY, x + width, rowY + ROW_H - 2, hover ? 0xFF232331 : 0xFF14141E);
			drawItemStack(graphics, offer.result().isEmpty() ? "" : offer.result().get(0).item(),
					x + 2, rowY + 4);
			Txt.draw(graphics, Txt.clip(resultName(offer), width - 38), x + 24, rowY + 5,
					hover ? Palette.PAPER : 0xFFC4BFB6);
			Txt.draw(graphics, "库存 " + offer.stock(), x + 24, rowY + 16,
					offer.stock() <= 0 ? Palette.BLOOD : Palette.DIM);
			if (!offer.locked().isBlank()) {
				Txt.draw(graphics, Txt.clip(offer.locked(), width - 36), x + 24, rowY + 24,
						Palette.BLOOD);
			}
		}
		if (scroll > 0) {
			Txt.draw(graphics, "▲", x + width - 10, y - 10, Palette.DIM);
		}
		if (scroll + ROWS < data.offers().size()) {
			Txt.draw(graphics, "▼", x + width - 10, y + ROWS * ROW_H, Palette.DIM);
		}
	}

	private void drawDetail(GuiGraphics graphics, int x, int y, int width, int mouseX, int mouseY) {
		if (selected < 0 || selected >= data.offers().size()) {
			Txt.draw(graphics, "没有可交易的货物。", x, y, Palette.GRAY);
			return;
		}
		DshNetworking.ShopOfferView offer = data.offers().get(selected);
		Txt.draw(graphics, "获得", x, y, Palette.DIM);
		int cursor = y + 14;
		for (DshNetworking.ShopItemView item : offer.result()) {
			drawItemStack(graphics, item.item(), x, cursor);
			Txt.draw(graphics, itemName(item.item()) + " ×" + item.count(), x + 22, cursor + 2,
					Palette.PAPER);
			cursor += 20;
		}
		cursor += 4;
		Chrome.rule(graphics, x, cursor, width, 0xFF242430);
		cursor += 8;
		Txt.draw(graphics, "支付" + (offer.discounted() ? "（声望折扣）" : ""), x, cursor,
				offer.discounted() ? Palette.CYAN : Palette.DIM);
		cursor += 14;
		for (DshNetworking.ShopItemView item : offer.cost()) {
			drawItemStack(graphics, item.item(), x, cursor);
			Txt.draw(graphics, itemName(item.item()) + " ×" + item.count(), x + 22, cursor + 2,
					Palette.GRAY);
			cursor += 20;
		}
		cursor = Math.max(cursor + 4, y + 140);
		Txt.draw(graphics, "库存 " + offer.stock(), x, cursor, Palette.DIM);
		if (!offer.locked().isBlank()) {
			Txt.draw(graphics, offer.locked(), x, cursor + 12, Palette.BLOOD);
		}

		// 数量控件
		int controlY = y + 168;
		Txt.draw(graphics, "数量", x, controlY + 5, Palette.DIM);
		drawButton(graphics, x + 42, controlY, 20, "-", mouseX, mouseY, 1);
		Txt.centered(graphics, String.valueOf(quantity), x + 64, 32, controlY + 5, Palette.PAPER);
		drawButton(graphics, x + 98, controlY, 20, "+", mouseX, mouseY, 2);

		int buttonY = y + 184;
		int buttonW = width;
		boolean enabled = offer.locked().isBlank() && offer.stock() >= quantity;
		boolean hover = mouseX >= x && mouseX <= x + buttonW && mouseY >= buttonY
				&& mouseY <= buttonY + 22;
		Chrome.shape(graphics, x, buttonY, buttonW, 22,
				!enabled ? 0xFF1A1A24 : (hover ? Palette.PAPER : 0xFFC8C3B9));
		Txt.centered(graphics, enabled ? "购买" : (offer.locked().isBlank() ? "库存不足" : "不可购买"),
				x, buttonW, buttonY + 7, enabled ? Palette.INK : Palette.DIM);
	}

	private void drawButton(GuiGraphics graphics, int x, int y, int width, String label,
			int mouseX, int mouseY, int id) {
		boolean hover = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + 20;
		graphics.fill(x, y, x + width, y + 20, hover ? 0xFF232331 : 0xFF14141E);
		Chrome.corner(graphics, x, y, hover ? Palette.CYAN : Palette.DIM);
		Txt.centered(graphics, label, x, width, y + 6, hover ? Palette.PAPER : Palette.GRAY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return false;
		}
		int uiX = toUiX(mouseX);
		int uiY = toUiY(mouseY);
		int listX = 12;
		int listY = 44;
		int listW = 148;
		if (uiX >= listX && uiX <= listX + listW && uiY >= listY
				&& uiY < listY + ROWS * ROW_H) {
			int row = (uiY - listY) / ROW_H;
			int index = scroll + row;
			if (index >= 0 && index < data.offers().size()) {
				selected = index;
				quantity = 1;
				return true;
			}
		}
		int detailX = 174;
		int width = UI_W - detailX - 12;
		int controlY = 44 + 168;
		if (uiY >= controlY && uiY <= controlY + 20) {
			if (uiX >= detailX + 42 && uiX <= detailX + 62) {
				quantity = Math.max(1, quantity - 1);
				return true;
			}
			if (uiX >= detailX + 98 && uiX <= detailX + 118) {
				quantity = Math.min(16, quantity + 1);
				return true;
			}
		}
		int buttonY = 44 + 184;
		if (uiX >= detailX && uiX <= detailX + width && uiY >= buttonY && uiY <= buttonY + 22
				&& selected >= 0 && selected < data.offers().size()) {
			DshNetworking.ShopOfferView offer = data.offers().get(selected);
			if (offer.locked().isBlank() && offer.stock() >= quantity
					&& ClientPlayNetworking.canSend(DshNetworking.ShopBuyPayload.TYPE)) {
				ClientPlayNetworking.send(new DshNetworking.ShopBuyPayload(data.entityId(), selected, quantity));
			}
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (data.offers().size() <= ROWS) {
			return false;
		}
		scroll = Mth.clamp(scroll + (scrollY < 0 ? 1 : -1), 0, data.offers().size() - ROWS);
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().setScreen(null);
	}

	private void drawItemStack(GuiGraphics graphics, String itemId, int x, int y) {
		ItemStack stack = stack(itemId);
		if (!stack.isEmpty()) {
			graphics.renderItem(stack, x, y);
		}
	}

	private static ItemStack stack(String itemId) {
		ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
		if (id == null) {
			return ItemStack.EMPTY;
		}
		var item = BuiltInRegistries.ITEM.get(id);
		return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
	}

	private static String itemName(String itemId) {
		ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
		if (id == null) {
			return "未知物品";
		}
		var item = BuiltInRegistries.ITEM.get(id);
		return item == Items.AIR ? id.toString() : item.getDescription().getString();
	}

	private static String resultName(DshNetworking.ShopOfferView offer) {
		return offer.result().isEmpty() ? "空" : itemName(offer.result().get(0).item());
	}

	private int toUiX(double mouseX) {
		return Math.round((float) ((mouseX - originX) / uiScale));
	}

	private int toUiY(double mouseY) {
		return Math.round((float) ((mouseY - originY) / uiScale));
	}

	private static String attitudeLabel(String attitude) {
		return switch (attitude == null ? "" : attitude) {
			case "friendly" -> "友好";
			case "hostile" -> "敌对";
			default -> "中立";
		};
	}

	private static int parseColor(String color, int fallback) {
		// 保留完整 ARGB；客户端色值来自数据包的 RRGGBB。
		if (color == null || color.isBlank()) {
			return fallback;
		}
		try {
			return 0xFF000000 | Integer.parseInt(color.replace("#", ""), 16);
		} catch (NumberFormatException ignored) {
			return fallback;
		}
	}
}
