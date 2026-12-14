package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 空间系的"换位"与技能 id 常量。
 *
 * <p>换位不占新的数据字段：技能 id 就是它的身份。服务端检查双方落点是否碰撞，
 * 再把两个实体互相传送；玩家会走 {@code ServerPlayer#teleportTo} 的位置包，
 * 客户端看到的是干净的瞬移，而不是一段穿墙飞行。
 */
public final class SpatialSkills {
	public static final ResourceLocation CUT =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "space_cut");
	public static final ResourceLocation SWAP =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "blink_swap");
	public static final ResourceLocation LOCK =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "space_lock");
	public static final ResourceLocation DOMAIN =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "spatial_domain");

	private SpatialSkills() {
	}

	/** 与射程内最近的一个生物交换位置。没有目标或落点被挡住就不动。 */
	public static void swap(ServerLevel level, ServerPlayer caster, ResourceLocation id, SkillType type) {
		double range = Math.max(2.0D, type.range());
		AABB box = new AABB(caster.position(), caster.position()).inflate(range);
		LivingEntity target = null;
		double best = range * range;
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != caster && e.isAlive() && !(e instanceof Player p && p.isSpectator()))) {
			double distance = candidate.position().distanceToSqr(caster.position());
			if (distance < best) {
				best = distance;
				target = candidate;
			}
		}
		if (target == null) {
			return;
		}
		Vec3 from = caster.position();
		Vec3 to = target.position();
		// 两边的落点都要能站住：否则换位会把实体塞进墙里
		if (!level.noCollision(caster, caster.getBoundingBox().move(to.x - from.x, to.y - from.y, to.z - from.z)
				.deflate(0.001D))) {
			return;
		}
		if (!level.noCollision(target, target.getBoundingBox()
				.move(from.x - to.x, from.y - to.y, from.z - to.z).deflate(0.001D))) {
			return;
		}
		caster.teleportTo(to.x, to.y, to.z);
		target.teleportTo(from.x, from.y, from.z);
		SkillFxBroadcast.swap(level, caster, id, type, from, to);
	}

}
