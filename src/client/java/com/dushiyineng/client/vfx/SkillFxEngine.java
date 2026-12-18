package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * 技能特效引擎。收服务端的表现事件，按技能配方生成特效，每帧画一次。
 *
 * <p>为什么自己画而不用原版粒子：原版粒子只有"面向镜头的小方片"一种形状，也只支持普通透明混合。
 * 冲击环要有朝向、拖尾要沿速度拉长、发光体要加法混合（叠在一起会更亮）—— 这些原版粒子都做不了。
 * 这里用一张批次画完所有特效：贴图相同的合成一次绘制，整帧通常只有个位数的 draw call。
 *
 * <p>画在半透明地形之后：这样水幕、玻璃会正确挡在特效前面。
 * 坐标与原版地形、粒子一样用相机相对值，顶点格式借原版粒子的那套（位置/uv/颜色/光照），
 * 所以烟尘能吃到光照贴图，在暗处会变暗，而发光体不受影响。
 */
public final class SkillFxEngine {
	/** 同时在场的特效上限。超出时淘汰最老的，保证再密集的战斗也不会无限堆积。 */
	private static final int MAX_EFFECTS = 480;
	/** 超出这个距离的特效不画。 */
	private static final double CULL_DISTANCE_SQR = 96.0 * 96.0;

	private static final List<Effect> EFFECTS = new ArrayList<>();
	/** tick 过程中生成的特效先排队：ScheduledFx 在 tick 里 add，不能直接改正在遍历的列表。 */
	private static final List<Effect> PENDING = new ArrayList<>();
	private static final List<Effect> TRANSPARENT = new ArrayList<>();
	private static final List<Effect> ADDITIVE = new ArrayList<>();
	private static final Comparator<Effect> TEXTURE_ORDER = Comparator.comparing(Effect::texture);

	/**
	 * 排查用慢放：环境变量 {@code DSH_VFX_SLOW=N} 让特效每 N 个客户端 tick 才推进一次。
	 * 特效动辄只有两三 tick，正常速度下肉眼和截图都来不及看它中间长什么样。
	 */
	/** 排查用慢放的当前倍率。可被 {@code /dshvfx slow} 在运行时改。 */
	private static int slowMotion = slowMotion();
	private static long slowTicks;

	private static int failedEffects;
	/** 排查用：环境变量 {@code DSH_VFX_DEBUG} 存在时，每 20 帧打一行场上特效统计。 */
	private static final boolean DEBUG = System.getenv("DSH_VFX_DEBUG") != null;
	private static int debugFrames;

	private SkillFxEngine() {
	}

	private static int slowMotion() {
		String raw = System.getenv("DSH_VFX_SLOW");
		if (raw == null) {
			return 1;
		}
		try {
			return Mth.clamp(Integer.parseInt(raw.trim()), 1, 200);
		} catch (NumberFormatException exception) {
			return 1;
		}
	}

	/** 运行时改慢放倍率（1 为正常速度）。只影响特效推进，不影响世界 tick。 */
	public static void setSlowMotion(int factor) {
		slowMotion = Mth.clamp(factor, 1, 20);
		// 改倍率时把相位清零，免得旧计数让新倍率前半秒不动
		slowTicks = 0;
	}

