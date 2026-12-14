package com.dushiyineng.gear;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.combat.DodgeState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.core.StageStats;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * 装备数值的唯一汇总点。
 *
 * <p>武器、四个护甲槽、Trinkets 随身槽全部在这里读一次，得到 {@link GearBonus}。
 * 其他系统只拿结果，不自己遍历背包 —— 否则每加一个装备来源就要改一处战斗代码。
 */
public final class GearService {
	private static final ResourceLocation MOVEMENT_ID =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "gear_movement");
	private static final float MAX_SKILL_POWER = 0.25F;
	private static final float MAX_COST_REDUCTION = 0.20F;
	private static final float MAX_COOLDOWN_REDUCTION = 0.15F;
	private static final float MAX_DAMAGE_REDUCTION = 0.20F;
	private static final float MAX_MOVEMENT = 0.15F;
	private static final int PROTOTYPE_SAVE_COOLDOWN = 90 * 20;
	private static final Map<UUID, Long> PROTOTYPE_SAVES = new HashMap<>();

	private GearService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) {
				return;
			}
			for (var level : server.getAllLevels()) {
				for (ServerPlayer player : level.players()) {
					refresh(player);
				}
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				refresh(handler.getPlayer()));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
				refresh(newPlayer));
	}

	/** 汇总当前装备。服务端与客户端都可以调用，不产生副作用。 */
	public static GearBonus bonus(LivingEntity entity) {
		Accumulator acc = new Accumulator();
		add(acc, entity.getMainHandItem());
		for (ItemStack stack : entity.getArmorSlots()) {
			add(acc, stack);
		}
		TrinketsApi.getTrinketComponent(entity).ifPresent(component -> addTrinkets(acc, component));
		applySetBonuses(acc);
		return acc.build();
	}

	private static void addTrinkets(Accumulator acc, TrinketComponent component) {
		component.forEach((reference, stack) -> add(acc, stack));
	}

	private static void add(Accumulator acc, ItemStack stack) {
		GearProfile profile = GearStats.of(stack);
		if (profile == null) {
			return;
		}
		acc.add(profile);
	}

	private static void applySetBonuses(Accumulator acc) {
		int school = acc.setCounts.getOrDefault("school", 0);
		int sports = acc.setCounts.getOrDefault("sports", 0);
		int bureau = acc.setCounts.getOrDefault("bureau", 0);
		int lab = acc.setCounts.getOrDefault("lab", 0);
		int night = acc.setCounts.getOrDefault("night", 0);
		int prototype = acc.setCounts.getOrDefault("prototype", 0);

		if (school >= 2) acc.energyRegen += 0.05F;
		if (school >= 4) acc.reputation += 0.10F;

		if (sports >= 2) acc.movement += 0.05F;
		if (sports >= 4) acc.dodge += 1.0F;

		if (bureau >= 2) acc.guardCostReduction += 0.10F;
		if (bureau >= 4) {
			acc.damageReduction += 0.04F;
			acc.energyMax += 0.05F;
		}

		if (lab >= 2) acc.skillPower += 0.04F;
		if (lab >= 4) acc.skillPower += 0.06F;

		if (night >= 2) acc.costReduction += 0.04F;
		if (night >= 4) {
			acc.skillPower += 0.05F;
			acc.reputation -= 0.10F;
		}

		if (prototype >= 2) acc.energyMax += 0.04F;
		if (prototype >= 4) {
			acc.damageReduction += 0.06F;
			acc.movement += 0.05F;
		}
	}

	/**
	 * 把装备的变化落到玩家属性与能量上限。
	 *
	 * <p>护甲值由原版 ArmorItem 自己处理；这里只处理“装备提供的移速”和能量上限。
	 * 每 20 tick 自检一次，换装/死亡/维度切换都不会留下旧修正。
	 */
	public static void refresh(ServerPlayer player) {
		GearBonus bonus = bonus(player);
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(MOVEMENT_ID);
			if (Math.abs(bonus.movement()) > 0.0001F) {
				speed.addTransientModifier(new AttributeModifier(MOVEMENT_ID,
						boundedMovement(bonus.movement()), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			}
		}
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		float oldMax = energy.max();
		StageStats.apply(player, false);
		if (Math.abs(energy.max() - oldMax) > 0.01F) {
			// 装备改变能量上限时，HUD 需要新的分母；否则客户端会显示旧的最大值。
			DshNetworking.sendProfile(player);
		}
	}

	private static float boundedMovement(float value) {
		return Mth.clamp(value, -0.20F, MAX_MOVEMENT);
	}

	public static float skillMultiplier(LivingEntity entity) {
		return 1.0F + Mth.clamp(bonus(entity).skillPower(), 0.0F, MAX_SKILL_POWER);
	}

	public static float costMultiplier(LivingEntity entity) {
		return 1.0F - Mth.clamp(bonus(entity).costReduction(), 0.0F, MAX_COST_REDUCTION);
	}

	public static float cooldownMultiplier(LivingEntity entity) {
		return 1.0F - Mth.clamp(bonus(entity).cooldownReduction(), 0.0F, MAX_COOLDOWN_REDUCTION);
	}

	public static float energyMaxMultiplier(LivingEntity entity) {
		return 1.0F + Mth.clamp(bonus(entity).energyMax(), -0.20F, 0.25F);
	}

	public static float energyRegenMultiplier(LivingEntity entity) {
		return 1.0F + Mth.clamp(bonus(entity).energyRegen(), 0.0F, 0.30F);
	}

	public static float guardCostMultiplier(LivingEntity entity) {
		return 1.0F - Mth.clamp(bonus(entity).guardCostReduction(), 0.0F, 0.30F);
	}

	public static int guardWindow(LivingEntity entity) {
		return (int) Mth.clamp(bonus(entity).guardWindow(), 0.0F, 6.0F);
	}

	public static float dodgeDistance(LivingEntity entity) {
		return Mth.clamp(bonus(entity).dodge(), 0.0F, 2.0F);
	}

	public static float damageReduction(LivingEntity entity) {
		return Mth.clamp(bonus(entity).damageReduction(), 0.0F, MAX_DAMAGE_REDUCTION);
	}

	public static float reputationMultiplier(LivingEntity entity) {
		return 1.0F + Mth.clamp(bonus(entity).reputation(), -0.20F, 0.20F);
	}

	/**
	 * 反异能抑制棍：对已经觉醒的目标额外伤害。只影响主动技能，不影响原版左键。
	 */
	public static float suppressorBonus(LivingEntity attacker, LivingEntity target) {
		GearProfile weapon = GearStats.of(attacker.getMainHandItem());
		if (weapon == null || !"gear.passive.suppressor".equals(weapon.passiveKey())) {
			return 0.0F;
		}
		if (!(target instanceof ServerPlayer player)) {
			return 0.0F;
		}
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		return ability != null && ability.isAwakened() ? 0.08F : 0.0F;
	}

	/**
	 * 零号原型 4 件套：一次致死伤害保留 1 点生命，并给短暂无敌。
	 * 只由伤害入口调用；冷却 90 秒，单独记录在服务端。
	 */
	public static boolean tryPrototypeSave(ServerPlayer player) {
		GearBonus bonus = bonus(player);
		if (bonus.setCounts().getOrDefault("prototype", 0) < 4) {
			return false;
		}
		long now = player.level().getGameTime();
		Long readyAt = PROTOTYPE_SAVES.get(player.getUUID());
		if (readyAt != null && now < readyAt) {
			return false;
		}
		PROTOTYPE_SAVES.put(player.getUUID(), now + PROTOTYPE_SAVE_COOLDOWN);
		player.setHealth(1.0F);
		DodgeState.grant(player, 20);
		return true;
	}

	/** 声望获取：只在正增长时吃装备修正，负声望照常结算。 */
	public static int applyReputationGain(LivingEntity entity, int delta) {
		if (delta <= 0) {
			return delta;
		}
		return Math.max(1, (int) Math.round(delta * reputationMultiplier(entity)));
	}

	private static final class Accumulator {
		private float skillPower;
		private float costReduction;
		private float cooldownReduction;
		private float energyMax;
		private float energyRegen;
		private float guardCostReduction;
		private int guardWindow;
		private float dodge;
		private float damageReduction;
		private float movement;
		private float reputation;
		private final Map<String, Integer> setCounts = new HashMap<>();

		private void add(GearProfile profile) {
			skillPower += profile.skillPower();
			costReduction += profile.costReduction();
			cooldownReduction += profile.cooldownReduction();
			energyMax += profile.energyMax();
			energyRegen += profile.energyRegen();
			guardCostReduction += profile.guardCostReduction();
			guardWindow += profile.guardWindow();
			dodge += profile.dodge();
			damageReduction += profile.damageReduction();
			movement += profile.movement();
			reputation += profile.reputation();
			if (profile.kind() == GearKind.ARMOR && profile.hasSet()) {
				setCounts.merge(profile.set(), 1, Integer::sum);
			}
		}

		private GearBonus build() {
			return new GearBonus(
					Mth.clamp(skillPower, 0.0F, MAX_SKILL_POWER),
					Mth.clamp(costReduction, 0.0F, MAX_COST_REDUCTION),
					Mth.clamp(cooldownReduction, 0.0F, MAX_COOLDOWN_REDUCTION),
					Mth.clamp(energyMax, -0.20F, 0.25F),
					Mth.clamp(energyRegen, 0.0F, 0.30F),
					Mth.clamp(guardCostReduction, 0.0F, 0.30F),
					(int) Mth.clamp(guardWindow, 0.0F, 6.0F),
					Mth.clamp(dodge, 0.0F, 2.0F),
					Mth.clamp(damageReduction, 0.0F, MAX_DAMAGE_REDUCTION),
					Mth.clamp(movement, -0.20F, MAX_MOVEMENT),
					Mth.clamp(reputation, -0.20F, 0.20F),
					Map.copyOf(setCounts));
		}
	}
}
