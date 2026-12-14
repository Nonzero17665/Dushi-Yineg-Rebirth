package com.dushiyineng.combat;

import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 有朝向的命中盒（OBB）判定。
 *
 * <p>为什么不用扇形：8 格距离下扇形在贴脸与侧后方都会漏判，而 OBB 直接贴合动作轮廓。
 * 盒的基向量由施法者的 yaw/pitch 现场构造，判定在服务端完成，客户端只收到"打中了"的结果。
 */
public final class SkillHitbox {
	private SkillHitbox() {
	}

	public static List<LivingEntity> findTargets(ServerLevel level, LivingEntity caster, SkillType type,
			int rangeBonus) {
		Vec3 forward = Vec3.directionFromRotation(caster.getXRot(), caster.getYRot());
		Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
		Vec3 right = forward.cross(worldUp);
		right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = right.cross(forward).normalize();

		double range = type.range() + Math.max(0, rangeBonus);
		Vec3 origin = caster.getEyePosition().add(0.0, -0.2, 0.0);

		// 旋身（≥180°）本质是绕身的环，用薄盒会把 8 格外的目标全部漏掉，所以单独走半径判定。
		if (type.isSpin()) {
			return radialTargets(level, caster, origin, range, Math.max(0.5, range * 0.5));
		}

		double hx;
		double hy;
		double hz;
		double offset;

		switch (type.shape()) {
			case FORWARD_BOX -> {
				hx = range * 0.5;
				hy = range * 0.5;
				hz = 0.5 + range * 0.5;
				offset = hz;
			}
			case HORIZONTAL_PLANE -> {
				hx = range;
				hy = range * 0.5;
				hz = 0.6;
				offset = range * 0.3;
			}
			case VERTICAL_PLANE -> {
				hx = 0.6;
				hy = range;
				hz = range * 0.5;
				offset = range * 0.5;
			}
			case LINE -> {
				// 一条从眼睛出发、贯到射程尽头的窄柱：横向 2 格、纵向 3.2 格
				hx = 1.0;
				hy = 1.6;
				hz = range * 0.5;
				offset = range * 0.5;
			}
			default -> throw new IllegalStateException("未知形状: " + type.shape());
		}

		Vec3 center = origin.add(forward.scale(offset));

		double radius = Math.sqrt(hx * hx + hy * hy + hz * hz) + offset;
		AABB broad = new AABB(
				center.x - radius, center.y - radius, center.z - radius,
				center.x + radius, center.y + radius, center.z + radius);

		List<LivingEntity> hit = new ArrayList<>();
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, broad,
				e -> e != caster && e.isAlive() && FactionService.canHarm(caster, e))) {
			if (!overlaps(candidate.getBoundingBox(), center, right, up, forward, hx, hy, hz)) {
				continue;
			}
			if (!hasLineOfSight(level, caster, candidate)) {
				continue;
			}
			hit.add(candidate);
		}
		return hit;
	}

	/** 绕身环判定：水平距离不超过射程，高差在允许范围内。用于 180° 以上的横扫。 */
	private static List<LivingEntity> radialTargets(ServerLevel level, LivingEntity caster, Vec3 origin,
			double range, double halfHeight) {
		AABB broad = new AABB(
				origin.x - range, origin.y - halfHeight, origin.z - range,
				origin.x + range, origin.y + halfHeight, origin.z + range);
		List<LivingEntity> hit = new ArrayList<>();
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, broad,
				e -> e != caster && e.isAlive() && FactionService.canHarm(caster, e))) {
			double dx = candidate.getX() - origin.x;
			double dz = candidate.getZ() - origin.z;
			if (dx * dx + dz * dz > range * range) {
				continue;
			}
			double centerY = candidate.getY() + candidate.getBbHeight() * 0.5;
			if (Math.abs(centerY - origin.y) > halfHeight) {
				continue;
			}
			if (!hasLineOfSight(level, caster, candidate)) {
				continue;
			}
			hit.add(candidate);
		}
		return hit;
	}

	private static boolean overlaps(AABB box, Vec3 center, Vec3 right, Vec3 up, Vec3 forward,
			double hx, double hy, double hz) {		for (Vec3 point : samplePoints(box)) {
			Vec3 d = point.subtract(center);
			if (Math.abs(d.dot(right)) <= hx
					&& Math.abs(d.dot(up)) <= hy
					&& Math.abs(d.dot(forward)) <= hz) {
				return true;
			}
		}
		return false;
	}

	/** 箱体中心 + 八个角，九点采样足以覆盖绝大多数实体碰撞箱。 */
	private static List<Vec3> samplePoints(AABB box) {
		List<Vec3> points = new ArrayList<>(9);
		points.add(box.getCenter());
		for (int i = 0; i < 8; i++) {
			double x = (i & 1) == 0 ? box.minX : box.maxX;
			double y = (i & 2) == 0 ? box.minY : box.maxY;
			double z = (i & 4) == 0 ? box.minZ : box.maxZ;
			points.add(new Vec3(x, y, z));
		}
		return points;
	}

	/** 隔墙不能打人。从施法者眼睛到目标胸口做一次方块射线。 */
	private static boolean hasLineOfSight(ServerLevel level, LivingEntity caster, LivingEntity target) {
		Vec3 from = caster.getEyePosition();
		Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.6, 0.0);
		HitResult result = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
		return result.getType() == HitResult.Type.MISS;
	}
}
