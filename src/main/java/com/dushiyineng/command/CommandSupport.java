package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.city.CityService;
import com.dushiyineng.city.CityTransitService;
import com.dushiyineng.city.OldTownEventService;
import com.dushiyineng.combat.BalanceAudit;
import com.dushiyineng.combat.Craters;
import com.dushiyineng.combat.DodgeState;
import com.dushiyineng.combat.SkillDestruction;
import com.dushiyineng.combat.SkillMotion;
import com.dushiyineng.combat.TimeDomain;
import com.dushiyineng.combat.MotionController;
import com.dushiyineng.combat.ChargeController;
import com.dushiyineng.combat.ChargeTier;
import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillFxBroadcast;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.combat.WeaponStyle;
import com.dushiyineng.core.AbilityRarity;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.AbilityTable;
import com.dushiyineng.core.AbilityType;
import com.dushiyineng.core.AssessmentService;
import com.dushiyineng.core.WantedService;
import com.dushiyineng.core.WantedState;
import com.dushiyineng.realm.RealmService;
import com.dushiyineng.realm.RealmTable;
import com.dushiyineng.realm.RealmTemplate;
import com.dushiyineng.buffer.BufferService;
import com.dushiyineng.buffer.BufferTable;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.core.LoadoutService;
import com.dushiyineng.core.LoadoutState;
import com.dushiyineng.core.ProfileService;
import com.dushiyineng.core.ProfileState;
import com.dushiyineng.core.ProfileStat;
import com.dushiyineng.core.SkillIds;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcService;
import com.dushiyineng.npc.NpcTable;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.enemy.EnemyTable;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.merchant.MerchantService;
import com.dushiyineng.npc.merchant.TradeTable;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 命令层共用的小工具：生成测试实体、取地表坐标、取执行者。
 *
 * <p>从 DshCommands 抽出来：自测命令和 fx/sfx 预览都要用它们，
 * 留在某一个命令类里会让另一个反向依赖它。
 */
public final class CommandSupport {

	private CommandSupport() {
	}

	public static ServerPlayer playerOrFail(CommandContext<CommandSourceStack> ctx) {
		try {
			return ctx.getSource().getPlayerOrException();
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal("该命令需要以玩家身份执行"));
			return null;
		}
	}

	public static Vec3 originOf(CommandSourceStack source, ServerLevel level) {
		BlockPos base = BlockPos.containing(source.getPosition());
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
		return new Vec3(base.getX() + 0.5, surface, base.getZ() + 0.5);
	}

	public static Vec3 surfaceAt(ServerLevel level, Vec3 origin, double dx, double dz) {
		return surfaceAt(level, origin.x + dx, origin.z + dz);
	}

	public static Vec3 surfaceAt(ServerLevel level, double x, double z) {
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		return new Vec3(x, surface, z);
	}

	public static <T extends Mob> T spawnCaster(ServerLevel level, EntityType<T> type, Vec3 at) {
		T entity = spawn(level, type, at);
		if (entity != null) {
			entity.setInvulnerable(true);
			// 测试施法者不跑 AI：站桩演示不会被随机走动带偏，冲刺测试也不会被 AI 覆盖速度
			entity.setNoAi(true);
			EnergyPool energy = entity.getAttachedOrCreate(DshAttachments.ENERGY);
			energy.setMax(1000.0F);
			energy.setCurrent(1000.0F);
		}
		return entity;
	}

	public static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, Vec3 at) {
		T entity = type.create(level);
		if (entity == null) {
			return null;
		}
		entity.moveTo(at.x, at.y, at.z, 0.0f, 0.0f);
		entity.setNoAi(true);
		entity.setPersistenceRequired();
		level.addFreshEntity(entity);
		return entity;
	}

}
