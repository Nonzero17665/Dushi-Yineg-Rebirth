package com.dushiyineng.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 能力树的静态内容表。每个能力一棵树：起始技能免费、评定解锁的主动技能用 DP 学习，
 * 另有 3 个被动与 2 选 1 的 Capstone。
 *
 * <p>树结构从 {@link AbilityType} 的 skills/unlocks 自动生成，新增数据包技能会自动出现；
 * 被动/Capstone 目前集中在这里，后续可以无痛迁到 data/ability_tree 的 JSON。
 */
public final class DevelopmentTree {
	public static final String PAGE_ABILITY = "ability";
	public static final String PAGE_COMMON = "common";

	public record Modifier(String type, float value) {
	}

	public record Node(String id, String kind, String skill, String name, String desc,
			int tier, float x, float y, int cost, boolean free, List<String> requires,
			@Nullable String group, List<Modifier> modifiers, String page) {
		public boolean isActive() {
			return "active".equals(kind);
		}

		public boolean isPassive() {
			return "passive".equals(kind) || "capstone".equals(kind);
		}

		public boolean isCommon() {
			return PAGE_COMMON.equals(page);
		}
	}

	public record Tree(ResourceLocation abilityId, List<Node> nodes) {
		@Nullable
		public Node node(String id) {
			for (Node node : nodes) {
				if (node.id().equals(id)) {
					return node;
				}
			}
			return null;
		}
	}

	private record Def(String suffix, String name, List<Modifier> modifiers) {
	}

	private DevelopmentTree() {
	}

	private static Modifier mod(String type, float value) {
		return new Modifier(type, value);
	}

	private static Def def(String suffix, String name, Modifier... modifiers) {
		return new Def(suffix, name, List.of(modifiers));
	}

	private static final Map<String, List<Def>> PASSIVES = new LinkedHashMap<>();
	private static final Map<String, List<Def>> CAPSTONES = new LinkedHashMap<>();
	private static final List<Def> COMMON_PASSIVES = List.of(
			def("brain_domain", "脑域开发", mod("regen", 0.08F)),
			def("endurance", "耐力训练", mod("max_health", 0.06F)),
			def("physical", "体术训练", mod("cost", -0.04F)),
			def("output_control", "输出控制", mod("damage", 0.05F), mod("cost", -0.04F)),
			def("multiple_brain", "多重脑域分割", mod("cooldown", -0.05F)),
			def("parallel_thought", "思考并列演算", mod("mastery_gain", 0.15F)),
			def("complete_consciousness", "意识完全解析", mod("max_energy", 0.08F)),
			def("absolute_self_control", "自我绝对控制", mod("damage", 0.06F), mod("max_health", 0.04F),
					mod("regen", 0.04F)));

