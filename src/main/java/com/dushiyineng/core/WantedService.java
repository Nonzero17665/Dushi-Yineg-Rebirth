package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.city.CityService;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 通缉的规则层：什么行为算犯事、什么时候派人来抓、什么时候销案。
 *
 * <p>三条判断：
 * <ol>
 *   <li><b>地点</b> —— 只在城市维度算。荒野里放开打是设计允许的，城里不行。</li>
 *   <li><b>强度</b> —— 用技能本体的杀伤力（{@code damage}）和是否破坏地形来加权，
 *       而不是看玩家等级。理由：NPC 看到的是"你在银行门口炸了一个坑"，不是你的档案。</li>
 *   <li><b>身份</b> —— 个人评定越高，同样一手的通缉越重。这是"高等级能力者在城里更受约束"的直接体现。</li>
 * </ol>
 *
 * <p>追捕不是永远挂红名：越过 60 派一次人，打退/熬过去以后数值会自然衰减。
 */
public final class WantedService {
	/** 触发追捕时派几个人。 */
	private static final int PURSUIT_SIZE = 2;
	private static final int MANHUNT_SIZE = 4;
	/** 追捕队使用的敌人模板（E 级街头混混：城里能被击退，但打得疼）。 */
	private static final ResourceLocation PURSUIT_UNIT =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "wild_thug_e");
	/** 追捕队生成在离玩家多远的位置。 */
	private static final double PURSUIT_RADIUS = 12.0;
	/** 派过人的记录：UUID -> 上次派人的游戏时间。避免同一波连续刷。 */
	private static final List<Record> LOG = new ArrayList<>();

	private record Record(UUID player, long at) {
	}

	private WantedService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(WantedService::tick);
	}

	public static WantedState of(ServerPlayer player) {
		return player.getAttachedOrCreate(DshAttachments.WANTED);
	}

	/**
	 * 一次公开施法。只在城市维度、只对造成伤害的技能计数。
	 *
	 * @param type 这次出手的技能定义
	 */
	public static void onPublicCast(ServerLevel level, ServerPlayer player, SkillType type) {
		if (type.damage() <= 0.0 || !isCity(level)) {
			return;
		}
		int weight = 1;
		if (type.damage() >= 6.0) {
			weight += 1;
		}
		if (type.damage() >= 12.0) {
			weight += 2;
		}
		if (type.destruction().active()) {
			weight += 4;
		}
		// 高评定能力者在城里出手更扎眼：C 级起每档 +1
		int grade = player.getAttachedOrCreate(DshAttachments.ABILITY).grade();
		if (grade >= 2) {
			weight += Math.min(3, grade - 1);
		}
		report(level, player, weight, "在城区使用异能");
	}

	/**
	 * 外部行为加通缉（对话、偷窃、打 NPC 等都可以接进来）。
	 */
	public static void report(ServerLevel level, ServerPlayer player, int amount, String reason) {
		WantedState state = of(player);
		int crossed = state.add(amount);
		if (crossed == WantedState.NONE) {
			return;
		}
		switch (crossed) {
			case WantedState.FLAG_AT -> {
				announce(level, player, "管理局记录了你。", SoundEvents.NOTE_BLOCK_BASS.value());
				FactionService.addReputation(player, "bureau", -6);
			}
			case WantedState.PURSUIT_AT -> {
				announce(level, player, "管理局的人出动了。", SoundEvents.RAID_HORN.value());
				FactionService.setWanted(player, "bureau", true);
				FactionService.addReputation(player, "bureau", -12);
				dispatch(level, player, PURSUIT_SIZE);
			}
			case WantedState.MANHUNT_AT -> {
				announce(level, player, "全区通缉。收拾干净，或者离开城区。", SoundEvents.WARDEN_ROAR);
				FactionService.setWanted(player, "bureau", true);
				FactionService.addReputation(player, "bureau", -20);
				dispatch(level, player, MANHUNT_SIZE);
			}
			default -> {
			}
		}
		Dushiyineng.LOGGER.info("[wanted] {} {}（{}）→ {}", player.getGameProfile().getName(),
				reason, amount, state.value());
	}

	/** 销案：清数值、解除通缉标记。 */
	public static void pardon(ServerPlayer player) {
		of(player).clear();
		FactionService.setWanted(player, "bureau", false);
	}

	public static boolean isCity(ServerLevel level) {
		return level.dimension().equals(CityService.CITY_KEY);
	}

	/** 城市维度判定要能接受任意 {@link Level}（命令里拿到的是 ServerLevel，但别处可能是父类）。 */
	public static boolean isCity(Level level) {
		return level.dimension().equals(CityService.CITY_KEY);
	}

	private static void announce(ServerLevel level, ServerPlayer player, String message,
			net.minecraft.sounds.SoundEvent sound) {
		player.displayClientMessage(Component.literal(message), true);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/**
	 * 派人。故意不刷在脚下：给玩家一个"要不要打"的选择。
	 * 生成失败不抛异常 —— 追捕队只是压力，不是流程必经。
	 */
	private static void dispatch(ServerLevel level, ServerPlayer player, int count) {
		for (int i = 0; i < count; i++) {
			double angle = Math.PI * 2.0 * i / count + player.getRandom().nextDouble() * 0.6;
			double x = player.getX() + Math.cos(angle) * PURSUIT_RADIUS;
			double z = player.getZ() + Math.sin(angle) * PURSUIT_RADIUS;
			Vec3 at = new Vec3(x, player.getY(), z);
			var unit = EnemyService.spawn(level, PURSUIT_UNIT, at, player.getYRot() + 180.0F);
			if (unit == null) {
				continue;
			}
			level.sendParticles(ParticleTypes.SMOKE, x, player.getY() + 0.9, z, 12, 0.4, 0.4, 0.4, 0.01);
		}
		LOG.add(new Record(player.getUUID(), level.getGameTime()));
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 10 != 0) {
			expireLog(server);
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			WantedState state = player.getAttached(DshAttachments.WANTED);
			if (state == null || state.value() <= 0) {
				continue;
			}
			// 衰减按 200 tick 一次；只在城区外也照样衰减，不然玩家躲进荒野就永远挂红名。
			if (server.getTickCount() % WantedState.decayInterval() == 0) {
				int before = state.value();
				if (state.decayTick() && state.value() == 0) {
					FactionService.setWanted(player, "bureau", false);
					player.displayClientMessage(Component.literal("通缉解除。"), true);
					Dushiyineng.LOGGER.info("[wanted] {} 通缉清零（{} → 0）",
							player.getGameProfile().getName(), before);
				}
			}
		}
		expireLog(server);
	}

	/** 日志表只用于排查，留 5 分钟。 */
	private static void expireLog(MinecraftServer server) {
		if (LOG.isEmpty()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		if (overworld == null) {
			LOG.clear();
			return;
		}
		long now = overworld.getGameTime();
		Iterator<Record> iterator = LOG.iterator();
		while (iterator.hasNext()) {
			if (now - iterator.next().at() > 6000L) {
				iterator.remove();
			}
		}
	}

	/** 是否在最近 5 分钟内被派过人。给自测用。 */
	public static boolean recentlyDispatched(ServerPlayer player, long gameTime) {
		UUID id = player.getUUID();
		for (Record record : LOG) {
			if (record.player().equals(id) && gameTime - record.at() <= 6000L) {
				return true;
			}
		}
		return false;
	}

	/** 供命令输出：把数值翻译成一句话。 */
	public static String describe(WantedState state) {
		int value = state.value();
		String tier = value >= WantedState.MANHUNT_AT ? "全区通缉"
				: value >= WantedState.PURSUIT_AT ? "正在追捕"
				: value >= WantedState.FLAG_AT ? "已被记录"
				: value > 0 ? "有轻微记录" : "干净";
		return value + "/" + WantedState.MAX + "（" + tier + "）";
	}

	/** 附近还有多少敌对单位（追捕队）。给自测与命令回显用，不参与规则判断。 */
	public static long nearbyPursuers(ServerLevel level, ServerPlayer player, double radius) {
		return level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
				entity -> entity.getType() == com.dushiyineng.npc.DshEntities.HOSTILE_NPC).size();
	}
}
