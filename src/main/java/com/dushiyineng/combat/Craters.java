package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 技能破坏地形。
 *
 * <p>不用原版 {@code Level.explode}：爆炸会额外结算一次实体伤害（和技能命中重复）、
 * 强制掉落方块、还能点燃。这里自己按形状挖：想掉就掉、想跳过什么就跳过什么、
 * 每次上限固定，服务器不会被一发终结技拖住。
 *
 * <p>粒子与音效直接用 {@link ServerLevel#destroyBlock} 自带的（原版碎块粒子 + 破坏音），
 * 客户端再按 {@link SkillFxBroadcast#crater} 报过来的坑位补扬尘、碎石和裂坑贴片。
 */
public final class Craters {
	/** 服务器开关：关掉之后技能照打，只是不挖方块。 */
	public static final GameRules.Key<GameRules.BooleanValue> SKILL_GRIEFING =
			GameRuleRegistry.register("dushiyinengSkillGriefing", GameRules.Category.MISC,
					GameRuleFactory.createBooleanRule(true));

	private static final TagKey<Block> BLAST_PROOF =
			TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "blast_proof"));

	/** 单次破坏的方块上限。大坑也炸不穿服务器。 */
	private static final int MAX_BLOCKS = 800;

	private Craters() {
	}

	/** 主入口调用一次：把 {@link #SKILL_GRIEFING} 所在类的静态初始化提前跑掉，gamerule 才会进规则表。 */
	public static void init() {
	}

	/**
	 * 按 {@code spec} 挖一个坑。
	 *
	 * @return 破坏的方块数（自测与日志用）
	 */
	public static int carve(ServerLevel level, Vec3 center, SkillDestruction spec) {
		if (!spec.active()) {
			return 0;
		}
		if (!level.getGameRules().getBoolean(SKILL_GRIEFING)) {
			return 0;
		}
		BlockPos origin = BlockPos.containing(center);
		int radius = (int) Math.ceil(spec.radius());
		int destroyed = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -radius; dy <= radius; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (!inside(spec, dx, dy, dz)) {
						continue;
					}
					pos.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
					if (tryBreak(level, pos, spec)) {
						destroyed++;
						if (destroyed >= MAX_BLOCKS) {
							return destroyed;
						}
					}
				}
			}
		}
		return destroyed;
	}

	/** 形状判定：球形看三轴距离，柱形只看水平距离且不许挖太高。 */
	private static boolean inside(SkillDestruction spec, int dx, int dy, int dz) {
		double horizontal = dx * dx + dz * dz;
		double radius = spec.radius();
		if (spec.shape() == SkillDestruction.Shape.CYLINDER) {
			return horizontal <= radius * radius && Math.abs(dy) <= 2;
		}
		return horizontal + (double) dy * dy <= radius * radius;
	}

	private static boolean tryBreak(ServerLevel level, BlockPos pos, SkillDestruction spec) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.is(BLAST_PROOF)) {
			return false;
		}
		if (!state.getFluidState().isEmpty()) {
			return false;
		}
		// 方块实体（箱子、刷怪笼）不碰：破坏它们会掉战利品、触发逻辑，和"打碎地面"不是一回事
		if (state.hasBlockEntity()) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		// 负数 = 不可破坏（基岩）；超过上限 = 这一招打不穿
		if (hardness < 0.0F || hardness > spec.hardness()) {
			return false;
		}
		return level.destroyBlock(pos, spec.drops());
	}
}
