package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 玩家模型皮肤来源。
 *
 * <p>优先级：内置 texture > 正版 uuid > 正版 player 名 > fallback。
 * 正版皮肤由服务端异步解析并缓存；失败不阻塞实体生成，直接使用回退纹理。
 */
public record NpcSkin(String texture, boolean slim, String player, String uuid, String fallback) {
	public static final NpcSkin EMPTY = new NpcSkin("", false, "", "", "");

	public static final Codec<NpcSkin> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("texture", "").forGetter(NpcSkin::texture),
			Codec.BOOL.optionalFieldOf("slim", false).forGetter(NpcSkin::slim),
			Codec.STRING.optionalFieldOf("player", "").forGetter(NpcSkin::player),
			Codec.STRING.optionalFieldOf("uuid", "").forGetter(NpcSkin::uuid),
			Codec.STRING.optionalFieldOf("fallback", "").forGetter(NpcSkin::fallback)
	).apply(instance, NpcSkin::new));

	public NpcSkin {
		texture = texture == null ? "" : texture.trim();
		player = player == null ? "" : player.trim();
		uuid = uuid == null ? "" : uuid.trim();
		fallback = fallback == null ? "" : fallback.trim();
	}

	public boolean hasTexture() {
		return !texture.isBlank();
	}

	public boolean hasPlayerSkin() {
		return !player.isBlank() || !uuid.isBlank();
	}

	/** 正版皮肤没有解析出来时客户端/服务端用的纹理。 */
	public String fallbackTexture() {
		if (!fallback.isBlank()) {
			return fallback;
		}
		if (!texture.isBlank()) {
			return texture;
		}
		return "dushiyineng:textures/npc/default.png";
	}
}
