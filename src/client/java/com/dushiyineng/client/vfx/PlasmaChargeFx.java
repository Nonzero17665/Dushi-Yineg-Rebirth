package com.dushiyineng.client.vfx;

import com.dushiyineng.client.state.ClientChargeState;
import com.dushiyineng.client.state.ClientLoadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 等离子体「按住 R 蓄力」阶段的头顶聚能表现（v4.2）。
 *
 * <p>v4.1 把 3 秒聚能塞进了技能自己的 {@code windup}，那等于在标准的「按住 R 蓄力三档」之外
 * 又造了一套蓄力；现在改回<b>与本模组其它技能同一套蓄力体系</b>：按住 R →
 * {@code ChargeController} 蓄力（HUD 的 CHARGE LV.0/I/II/MAX 条、{@code charge_vector} 架势、
 * 蓄力音效都照常）→ 松手 {@code castCharged(tier)}，只留 4 tick 出手前摇。这个类只负责在这段
 * <b>ChargeController 蓄力期间</b>，在头顶上空（前 4 / 上 11 格，与 {@code PlasmaStrike.focusOf}
 * 同一公式）把等离子核心养出来，大小随 {@link ClientChargeState#ratio()} 长大。
 *
 * <p>只画本地玩家（蓄力状态本来就是本地 {@code ChargeStatePayload} 驱动的）；别的玩家看到的
 * 是标准蓄力架势动画，松手后的发射 / 落点爆炸是对所有人广播的 {@code PLASMA_SHOT} /
 * {@code PLASMA_BOOM} 事件。
 */
final class PlasmaChargeFx {
	private static final ResourceLocation PLASMA_SKILL =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "plasma_generation");
	private static final Vec3 UP = new Vec3(0.0D, 1.0D, 0.0D);
	private static final float[] ICE = {0.58F, 0.80F, 1.00F};
	private static final float[] WHITE = {1.00F, 0.97F, 0.94F};
	private static final float[] VIOLET = {0.62F, 0.45F, 1.00F};

	/** 与 PlasmaStrike.focusOf / VectorFx.plasmaFocus 同一公式：前 4 格、上 11 格。 */
	private static Vec3 focusOf(LocalPlayer player) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0D, look.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			flat = new Vec3(0.0D, 0.0D, 1.0D);
		}
		flat = flat.normalize();
		return player.position().add(flat.scale(4.0D)).add(0.0D, 11.0D, 0.0D);
	}

	/** 由 {@code SkillFxEngine.tick} 在每个特效 tick 调用（慢放时跟着慢放）。 */
	static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null || !ClientChargeState.charging()) {
			return;
		}
		ResourceLocation active = ClientLoadout.slot(ClientLoadout.active());
		if (active == null || !PLASMA_SKILL.equals(active)) {
			return;
		}
		float ratio = ClientChargeState.ratio();
		long now = client.level.getGameTime();
		RandomSource rng = client.level.random;
		Vec3 focus = focusOf(player);
		Vec3 feet = player.position();
		// 核心：大小随蓄力比例 0.9 → 5.0 格；每 tick 续一颗 4 tick 寿命的光球重叠成连续生长
		float size = 0.9F + 4.1F * ratio;
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, focus.x, focus.y, focus.z, 4)
				.size(size * 0.78F, size, 4).roll((now % 21) * 0.21F, (now % 21) * 0.21F + 0.16F)
				.color(ICE, WHITE).alpha(0.0F, 0.80F).fadeIn(1));
		SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, focus.x, focus.y, focus.z, 4)
				.size(size * 1.5F, size * 2.0F, 4).color(ICE, ICE).alpha(0.0F, 0.28F));
		if (now % 2 == 0) {
			// 收束环：越蓄越快、越收越紧
			SkillFxEngine.add(SkillFxLibrary.ring(focus, (now % 4 == 0) ? UP : player.getLookAngle())
					.life(6).radius(4.4F - 0.45F * (now % 3), 0.4F).thickness(0.10F, 0.02F)
					.alpha(0.50F, 0.0F).color((now % 4 == 0) ? ICE : VIOLET)
					.spin(1.4F + 0.2F * (now % 5)).build());
			// 向心电离丝
			for (int i = 0; i < 2; i++) {
				double a = rng.nextDouble() * Mth.TWO_PI;
				double b = (rng.nextDouble() - 0.5D) * 1.6D;
				Vec3 out = new Vec3(Math.cos(a) * 0.85D, b, Math.sin(a) * 0.85D);
				Vec3 from = focus.add(out.scale(3.8D + rng.nextDouble() * 2.0D));
				SkillFxLibrary.streak(VfxTextures.STREAK, from, focus, 0.010F, 0.06F, ICE, WHITE, 0.55F,
						5, focus.subtract(from).scale(0.10D));
			}
			// 地面升向核心的能量柱
			for (int i = 0; i < 2; i++) {
				double a = rng.nextDouble() * Mth.TWO_PI;
				Vec3 out = new Vec3(Math.cos(a), 0.0D, Math.sin(a)).scale(1.4D + rng.nextDouble() * 1.4D);
				Vec3 from = new Vec3(focus.x + out.x, feet.y + 0.2D, focus.z + out.z);
				SkillFxLibrary.streak(VfxTextures.STREAK, from, focus, 0.012F, 0.07F, ICE, WHITE, 0.42F,
						5, new Vec3(0.0D, 0.26D, 0.0D));
			}
			// 脚下随蓄力张开的聚能环
			SkillFxEngine.add(SkillFxLibrary.ring(feet.add(0.0D, 0.05D, 0.0D), UP).life(6)
					.radius(0.5F, 2.4F + 1.2F * ratio).thickness(0.16F, 0.03F).alpha(0.42F, 0.0F)
					.color(ICE).turbulence(0.4F).spin(1.5F).build());
		}
		if (now % 3 == 0) {
			// 绕核电弧
			Vec3 off = new Vec3((rng.nextDouble() - 0.5D) * 3.0D, (rng.nextDouble() - 0.5D) * 2.2D,
					(rng.nextDouble() - 0.5D) * 3.0D);
			Vec3 a = focus.add(off.scale(0.4D));
			Vec3 b = focus.add(off.scale(1.6D));
			SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, a.x, a.y, a.z, b.x, b.y, b.z,
					5, 9, 0.07F, 0.26F, ICE, 0.55F, 0.0F));
		}
		if (now % 6 == 0) {
			// 身体 → 核心的通道光带
			Vec3 chest = player.getEyePosition().add(0.0D, -0.25D, 0.0D);
			SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true, chest.x, chest.y, chest.z,
					focus.x, focus.y, focus.z).width(0.02F, 0.10F)
					.tailColor(ICE[0], ICE[1], ICE[2]).headColor(WHITE[0], WHITE[1], WHITE[2])
					.alpha(0.30F, 0.0F).life(5).build());
		}
	}
}
