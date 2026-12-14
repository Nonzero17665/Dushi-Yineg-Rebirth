package com.dushiyineng.combat;

import com.dushiyineng.net.DshNetworking;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 共振标记：被「共振标记」命中的目标会发光并被记下，最多叠三层；
 * 「共振爆破」以施法者为圆心，把射程内所有标记一起引爆 —— 每层 12 伤害。
 *
 * <p>标记用 {@code glowing} 而不是自绘光效：原版发光是穿墙轮廓，目标在人群里也能一眼看到，
 * 而且不需要新增状态注册表/同步包。层数与到期只在服务端记，客户端从命中的 FX 事件里看出层数。
 */
public final class ResonanceMark {
	public static final int MAX_LAYERS = 3;
	/** 标记存活 tick（8 秒）。 */
	private static final int LIFETIME = 160;
	private static final float DAMAGE_PER_LAYER = 12.0F;
	/** 引爆时把目标往上带一点、往外推一点。 */
	private static final double BURST_LAUNCH = 0.55D;
	private static final double BURST_PUSH = 0.42D;

	private static final class Mark {
		private final LivingEntity target;
		private int layers;
		private long until;

		private Mark(LivingEntity target, int layers, long until) {
			this.target = target;
			this.layers = layers;
			this.until = until;
		}
	}

	private static final Map<UUID, Mark> MARKS = new HashMap<>();

	private ResonanceMark() {
	}

	public static int layers(LivingEntity target) {
		Mark mark = MARKS.get(target.getUUID());
		return mark == null ? 0 : mark.layers;
	}

	/** 叠一层。重复命中会刷新到期并提升层数（最多三层）。 */
	public static void apply(ServerLevel level, LivingEntity caster, LivingEntity target,
			SkillType type, ResourceLocation skill) {
		long now = level.getGameTime();
		Mark mark = MARKS.get(target.getUUID());
		if (mark == null || mark.until <= now || mark.target.isRemoved()) {
			mark = new Mark(target, 0, now + LIFETIME);
			MARKS.put(target.getUUID(), mark);
		}
		mark.layers = Math.min(MAX_LAYERS, mark.layers + 1);
		mark.until = now + LIFETIME;
		// 发光和标记同寿：到期后轮廓自动消失，不需要额外清理特效
		target.addEffect(new MobEffectInstance(MobEffects.GLOWING, LIFETIME, 0, false, false, false));
		SkillFxBroadcast.sonicMark(level, caster, target, skill, type, mark.layers);
	}

	/** 引爆射程内的标记。每层 12 伤害，并带一点上挑/外推。 */
	public static void detonate(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		double radius = Math.max(2.0D, type.range());
		Vec3 center = owner.position();
		Iterator<Map.Entry<UUID, Mark>> iterator = MARKS.entrySet().iterator();
		while (iterator.hasNext()) {
			Mark mark = iterator.next().getValue();
			LivingEntity target = mark.target;
			if (target.isRemoved() || !target.isAlive() || target.level() != level) {
				iterator.remove();
				continue;
			}
			// 射程外的标记保留，等下次爆破或者自然过期
			if (target.position().distanceToSqr(center) > radius * radius) {
				continue;
			}
			iterator.remove();
			float damage = DAMAGE_PER_LAYER * mark.layers;
			boolean applied = target.hurt(DshDamageTypes.skillImpact(level, owner), damage);
			target.removeEffect(MobEffects.GLOWING);

			Vec3 direction = target.position().subtract(center);
			Vec3 push = direction.lengthSqr() < 1.0E-4D ? owner.getLookAngle() : direction.normalize();
			if (target instanceof ServerPlayer player) {
				// 玩家位置客户端权威，击退同样要走冲量包
				DshNetworking.sendMotion(player, new Vec3(push.x * BURST_PUSH, BURST_LAUNCH,
						push.z * BURST_PUSH));
			} else {
				Vec3 velocity = target.getDeltaMovement();
				target.setDeltaMovement(velocity.x + push.x * BURST_PUSH,
						Math.max(velocity.y, BURST_LAUNCH), velocity.z + push.z * BURST_PUSH);
				target.hurtMarked = true;
			}
			type.fx().sound(level, target, damage);
			if (applied) {
				SkillFxBroadcast.hit(level, owner, target, skill, type, damage);
			}
		}
		// 施法者身上报一次周身爆发：由技能角度（360）自动走 burst 表现
		SkillFxBroadcast.strike(level, owner, skill, type, 0.0, 0);
	}

	public static void tickLevel(ServerLevel level) {
		if (MARKS.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Iterator<Map.Entry<UUID, Mark>> iterator = MARKS.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Mark> entry = iterator.next();
			Mark mark = entry.getValue();
			if (mark.until <= now || mark.target.isRemoved() || !mark.target.isAlive()) {
				iterator.remove();
			}
		}
	}

	public static void clear() {
		MARKS.clear();
	}
}
