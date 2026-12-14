package com.dushiyineng.npc.skin;

/**
 * Mojang profile 里解析出来的皮肤属性。value/signature 原样下发给客户端，
 * 客户端交给 SkinManager 解码；服务端不下载 PNG。
 */
public record ResolvedSkin(String value, String signature, boolean slim) {
}