	/** 验收台用：不经过网络，直接把一条表现事件交给配方库。 */
	public static void preview(DshNetworking.SkillFxPayload payload) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}
		SkillFxLibrary.play(client.level, payload, client.player);
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(DshNetworking.SkillFxPayload.TYPE, (payload, context) ->
				context.client().execute(() -> handle(payload)));
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
		WorldRenderEvents.AFTER_TRANSLUCENT.register(SkillFxEngine::render);
		// 残影是玩家模型，走实体渲染阶段，和贴图特效不是一批
		WorldRenderEvents.AFTER_ENTITIES.register(SpeedAfterimage::render);
		SpatialWarpFx.init();
		ScreenGlitchFx.init();
		ScreenBloomFx.init();
		ScreenGradeFx.init();
		ScreenImpactFx.init();
		ScreenHitFrameFx.init();
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
	}

	/** 当前在场的特效数。排查"特效没出来/太多"时用。 */
	public static int activeCount() {
		return EFFECTS.size() + PENDING.size();
	}

	static void add(Effect effect) {
		PENDING.add(effect);
	}

	private static void flushPending() {
		if (PENDING.isEmpty()) {
			return;
		}
		EFFECTS.addAll(PENDING);
		PENDING.clear();
		while (EFFECTS.size() > MAX_EFFECTS) {
			EFFECTS.remove(0);
		}
	}

	/** 离开世界：所有正在播的特效、震动、闪光一并清掉。 */
	public static void clear() {
		EFFECTS.clear();
		PENDING.clear();
		CameraShake.clear();
		ScreenFlash.clear();
		ScreenHitFrameFx.clear();
		SpeedAfterimage.clear();
		FovPunch.clear();
		ComboHeat.clear();
		VfxLab.clear();
		com.dushiyineng.client.state.ClientVectorFieldState.clear();
	}

	private static void handle(DshNetworking.SkillFxPayload payload) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}
		// 极速系的招式自带残影余韵：开关没开也拖一小段，才像"速度本身"而不像 buff
		if (client.player.getId() == payload.entityId()
				&& payload.skill().getPath().startsWith("speedster_")) {
			// 时停要覆盖整段冻结时长，普通招式只续一小段
			int pulse = payload.kind() == DshNetworking.SkillFxPayload.STOP
					? Math.max(16, (int) payload.power() + 2)
					: 16;
			com.dushiyineng.client.state.ClientTimeState.pulse(pulse);
		}
		SkillFxLibrary.play(client.level, payload, client.player);
	}

	private static void tick(Minecraft client) {
		CameraShake.tick();
		ScreenFlash.tick();
		FovPunch.tick();
		VfxLab.tick(client);
		if (client.level != null) {
			ComboHeat.tick(client.level.getGameTime());
		}
		VfxCapture.tick(client);
		SpeedAfterimage.tick(client);
		if (slowMotion > 1 && slowTicks++ % slowMotion != 0) {
			return;
		}
		if (client.level == null) {
			EFFECTS.clear();
			PENDING.clear();
			return;
		}
		// 等离子体：按住 R（ChargeController）蓄力时在头顶聚核心，随蓄力比例长大。
		PlasmaChargeFx.tick(client);
		flushPending();
		Iterator<Effect> iterator = EFFECTS.iterator();
		while (iterator.hasNext()) {
			Effect effect = iterator.next();
			effect.tick(client.level);
			if (effect.dead) {
				iterator.remove();
			}
		}
		// 子特效（ScheduledFx/Timeline 层）在 tick 里排队，下一 tick 才加入并推进；
		// 这样绝不会在遍历 EFFECTS 的过程中改它。
		flushPending();
	}

	private static void render(WorldRenderContext context) {
		if (EFFECTS.isEmpty()) {
			return;
		}
		ClientLevel level = context.world();
		if (level == null) {
			return;
		}
		Camera camera = context.camera();
		Frame frame = new Frame(camera);
		float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(true);

		TRANSPARENT.clear();
		ADDITIVE.clear();
		for (Effect effect : EFFECTS) {
			double dx = effect.x - frame.camX;
			double dy = effect.y - frame.camY;
			double dz = effect.z - frame.camZ;
			if (dx * dx + dy * dy + dz * dz > CULL_DISTANCE_SQR) {
				continue;
			}
			(effect.additive() ? ADDITIVE : TRANSPARENT).add(effect);
		}
		// 普通透明混合有前后遮挡关系：贴图相同的挨在一起合批，同贴图内从远到近
		TRANSPARENT.sort((a, b) -> {
			int texture = a.texture().compareTo(b.texture());
			return texture != 0 ? texture : Double.compare(distanceSqr(b, frame), distanceSqr(a, frame));
		});
		ADDITIVE.sort(TEXTURE_ORDER);
		if (DEBUG && ++debugFrames % 20 == 0) {
			logState(frame);
		}

		LightTexture lightTexture = context.gameRenderer().lightTexture();
		RenderSystem.setShader(GameRenderer::getParticleShader);
		lightTexture.turnOnLightLayer();
		RenderSystem.enableDepthTest();
		// 只测深度不写深度：特效之间不互相遮挡，加法叠加才成立
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();

		RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA,
				SourceFactor.ONE, DestFactor.ZERO);
		draw(TRANSPARENT, frame, partialTick);
		RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE,
				SourceFactor.ONE, DestFactor.ONE);
		draw(ADDITIVE, frame, partialTick);

		lightTexture.turnOffLightLayer();
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
	}

	private static double distanceSqr(Effect effect, Frame frame) {
		double dx = effect.x - frame.camX;
		double dy = effect.y - frame.camY;
		double dz = effect.z - frame.camZ;
		return dx * dx + dy * dy + dz * dz;
	}

	/** 排查用统计：两批各多少、第一个的贴图/光照/位置。 */
	private static void logState(Frame frame) {
		Dushiyineng.LOGGER.info("[vfx] 场上 {} 个（透明 {}，加法 {}）",
				EFFECTS.size(), TRANSPARENT.size(), ADDITIVE.size());
		logSample("透明", TRANSPARENT.isEmpty() ? null : TRANSPARENT.get(0));
		logSample("加法", ADDITIVE.isEmpty() ? null : ADDITIVE.get(0));
	}

	private static void logSample(String pass, @Nullable Effect effect) {
		if (effect == null) {
			return;
		}
		Dushiyineng.LOGGER.info("[vfx] {}批首个 {} {} 光照={} 位置=({}, {}, {})", pass,
				effect.getClass().getSimpleName(), effect.texture(), Integer.toHexString(effect.light),
				(int) effect.x, (int) effect.y, (int) effect.z);
	}

	/** 按顺序写入；贴图一变就先把上一批画掉。 */
	private static void draw(List<Effect> effects, Frame frame, float partialTick) {
		ResourceLocation bound = null;
		BufferBuilder buffer = null;
		for (Effect effect : effects) {
			if (buffer == null || !effect.texture().equals(bound)) {
				buffer = flush(buffer);
				bound = effect.texture();
				RenderSystem.setShaderTexture(0, bound);
				buffer = begin();
			}
			if (!writeSafely(effect, buffer, frame, partialTick)) {
				// 这一批里可能留着半个顶点：整批丢掉重开，不能带着它去上传
				discard(buffer);
				buffer = begin();
			}
		}
		flush(buffer);
	}

	private static BufferBuilder begin() {
		return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
	}

	/**
	 * 单个特效写坏了不能连累整帧 —— 世界渲染里抛异常会把玩家直接踢回桌面。
	 * 出错的那一个当场丢弃，日志只打前几次，避免刷屏。
	 *
	 * @return 是否完整写入
	 */
	private static boolean writeSafely(Effect effect, BufferBuilder buffer, Frame frame, float partialTick) {
		try {
			effect.write(buffer, frame, partialTick);
			return true;
		} catch (RuntimeException exception) {
			effect.dead = true;
			if (failedEffects++ < 5) {
				Dushiyineng.LOGGER.warn("[vfx] 特效 {} 写顶点失败，已丢弃",
						effect.getClass().getSimpleName(), exception);
			}
			return false;
		}
	}

	@Nullable
	private static BufferBuilder flush(@Nullable BufferBuilder buffer) {
		if (buffer == null) {
			return null;
		}
		MeshData mesh = buffer.build();
		if (mesh != null) {
			BufferUploader.drawWithShader(mesh);
		}
		return null;
	}

	/** 结束当前批次但不画。 */
	private static void discard(BufferBuilder buffer) {
		try {
			MeshData mesh = buffer.build();
			if (mesh != null) {
				mesh.close();
			}
		} catch (RuntimeException ignored) {
			// 批次本身已经不完整，丢弃失败也没有别的补救办法
		}
	}
}
