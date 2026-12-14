package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 技能自带的位移执行器（服务端权威）。
 *
 * <p>三种：冲刺、跳跃、瞬移。冲刺是"每 tick 重推速度"而不是一次性给初速 ——
 * 玩家每一 tick 都会按自己的输入改写速度，只在起手给一次会在几 tick 内被吃光。
 *
 * <p>冲刺期间关重力，撞墙立刻结束；瞬移先打射线，落点脚下必须有地，否则宁可不瞬移，
 * 免得把玩家送进虚空或者墙里。
 */
public final class MotionController {
	private static final Map<UUID, ActiveMotion> ACTIVE = new HashMap<>();
	/** 冲刺最长持续 tick（防数据写坏导致一直飞）。 */
	private static final int MAX_TICKS = 20;
	public static boolean DEBUG;

	private static final class ActiveMotion {
		private final LivingEntity caster;
		private final double speed;
		private final double curve;
		private final boolean noGravity;
		private final double distance;
		/** 起跑点：玩家那边客户端和服务端各推一次速度，实际位移大约翻倍，
		 *  所以用"已经跑了多远"收尾，而不是只数 tick。 */
		private final Vec3 origin;
		private Vec3 dir;
		private double remaining;
		private int ticks;

		private ActiveMotion(LivingEntity caster, Vec3 dir, double speed, double curve, double remaining,
				boolean noGravity, double distance) {
			this.caster = caster;
			this.dir = dir;
			this.speed = speed;
			this.curve = curve;
			this.remaining = remaining;
			this.noGravity = noGravity;
			this.distance = distance;
			this.origin = caster.position();
		}
	}

	private MotionController() {
	}

	/** 起手/命中时根据 {@link SkillMotion} 开动。{@code origin} 用于瞬移报告的起点。 */
	public static void start(ServerLevel level, LivingEntity caster, SkillMotion motion,
			ResourceLocation skill, SkillType type) {
		if (!motion.active()) {
			return;
		}
		Vec3 dir = motion.backward() ? look(caster).reverse() : look(caster);
		switch (motion.type()) {
			case DASH -> {
				stop(caster);
				caster.setNoGravity(true);
				ACTIVE.put(caster.getUUID(), new ActiveMotion(caster, dir, motion.speed(), motion.curve(),
						motion.distance(), true, motion.distance()));
			}
			case LEAP -> {
				stop(caster);
				Vec3 impulse = dir.scale(motion.speed()).add(0.0, motion.vertical(), 0.0);
				if (caster instanceof ServerPlayer player) {
					// 玩家：冲量发给客户端，由客户端吃下（服务端也记一份，避免第一 tick 位置对不上）
					player.setDeltaMovement(impulse);
					DshNetworking.sendMotion(player, impulse);
				} else {
					// 生物：AI 会覆盖速度，直接把这一下走掉
					caster.setDeltaMovement(impulse);
					caster.move(MoverType.SELF, impulse);
				}
			}
			case TELEPORT -> teleport(level, caster, motion, skill, type);
			case NONE -> {
			}
		}
	}

