package com.dushiyineng.client.npc;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshNpcEntity;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端正版皮肤缓存。
 *
 * <p>服务端只下发 textures value/signature；这里构造成 GameProfile 交给 SkinManager，
 * 由原版完成皮肤下载和缓存。网络失败时按 fallback 纹理渲染，不阻塞世界。
 */
public final class ClientNpcSkins {
	private static final ResourceLocation DEFAULT_SKIN =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "textures/npc/default.png");
	private static final Map<Integer, SkinData> SKINS = new ConcurrentHashMap<>();

	private ClientNpcSkins() {
	}

	public static void apply(DshNetworking.NpcSkinPayload payload) {
		SKINS.put(payload.entityId(), new SkinData(payload.value(), payload.signature(),
				payload.slim(), payload.fallback()));
	}

	public static ResourceLocation textureFor(DshNpcEntity entity) {
		SkinData data = SKINS.get(entity.getId());
		if (data != null) {
			ResourceLocation resolved = resolve(data);
			if (resolved != null) {
				return resolved;
			}
			return parse(data.fallback());
		}
		return parse(entity.skinTexture());
	}

	@Nullable
	private static ResourceLocation resolve(SkinData data) {
		if (data.value() == null || data.value().isBlank()) {
			return null;
		}
		try {
			GameProfile profile = new GameProfile(
					UUID.nameUUIDFromBytes(data.value().getBytes(StandardCharsets.UTF_8)), "npc");
			profile.getProperties().put("textures", new Property("textures",
					data.value(), data.signature() == null ? "" : data.signature()));
			PlayerSkin skin = Minecraft.getInstance().getSkinManager().getInsecureSkin(profile);
			return skin == null ? null : skin.texture();
		} catch (Exception exception) {
			return null;
		}
	}

	private static ResourceLocation parse(String value) {
		ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value);
		return id == null ? DEFAULT_SKIN : id;
	}

	public static void clear() {
		SKINS.clear();
	}

	private record SkinData(String value, String signature, boolean slim, String fallback) {
	}
}