	static {
		// 蛮力：正面硬撼与承伤
		register("brute_force",
				List.of(def("breaker", "破势", mod("damage", 0.08F)),
						def("iron_body", "铁骨", mod("max_health", 0.08F)),
						def("relentless", "不屈", mod("cooldown", -0.06F))),
				List.of(def("tyrant", "暴君之躯", mod("damage", 0.18F), mod("cooldown", -0.05F)),
						def("colossus", "泰坦壁垒", mod("max_health", 0.18F), mod("damage", 0.08F))));
		// 电气：回路、频率与放电
		register("electricity",
				List.of(def("conductor", "导体体质", mod("regen", 0.15F)),
						def("capacitor", "电容回路", mod("cooldown", -0.06F)),
						def("overcharge", "过载蓄能", mod("damage", 0.08F))),
				List.of(def("raijin", "雷神形态", mod("damage", 0.20F), mod("cost", -0.08F)),
						def("railgun", "超电磁炮", mod("cooldown", -0.12F), mod("max_energy", 0.10F))));
		// 气流：机动、范围与持续
		register("gale",
				List.of(def("lightstep", "轻身", mod("cooldown", -0.06F)),
						def("tailwind", "顺风", mod("cost", -0.06F)),
						def("vacuum", "真空亲和", mod("damage", 0.08F))),
				List.of(def("tempest", "风暴之主", mod("damage", 0.20F), mod("cooldown", -0.06F)),
						def("seraph", "天穹之翼", mod("regen", 0.15F), mod("cost", -0.08F))));
		// 重力：质量、奇点与承受
		register("gravity",
				List.of(def("adaptation", "重力适应", mod("max_energy", 0.12F)),
						def("mass", "质量操控", mod("cooldown", -0.06F)),
						def("singularity", "奇点", mod("damage", 0.08F))),
				List.of(def("blackhole", "黑洞", mod("damage", 0.22F), mod("cost", -0.06F)),
						def("gravity_king", "引力君王", mod("max_health", 0.15F), mod("regen", 0.12F))));
		// 硬化：减伤、耐久与反击
		register("hardening",
				List.of(def("iron_skin", "铁皮", mod("max_health", 0.10F)),
						def("rebound", "反震", mod("regen", 0.12F)),
						def("unyielding", "不屈壁垒", mod("cost", -0.06F))),
				List.of(def("aegis", "绝对壁垒", mod("max_health", 0.22F), mod("damage", 0.06F)),
						def("diamond", "钻石之躯", mod("cooldown", -0.10F), mod("cost", -0.10F))));
		// 共振：标记、回响与频率
		register("resonance",
				List.of(def("cavity", "共振腔", mod("damage", 0.08F)),
						def("pressure", "声压", mod("cooldown", -0.06F)),
						def("echo", "回响", mod("cost", -0.06F))),
				List.of(def("requiem", "镇魂曲", mod("damage", 0.20F), mod("regen", 0.10F)),
						def("resonator", "共鸣核心", mod("cooldown", -0.12F), mod("max_energy", 0.10F))));
		// 空间：距离、落点与冷却
		register("spatial",
				List.of(def("spatial_sense", "空间感", mod("cooldown", -0.07F)),
						def("safe_landing", "安全落点", mod("cost", -0.06F)),
						def("rift", "裂隙亲和", mod("max_energy", 0.10F))),
				List.of(def("void_walker", "虚空行者", mod("damage", 0.18F), mod("cooldown", -0.08F)),
						def("folding_master", "折叠大师", mod("regen", 0.18F), mod("cost", -0.06F))));
		// 极速：频率、成本与残影
		register("speedster",
				List.of(def("afterimage", "残影", mod("cooldown", -0.07F)),
						def("fast_twitch", "快肌", mod("cost", -0.06F)),
						def("time_sense", "时感", mod("damage", 0.08F))),
				List.of(def("flash_god", "瞬神", mod("cooldown", -0.14F), mod("damage", 0.10F)),
						def("overclock", "超频", mod("regen", 0.15F), mod("max_energy", 0.10F))));
		// 暗影：潜伏、暗视与背刺
		register("umbra",
				List.of(def("shadow_veil", "潜行", mod("damage", 0.09F)),
						def("dark_sight", "暗视", mod("regen", 0.12F)),
						def("backstab", "背刺", mod("cooldown", -0.06F))),
				List.of(def("night_sovereign", "夜之主宰", mod("damage", 0.20F), mod("cooldown", -0.06F)),
						def("void_form", "虚空形态", mod("max_health", 0.16F), mod("cost", -0.08F))));
		// 矢量操作：动量、偏转与动能回路
		register("vector",
				List.of(def("momentum", "动量掌控", mod("damage", 0.08F)),
						def("deflection", "偏转体质", mod("cooldown", -0.06F)),
						def("inertia", "惯性回路", mod("cost", -0.06F))),
				List.of(def("vector_emperor", "矢量君主", mod("damage", 0.20F), mod("cooldown", -0.05F)),
						def("absolute_reflection", "绝对反射", mod("max_health", 0.16F), mod("regen", 0.12F))));
		// 原子崩坏：电子束、聚束与冷却回路
		register("meltdowner",
				List.of(def("electron_core", "电子回路", mod("damage", 0.08F)),
						def("coolant", "冷却液回路", mod("cooldown", -0.06F)),
						def("focus_lens", "聚束透镜", mod("cost", -0.06F))),
				List.of(def("particle_cannon", "粒机炮台", mod("damage", 0.20F), mod("cooldown", -0.06F)),
						def("light_of_judgment", "裁决之光", mod("max_energy", 0.15F), mod("regen", 0.10F))));
		// 未元物质：塑形、自愈与不定形
		register("darkmatter",
				List.of(def("matter_reshape", "物质重铸", mod("damage", 0.08F)),
						def("self_repair", "自我修补", mod("regen", 0.12F)),
						def("unstable_form", "不定形", mod("cooldown", -0.06F))),
				List.of(def("six_wings_true", "六翼真身", mod("damage", 0.20F), mod("cooldown", -0.05F)),
						def("endless_matter", "无尽物质", mod("max_health", 0.16F), mod("cost", -0.08F))));
		// 心理掌握：读心、控场与意志力
		register("mentalout",
				List.of(def("mind_reader", "读心", mod("damage", 0.08F)),
						def("calm_surface", "平静水面", mod("cost", -0.06F)),
						def("willpower", "意志力", mod("cooldown", -0.06F))),
				List.of(def("absolute_mind", "绝对心理", mod("damage", 0.20F), mod("regen", 0.10F)),
						def("hive_queen", "蜂巢女王", mod("cooldown", -0.12F), mod("max_energy", 0.10F))));
	}

