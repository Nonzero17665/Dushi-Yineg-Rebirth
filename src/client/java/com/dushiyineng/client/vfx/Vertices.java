package com.dushiyineng.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;

/**
 * 顶点写入。格式固定为原版粒子的 {@code POSITION_TEX_COLOR_LMAP}，
 * 所以必须按 位置 → uv → 颜色 → 光照 的顺序写，顺序错了 BufferBuilder 会直接抛异常。
 */
final class Vertices {
	private Vertices() {
	}

	static void put(BufferBuilder buffer, Frame frame, double x, double y, double z,
			float u, float v, float r, float g, float b, float a, int light) {
		buffer.addVertex((float) (x - frame.camX), (float) (y - frame.camY), (float) (z - frame.camZ))
				.setUv(u, v)
				.setColor(r, g, b, a)
				.setLight(light);
	}
}
