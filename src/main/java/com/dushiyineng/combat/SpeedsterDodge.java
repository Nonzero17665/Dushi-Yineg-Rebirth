package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.gear.GearService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 「闪避」：可开关的被动技。
 *
 * <p>开着的时候，受到任何伤害的瞬间（虚空/即死类除外），如果能量够、不在冷却里：
 * 给 {@value #IFRAME_TICKS} tick 完全无敌、往随机方向挪一格、原地留一道残影，
 * 再扣 {@value #COST} 点能量。伤害在事件入口直接取消，所以不会吃到、也不会打断出招。
 *
 * <p>冷却 {@value #COOLDOWN_TICKS} tick 是内部节奏，不上 HUD —— 短无敌加随机挪格
 * 如果每一下都能触发，对付高频攻击就变成无解。
 */
public final class SpeedsterDodge {
	public static final ResourceLocation SKILL =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "speedster_dodge");

	/** 每次触发扣的能量。 */
	private static final float COST = 12.0F;
	/** 无敌帧长度。 */
	private static final int IFRAME_TICKS = 10;
	/** 两次触发之间的最小间隔。 */
	private static final int COOLDOWN_TICKS = 30;
	/** 八方向各挪一格；对角线是斜着闪，比只走四方向更像"人"。 */
	private static final double[] DX = {1.0D, -1.0D, 0.0D, 0.0D, 0.7071D, 0.7071D, -0.7071D, -0.7071D};
	private static final double[] DZ = {0.0D, 0.0D, 1.0D, -1.0D, 0.7071D, -0.7071D, 0.7071D, -0.7071D};
	private static final Map<UUID, Long> LAST_TRIGGER = new HashMap<>();

	private SpeedsterDodge() {
	}

	public static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player)) {
				return true;
			}
			// 本次刚闪掉，或已经处在无敌帧里（后空翻/上一次闪避）—— 都不吃这一下
			return !tryDodge(player, source) && !DodgeState.isDodging(player);
		});
	}

	public static boolean enabled(LivingEntity player) {
		Boolean on = player.getAttached(DshAttachments.DODGE_ON);
		return on != null && on;
	}

	/** 开/关切换。返回 true 表示现在开着了。 */
	public static boolean toggle(ServerPlayer player) {
		boolean next = !enabled(player);
		player.setAttached(DshAttachments.DODGE_ON, next);
		return next;
	}

	public static void forget(ServerPlayer player) {
		LAST_TRIGGER.remove(player.getUUID());
	}

	public static void clear() {
		LAST_TRIGGER.clear();
	}

	public static boolean tryDodge(ServerPlayer player, DamageSource source) {
		if (!enabled(player) || player.isSpectator()) {
			return false;
		}
		// 已有的无敌帧（后空翻、上一次闪避）期间不重复触发，别白扣能量
		if (player.isInvulnerableTo(source) || DodgeState.isDodging(player)) {
			return false;
		}
		// 虚空、/kill 这类"无视无敌"的伤害不该被闪掉，否则等于永久免死
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (!(player.level() instanceof ServerLevel level)) {
			return false;
		}
		long now = level.getGameTime();
		Long last = LAST_TRIGGER.get(player.getUUID());
		if (last != null && now - last < COOLDOWN_TICKS) {
			return false;
		}
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		if (!energy.has(COST)) {
			return false;
		}
		energy.spend(COST, now);
		LAST_TRIGGER.put(player.getUUID(), now);
		DodgeState.grant(player, IFRAME_TICKS);

		Vec3 from = player.position();
		Vec3 step = randomStep(level, player);
		if (step != null) {
			player.teleportTo(step.x, step.y, step.z);
		}
		level.playSound(null, from.x, from.y, from.z, com.dushiyineng.core.DshSounds.DODGE,
				SoundSource.PLAYERS, 0.65F, 1.2F);
		SkillType type = SkillTable.get().get(SKILL);
		if (type != null) {
			SkillFxBroadcast.dodge(level, player, SKILL, type, from);
		}
		return true;
	}

	/** 随机挑一个不卡墙的方向。全被挡住就原地闪（无敌照给）。 */
	private static Vec3 randomStep(ServerLevel level, ServerPlayer player) {
		double reach = 1.0D + GearService.dodgeDistance(player);
		int start = player.getRandom().nextInt(DX.length);
		for (int i = 0; i < DX.length; i++) {
			int index = (start + i) % DX.length;
			AABB box = player.getBoundingBox().move(DX[index] * reach, 0.0D, DZ[index] * reach);
			if (level.noCollision(player, box)) {
				return player.position().add(DX[index] * reach, 0.0D, DZ[index] * reach);
			}
		}
		return null;
	}
}