	private static void register(String abilityPath, List<Def> passives, List<Def> capstones) {
		PASSIVES.put(abilityPath, passives);
		CAPSTONES.put(abilityPath, capstones);
	}

	private static final List<Def> DEFAULT_PASSIVES = List.of(
			def("potential", "潜能", mod("damage", 0.06F)),
			def("endurance", "耐力", mod("regen", 0.10F)),
			def("focus", "专注", mod("cooldown", -0.05F)));
	private static final List<Def> DEFAULT_CAPSTONES = List.of(
			def("awakened", "觉醒形态", mod("damage", 0.16F), mod("cooldown", -0.05F)),
			def("transcendent", "超越形态", mod("max_health", 0.15F), mod("regen", 0.12F)));

	/** 按能力生成树；未觉醒/未知能力返回空树。能力专精与通用素养分两页。 */
	public static Tree forAbility(@Nullable ResourceLocation abilityId) {
		if (abilityId == null) {
			return new Tree(null, List.of());
		}
		AbilityType type = AbilityTable.get().get(abilityId);
		if (type == null) {
			return new Tree(abilityId, List.of());
		}
		String path = abilityId.getPath();
		List<Node> nodes = new ArrayList<>();

		// 能力专精页：根节点在最左，按评定等级向右推进；被动放在下方独立 lane。
		List<ResourceLocation> starters = dedupe(type.startingSkills());
		String root = null;
		for (int i = 0; i < starters.size(); i++) {
			ResourceLocation skill = starters.get(i);
			String id = "active:" + skill.getPath();
			float y = (i - (starters.size() - 1) / 2.0F) * 0.8F;
			nodes.add(new Node(id, "active", skill.toString(), "", activeDesc(skill),
					0, 0.0F, y, 0, true, List.of(), null, List.of(), PAGE_ABILITY));
			if (root == null) {
				root = id;
			}
		}
		String lastLink = root;
		for (int grade = 1; grade <= 5; grade++) {
			List<ResourceLocation> unlocks = dedupe(type.unlockedAt(grade));
			for (int ui = 0; ui < unlocks.size(); ui++) {
				ResourceLocation skill = unlocks.get(ui);
				String id = "active:" + skill.getPath();
				List<String> requires = lastLink == null ? List.of() : List.of(lastLink);
				float y = ui == 0 ? -0.35F : (ui == 1 ? 0.75F : 1.55F);
				int cost = grade >= 5 ? 2 : 1;
				nodes.add(new Node(id, "active", skill.toString(), "", activeDesc(skill),
						grade, grade, y, cost, false, requires, null, List.of(), PAGE_ABILITY));
				lastLink = id;
			}
		}

		String passiveLink = root;
		List<Def> passives = PASSIVES.getOrDefault(path, DEFAULT_PASSIVES);
		for (int i = 0; i < passives.size(); i++) {
			Def def = passives.get(i);
			int tier = Math.min(3, i + 1);
			String id = "passive:" + def.suffix();
			nodes.add(new Node(id, "passive", "", def.name(), describe(def.modifiers()),
					tier, 0.85F + i, 1.75F + i * 0.62F, i == 0 ? 1 : 2, false,
					passiveLink == null ? List.of() : List.of(passiveLink), null, def.modifiers(), PAGE_ABILITY));
			passiveLink = id;
		}
		String lastPassive = passiveLink;
		List<Def> capstones = CAPSTONES.getOrDefault(path, DEFAULT_CAPSTONES);
		for (int i = 0; i < capstones.size(); i++) {
			Def def = capstones.get(i);
			String id = "capstone:" + def.suffix();
			List<String> requires = new ArrayList<>();
			if (lastLink != null) {
				requires.add(lastLink);
			}
			if (lastPassive != null && !lastPassive.equals(lastLink)) {
				requires.add(lastPassive);
			}
			nodes.add(new Node(id, "capstone", "", def.name(), describe(def.modifiers()),
					5, 6.0F, i == 0 ? -1.60F : 0.70F, 4, false, List.copyOf(requires),
					"capstone:" + path, def.modifiers(), PAGE_ABILITY));
		}

		// 通用素养页：8 个所有能力共享的被动，独立页签、独立布局。
		String[] commonNames = {"brain_domain", "endurance", "physical", "output_control",
				"multiple_brain", "parallel_thought", "complete_consciousness", "absolute_self_control"};
		String[] commonRequires = {"", "common:brain_domain", "common:brain_domain", "common:brain_domain",
				"common:brain_domain", "common:multiple_brain", "common:parallel_thought",
				"common:complete_consciousness"};
		int[] commonTier = {0, 0, 0, 0, 1, 2, 3, 5};
		float[][] commonPos = {{0, 0}, {1, -1}, {1, 0}, {1, 1}, {2, -0.5F}, {3, -0.5F}, {4, -0.5F}, {5, -0.5F}};
		for (int i = 0; i < COMMON_PASSIVES.size(); i++) {
			Def def = COMMON_PASSIVES.get(i);
			String id = "common:" + def.suffix();
			List<String> requires = commonRequires[i].isEmpty() ? List.of() : List.of(commonRequires[i]);
			nodes.add(new Node(id, "passive", "", def.name(), describe(def.modifiers()),
					commonTier[i], commonPos[i][0], commonPos[i][1], 1, false, requires, null,
					def.modifiers(), PAGE_COMMON));
		}
		return new Tree(abilityId, List.copyOf(nodes));
	}

