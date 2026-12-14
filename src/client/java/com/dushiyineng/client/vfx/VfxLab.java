package com.dushiyineng.client.vfx;

import com.dushiyineng.combat.WeaponStyle;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * 表现验收台。只给开发/验收用：把"出手"和"命中"按真实时序在玩家面前放一遍，
 * 不经过战斗、不碰服务端数据。
 *
 * <p>为什么需要它：三段连招的特效只有几 tick，正常打的时候截图永远差半帧。
 * 有了 {@code /dshvfx slow} 和 {@code /dshvfx play}，可以在原地重复播放并逐帧看。
 *
 * <p>本类不参与任何玩法逻辑；关服/切世界即清空，不会留下状态。
 */
public final class VfxLab {
	/** 武器覆盖：-1 表示按玩家实际手持判断。 */
	private static int weaponOverride = -1;

	private static final List<Delayed> PENDING = new ArrayList<>();

	private static final class Delayed {
		private final SkillFxPayload payload;
		private int left;

		private Delayed(SkillFxPayload payload, int left) {
			this.payload = payload;
			this.left = left;
		}
	}

	private VfxLab() {
	}

	/** 实际用于出图的武器序号。 */
	public static int weapon(int fallback) {
		return weaponOverride >= 0 ? weaponOverride : fallback;
	}

	public static int weaponOverride() {
		return weaponOverride;
	}

	public static void setWeapon(int style) {
		weaponOverride = style;
	}

	public static void clearWeapon() {
		weaponOverride = -1;
	}

	/** 当前覆盖的分类名，给命令回显用。 */
	public static String weaponOverrideName() {
		if (weaponOverride < 0) {
			return "实际手持";
		}
		WeaponStyle[] values = WeaponStyle.values();
		return weaponOverride < values.length ? values[weaponOverride].getSerializedName() : "实际手持";
	}

	/**
	 * 在玩家面前放一遍"出手 → 命中"。
	 *
	 * @param delayTicks 命中比出手晚多少 tick，默认 2（贴近基础招式的实际命中帧）
	 */
	public static void preview(LocalPlayer player, ResourceLocation skill, int style, int delayTicks) {
		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}
		int weapon = weapon(WeaponStyle.of(player.getMainHandItem()).ordinal());
		Vec3 eye = player.getEyePosition();
		Vec3 dir = player.getLookAngle();
		Vec3 at = eye.add(dir.scale(2.2)).subtract(0.0, 0.15, 0.0);

		SkillFxEngine.preview(new SkillFxPayload(player.getId(), SkillFxPayload.STRIKE, skill, style, weapon,
				6, player.getX(), player.getY(), player.getZ(),
				(float) dir.x, (float) dir.y, (float) dir.z, 7.0F, 3.0F));
		PENDING.add(new Delayed(new SkillFxPayload(player.getId(), SkillFxPayload.HIT, skill, style, weapon,
				0, at.x, at.y, at.z, (float) dir.x, 0.0F, (float) dir.z, 7.0F, 0.0F),
				Math.max(1, delayTicks)));
	}

	/** 客户端的假延迟：模仿服务端"出手和命中不在同一 tick"的时序。 */
	static void tick(Minecraft client) {
		if (PENDING.isEmpty()) {
			return;
		}
		if (client.level == null) {
			PENDING.clear();
			return;
		}
		Iterator<Delayed> iterator = PENDING.iterator();
		while (iterator.hasNext()) {
			Delayed delayed = iterator.next();
			if (--delayed.left <= 0) {
				SkillFxEngine.preview(delayed.payload);
				iterator.remove();
			}
		}
	}

	static void clear() {
		PENDING.clear();
	}
}
