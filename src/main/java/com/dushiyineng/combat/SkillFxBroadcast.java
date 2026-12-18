package com.dushiyineng.combat;

import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 技能表现事件的出口。服务端只负责"在正确的 tick 说出发生了什么"，
 * 粒子、贴图、镜头震动一概不知道 —— 那些都在客户端的特效引擎里。
 *
 * <p>为什么不用 {@code sendParticles}：原版粒子只有一种渲染方式，做不出加法发光和有朝向的冲击面；
 * 而且粒子的形状在服务端就定死了，技能想要自己的样子只能靠服务端认识贴图。这里只报事件，
 * 每个技能长什么样由客户端的配方决定。
 */
public final class SkillFxBroadcast {
	/** 自测探针：非 null 时每次广播都抄送一份。 */
	@Nullable
	private static Consumer<SkillFxPayload> probe;

	private SkillFxBroadcast() {
	}

	/** 自测用：挂/摘探针。 */
	public static void probe(@Nullable Consumer<SkillFxPayload> listener) {
		probe = listener;
	}

	/** 起手。位置是施法者脚底，方向是视线。威力带技能基础伤害，客户端据此定蓄势的规模。 */
	public static void cast(ServerLevel level, LivingEntity caster, ResourceLocation id,
			SkillType type) {
		send(level, build(caster, SkillFxPayload.CAST, id, type, type.windup(),
				caster.position(), caster.getLookAngle(), type.damage(), type.range()));
	}

	/**
	 * 出手：命中段的第一帧。打空了也发 —— 空挥照样推开空气。
	 *
	 * <p>旋身类（{@code angle >= 180}）报成周身爆发，带作用半径；其余报成定向出手。
	 */
	public static void strike(ServerLevel level, LivingEntity caster, ResourceLocation id,
			SkillType type, double damage, int rangeBonus) {
		int kind = type.isSpin() ? SkillFxPayload.BURST : SkillFxPayload.STRIKE;
		send(level, build(caster, kind, id, type, type.windup(), caster.position(), caster.getLookAngle(),
				damage, type.range() + Math.max(0, rangeBonus)));
	}

