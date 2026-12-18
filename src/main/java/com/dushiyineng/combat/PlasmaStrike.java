package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 等离子体（{@code plasma_generation}）的「蓄力于上空 → 扔出去 → 落点爆炸」调度。
 *
 * <p>对应 AcademyCraft-Reborn 的 {@code PlasmaGeneration}：先在<b>头顶上空</b>聚出等离子核心，
 * 蓄力完成后向**视线选定的位置**发射；等离子核心以固定速度飞过去，抵达后在那里炸开
 * 大范围伤害 + 地形破坏 —— 爆炸中心是目标点，不是施术者脚下。
 *
 * <p>本模组里「蓄力」由技能的 {@code windup}（60 tick = 3 秒）承载（CAST 事件里客户端画
 * 头顶聚能）；{@code windup} 结束的命中帧调用 {@link #launch}：射线取目标点 → 记一条飞行
 * 记录 → 每 tick 推进，抵达时 {@link #explode}。飞行中客户端用 {@code PLASMA_SHOT} 事件画
 * 移动的等离子核心，爆炸时用 {@code PLASMA_BOOM} 事件画落点爆炸。
 *
 * <p>不走 {@link SkillHitbox} 的近身判定（{@link SkillCaster} 的 {@code ImpactBehavior} 在
 * 最前面就分流了）：所以 {@code angle=360} / {@code range} 这些字段只用于数据自检与射程，
 * 实际范围是这里的 {@link #EXPLOSION_RADIUS}。
 */
public final class PlasmaStrike {
	public static final ResourceLocation SKILL =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "plasma_generation");

	/**
	 * 聚能核心悬停的位置：玩家水平视线前方 {@value} 格、脚下上方 {@value #FOCUS_HEIGHT} 格。
	 * 客户端 {@code VectorFx.castPlasma} 用同一组常量，保证聚能画面与发射起点对得上。
	 * （AC 原版是前方 6 格、上方 31 格；本模组按城市空间与 32 格射程收了一些。）
	 */
	public static final double FOCUS_FORWARD = 4.0D;
	public static final double FOCUS_HEIGHT = 11.0D;
	/** 等离子核心飞向目标的速度（格/tick）。 */
	public static final double TRAVEL_SPEED = 1.5D;
	/** 落点爆炸的伤害半径（格）。 */
	public static final float EXPLOSION_RADIUS = 10.0F;
	/** 最近/最远飞行时间（tick），防止贴脸时 0 tick 或超远时等太久。 */
	private static final int MIN_TRAVEL_TICKS = 3;
	private static final int MAX_TRAVEL_TICKS = 60;

	private static final class Shot {
		private final ServerLevel level;
		private final ServerPlayer owner;
		private final ResourceLocation skill;
		private final SkillType type;
		private final Vec3 start;
		private final Vec3 target;
		private final double damage;
		private final double knockbackMultiplier;
		private final double launchMultiplier;
		private final int travelTicks;
		private final int explodeTick;

		private Shot(ServerLevel level, ServerPlayer owner, ResourceLocation skill, SkillType type,
				Vec3 start, Vec3 target, double damage, double knockbackMultiplier,
				double launchMultiplier, int travelTicks, int explodeTick) {
			this.level = level;
			this.owner = owner;
			this.skill = skill;
			this.type = type;
			this.start = start;
			this.target = target;
			this.damage = damage;
			this.knockbackMultiplier = knockbackMultiplier;
			this.launchMultiplier = launchMultiplier;
			this.travelTicks = travelTicks;
			this.explodeTick = explodeTick;
		}
	}

	private static final List<Shot> SHOTS = new ArrayList<>();

	private PlasmaStrike() {
	}

	/** 蓄力时等离子核心悬停的位置（服务端与客户端同一公式）。 */
	public static Vec3 focusOf(LivingEntity caster) {
		Vec3 look = caster.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0D, look.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			flat = new Vec3(0.0D, 0.0D, 1.0D);
		}
		flat = flat.normalize();
		return caster.position().add(flat.scale(FOCUS_FORWARD)).add(0.0D, FOCUS_HEIGHT, 0.0D);
	}

	/** 命中帧（windup 结束）：瞄准 → 发射。 */
	public static void launch(ServerLevel level, LivingEntity caster, ResourceLocation id, SkillType type,
			double damage, double knockbackMultiplier, double launchMultiplier, int rangeBonus) {
		if (!(caster instanceof ServerPlayer player)) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		double maxDist = Math.max(4.0D, type.range() + Math.max(0, rangeBonus));
		Vec3 target = pickTarget(level, player, eye, look, maxDist);
		Vec3 start = focusOf(player);
		double distance = Math.sqrt(target.distanceToSqr(start));
		int travel = (int) Math.round(distance / TRAVEL_SPEED);
		travel = Math.max(MIN_TRAVEL_TICKS, Math.min(MAX_TRAVEL_TICKS, travel));
		long now = level.getGameTime();
		SHOTS.add(new Shot(level, player, id, type, start, target, damage, knockbackMultiplier,
				launchMultiplier, travel, (int) now + travel));
		SkillFxBroadcast.plasmaShot(level, player, id, type, start, target, travel);
		level.playSound(null, start.x, start.y, start.z, SoundEvents.FIREWORK_ROCKET_LAUNCH,
				SoundSource.PLAYERS, 1.2F, 0.55F);
	}

	/** 沿视线取目标点：先看有没有可伤害的实体落在射线上，否则取方块命中点，再不行取射程尽头。 */
	private static Vec3 pickTarget(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, double maxDist) {
		Vec3 end = eye.add(look.scale(maxDist));
		AABB broad = new AABB(eye, end).inflate(1.5D);
		LivingEntity best = null;
		double bestDist = maxDist;
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, broad,
				e -> e != player && e.isAlive() && FactionService.canHarm(player, e))) {
			double dist = rayBoxDistance(eye, look, candidate.getBoundingBox().inflate(0.35D));
			if (dist >= 0.0D && dist < bestDist) {
				bestDist = dist;
				best = candidate;
			}
		}
		if (best != null) {
			return best.getBoundingBox().getCenter();
		}
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 hitPos = hit.getLocation();
			BlockPos pos = hit.getBlockPos();
			boolean solid = !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
			if (solid) {
				return hitPos.add(hit.getDirection().getStepX() * 0.15D,
						hit.getDirection().getStepY() * 0.15D + 0.15D,
						hit.getDirection().getStepZ() * 0.15D);
			}
			return hitPos;
		}
		return end;
	}

	/** 射线与 AABB 的进入距离；不相交返回 -1。 */
	private static double rayBoxDistance(Vec3 origin, Vec3 dir, AABB box) {
		double tMin = 0.0D;
		double tMax = Double.MAX_VALUE;
		double[] o = {origin.x, origin.y, origin.z};
		double[] d = {dir.x, dir.y, dir.z};
		double[] min = {box.minX, box.minY, box.minZ};
		double[] max = {box.maxX, box.maxY, box.maxZ};
		for (int i = 0; i < 3; i++) {
			if (Math.abs(d[i]) < 1.0E-8D) {
				if (o[i] < min[i] || o[i] > max[i]) {
					return -1.0D;
				}
			} else {
				double t1 = (min[i] - o[i]) / d[i];
				double t2 = (max[i] - o[i]) / d[i];
				if (t1 > t2) {
					double tmp = t1;
					t1 = t2;
					t2 = tmp;
				}
				tMin = Math.max(tMin, t1);
				tMax = Math.min(tMax, t2);
				if (tMin > tMax) {
					return -1.0D;
				}
			}
		}
		return tMin;
	}

	public static void tickLevel(ServerLevel level) {
		if (SHOTS.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Iterator<Shot> iterator = SHOTS.iterator();
		while (iterator.hasNext()) {
			Shot shot = iterator.next();
			if (shot.level != level) {
				continue;
			}
			if (now >= shot.explodeTick) {
				iterator.remove();
				explode(level, shot);
			}
		}
	}

	private static void explode(ServerLevel level, Shot shot) {
		Vec3 center = shot.target;
		SkillFxBroadcast.plasmaBoom(level, shot.owner, shot.skill, shot.type, center, EXPLOSION_RADIUS,
				shot.damage);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
				SoundSource.PLAYERS, 2.6F, 0.75F);
		DamageSource source = DshDamageTypes.skillImpact(level, shot.owner);
		AABB box = new AABB(center, center).inflate(EXPLOSION_RADIUS);
		List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != shot.owner && e.isAlive() && FactionService.canHarm(shot.owner, e));
		for (LivingEntity victim : victims) {
			if (victim.getBoundingBox().getCenter().distanceToSqr(center) > EXPLOSION_RADIUS * EXPLOSION_RADIUS) {
				continue;
			}
			float amount = (float) shot.damage;
			boolean applied = victim.hurt(source, amount);
			if (applied) {
				HitStop.punch(level, shot.owner, victim, shot.type, amount,
						shot.knockbackMultiplier, shot.launchMultiplier, shot.type.hitStopTicks());
				SkillFxBroadcast.hit(level, shot.owner, victim, shot.skill, shot.type, amount);
			}
		}
		if (shot.type.destruction().active()) {
			int destroyed = Craters.carve(level, center, shot.type.destruction());
			if (destroyed > 0) {
				SkillFxBroadcast.crater(level, shot.owner, shot.skill, shot.type, center,
						shot.type.destruction().radius());
			}
		}
	}

	/** 服务端停服 / 清理：还没落地的等离子直接丢掉，不跨存档残留。 */
	public static void clear() {
		SHOTS.clear();
	}
}
