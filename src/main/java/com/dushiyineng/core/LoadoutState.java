package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家的技能装载状态。三层，全部服务端权威。
 *
 * <ul>
 *   <li>{@code known} —— 已拥有。只由世界内事件授予，客户端不能改。</li>
 *   <li>{@code slots} —— 6 个装填槽。只能装 {@code known} 里的技能。</li>
 *   <li>{@code active} —— 当前选中槽。</li>
 * </ul>
 *
 * <p>刻意不存"熟练度""使用次数"这类东西：面板不该给出任何战斗优势。
 */
public final class LoadoutState {
	public static final int SLOTS = 6;

	public static final Codec<LoadoutState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.listOf().optionalFieldOf("known", List.of())
					.forGetter(s -> List.copyOf(s.known)),
			Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).optionalFieldOf("slots", Map.of())
					.forGetter(LoadoutState::slotMap),
			Codec.INT.optionalFieldOf("active", 0).forGetter(s -> s.active)
	).apply(instance, (known, slots, active) -> {
		LoadoutState state = new LoadoutState();
		state.known.addAll(known);
		slots.forEach((key, value) -> {
			try {
				int index = Integer.parseInt(key);
				if (index >= 0 && index < SLOTS) {
					state.slots[index] = value;
				}
			} catch (NumberFormatException ignored) {
				// 存档被手改坏：跳过这一格，不影响其余
			}
		});
		state.active = Math.max(0, Math.min(SLOTS - 1, active));
		return state;
	}));

	private final Set<ResourceLocation> known = new LinkedHashSet<>();
	private final ResourceLocation[] slots = new ResourceLocation[SLOTS];
	private int active;

	public boolean knows(ResourceLocation id) {
		return known.contains(id);
	}

	public Set<ResourceLocation> known() {
		return Set.copyOf(known);
	}

	public boolean learn(ResourceLocation id) {
		return known.add(id);
	}

	@Nullable
	public ResourceLocation slot(int index) {
		return index >= 0 && index < SLOTS ? slots[index] : null;
	}

	/** 带空位的槽列表。{@code List.of} 不接受 null，所以用 Arrays.asList。 */
	public List<ResourceLocation> slotList() {
		return java.util.Arrays.asList(slots);
	}

	public void put(int index, @Nullable ResourceLocation id) {
		if (index >= 0 && index < SLOTS) {
			slots[index] = id;
		}
	}

	public int active() {
		return active;
	}

	public void setActive(int index) {
		if (index >= 0 && index < SLOTS) {
			this.active = index;
		}
	}

	/** 当前选中槽对应的技能；空槽返回 null。 */
	@Nullable
	public ResourceLocation activeSkill() {
		return slots[active];
	}

	private Map<String, ResourceLocation> slotMap() {
		Map<String, ResourceLocation> map = new HashMap<>();
		for (int i = 0; i < SLOTS; i++) {
			if (slots[i] != null) {
				map.put(Integer.toString(i), slots[i]);
			}
		}
		return map;
	}
}
