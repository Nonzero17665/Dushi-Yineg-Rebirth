package com.dushiyineng.npc.skin;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcSkin;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 玩家名/UUID → 正版皮肤属性。
 *
 * <p>只用 Mojang 的公开 profile 接口，异步执行、内存/磁盘缓存、失败负缓存；
 * 服务器线程永远不等待 HTTP。离线服务器或 Mojang 限流时，调用方保留内置回退纹理。
 *
 * <p>网络结果是 GameProfile 的 textures property（value/signature），不是 PNG。
 * 真正的皮肤下载和解码在客户端 SkinManager 完成，避免服务端传大图、也避免重复下载。
 */
public final class SkinResolver {
	private static final Gson GSON = new GsonBuilder().create();
	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(8))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();
	private static final Path CACHE_FILE = FabricLoader.getInstance().getConfigDir()
			.resolve("dushiyineng_skins.json");
	private static final Map<String, ResolvedSkin> CACHE = new ConcurrentHashMap<>();
	private static final Map<String, CompletableFuture<ResolvedSkin>> IN_FLIGHT =
			new ConcurrentHashMap<>();
	private static boolean loaded;

	private SkinResolver() {
	}

	public static void init() {
		loadCache();
	}

	/** 实体应用定义时调用；没有 player/uuid 时什么也不做。 */
	public static void resolve(DshNpcEntity entity, NpcSkin skin) {
		if (skin == null || !skin.hasPlayerSkin() || entity.level().isClientSide) {
			return;
		}
		String key = key(skin);
		ResolvedSkin cached = CACHE.get(key);
		if (cached != null) {
			entity.getServer().execute(() -> entity.applyResolvedSkin(cached));
			return;
		}
		CompletableFuture<ResolvedSkin> future = IN_FLIGHT.get(key);
		if (future == null) {
			future = CompletableFuture.supplyAsync(() -> fetch(skin))
					.orTimeout(20, TimeUnit.SECONDS)
					.exceptionally(error -> {
						Dushiyineng.LOGGER.warn("[skin] 解析失败 {}：{}", key, error.getMessage());
						return null;
					});
			IN_FLIGHT.put(key, future);
			future.thenAccept(result -> {
				IN_FLIGHT.remove(key);
				if (result == null) {
					return;
				}
				CACHE.put(key, result);
				saveCache();
				if (entity.getServer() != null && !entity.isRemoved()) {
					entity.getServer().execute(() -> entity.applyResolvedSkin(result));
				}
			});
		} else {
			future.thenAccept(result -> {
				if (result != null && entity.getServer() != null && !entity.isRemoved()) {
					entity.getServer().execute(() -> entity.applyResolvedSkin(result));
				}
			});
		}
	}

	private static ResolvedSkin fetch(NpcSkin skin) {
		String profileUuid = skin.uuid();
		if (profileUuid.isBlank() && !skin.player().isBlank()) {
			String encodedName = URLEncoder.encode(skin.player(), StandardCharsets.UTF_8);
			JsonObject profile = getJson("https://api.mojang.com/users/profiles/minecraft/" + encodedName);
			if (profile == null || !profile.has("id")) {
				return null;
			}
			profileUuid = profile.get("id").getAsString();
		}
		if (profileUuid.isBlank()) {
			return null;
		}
		JsonObject profile = getJson("https://sessionserver.mojang.com/session/minecraft/profile/"
				+ URLEncoder.encode(profileUuid, StandardCharsets.UTF_8));
		if (profile == null || !profile.has("properties")) {
			return null;
		}
		for (var element : profile.getAsJsonArray("properties")) {
			JsonObject property = element.getAsJsonObject();
			if (!"textures".equals(property.get("name").getAsString())) {
				continue;
			}
			String value = property.get("value").getAsString();
			String signature = property.has("signature") ? property.get("signature").getAsString() : "";
			return new ResolvedSkin(value, signature, isSlim(value));
		}
		return null;
	}

	private static JsonObject getJson(String url) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
					.timeout(Duration.ofSeconds(10))
					.header("User-Agent", "dushiyineng/0.1 (NPC skin resolver)")
					.GET()
					.build();
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200 || response.body() == null || response.body().isBlank()) {
				return null;
			}
			return JsonParser.parseString(response.body()).getAsJsonObject();
		} catch (Exception exception) {
			Dushiyineng.LOGGER.debug("[skin] 请求失败 {}：{}", url, exception.getMessage());
			return null;
		}
	}

	private static boolean isSlim(String textureValue) {
		try {
			String json = new String(Base64.getDecoder().decode(textureValue), StandardCharsets.UTF_8);
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			JsonObject skin = root.getAsJsonObject("textures").getAsJsonObject("SKIN");
			if (skin != null && skin.has("metadata")) {
				JsonObject metadata = skin.getAsJsonObject("metadata");
				return metadata.has("model") && "slim".equals(metadata.get("model").getAsString());
			}
		} catch (Exception ignored) {
			// 坏纹理不影响主流程，按普通手臂渲染。
		}
		return false;
	}

	private static String key(NpcSkin skin) {
		return skin.uuid().isBlank() ? skin.player().toLowerCase() : "uuid:" + skin.uuid();
	}

	private static void loadCache() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			if (!Files.exists(CACHE_FILE)) {
				return;
			}
			JsonObject root = JsonParser.parseString(Files.readString(CACHE_FILE, StandardCharsets.UTF_8))
					.getAsJsonObject();
			for (var entry : root.entrySet()) {
				JsonObject value = entry.getValue().getAsJsonObject();
				CACHE.put(entry.getKey(), new ResolvedSkin(
						value.get("value").getAsString(),
						value.has("signature") ? value.get("signature").getAsString() : "",
						value.has("slim") && value.get("slim").getAsBoolean()));
			}
			Dushiyineng.LOGGER.info("[skin] 皮肤缓存加载 {} 条", CACHE.size());
		} catch (Exception exception) {
			Dushiyineng.LOGGER.warn("[skin] 皮肤缓存读取失败：{}", exception.getMessage());
		}
	}

	private static synchronized void saveCache() {
		try {
			Files.createDirectories(CACHE_FILE.getParent());
			JsonObject root = new JsonObject();
			for (var entry : CACHE.entrySet()) {
				JsonObject value = new JsonObject();
				value.addProperty("value", entry.getValue().value());
				value.addProperty("signature", entry.getValue().signature());
				value.addProperty("slim", entry.getValue().slim());
				root.add(entry.getKey(), value);
			}
			Files.writeString(CACHE_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
		} catch (Exception exception) {
			Dushiyineng.LOGGER.warn("[skin] 皮肤缓存写入失败：{}", exception.getMessage());
		}
	}
}
