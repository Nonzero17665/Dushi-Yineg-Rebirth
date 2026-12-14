package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 渲染模型声明。
 *
 * <p>{@code player} 走原版玩家模型 + 皮肤；{@code gecko} 走 GeckoLib 特殊 NPC。
 * 两者是不同的实体类型，不能运行时互换 —— 数据里的 type 只决定生成时选哪一个。
 */
public record NpcModel(String type, String model, String texture, String animation, double scale) {
	public static final NpcModel PLAYER = new NpcModel("player", "", "", "", 0.9);

	public static final Codec<NpcModel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("type", "player").forGetter(NpcModel::type),
			Codec.STRING.optionalFieldOf("model", "").forGetter(NpcModel::model),
			Codec.STRING.optionalFieldOf("texture", "").forGetter(NpcModel::texture),
			Codec.STRING.optionalFieldOf("animation", "").forGetter(NpcModel::animation),
			Codec.doubleRange(0.5, 2.0).optionalFieldOf("scale", 0.9).forGetter(NpcModel::scale)
	).apply(instance, NpcModel::new));

	public NpcModel {
		type = type == null || type.isBlank() ? "player" : type.trim();
		model = model == null ? "" : model.trim();
		texture = texture == null ? "" : texture.trim();
		animation = animation == null ? "" : animation.trim();
		if (!"player".equals(type) && !"gecko".equals(type)) {
			throw new IllegalArgumentException("NpcModel.type 只能是 player/gecko：" + type);
		}
	}

	public boolean gecko() {
		return "gecko".equals(type);
	}

	public String modelOr(String fallback) {
		return model.isBlank() ? fallback : model;
	}

	public String textureOr(String fallback) {
		return texture.isBlank() ? fallback : texture;
	}

	public String animationOr(String fallback) {
		return animation.isBlank() ? fallback : animation;
	}
}
