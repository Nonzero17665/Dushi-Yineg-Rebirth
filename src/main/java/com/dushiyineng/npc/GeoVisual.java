package com.dushiyineng.npc;

/**
 * GeckoLib 实体共用的视觉路径接口。服务端把路径同步到实体，客户端模型按实体读取。
 */
public interface GeoVisual {
	String geoModelPath();

	String geoTexturePath();

	String geoAnimationPath();

	double geoScale();
}