	private static List<ResourceLocation> dedupe(List<ResourceLocation> input) {
		List<ResourceLocation> out = new ArrayList<>();
		for (ResourceLocation id : input) {
			if (!out.contains(id)) {
				out.add(id);
			}
		}
		return out;
	}

	/** 把修正值翻译成面板短句；不依赖语言文件，保证数据驱动稳定。 */
	public static String describe(List<Modifier> modifiers) {
		StringBuilder out = new StringBuilder();
		for (Modifier modifier : modifiers) {
			if (out.length() > 0) {
				out.append(" · ");
			}
			out.append(modifierName(modifier.type()));
			float percent = modifier.value() * 100.0F;
			out.append(String.format(java.util.Locale.ROOT, "%+.0f%%", percent));
		}
		return out.toString();
	}

	/**
	 * 主动节点档案里的一行速览：伤害、射程、消耗、冷却与动作时长。
	 * 玩家点亮「光点」前能先确认这到底是不是自己想要的异能。
	 */
	private static String activeDesc(ResourceLocation skill) {
		com.dushiyineng.combat.SkillType type = SkillTable.get().get(skill);
		if (type == null) {
			return "";
		}
		StringBuilder line = new StringBuilder();
		if (type.damage() > 0.0) {
			line.append("伤害 ").append(number(type.damage()));
		} else {
			line.append("功能 / 辅助");
		}
		if (type.range() > 0.0) {
			line.append(" · 射程 ").append(number(type.range()));
		}
		if (type.cost() > 0.0) {
			line.append(" · 消耗 ").append(number(type.cost()));
		}
		if (type.cooldown() > 0) {
			line.append(" · 冷却 ").append(type.cooldown()).append("t");
		}
		line.append(" · 动作 ").append(number(type.total() / 20.0)).append("s");
		return line.toString();
	}

	private static String number(double value) {
		if (Math.abs(value - Math.rint(value)) < 0.001) {
			return Long.toString(Math.round(value));
		}
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}

	public static String modifierName(String type) {
		return switch (type) {
			case "damage" -> "技能伤害";
			case "cooldown" -> "冷却时间";
			case "cost" -> "能量消耗";
			case "max_energy" -> "能量上限";
			case "regen" -> "回能速度";
			case "max_health" -> "最大生命";
			case "mastery_gain" -> "掌握度获取";
			default -> type;
		};
	}

	/** 开发点奖励：升到某档时发放；觉醒时另有初始点。 */
	public static int gradeReward(int grade) {
		return switch (grade) {
			case 1 -> 2;
			case 2 -> 2;
			case 3 -> 3;
			case 4 -> 3;
			case 5 -> 4;
			default -> 0;
		};
	}

	public static int rewardsThrough(int grade) {
		int total = 0;
		for (int i = 1; i <= grade; i++) {
			total += gradeReward(i);
		}
		return total;
	}
}
