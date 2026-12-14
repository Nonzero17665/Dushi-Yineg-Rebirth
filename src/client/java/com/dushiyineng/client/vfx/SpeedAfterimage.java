package com.dushiyineng.client.vfx;

import com.dushiyineng.client.state.ClientTimeState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.phys.Vec3;

/**
 * 跑动残影：极速者唯一的视觉语言（按需求，不加 HUD 文字、不加晕影）。
 *
 * <p>影子不是一张贴图，而是<b>把本地玩家的模型在跑过的位置重画一遍</b>：
 * 带皮肤、带跑步摆臂、半透明地往后拖一串，8 tick 内淡出。
 * 所以第三人称看自己冲刺时，能明确看出"我刚刚跑过了哪"。
 *
 * <p>只有「时感」开着才留影（服务端同步），平时冲刺不留 —— 这是极速者
 * 开了能力才有的状态，而不是所有人的跑步特效。
 */
final class SpeedAfterimage {
	/** 一 tick 挪这么多格才记一笔。开了时感后走路约 0.3～0.4 格/tick，都会触发。 */
	private static final double MIN_STEP = 0.12D;
	/** 相邻两道残影至少隔这么远，避免叠成一团白雾。 */
	private static final double SPACING = 0.6D;
	/** 一道残影活多少 tick。 */
	private static final int LIFE = 8;
	/** 同时最多留几道。 */
	private static final int MAX_GHOSTS = 14;
	/** 出生不透明度。 */
	private static final float MAX_ALPHA = 0.46F;
	/** 残影的冷白色（ARGB 里的 RGB 部分，贴着皮肤色不染色，只提亮）。 */
	private static final int TINT = 0xE8F3FF;

	private static final List<Ghost> GHOSTS = new ArrayList<>();

	private record Ghost(double x, double y, double z, float bodyYaw, float headYaw, float pitch,
			float limbSwing, float limbSwingAmount, long born, int tint) {
	}

	private static boolean primed;
	private static boolean ghostPrimed;
	private static double lastX;
	private static double lastY;
	private static double lastZ;
	private static double lastGhostX;
	private static double lastGhostY;
	private static double lastGhostZ;
	private static long ticks;

	private SpeedAfterimage() {
	}

	static void tick(Minecraft client) {
		ticks++;
		ClientTimeState.tickPulse();
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			primed = false;
			GHOSTS.clear();
			return;
		}
		if (!primed) {
			prime(player);
			return;
		}
		double stepX = player.getX() - lastX;
		double stepZ = player.getZ() - lastZ;
		double step = Math.sqrt(stepX * stepX + stepZ * stepZ);
		double fromGhost = ghostPrimed
				? Math.sqrt(Math.pow(player.getX() - lastGhostX, 2.0D) + Math.pow(player.getZ() - lastGhostZ, 2.0D))
				: Double.MAX_VALUE;
		// 时缓/加速都没开就不留影：普通玩家冲刺也拖影子会破坏"这能力有代价"的感觉
		if (ClientTimeState.any() && step > MIN_STEP && fromGhost >= SPACING) {
			spawn(player);
		}
		lastX = player.getX();
		lastY = player.getY();
		lastZ = player.getZ();
		GHOSTS.removeIf(ghost -> ticks - ghost.born() > LIFE);
	}

	/** 在指定位置补一道残影（被动闪避用：人已经挪走了，旧位置得留个影子）。 */
	static void spawnAt(Vec3 at) {
		spawnAt(at, TINT);
	}

	/** 指定颜色版本：暗影步用暗紫残影，极速者用冷白。 */
	static void spawnAt(Vec3 at, int tint) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		if (GHOSTS.size() >= MAX_GHOSTS) {
			GHOSTS.remove(0);
		}
		GHOSTS.add(new Ghost(at.x, at.y, at.z, player.yBodyRot, player.yHeadRot, player.getXRot(),
				player.walkAnimation.position(), player.walkAnimation.speed(), ticks, tint));
	}

	private static void spawn(LocalPlayer player) {
		if (GHOSTS.size() >= MAX_GHOSTS) {
			GHOSTS.remove(0);
		}
		GHOSTS.add(new Ghost(player.getX(), player.getY(), player.getZ(),
				player.yBodyRot, player.yHeadRot, player.getXRot(),
				player.walkAnimation.position(), player.walkAnimation.speed(), ticks, TINT));
		lastGhostX = player.getX();
		lastGhostY = player.getY();
		lastGhostZ = player.getZ();
		ghostPrimed = true;
	}

	/**
	 * 半透明重画本地玩家：直接借原版 {@link EntityRenderDispatcher}，
	 * 尺寸、行走姿势、皮肤和玩家本体完全一致；着色器颜色乘上透明度即可。
	 *
	 * <p>每画完一道就冲刷一次缓冲 —— 颜色调制器是着色器全局状态，
	 * 不立刻画掉的话，等最后统一冲刷时透明度已经恢复成 1 了。
	 */
	static void render(WorldRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (GHOSTS.isEmpty() || player == null || context.consumers() == null || context.world() == null) {
			return;
		}
		// 第一人称时相机就在角色身体里，残影只会糊在镜头上 —— 不画
		if (client.options.getCameraType().isFirstPerson()) {
			return;
		}
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		PoseStack pose = context.matrixStack();
		Vec3 camera = context.camera().getPosition();
		float delta = client.getTimer().getGameTimeDeltaPartialTick(true);
		// 影子不该有影子；原版这层没有 getter，画完恢复默认值
		dispatcher.setRenderShadow(false);
		try {
			for (Ghost ghost : GHOSTS) {
				float age = ((float) (ticks - ghost.born()) + delta) / LIFE;
				if (age >= 1.0F) {
					continue;
				}
				int tint = ghost.tint();
				RenderSystem.setShaderColor(
						((tint >> 16) & 0xFF) / 255.0F,
						((tint >> 8) & 0xFF) / 255.0F,
						(tint & 0xFF) / 255.0F,
						MAX_ALPHA * (1.0F - age));
				pose.pushPose();
				dispatcher.render(player, ghost.x() - camera.x, ghost.y() - camera.y, ghost.z() - camera.z,
						ghost.bodyYaw(), delta, pose, context.consumers(), LightTexture.pack(15, 15));
				pose.popPose();
				if (context.consumers() instanceof MultiBufferSource.BufferSource source) {
					source.endBatch();
				}
			}
		} finally {
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			dispatcher.setRenderShadow(true);
		}
	}

	private static void prime(LocalPlayer player) {
		primed = true;
		lastX = player.getX();
		lastY = player.getY();
		lastZ = player.getZ();
	}

	static void clear() {
		primed = false;
		ghostPrimed = false;
		GHOSTS.clear();
	}
}
