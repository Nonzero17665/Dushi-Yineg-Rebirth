package com.dushiyineng.client.npc;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.DshNpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * 用原版玩家模型渲染城市 NPC。
 *
 * <p>玩家模型本身自带行走/转头动画，皮肤也是标准 64×64 玩家皮肤格式；
 * 对“都市里的人”来说，这比每个 NPC 建一套 GeckoLib 骨骼便宜得多，也更容易扩内容。
 * 特殊角色（制服怪人、E~S 人形敌人）以后用独立实体类型 + GeoEntityRenderer，
 * 不在这个 renderer 里混模型。
 */
public class DshNpcRenderer extends MobRenderer<DshNpcEntity, PlayerModel<DshNpcEntity>> {
	private static final ResourceLocation DEFAULT_SKIN =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "textures/npc/default.png");

	private final PlayerModel<DshNpcEntity> wideModel;
	private final PlayerModel<DshNpcEntity> slimModel;

	public DshNpcRenderer(EntityRendererProvider.Context context) {
		super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
		this.wideModel = this.model;
		this.slimModel = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
	}

	@Override
	public void render(DshNpcEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
			MultiBufferSource buffer, int packedLight) {
		// 同一个实体类型支持普通/纤细两种手臂；模型只差 1 像素宽度，切换成本很低。
		this.model = entity.slim() ? this.slimModel : this.wideModel;
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}

	@Override
	public ResourceLocation getTextureLocation(DshNpcEntity entity) {
		ResourceLocation texture = ClientNpcSkins.textureFor(entity);
		return texture == null ? DEFAULT_SKIN : texture;
	}
}
