package com.dushiyineng.client.menu.page;

import com.dushiyineng.client.menu.Chrome;
import com.dushiyineng.client.menu.Content;
import com.dushiyineng.client.menu.Page;
import com.dushiyineng.client.menu.Palette;
import com.dushiyineng.client.menu.Txt;
import com.dushiyineng.client.state.ClientParty;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 队伍页：成员、待处理邀请、邀请附近玩家、离开/解散。
 *
 * <p>版式与其它页一致（三栏）。队伍只影响"谁看得见谁"，**不产生任何数值加成** ——
 * 这一条写在 {@link #hint()} 里，也是服务端实现时的硬约束。
 *
 * <p>按钮只发请求，成员关系仍由服务端裁决：未组队、队伍已满、对方已在别的队，
 * 都会在服务端被拒并回一条提示。
 */
public class PartyPage implements Page {
	private static final int ROW_HEIGHT = 22;
	private static final int ACTION_HEIGHT = 20;

	/** 渲染时记下来的可点区域；点击时按顺序匹配。 */
	private record Hit(int x, int y, int width, int height, int action, String target) {
		private boolean contains(double mouseX, double mouseY) {
			return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
		}
	}

	private final List<Hit> hits = new ArrayList<>();

	@Override
	public String tabLabel() {
		return "队伍";
	}

	@Override
	public String hint() {
		return "队伍：最多 4 人，可邀请附近玩家同行。不合并能量，也不共享本源、不提供任何数值加成。";
	}

	@Override
	public String columnTitle(int column) {
		return switch (column) {
			case 0 -> "成员 · PARTY";
			case 1 -> "同行 · TOGETHER";
			default -> "邀请 · INVITE";
		};
	}

	@Override
	public void renderColumn(int column, GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		switch (column) {
			case 0 -> renderMembers(graphics, x, y, width, height);
			case 1 -> Content.portrait(graphics, x, y, width, height, "同行", "队 伍",
					"最多 " + ClientParty.maxSize() + " 人 / 无数值加成", "PARTY");
			default -> renderActions(graphics, x, y, width, height, mouseX, mouseY);
		}
	}

	private void renderMembers(GuiGraphics graphics, int x, int y, int width, int height) {
		List<DshNetworking.PartyMemberView> members = ClientParty.members();
		if (members.isEmpty()) {
			Txt.draw(graphics, "你一个人。", x, y, Palette.GRAY);
			Txt.draw(graphics, "邀请附近玩家即可建队。", x, y + 14, Palette.DIM);
			return;
		}
		int cursor = y;
		for (DshNetworking.PartyMemberView member : members) {
			int mark = member.online() ? (member.leader() ? Palette.BLOOD : Palette.CYAN) : 0xFF4A4A55;
			graphics.fill(x, cursor + 3, x + 3, cursor + 12, mark);
			Txt.draw(graphics, Txt.clip(member.name() + (member.leader() ? " · 队长" : ""), width - 12),
					x + 8, cursor, member.online() ? Palette.PAPER : Palette.DIM);
			String detail = member.online()
					? member.dimension() + " · " + Math.round(member.health() * 100.0F) + "%"
					: "离线（保留 5 分钟）";
			Txt.draw(graphics, detail, x + 8, cursor + 10,
					member.online() ? 0xFF7C7780 : 0xFF5A5A66);
			Chrome.rule(graphics, x, cursor + ROW_HEIGHT - 2, width, Palette.LINE);
			cursor += ROW_HEIGHT;
			if (cursor + ROW_HEIGHT > y + height) {
				break;
			}
		}
		Txt.draw(graphics, ClientParty.size() + " / " + ClientParty.maxSize(), x, y + height - 12,
				Palette.GRAY);
	}

	private void renderActions(GuiGraphics graphics, int x, int y, int width, int height,
			int mouseX, int mouseY) {
		// 每帧重建可点区域；只在本栏添加，所以在这里清空。
		this.hits.clear();
		int cursor = y;
		List<DshNetworking.PartyInviteView> invites = ClientParty.invites();
		if (!invites.isEmpty()) {
			Txt.draw(graphics, "待处理邀请", x, cursor, Palette.BLOOD);
			cursor += 14;
			for (DshNetworking.PartyInviteView invite : invites) {
				boolean hover = mouseX >= x && mouseX <= x + width
						&& mouseY >= cursor && mouseY < cursor + ROW_HEIGHT;
				if (hover) {
					graphics.fill(x - 2, cursor - 1, x + width + 2, cursor + ROW_HEIGHT - 2, 0x22F3EFE6);
				}
				Txt.draw(graphics, invite.fromName() + "（" + invite.size() + " 人）",
						x + 6, cursor + 2, Palette.PAPER);
				Txt.draw(graphics, invite.secondsLeft() + " 秒内 · 点击接受", x + 6, cursor + 12,
						0xFF7C7780);
				this.hits.add(new Hit(x, cursor, width, ROW_HEIGHT, 1, ""));
				Chrome.rule(graphics, x, cursor + ROW_HEIGHT - 2, width, Palette.LINE);
				cursor += ROW_HEIGHT;
			}
			cursor += 6;
		}

		boolean roomLeft = ClientParty.size() < ClientParty.maxSize();
		int buttonY = Math.max(cursor, y + height - ACTION_HEIGHT * 3 - 4);
		buttonY = drawButton(graphics, x, buttonY, width, "邀请附近玩家（24 格内）",
				roomLeft, 0, "", mouseX, mouseY);
		if (ClientParty.inParty()) {
			buttonY = drawButton(graphics, x, buttonY, width,
					ClientParty.isLeader() ? "解散队伍" : "离开队伍",
					true, ClientParty.isLeader() ? 4 : 3, "", mouseX, mouseY);
		}
		if (invites.isEmpty() && !ClientParty.inParty()) {
			Txt.draw(graphics, "收到邀请后会出现在这里。", x, y + height - 14, 0xFF5A5A66);
		}
	}

	private int drawButton(GuiGraphics graphics, int x, int y, int width, String label,
			boolean enabled, int action, String target, int mouseX, int mouseY) {
		boolean hover = enabled && mouseX >= x && mouseX <= x + width
				&& mouseY >= y && mouseY <= y + ACTION_HEIGHT;
		graphics.fill(x, y, x + width, y + ACTION_HEIGHT, hover ? 0xFF3A0F16 : 0xFF1C1C25);
		graphics.fill(x, y, x + width, y + 1, enabled ? Palette.BLOOD : 0xFF3A3A46);
		Txt.draw(graphics, label, x + 8, y + 6, enabled ? Palette.PAPER : 0xFF5A5A66);
		if (enabled) {
			this.hits.add(new Hit(x, y, width, ACTION_HEIGHT, action, target));
		}
		return y + ACTION_HEIGHT + 6;
	}

	@Override
	public boolean clicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return false;
		}
		Hit matched = null;
		for (Hit hit : this.hits) {
			if (hit.contains(mouseX, mouseY)) {
				matched = hit;
				break;
			}
		}
		if (matched == null) {
			return false;
		}
		if (!ClientPlayNetworking.canSend(DshNetworking.PartyActionPayload.TYPE)) {
			return false;
		}
		ClientPlayNetworking.send(new DshNetworking.PartyActionPayload(matched.action(), matched.target()));
		// 本地不预判结果：成员关系要等服务端下一帧同步回来。
		this.hits.clear();
		return true;
	}
}
