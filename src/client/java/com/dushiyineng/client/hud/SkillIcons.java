package com.dushiyineng.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 技能图标。
 *
 * <p>约定路径：{@code assets/<命名空间>/textures/gui/skill/<技能 id 路径>.png}。
 * 数据包加技能时只要放一张同名 16×16 图，HUD/轮盘/面板就会自动用上；没有图则用默认菱形。
 */
public final class SkillIcons {
	private static final ResourceLocation DEFAULT =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "textures/gui/skill/default.png");

	private SkillIcons() {
	}

	public static ResourceLocation icon(ResourceLocation id) {
		return ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
				"textures/gui/skill/" + id.getPath() + ".png");
	}

	/** 画在指定方形区域内；{@code alpha} 用于 HUD 淡出。 */
	public static void draw(GuiGraphics graphics, ResourceLocation id, int x, int y, int size, float alpha) {
		ResourceLocation path = exists(icon(id)) ? icon(id) : DEFAULT;
		graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
		graphics.blit(path, x, y, 0, 0, size, size, 16, 16);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static boolean exists(ResourceLocation path) {
		return Minecraft.getInstance().getResourceManager().getResource(path).isPresent();
	}
}
