package com.dushiyineng.client.menu.dialogue;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * NPC 对话界面。
 *
 * <p>不是原版聊天框，也不是村民交易 GUI：左边是人物档案，右边是当前节点的正文与选项。
 * 视觉延续档案面板的“黑底 + 纸白 + 血红 + 青色”体系，接取/交付委托用红/青区分。
 *
 * <p>客户端只知道自己收到的选项文本和下标；选项对应的动作、任务、奖励全在服务端。
 */
public class NpcDialogueScreen extends Screen {
	private static final int UI_W = 420;
	private static final int UI_H = 256;
	private static final int PORTRAIT_W = 92;
	private static final int OPTION_TOP = 148;
	private static final int OPTION_H = 16;
	private static final int OPTION_ROWS = 6;
	private static final int NOTICE_MS = 2600;
	private static final ResourceLocation DEFAULT_SKIN =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "textures/npc/default.png");

	private final DshNetworking.DialogueOpenPayload data;
	private float uiScale = 1.0F;
	private int originX;
	private int originY;

	private int scroll;
	private int hoverIndex = -1;
	private boolean waiting;
	private boolean serverClosed;
	/** 服务端换节点时旧界面会被新界面替换，此时不能再发关闭请求。 */
	private boolean skipClose;

	private String notice = "";
	private boolean noticeSuccess;
	private long noticeUntil;

	public NpcDialogueScreen(DshNetworking.DialogueOpenPayload data) {
		super(Component.literal("对话"));
		this.data = data;
	}

	public static void show(DshNetworking.DialogueOpenPayload data) {
		Minecraft client = Minecraft.getInstance();
		NpcDialogueScreen next = new NpcDialogueScreen(data);
		if (client.screen instanceof NpcDialogueScreen previous) {
			previous.skipClose = true;
			// 服务端先发 notice、再发下一节点时，旧界面会被替换；
			// 有效的短提示要跟着新界面走，否则“已接取/获得物品”会闪不出来。
			if (Util.getMillis() < previous.noticeUntil) {
				next.notice = previous.notice;
				next.noticeSuccess = previous.noticeSuccess;
				next.noticeUntil = previous.noticeUntil;
			}
		}
		client.setScreen(next);
	}

	public static void closeIf(int entityId) {
		if (Minecraft.getInstance().screen instanceof NpcDialogueScreen screen
				&& screen.data.entityId() == entityId) {
			screen.closeFromServer();
		}
	}

	public static void notice(DshNetworking.DialogueNoticePayload payload) {
		if (Minecraft.getInstance().screen instanceof NpcDialogueScreen screen) {
			screen.notice = payload.message();
			screen.noticeSuccess = payload.success();
			screen.noticeUntil = Util.getMillis() + NOTICE_MS;
			screen.waiting = false;
		}
	}

	/** 断线时直接丢弃界面，不再给服务端发关闭包。 */
	public static void dismiss() {
		if (Minecraft.getInstance().screen instanceof NpcDialogueScreen screen) {
			screen.serverClosed = true;
			Minecraft.getInstance().setScreen(null);
		}
	}

	private void closeFromServer() {
		this.serverClosed = true;
		Minecraft.getInstance().setScreen(null);
	}

	@Override
	protected void init() {
		float base = Math.min(this.width / (float) UI_W, this.height / (float) UI_H);
		this.uiScale = Mth.clamp(base, 0.5F, 2.5F);
		this.originX = Mth.floor((this.width - UI_W * this.uiScale) / 2.0F);
		this.originY = Mth.floor((this.height - UI_H * this.uiScale) / 2.0F);
		this.scroll = 0;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// 不做原版模糊背景：对话发生在世界里，保留周围环境才像“站在街上说话”。
		graphics.fill(0, 0, this.width, this.height, 0x8A000000);
		graphics.pose().pushPose();
		graphics.pose().translate(this.originX, this.originY, 0.0F);
		graphics.pose().scale(this.uiScale, this.uiScale, 1.0F);

		int uiMouseX = toUiX(mouseX);
		int uiMouseY = toUiY(mouseY);
		drawPanel(graphics, uiMouseX, uiMouseY);
		graphics.pose().popPose();
	}

	private void drawPanel(GuiGraphics graphics, int mouseX, int mouseY) {
		Chrome.panel(graphics, 0, 0, UI_W, UI_H, Palette.BORDER, 0xEE0A1828);
		graphics.fill(PORTRAIT_W, 14, PORTRAIT_W + 1, UI_H - 14, Palette.LINE);

		// 左栏：立绘框 + 姓名 + 阵营/职能
		Chrome.rounded(graphics, 14, 16, PORTRAIT_W - 14, 82, 4, Palette.BORDER);
		Chrome.rounded(graphics, 15, 17, PORTRAIT_W - 16, 80, 3, 0xFF0B1A29);
		drawPortrait(graphics, 14, 18, PORTRAIT_W - 28, 64);

		String name = data.npcName() == null ? "" : data.npcName();
		Txt.bold(graphics, Txt.clip(name, PORTRAIT_W - 20), 14, 92, Palette.PAPER);
		Txt.draw(graphics, data.factionDisplay() == null || data.factionDisplay().isBlank()
				? factionLabel(data.faction()) : data.factionDisplay(), 14, 106,
				parseColor(data.factionColor(), factionColor(data.faction())));
		Txt.draw(graphics, roleLabel(data.role()), 14, 118, Palette.GRAY);
		Txt.draw(graphics, "态度 " + attitudeLabel(data.attitude()), 14, 130,
				attitudeColor(data.attitude()));

		Chrome.rule(graphics, 14, 142, PORTRAIT_W - 28, Palette.LINE);
		Txt.draw(graphics, "声望 " + data.reputation(), 14, 148, Palette.DIM);
		Txt.draw(graphics, "DIALOGUE", 14, 160, Palette.DIM);

		// 右栏：正文
		int contentX = PORTRAIT_W + 18;
		int contentW = UI_W - contentX - 18;
		List<String> lines = wrap(data.text(), contentW, 4);
		int textY = 20;
		for (String line : lines) {
			Txt.draw(graphics, line, contentX, textY, 0xFFD4E4F0);
			textY += 12;
		}
		Chrome.rule(graphics, contentX, 72, contentW, Palette.LINE);
		Txt.draw(graphics, "你的回应", contentX, 80, Palette.DIM);

		drawOptions(graphics, contentX, mouseX, mouseY);
		drawNotice(graphics);
		Txt.draw(graphics, "ESC 离开   ·   滚轮翻页", 14, UI_H - 12, Palette.DIM);
	}

	private void drawPortrait(GuiGraphics graphics, int x, int y, int width, int height) {
		ResourceLocation skin = data.skin() == null || data.skin().isBlank()
				? DEFAULT_SKIN : ResourceLocation.tryParse(data.skin());
		if (skin == null) {
			skin = DEFAULT_SKIN;
		}
		int faceSize = 8;
		float scale = 5.5F;
		int portraitW = (int) (faceSize * scale);
		int portraitH = (int) (faceSize * scale);
		int px = x + (width - portraitW) / 2;
		int py = y + Math.max(2, (height - portraitH) / 2);
		graphics.pose().pushPose();
		graphics.pose().translate(px, py, 0.0F);
		graphics.pose().scale(scale, scale, 1.0F);
		graphics.blit(skin, 0, 0, 8, 8, faceSize, faceSize, 64, 64);
		// 帽子/头发层单独叠一次，和原版皮肤预览一致。
		graphics.blit(skin, 0, 0, 40, 8, faceSize, faceSize, 64, 64);
		graphics.pose().popPose();
		Chrome.corner(graphics, px - 2, py - 2, Palette.alpha(Palette.CYAN, 0.8F));
	}

	private void drawOptions(GuiGraphics graphics, int x, int mouseX, int mouseY) {
		int contentW = UI_W - x - 18;
		this.hoverIndex = -1;
		int visible = Math.min(OPTION_ROWS, data.options().size());
		for (int row = 0; row < visible; row++) {
			int index = this.scroll + row;
			if (index >= data.options().size()) {
				break;
			}
			DshNetworking.DialogueOptionView option = data.options().get(index);
			int y = OPTION_TOP + row * OPTION_H;
			boolean hover = mouseX >= x && mouseX <= x + contentW
					&& mouseY >= y && mouseY < y + OPTION_H - 2;
			if (hover) {
				this.hoverIndex = index;
			}
			int accent = toneColor(option.tone());
			int fill = hover ? Palette.SURFACE_HI : Palette.SURFACE;
			Chrome.rounded(graphics, x, y, contentW, OPTION_H - 2, 4, hover ? Palette.alpha(accent, 0.85F) : Palette.BORDER);
			Chrome.rounded(graphics, x + 1, y + 1, contentW - 2, OPTION_H - 4, 3, fill);
			Chrome.rounded(graphics, x + 1, y + 4, 2, OPTION_H - 10, 1, accent);
			Txt.draw(graphics, "[" + (index + 1) + "]", x + 7, y + 4, accent);
			Txt.draw(graphics, Txt.clip(option.text(), contentW - 76), x + 28, y + 4,
					hover ? Palette.PAPER : Palette.GRAY);
			if (!option.hint().isBlank()) {
				Txt.draw(graphics, option.hint(), x + contentW - Txt.width(option.hint()) - 7,
						y + 4, accent);
			}
		}
		if (this.scroll > 0) {
			Txt.draw(graphics, "▲", x + contentW - 14, OPTION_TOP - 11, Palette.DIM);
		}
		if (this.scroll + OPTION_ROWS < data.options().size()) {
			Txt.draw(graphics, "▼", x + contentW - 14, OPTION_TOP + OPTION_ROWS * OPTION_H, Palette.DIM);
		}
	}

	private void drawNotice(GuiGraphics graphics) {
		if (this.notice == null || this.notice.isBlank() || Util.getMillis() > this.noticeUntil) {
			return;
		}
		int color = this.noticeSuccess ? Palette.CYAN : Palette.BLOOD;
		int width = UI_W - PORTRAIT_W - 36;
		Txt.draw(graphics, Txt.clip(this.notice, width), PORTRAIT_W + 18, 136, color);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button != 0 || this.waiting) {
			return false;
		}
		int uiX = toUiX(mouseX);
		int uiY = toUiY(mouseY);
		int contentX = PORTRAIT_W + 18;
		int contentW = UI_W - contentX - 18;
		if (uiX < contentX || uiX > contentX + contentW) {
			return false;
		}
		int row = (uiY - OPTION_TOP) / OPTION_H;
		if (row < 0 || row >= OPTION_ROWS) {
			return false;
		}
		int index = this.scroll + row;
		if (index < 0 || index >= data.options().size()) {
			return false;
		}
		choose(index);
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (data.options().size() <= OPTION_ROWS) {
			return false;
		}
		this.scroll = Mth.clamp(this.scroll + (scrollY < 0 ? 1 : -1), 0,
				Math.max(0, data.options().size() - OPTION_ROWS));
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9 && !this.waiting) {
			int index = this.scroll + (keyCode - GLFW.GLFW_KEY_1);
			if (index >= 0 && index < data.options().size()) {
				choose(index);
				return true;
			}
		}
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			this.onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().setScreen(null);
	}

	private void choose(int index) {
		this.waiting = true;
		if (ClientPlayNetworking.canSend(DshNetworking.DialogueChoosePayload.TYPE)) {
			ClientPlayNetworking.send(new DshNetworking.DialogueChoosePayload(data.entityId(), index));
		}
	}

	@Override
	public void removed() {
		if (!this.serverClosed && !this.skipClose
				&& ClientPlayNetworking.canSend(DshNetworking.DialogueCloseRequestPayload.TYPE)) {
			ClientPlayNetworking.send(new DshNetworking.DialogueCloseRequestPayload(data.entityId()));
		}
		super.removed();
	}

	private int toUiX(double mouseX) {
		return Math.round((float) ((mouseX - this.originX) / this.uiScale));
	}

	private int toUiY(double mouseY) {
		return Math.round((float) ((mouseY - this.originY) / this.uiScale));
	}

	private static int toneColor(int tone) {
		return switch (tone) {
			case 1 -> Palette.CYAN;
			case 2 -> Palette.BLOOD;
			default -> Palette.PAPER;
		};
	}

	private static String attitudeLabel(String attitude) {
		return switch (attitude == null ? "" : attitude) {
			case "friendly" -> "友好";
			case "hostile" -> "敌对";
			default -> "中立";
		};
	}

	private static int attitudeColor(String attitude) {
		return switch (attitude == null ? "" : attitude) {
			case "friendly" -> Palette.CYAN;
			case "hostile" -> Palette.BLOOD;
			default -> Palette.GRAY;
		};
	}

	private static int parseColor(String color, int fallback) {
		if (color == null || color.isBlank()) {
			return fallback;
		}
		try {
			return 0xFF000000 | Integer.parseInt(color.replace("#", ""), 16);
		} catch (NumberFormatException ignored) {
			return fallback;
		}
	}

	private static int factionColor(String faction) {
		return switch (faction == null ? "" : faction) {
			case "bureau" -> Palette.CYAN;
			case "school" -> 0xFFD7B35A;
			case "black_market" -> 0xFFB06CFF;
			case "civilian" -> Palette.GRAY;
			default -> 0xFFB8C8B8;
		};
	}

	private static String factionLabel(String faction) {
		return switch (faction == null ? "" : faction) {
			case "bureau" -> "异能管理局";
			case "school" -> "异能学院";
			case "black_market" -> "黑市";
			case "civilian" -> "普通市民";
			case "wild" -> "野生觉醒者";
			default -> faction == null || faction.isBlank() ? "无阵营" : faction;
		};
	}

	private static String roleLabel(String role) {
		return switch (role == null ? "" : role) {
			case "quest_giver" -> "委托发布";
			case "merchant" -> "商人";
			case "trainer" -> "教官";
			case "informant" -> "情报员";
			case "guard" -> "守卫";
			default -> "市民";
		};
	}

	/** 逐字换行；中文没有空格，只能按像素宽度断。 */
	private static List<String> wrap(String text, int width, int maxLines) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isBlank()) {
			return lines;
		}
		StringBuilder line = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (c == '\n' || Txt.width(line.toString() + c) > width) {
				if (!line.isEmpty()) {
					lines.add(line.toString());
					line.setLength(0);
					if (lines.size() >= maxLines) {
						break;
					}
				}
				if (Character.isWhitespace(c)) {
					continue;
				}
			}
			line.append(c);
		}
		if (!line.isEmpty() && lines.size() < maxLines) {
			lines.add(line.toString());
		}
		return lines;
	}
}