	/** 命中。位置是目标胸口，方向是这一下把人推开的方向。 */
	public static void hit(ServerLevel level, LivingEntity caster, LivingEntity victim,
			ResourceLocation id, SkillType type, double damage) {
		double dx = victim.getX() - caster.getX();
		double dz = victim.getZ() - caster.getZ();
		double length = Math.sqrt(dx * dx + dz * dz);
		// 贴脸时水平方向不可靠，退回施法者的视线
		Vec3 dir = length < 1.0E-4 ? caster.getLookAngle() : new Vec3(dx / length, 0.0, dz / length);
		Vec3 chest = new Vec3(victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ());
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.HIT, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), 0,
				chest.x, chest.y, chest.z, (float) dir.x, (float) dir.y, (float) dir.z,
				(float) damage, 0.0F));
	}

	/**
	 * 破坏坑位。位置是坑心，{@code radius} 同时当威力用 —— 客户端按半径决定裂坑贴片多大、碎石多少。
	 * 只在真的挖掉了方块时发，空挥不会被当成"炸了"。
	 */
	public static void crater(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 at, double radius) {
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.CRATER, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), 0,
				at.x, at.y, at.z, 0.0F, 0.0F, 0.0F, (float) radius, (float) radius));
	}

	/** 时间停止：半径内完全冻结，{@code ticks} 是持续时长（客户端据此画一圈撑满时长的滞留环）。 */
	public static void stop(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			double radius, int ticks) {
		send(level, build(caster, SkillFxPayload.STOP, id, type, 0, caster.position(),
				caster.getLookAngle(), ticks, radius));
	}

	/** 换位：起点放 position，终点用 dx/dy/dz 直接带绝对坐标，客户端画连接线。 */
	public static void swap(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 from, Vec3 to) {
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.SWAP, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), 0,
				from.x, from.y, from.z, (float) to.x, (float) to.y, (float) to.z, 1.0F, 0.0F));
	}

	/** 共振标记：把当前层数发给客户端，层数越多符文环越多。 */
	public static void sonicMark(ServerLevel level, LivingEntity caster, LivingEntity target,
			ResourceLocation id, SkillType type, int layers) {
		Vec3 chest = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ());
		send(level, build(caster, SkillFxPayload.MARK, id, type, 0, chest,
				caster.getLookAngle(), layers, 0.0));
	}

	/** 持续场脉冲：{@code phase} 1 = 持续脉冲，0 = 坍缩结束的爆发。重力井/暗域共用。 */
	public static void fieldPulse(ServerLevel level, LivingEntity caster, ResourceLocation id,
			SkillType type, Vec3 center, double radius, float phase) {
		send(level, build(caster, SkillFxPayload.FIELD, id, type, 0, center,
				caster.getLookAngle(), phase, radius));
	}

	/** 被动闪避：只在原位置报一次，客户端据此原地留一道残影。 */
	public static void dodge(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 from) {
		send(level, build(caster, SkillFxPayload.BLINK, id, type, 0, from, caster.getLookAngle(), 1.0, 0.0));
	}

	/**
	 * 矢量反射触发：{@code at} 是反射发生的位置（来袭者胸口 / 被弹回的投射物），
	 * {@code dir} 是「弹回去」的方向，{@code power} 是被反射的伤害量（客户端据此定规模）。
	 */
	public static void reflect(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 at, Vec3 dir, double power) {
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.REFLECT, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), 0,
				at.x, at.y, at.z, (float) dir.x, (float) dir.y, (float) dir.z,
				(float) power, 1.0F));
	}

	/**
	 * 等离子体发射：{@code from} 是头顶聚能核心的位置，{@code target} 是落点（绝对坐标放在
	 * dx/dy/dz 里，和换位事件同一套写法），{@code travelTicks} 是飞行时长。
	 */
	public static void plasmaShot(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 from, Vec3 target, int travelTicks) {
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.PLASMA_SHOT, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), travelTicks,
				from.x, from.y, from.z, (float) target.x, (float) target.y, (float) target.z,
				0.0F, 0.0F));
	}

	/** 等离子体落点爆炸：{@code center} 是爆炸中心，{@code radius} 是伤害半径，{@code damage} 是伤害量。 */
	public static void plasmaBoom(ServerLevel level, LivingEntity caster, ResourceLocation id,
			SkillType type, Vec3 center, double radius, double damage) {
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.PLASMA_BOOM, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), 0,
				center.x, center.y, center.z, 0.0F, 0.0F, 0.0F,
				(float) damage, (float) radius));
	}

	/** 瞬移的两端各报一次：起点是收束，落点是炸开。 */
	public static void blink(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			Vec3 from, Vec3 to) {
		int style = type.fx().ordinal();
		int weapon = WeaponStyle.of(caster.getMainHandItem()).ordinal();
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.BLINK, id, style, weapon, 0,
				from.x, from.y, from.z, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F));
		send(level, new SkillFxPayload(caster.getId(), SkillFxPayload.BLINK, id, style, weapon, 0,
				to.x, to.y, to.z, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F));
	}

	private static SkillFxPayload build(LivingEntity caster, int kind, ResourceLocation id,
			SkillType type, int windup, Vec3 pos, Vec3 dir, double power, double radius) {
		return new SkillFxPayload(caster.getId(), kind, id, type.fx().ordinal(),
				WeaponStyle.of(caster.getMainHandItem()).ordinal(), windup,
				pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z,
				(float) power, (float) radius);
	}

	private static void send(ServerLevel level, SkillFxPayload payload) {
		if (probe != null) {
			probe.accept(payload);
		}
		DshNetworking.sendSkillFx(level, payload);
	}
}