	/** 每 tick 推进所有冲刺。由 {@code SkillCaster.tickLevel} 每 tick 调一次。 */
	public static void tick(ServerLevel level) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveMotion>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			ActiveMotion motion = it.next().getValue();
			LivingEntity caster = motion.caster;
			// tick 是按维度分发的：不是这张表里那个实体所在的维度就跳过，不能当成"失效"删掉
			if (caster.level() != level) {
				continue;
			}
			if (caster.isRemoved() || !caster.isAlive()) {
				finish(motion);
				it.remove();
				continue;
			}
			// 撞墙用"前方半格有没有碰撞体积"判：玩家和生物都适用，不受上一 tick 碰撞标记的影响
			Vec3 ahead = caster.position().add(motion.dir.scale(motion.speed))
					.add(0.0, caster.getBbHeight() * 0.5D, 0.0);
			BlockPos aheadPos = BlockPos.containing(ahead);
			boolean blocked = !level.getBlockState(aheadPos).getCollisionShape(level, aheadPos).isEmpty();
			if (DEBUG) {
				Dushiyineng.LOGGER.info("[motion] tick={} pos=({}, {}, {}) dir={} remaining={} blocked={} coll={}",
						motion.ticks, (int) caster.getX(), (int) caster.getY(), (int) caster.getZ(),
						motion.dir, motion.remaining, blocked, caster.horizontalCollision);
			}
			double traveled = Math.sqrt(Math.pow(caster.getX() - motion.origin.x, 2.0D)
					+ Math.pow(caster.getZ() - motion.origin.z, 2.0D));
			if (++motion.ticks > MAX_TICKS || motion.remaining <= 0.0D || blocked
					|| traveled >= motion.distance - motion.speed * 0.5D) {
				finish(motion);
				it.remove();
				continue;
			}
			// 侧向弧：每 tick 把方向转一点，走出来的轨迹是弯的
			if (motion.curve != 0.0D) {
				Vec3 rotated = motion.dir.yRot((float) motion.curve);
				motion.dir = new Vec3(rotated.x, motion.dir.y, rotated.z).normalize();
			}
			// 玩家：给速度并标 hurtMarked，服务端会把速度同步给客户端（和原版击退同一路）
			// 生物：AI 每 tick 会覆盖 setDeltaMovement，所以直接 move 一步（碰撞交给原版）
			if (caster instanceof ServerPlayer player) {
				// 客户端权威：把冲量发给客户端，让它自己推；服务端也记一份
				Vec3 step = new Vec3(motion.dir.x * motion.speed, 0.0D, motion.dir.z * motion.speed);
				player.setDeltaMovement(step.x, player.getDeltaMovement().y * 0.2D, step.z);
				DshNetworking.sendMotion(player, step);
			} else {
				caster.move(MoverType.SELF,
						new Vec3(motion.dir.x * motion.speed, 0.0D, motion.dir.z * motion.speed));
			}
			motion.remaining -= motion.speed;
		}
	}

	/** 打断/死亡时立刻停：把重力还回去，夏掉速度。 */
	public static void stop(LivingEntity caster) {
		ActiveMotion motion = ACTIVE.remove(caster.getUUID());
		if (motion != null) {
			finish(motion);
		}
	}

	public static void clear() {
		for (ActiveMotion motion : ACTIVE.values()) {
			finish(motion);
		}
		ACTIVE.clear();
	}

	private static void finish(ActiveMotion motion) {
		if (motion.noGravity) {
			motion.caster.setNoGravity(false);
		}
	}

	private static Vec3 look(LivingEntity caster) {
		Vec3 dir = Vec3.directionFromRotation(caster.getXRot(), caster.getYRot());
		return new Vec3(dir.x, 0.0, dir.z).normalize();
	}

	/**
	 * 瞬移：沿视线打射线，落在墙前；落点脚下必须有地，连着往回收几次都找不到就不瞬移。
	 */
	private static void teleport(ServerLevel level, LivingEntity caster, SkillMotion motion,
			ResourceLocation skill, SkillType type) {
		Vec3 from = caster.getEyePosition();
		Vec3 dir = caster.getLookAngle();
		Vec3 wanted = from.add(dir.scale(motion.distance()));
		HitResult hit = level.clip(new ClipContext(from, wanted, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, caster));
		Vec3 end = hit.getType() == HitResult.Type.MISS ? wanted : hit.getLocation().subtract(dir.scale(0.4D));

		Vec3 feet = end.subtract(0.0, caster.getEyeHeight(), 0.0);
		for (int attempt = 0; attempt < 4; attempt++) {
			Vec3 landing = ground(level, feet);
			if (landing != null) {
				Vec3 origin = caster.position();
				caster.teleportTo(landing.x, landing.y, landing.z);
				caster.setDeltaMovement(Vec3.ZERO);
				caster.hurtMarked = true;
				SkillFxBroadcast.blink(level, caster, skill, type, origin, landing);
				return;
			}
			// 往回收半格再试：越靠近原位越可能踩到地
			feet = feet.add(caster.position().subtract(feet).normalize().scale(0.5D));
		}
	}

	/** 从 {@code feet} 往下 4 格找地面，找到就返回站在地面上的坐标。 */
	private static Vec3 ground(ServerLevel level, Vec3 feet) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(feet).mutable();
		for (int i = 0; i < 4; i++) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) {
				return new Vec3(feet.x, pos.getY() + 1.0D, feet.z);
			}
			pos.setY(pos.getY() - 1);
		}
		return null;
	}
}
