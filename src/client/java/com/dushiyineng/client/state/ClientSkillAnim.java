package com.dushiyineng.client.state;

import com.dushiyineng.Dushiyineng;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.enums.PlayState;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家骨骼动作的客户端播放器（Player Animation Library）。
 *
 * <p>每个玩家挂一个 {@link PlayerAnimationController}，起手就 triggerAnimation 对应动作。
 * 独立层是为了不和别的模组（表情、坐姿之类）抢同一批骨骼。
 *
 * <p>第一人称：PAL 的做法不是动原版手臂，而是让第三人称模型的手臂出现在镜头里
 * （{@link FirstPersonMode#THIRD_PERSON_MODEL}）。这正是"第一人称看不到动作"的解法。
 */
public final class ClientSkillAnim {
	private static final ResourceLocation LAYER_ID =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "skill_anim");
	/** 1500+ = 重要的玩法动画，压过表情动作。 */
	private static final int PRIORITY = 1500;
	/** 防御姿态是循环动作，松手/破防时 stop。 */
	private static final ResourceLocation GUARD_STANCE =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "guard_stance");
	/** 体术/未知技能的兜底蓄力姿态（蓄拳）。非体术技能会由服务端下发各自本源的蓄力姿态。 */
	private static final ResourceLocation CHARGE_STANCE_FALLBACK =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "charge_stance");
	private static final Set<UUID> GUARDING_CLIENTS = new HashSet<>();
	private static final Set<UUID> CHARGING_CLIENTS = new HashSet<>();

	private ClientSkillAnim() {
	}

	/** 客户端初始化时调用一次；晚于玩家构造就挂不上层。 */
	public static void registerFactory() {
		PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, PRIORITY, player -> {
			PlayerAnimationController controller = new PlayerAnimationController(player,
					(controllerRef, state, animSetter) -> PlayState.STOP);
			controller.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
			// 手里有武器时，武器本体交给原版第一人称渲染 —— PAL 的第一人称手持物渲染
			// 会取错图集，显示成一片棋盘格；刀光、挥砍动作不受影响。
			controller.setFirstPersonConfiguration(new FirstPersonConfiguration()
					.setShowRightArm(true)
					.setShowLeftArm(true)
					.setShowArmor(false));
			controller.setFirstPersonFollowsCamera(true);
			controller.setFirstPersonTransitionLength(2);
			return controller;
		});
	}

	public static void play(AbstractClientPlayer player, @Nullable ResourceLocation animation) {
		PlayerAnimationController controller = controllerOf(player);
		if (controller == null || animation == null) {
			return;
		}
		// 出招优先于防御/蓄力姿态；服务端起手时会先发 guard=false / charge=false。
		GUARDING_CLIENTS.remove(player.getUUID());
		CHARGING_CLIENTS.remove(player.getUUID());
		if (!controller.triggerAnimation(animation)) {
			// 动画 id 找不到时 PAL 只会返回 false，这里补一条日志，省得"没反应"无从排查
			Dushiyineng.LOGGER.warn("[anim] 找不到动作 {}，检查 assets/dushiyineng/player_animations/ 里的名字",
					animation);
		}
	}

	/** 防御开始/松手/破防由服务端即时通知，驱动循环姿态。 */
	public static void setGuard(AbstractClientPlayer player, boolean guarding) {
		PlayerAnimationController controller = controllerOf(player);
		if (controller == null) {
			return;
		}
		if (guarding) {
			CHARGING_CLIENTS.remove(player.getUUID());
			if (GUARDING_CLIENTS.add(player.getUUID()) && !controller.triggerAnimation(GUARD_STANCE)) {
				Dushiyineng.LOGGER.warn("[anim] 找不到防御动作 {}", GUARD_STANCE);
			}
		} else if (GUARDING_CLIENTS.remove(player.getUUID())) {
			controller.stop();
		}
	}

	/**
	 * 蓄力开始/松手/取消由服务端通知，驱动循环姿态。
	 *
	 * @param chargeAnimation 服务端按技能本源选好的蓄力姿态（如 charge_electricity）；空则回退体术蓄拳
	 */
	public static void setCharging(AbstractClientPlayer player, boolean charging, String chargeAnimation) {
		PlayerAnimationController controller = controllerOf(player);
		if (controller == null) {
			return;
		}
		if (charging) {
			GUARDING_CLIENTS.remove(player.getUUID());
			if (!CHARGING_CLIENTS.add(player.getUUID())) {
				return;
			}
			ResourceLocation stance = null;
			if (chargeAnimation != null && !chargeAnimation.isBlank()) {
				stance = ResourceLocation.tryParse(chargeAnimation);
			}
			if (stance == null) {
				stance = CHARGE_STANCE_FALLBACK;
			}
			if (!controller.triggerAnimation(stance)) {
				Dushiyineng.LOGGER.warn("[anim] 找不到蓄力动作 {}（{}），回退到体术蓄拳",
						stance, chargeAnimation);
				if (!stance.equals(CHARGE_STANCE_FALLBACK)
						&& !controller.triggerAnimation(CHARGE_STANCE_FALLBACK)) {
					Dushiyineng.LOGGER.warn("[anim] 连兜底蓄力动作 {} 都找不到", CHARGE_STANCE_FALLBACK);
				}
			}
		} else if (CHARGING_CLIENTS.remove(player.getUUID())) {
			controller.stop();
		}
	}

	/** 断线时清掉本地记录，避免下次进入世界时误判"还在防御/蓄力"。 */
	public static void clearTracking() {
		GUARDING_CLIENTS.clear();
		CHARGING_CLIENTS.clear();
	}

	public static void stop(AbstractClientPlayer player) {
		GUARDING_CLIENTS.remove(player.getUUID());
		CHARGING_CLIENTS.remove(player.getUUID());
		PlayerAnimationController controller = controllerOf(player);
		if (controller != null) {
			controller.stop();
		}
	}

	@Nullable
	private static PlayerAnimationController controllerOf(AbstractClientPlayer player) {
		IAnimation layer = PlayerAnimationAccess.getPlayerAnimationLayer(player, LAYER_ID);
		return layer instanceof PlayerAnimationController controller ? controller : null;
	}
}
