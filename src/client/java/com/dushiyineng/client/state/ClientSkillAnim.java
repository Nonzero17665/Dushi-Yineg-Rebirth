package com.dushiyineng.client.state;

import com.dushiyineng.Dushiyineng;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.enums.PlayState;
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

	private ClientSkillAnim() {
	}

	/** 客户端初始化时调用一次；晚于玩家构造就挂不上层。 */
	public static void registerFactory() {
		PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, PRIORITY, player -> {
			PlayerAnimationController controller = new PlayerAnimationController(player,
					(controllerRef, state, animSetter) -> PlayState.STOP);
			controller.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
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
		if (!controller.triggerAnimation(animation)) {
			// 动画 id 找不到时 PAL 只会返回 false，这里补一条日志，省得"没反应"无从排查
			Dushiyineng.LOGGER.warn("[anim] 找不到动作 {}，检查 assets/dushiyineng/player_animations/ 里的名字",
					animation);
		}
	}

	public static void stop(AbstractClientPlayer player) {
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
