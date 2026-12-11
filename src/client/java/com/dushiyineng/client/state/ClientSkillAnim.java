package com.dushiyineng.client.state;

import dev.kosmx.playerAnim.api.IPlayable;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家骨骼动作的客户端播放器。
 *
 * <p>每个玩家在构造时挂一个独立的 {@link ModifierLayer}，技能起手就把它喂成对应动作 ——
 * 这样不会覆盖别的模组（比如表情模组）在同一玩家身上播的东西。
 *
 * <p>动作资源是 Bedrock 关键帧格式，放在 {@code assets/dushiyineng/player_animation/}，
 * 由 PlayerAnimator 的资源监听器加载。加动作不用改代码，改 JSON 就行。
 */
public final class ClientSkillAnim {
	private static final ResourceLocation LAYER_ID =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "skill_anim");
	/** 优先级高于表情动作，低于受击/死亡这类硬状态。 */
	private static final int PRIORITY = 200;

	private ClientSkillAnim() {
	}

	/** 必须在客户端初始化时调用一次，晚于玩家构造就挂不上了。 */
	public static void registerFactory() {
		PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
				LAYER_ID, PRIORITY, player -> new ModifierLayer<>());
	}

	public static void play(AbstractClientPlayer player, @Nullable ResourceLocation animation) {
		ModifierLayer<IAnimation> layer = layerOf(player);
		if (layer == null || animation == null) {
			return;
		}
		IPlayable data = PlayerAnimationRegistry.getAnimation(animation);
		if (data instanceof KeyframeAnimation keyframe) {
			layer.setAnimation(new KeyframeAnimationPlayer(keyframe));
		}
	}

	public static void stop(AbstractClientPlayer player) {
		ModifierLayer<IAnimation> layer = layerOf(player);
		if (layer != null) {
			layer.setAnimation(null);
		}
	}

	@SuppressWarnings("unchecked")
	@Nullable
	private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
		Object layer = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
		return layer instanceof ModifierLayer<?> ? (ModifierLayer<IAnimation>) layer : null;
	}
}
