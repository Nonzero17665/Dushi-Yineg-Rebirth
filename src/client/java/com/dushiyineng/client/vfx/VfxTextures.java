package com.dushiyineng.client.vfx;

import com.dushiyineng.Dushiyineng;
import net.minecraft.resources.ResourceLocation;

/** 技能特效用的独立贴图。走 TextureManager 按需加载，不进粒子贴图集。 */
final class VfxTextures {
	/** 柔光晕：闪光核心、聚气、火星本体。 */
	static final ResourceLocation SOFT_GLOW = id("textures/vfx/soft_glow.png");
	/** 带噪点的烟团：尘、碎屑扬起的灰。 */
	static final ResourceLocation SMOKE = id("textures/vfx/smoke.png");
	/** 冲击环的横截面：内软外利。 */
	static final ResourceLocation RING = id("textures/vfx/ring_strip.png");
	/** 两端收尖的光条：拖尾、气流线。 */
	static final ResourceLocation STREAK = id("textures/vfx/streak.png");
	/** 地面裂纹。 */
	static final ResourceLocation CRACK = id("textures/vfx/crack.png");
	/** 六边甲片。 */
	static final ResourceLocation SHIELD = id("textures/vfx/shield.png");
	/** 弧形刀光。 */
	static final ResourceLocation SLASH = id("textures/vfx/slash.png");
	/** 挥击抹痕：头亮尾淡的弧带，跟着滚转角在镜头平面里扫过去。 */
	static final ResourceLocation SWING_SMEAR = id("textures/vfx/swing_smear.png");
	/** 星芒闪光：命中瞬间的那一下。 */
	static final ResourceLocation FLASH = id("textures/vfx/flash.png");
	/** 空间系的玻璃碎片。 */
	static final ResourceLocation GLASS = id("textures/vfx/glass_shard.png");
	/** 空间斩的薄刃斩痕。 */
	static final ResourceLocation SPACE_SLASH = id("textures/vfx/space_slash.png");
	/** 4×4 逐帧序列：电弧、空间裂缝、气旋、重力核心。 */
	static final ResourceLocation ELECTRIC_SHEET = id("textures/vfx/electric_sheet.png");
	static final ResourceLocation SPACE_SHEET = id("textures/vfx/space_sheet.png");
	static final ResourceLocation GALE_SHEET = id("textures/vfx/gale_sheet.png");
	static final ResourceLocation GRAVITY_SHEET = id("textures/vfx/gravity_sheet.png");
	/** 暗影：五股旋转的烟尾与压暗的核心。 */
	static final ResourceLocation SHADOW_SHEET = id("textures/vfx/shadow_sheet.png");
	/** 极速：从中心抽出的径向速度线，随帧旋转。 */
	static final ResourceLocation SPEED_SHEET = id("textures/vfx/speed_sheet.png");
	/** 共振：被声压压扁的同心环。 */
	static final ResourceLocation SONIC_SHEET = id("textures/vfx/sonic_sheet.png");
	/** 每把技能的个人符文/印记；运行时按技能 hash 选一种并染色。 */
	static final ResourceLocation SIGIL_A = id("textures/vfx/sigil_a.png");
	static final ResourceLocation SIGIL_B = id("textures/vfx/sigil_b.png");
	static final ResourceLocation SIGIL_C = id("textures/vfx/sigil_c.png");
	static final ResourceLocation SIGIL_D = id("textures/vfx/sigil_d.png");
	/** 矢量操作 v4：等离子体的白热 -> 冰蓝 -> 紫电离光球。 */
	static final ResourceLocation PLASMA_CORE = id("textures/vfx/plasma_core.png");
	/** 矢量操作 v4：黑翼的炭黑羽刃（赤红羽缘、白热羽脊，非叠加）。 */
	static final ResourceLocation VECTOR_WING = id("textures/vfx/vector_wing.png");
	/** 矢量操作 v4：矢量冲击的云雾风眼（同心云环 + 螺旋风带，中间留空）。 */
	static final ResourceLocation VECTOR_FUNNEL = id("textures/vfx/vector_funnel.png");
	/** 矢量操作 v4：矢量反射阵的六边晶格环。 */
	static final ResourceLocation VECTOR_LATTICE = id("textures/vfx/vector_lattice.png");

	private VfxTextures() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}
}
