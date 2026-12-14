package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 附着实体的战斗状态。玩家与生物共用同一套。
 *
 * <p>只记录"当前在做什么"以及做到第几帧 —— 不记录强度、不记录胜率、不记录评价。
 *
 * <p><b>当前动作不落盘，只落冷却。</b>玩家退出时可能正停在重击第 12 tick；如果把动作
 * 也存下来，重进后没有任何 tick 推进它，状态会永远非 idle，所有施法都会被拒绝。
 *
 * <p>冷却按<b>技能 id</b> 分开存：轻击的冷却结束不影响重击能不能放。
 * 参考模组里战斗/防御/简易领域/后撤各有自己的冷却，而不是共用一条计时器。
 */
public final class CombatState {
	public static final Codec<CombatState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("cooldowns", Map.of())
					.forGetter(CombatState::cooldownMap)
	).apply(instance, cooldowns -> {
		CombatState state = new CombatState();
		cooldowns.forEach((key, end) -> {
			ResourceLocation id = ResourceLocation.tryParse(key);
			if (id != null) {
				state.cooldowns.put(id, end);
			}
		});
		return state;
	}));

	private ResourceLocation skillId;
	private int tick;
	/** 技能 id → 冷却截止 gameTime。 */
	private final Map<ResourceLocation, Long> cooldowns = new HashMap<>();

	public boolean isIdle() {
		return skillId == null;
	}

	public ResourceLocation skillId() {
		return skillId;
	}

	public int tick() {
		return tick;
	}

	public void start(ResourceLocation id) {
		this.skillId = id;
		this.tick = 0;
	}

	public void advance() {
		this.tick++;
	}

	public void stop() {
		this.skillId = null;
		this.tick = 0;
	}

	/** 硬控：立即中断，不进入收招。 */
	public void interrupt() {
		stop();
	}

	public boolean onCooldown(ResourceLocation id, long gameTime) {
		Long until = cooldowns.get(id);
		return until != null && gameTime < until;
	}

	public void setCooldown(ResourceLocation id, long until) {
		cooldowns.put(id, until);
	}

	/** 剩余冷却 tick；已好或没放过返回 0。 */
	public long cooldownRemaining(ResourceLocation id, long gameTime) {
		Long until = cooldowns.get(id);
		return until == null ? 0L : Math.max(0L, until - gameTime);
	}

	public Map<ResourceLocation, Long> cooldowns() {
		return Map.copyOf(cooldowns);
	}

	private Map<String, Long> cooldownMap() {
		Map<String, Long> map = new HashMap<>();
		cooldowns.forEach((id, end) -> map.put(id.toString(), end));
		return map;
	}
}
