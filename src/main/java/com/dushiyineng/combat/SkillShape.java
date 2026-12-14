package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 命中形状。
 *
 * <p>距离不能只靠扇形判定 —— 8 格的距离下扇形会漏判侧面与贴脸目标。
 * 这里用有朝向的长方体（OBB），尺寸随距离缩放，旋身类技能（角度 ≥ 180）自动放大横向。
 */
public enum SkillShape implements StringRepresentable {
	/** 前向长条：突刺、直拳、冲击波。 */
	FORWARD_BOX("forward_box"),
	/** 水平横扫：横向范围大，纵深薄。 */
	HORIZONTAL_PLANE("horizontal_plane"),
	/** 垂直劈砍：纵深中等，上下范围大。 */
	VERTICAL_PLANE("vertical_plane"),
	/** 细长直线：空间斩/贯穿射线，横向很窄、纵深拉满。 */
	LINE("line");

	public static final Codec<SkillShape> CODEC = StringRepresentable.fromEnum(SkillShape::values);

	private final String name;

	SkillShape(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
