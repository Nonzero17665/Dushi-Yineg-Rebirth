package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.DshSounds;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.faction.FactionService;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 矢量操作的两张常驻矢量场（一方通行的「反射」与「偏移」）。
 *
 * <ul>
 *   <li><b>矢量偏移</b>（{@code vector_deviation}）：开关型。半径内的生物被持续挂上缓慢 II /
 *       虚弱 / 挖掘疲劳，投射物被压到近乎停住。对应 AcademyCraft 的 {@code vector_deviation}。</li>
 *   <li><b>矢量反射</b>（{@code vector_reflection}）：开关型。挨打瞬间把这一下伤害整个取消，
 *       按原伤害的 {@value #REFLECTION_BACKLASH} 倍反弹给来源；飞进场的投射物被掉头、
 *       改认施术者为主人；身上的负面状态每 {@value #FILTER_INTERVAL} tick 被过滤一次
 *       （「过滤网」）。对应 AcademyCraft 的 {@code vector_reflection} + {@code reflection_filter}。</li>
 * </ul>
 *
 * <p>两种场都按 tick 抽能量，抽干自动关闭；开关切换沿用 {@link SkillCaster} 的起手流程，
 * 所以冷却、动作、音效、HUD 状态与其它技能一致。伤害拦截挂在
 * {@link ServerLivingEntityEvents#ALLOW_DAMAGE} 上，与闪避/格挡走同一条入口。
 *
 * <p>反射出去的伤害用独立的 {@link DshDamageTypes#VECTOR_REFLECT} 类型并且带重入保护，
 * 不会出现两个反射场互相弹到死的死循环。
 */
public final class VectorFieldService {
	/** 矢量偏移 / 矢量反射的技能 id（开关型场，按 id 触发）。 */
	public static final ResourceLocation DEVIATION_SKILL =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "vector_deviation");
	public static final ResourceLocation REFLECTION_SKILL =
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "vector_reflection");

	/** 矢量偏移每 tick 抽的能量。 */
	private static final float DEVIATION_DRAIN = 0.50F;
	/** 矢量反射每 tick 抽的能量。 */
	private static final float REFLECTION_DRAIN = 0.90F;
	/** 开场所需的最低能量，避免空池还开出场。 */
	private static final float ACTIVATE_MIN = 10.0F;
	/** 脉动特效间隔（tick）。 */
	private static final int FX_INTERVAL = 4;
	/** 减速 debuff 的刷新间隔。 */
	private static final int DEBUFF_INTERVAL = 10;
	/** 偏移场里投射物每 tick 保留的速度比例。 */
	private static final double DEVIATION_PROJECTILE_SLOW = 0.12D;
	/** 反射回去的伤害倍率。 */
	private static final double REFLECTION_BACKLASH = 0.85D;
	/** 单次反射的伤害上限，避免把超高额伤害原样放大成秒杀。 */
	private static final float REFLECTION_CAP = 120.0F;
	/** 每 tick 最多反弹多少个投射物（防箭雨卡死）。 */
	private static final int MAX_PROJECTILE_REFLECTIONS = 12;
	/** 过滤负面状态的间隔（tick）。 */
	private static final int FILTER_INTERVAL = 5;
	private static final Vec3 UP = new Vec3(0.0D, 1.0D, 0.0D);

	private static final class Field {
		private final ServerPlayer owner;
		private final double radius;
		private final ResourceLocation skill;
		private final SkillType type;
		private long nextFx;
		private long nextTick;
		private long lastFeedback;

		private Field(ServerPlayer owner, double radius, ResourceLocation skill, SkillType type) {
			this.owner = owner;
			this.radius = radius;
			this.skill = skill;
			this.type = type;
		}
	}

	private static final Map<UUID, Field> DEVIATION = new HashMap<>();
	private static final Map<UUID, Field> REFLECTION = new HashMap<>();
	/** 反射伤害的重入保护：反射出去的伤害不再被任何反射场接第二次。 */
	private static final ThreadLocal<Boolean> IN_REFLECT = ThreadLocal.withInitial(() -> Boolean.FALSE);

	private VectorFieldService() {
	}

	public static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(VectorFieldService::allowDamage);
	}

	public static boolean deviationActive(ServerPlayer owner) {
		return DEVIATION.containsKey(owner.getUUID());
	}

	public static boolean reflectionActive(ServerPlayer owner) {
		return REFLECTION.containsKey(owner.getUUID());
	}

	// ------------------------------------------------------------------
	// 开关
	// ------------------------------------------------------------------

	/** 矢量偏移开/关。返回 true 表示这一下是「开」。 */
	public static boolean toggleDeviation(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		if (DEVIATION.remove(owner.getUUID()) != null) {
			close(level, owner, skill, type, "矢量偏移");
			return false;
		}
		if (!canActivate(owner)) {
			return false;
		}
		// 两张矢量场互斥（AC 里开启一张会强制关掉另一张）
		Field otherDeviation = REFLECTION.remove(owner.getUUID());
		if (otherDeviation != null) {
			SkillFxBroadcast.fieldPulse(level, owner, otherDeviation.skill, otherDeviation.type,
					owner.position(), otherDeviation.radius, 0.0F);
		}
		Field field = new Field(owner, radiusOf(type), skill, type);
		field.nextFx = level.getGameTime() + FX_INTERVAL;
		field.nextTick = level.getGameTime();
		DEVIATION.put(owner.getUUID(), field);
		open(level, owner, skill, type, "矢量偏移");
		return true;
	}

	/** 矢量反射开/关。返回 true 表示这一下是「开」。 */
	public static boolean toggleReflection(ServerLevel level, ServerPlayer owner, SkillType type,
			ResourceLocation skill) {
		if (REFLECTION.remove(owner.getUUID()) != null) {
			close(level, owner, skill, type, "矢量反射");
			return false;
		}
		if (!canActivate(owner)) {
			return false;
		}
		// 两张矢量场互斥（AC 里开启一张会强制关掉另一张）
		Field otherDeviation = DEVIATION.remove(owner.getUUID());
		if (otherDeviation != null) {
			SkillFxBroadcast.fieldPulse(level, owner, otherDeviation.skill, otherDeviation.type,
					owner.position(), otherDeviation.radius, 0.0F);
		}
		Field field = new Field(owner, radiusOf(type), skill, type);
		field.nextFx = level.getGameTime() + FX_INTERVAL;
		field.nextTick = level.getGameTime();
		REFLECTION.put(owner.getUUID(), field);
		open(level, owner, skill, type, "矢量反射");
		return true;
	}

	private static double radiusOf(SkillType type) {
		return Math.max(3.0D, Math.min(16.0D, type.range()));
	}

	private static boolean canActivate(ServerPlayer owner) {
		EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
		return energy.current() >= ACTIVATE_MIN;
	}

	private static void open(ServerLevel level, ServerPlayer owner, ResourceLocation skill, SkillType type,
			String label) {
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				DshSounds.GUARD_PARRY, SoundSource.PLAYERS, 0.55F, label.equals("矢量反射") ? 0.82F : 1.10F);
		SkillFxBroadcast.fieldPulse(level, owner, skill, type, owner.position(), radiusOf(type), 2.0F);
	}

	private static void close(ServerLevel level, ServerPlayer owner, ResourceLocation skill, SkillType type,
			String label) {
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				DshSounds.DODGE, SoundSource.PLAYERS, 0.45F, label.equals("矢量反射") ? 0.90F : 1.15F);
		SkillFxBroadcast.fieldPulse(level, owner, skill, type, owner.position(), radiusOf(type), 0.0F);
	}

	public static void forget(ServerPlayer player) {
		DEVIATION.remove(player.getUUID());
		REFLECTION.remove(player.getUUID());
	}

	public static void clear() {
		DEVIATION.clear();
		REFLECTION.clear();
	}

	// ------------------------------------------------------------------
	// 每 tick
	// ------------------------------------------------------------------

	public static void tickLevel(ServerLevel level) {
		if (!DEVIATION.isEmpty()) {
			tickDeviation(level);
		}
		if (!REFLECTION.isEmpty()) {
			tickReflection(level);
		}
	}

	private static void tickDeviation(ServerLevel level) {
		long now = level.getGameTime();
		Iterator<Map.Entry<UUID, Field>> iterator = DEVIATION.entrySet().iterator();
		while (iterator.hasNext()) {
			Field field = iterator.next().getValue();
			ServerPlayer owner = field.owner;
			if (owner.level() != level) {
				continue;
			}
			if (owner.isRemoved() || !owner.isAlive()) {
				iterator.remove();
				continue;
			}
			EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
			if (!energy.spend(DEVIATION_DRAIN, now)) {
				iterator.remove();
				SkillFxBroadcast.fieldPulse(level, owner, field.skill, field.type, owner.position(),
						field.radius, 0.0F);
				continue;
			}
			boolean refresh = now >= field.nextTick;
			if (refresh) {
				field.nextTick = now + DEBUFF_INTERVAL;
			}
			applyDeviation(level, field, refresh);
			if (now >= field.nextFx) {
				field.nextFx = now + FX_INTERVAL;
				SkillFxBroadcast.fieldPulse(level, owner, field.skill, field.type, owner.position(),
						field.radius, 1.0F);
			}
		}
	}

	private static void applyDeviation(ServerLevel level, Field field, boolean refresh) {
		ServerPlayer owner = field.owner;
		double radius = field.radius;
		Vec3 center = owner.position();
		AABB box = new AABB(center, center).inflate(radius);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != owner && e.isAlive() && FactionService.canHarm(owner, e))) {
			if (victim.position().distanceToSqr(center) > radius * radius) {
				continue;
			}
			if (refresh) {
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 34, 1, true, false, true));
				victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 34, 0, true, false, true));
				victim.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 34, 1, true, false, true));
			}
			// 场内实体每 tick 都被「拖住」：对非玩家直接削速度，玩家交给缓慢效果。
			if (!(victim instanceof ServerPlayer)) {
				Vec3 velocity = victim.getDeltaMovement();
				victim.setDeltaMovement(velocity.x * 0.55D, velocity.y, velocity.z * 0.55D);
				victim.hurtMarked = true;
			}
		}
		for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, box,
				p -> p.isAlive() && p.getOwner() != owner)) {
			if (projectile.position().distanceToSqr(center) > (radius + 0.5D) * (radius + 0.5D)) {
				continue;
			}
			Vec3 velocity = projectile.getDeltaMovement();
			if (velocity.lengthSqr() < 1.0E-7D) {
				continue;
			}
			// 朝施术者飞来的投射物：矢量偏移把它「折」到侧上方 60° 去（AC 的 refract 行为），
			// 改认施术者为主人并加速 1.2 倍 —— 偏移不是盾，是让攻击拐弯。
			Vec3 chest = center.add(0.0D, owner.getBbHeight() * 0.5D, 0.0D);
			Vec3 toOwner = chest.subtract(projectile.position());
			if (toOwner.lengthSqr() > 1.0E-8D && velocity.dot(toOwner) > 0.0D
					&& refractProjectile(level, field, projectile, chest, velocity)) {
				continue;
			}
			// 不朝自己来的（路过、已经飞过头的）：压到 12% 速度，几乎悬停。
			projectile.setDeltaMovement(velocity.scale(DEVIATION_PROJECTILE_SLOW));
			projectile.hasImpulse = true;
		}
	}

	/**
	 * AC {@code VectorDeviation.refractedDirection} 的同一套几何：把来袭方向绕开视线 60°，
	 * 竖直分量夹在 0～0.5（只往上偏、不往地里拐）。
	 */
	private static Vec3 refractedDirection(Vec3 viewDirection, Vec3 incomingDirection) {
		Vec3 view = viewDirection.lengthSqr() < 1.0E-8D ? Vec3.ZERO : viewDirection.normalize();
		Vec3 incoming = incomingDirection.lengthSqr() < 1.0E-8D ? Vec3.ZERO : incomingDirection.normalize();
		if (view == Vec3.ZERO || incoming == Vec3.ZERO) {
			return Vec3.ZERO;
		}
		Vec3 tangent = incoming.subtract(view.scale(incoming.dot(view)));
		if (tangent.lengthSqr() < 1.0E-8D) {
			tangent = view.cross(UP);
			if (tangent.lengthSqr() < 1.0E-8D) {
				tangent = view.cross(new Vec3(1.0D, 0.0D, 0.0D));
			}
		}
		tangent = tangent.normalize();
		Vec3 dir = view.scale(0.5D).add(tangent.scale(0.8660254037844386D)).normalize();
		double y = net.minecraft.util.Mth.clamp(dir.y, 0.0D, 0.5D);
		Vec3 horiz = new Vec3(dir.x, 0.0D, dir.z);
		if (horiz.lengthSqr() < 1.0E-8D) {
			horiz = new Vec3(view.x, 0.0D, view.z);
		}
		if (horiz.lengthSqr() < 1.0E-8D) {
			horiz = new Vec3(0.0D, 0.0D, 1.0D);
		}
		horiz = horiz.normalize();
		double horizontal = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
		return horiz.scale(horizontal).add(0.0D, y, 0.0D);
	}

	private static boolean refractProjectile(ServerLevel level, Field field, Projectile projectile,
			Vec3 chest, Vec3 velocity) {
		ServerPlayer owner = field.owner;
		Vec3 out = refractedDirection(owner.getLookAngle(), velocity);
		if (out.lengthSqr() < 1.0E-8D) {
			return false;
		}
		double speed = velocity.length();
		projectile.setOwner(owner);
		Vec3 push = chest.add(out.scale(Math.max(owner.getBbWidth(), 0.75D) + 0.6D));
		projectile.setPos(push.x, push.y, push.z);
		projectile.setDeltaMovement(out.scale(Math.max(speed, 1.5D) * 1.2D));
		projectile.hasImpulse = true;
		Vec3 at = projectile.position();
		SkillFxBroadcast.reflect(level, owner, field.skill, field.type, at, out, Math.max(2.0D, speed * 2.0D));
		if (level.getGameTime() >= field.lastFeedback) {
			field.lastFeedback = level.getGameTime() + 2;
			level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
					DshSounds.GUARD_PARRY, SoundSource.PLAYERS, 0.55F, 1.5F);
		}
		return true;
	}

	private static void tickReflection(ServerLevel level) {
		long now = level.getGameTime();
		Iterator<Map.Entry<UUID, Field>> iterator = REFLECTION.entrySet().iterator();
		while (iterator.hasNext()) {
			Field field = iterator.next().getValue();
			ServerPlayer owner = field.owner;
			if (owner.level() != level) {
				continue;
			}
			if (owner.isRemoved() || !owner.isAlive()) {
				iterator.remove();
				continue;
			}
			EnergyPool energy = owner.getAttachedOrCreate(DshAttachments.ENERGY);
			if (!energy.spend(REFLECTION_DRAIN, now)) {
				iterator.remove();
				SkillFxBroadcast.fieldPulse(level, owner, field.skill, field.type, owner.position(),
						field.radius, 0.0F);
				continue;
			}
			// 投射物每 tick 都要看：箭 3 格/tick，5 tick 才看一次的话它早就穿过去了。
			reflectProjectiles(level, field);
			if (now >= field.nextTick) {
				field.nextTick = now + FILTER_INTERVAL;
				filterHarmfulEffects(owner);
			}
			if (now >= field.nextFx) {
				field.nextFx = now + FX_INTERVAL;
				SkillFxBroadcast.fieldPulse(level, owner, field.skill, field.type, owner.position(),
						field.radius, 1.0F);
			}
		}
	}

	/** 「过滤网」：反射场开着时，身上的负面状态会被持续滤掉（正面状态不受影响）。 */
	private static void filterHarmfulEffects(ServerPlayer owner) {
		List<MobEffectInstance> active = List.copyOf(owner.getActiveEffects());
		for (MobEffectInstance instance : active) {
			if (instance.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
				owner.removeEffect(instance.getEffect());
			}
		}
	}

	/** 飞进反射场的投射物：掉头、改认主人，让它沿来路打回去。 */
	private static void reflectProjectiles(ServerLevel level, Field field) {
		ServerPlayer owner = field.owner;
		Vec3 center = owner.position();
		double reach = field.radius + 0.75D;
		AABB box = new AABB(center, center).inflate(reach);
		int budget = MAX_PROJECTILE_REFLECTIONS;
		for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, box,
				p -> p.isAlive() && p.getOwner() != owner)) {
			if (budget-- <= 0) {
				break;
			}
			if (projectile.position().distanceToSqr(center) > reach * reach) {
				continue;
			}
			Vec3 velocity = projectile.getDeltaMovement();
			if (velocity.lengthSqr() < 1.0E-5D) {
				continue;
			}
			projectile.setOwner(owner);
			projectile.setDeltaMovement(velocity.scale(-1.0D));
			projectile.hasImpulse = true;
			Vec3 at = projectile.position();
			SkillFxBroadcast.reflect(level, owner, field.skill, field.type, at, velocity.normalize(), 8.0D);
			if (level.getGameTime() >= field.lastFeedback) {
				field.lastFeedback = level.getGameTime() + 2;
				level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
						DshSounds.GUARD_PARRY, SoundSource.PLAYERS, 0.60F, 1.30F);
			}
		}
	}

	// ------------------------------------------------------------------
	// 伤害拦截
	// ------------------------------------------------------------------

	/**
	 * @return true = 让这一下正常结算；false = 已经被反射场吃掉（不扣血、不打断）。
	 */
	private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (!(entity instanceof ServerPlayer player)) {
			return true;
		}
		Field field = REFLECTION.get(player.getUUID());
		if (field == null || amount <= 0.0F) {
			return true;
		}
		if (Boolean.TRUE.equals(IN_REFLECT.get())) {
			return true;
		}
		// 虚空、/kill 这类「无视无敌」的伤害不吃反射，不然就是永久免死。
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		// 自己打自己、或反射伤害本身：放行，避免套娃。
		if (source.is(DshDamageTypes.VECTOR_REFLECT)) {
			return true;
		}
		Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
		if (attacker == null || attacker == player) {
			return true;
		}
		// 矢量反射是「身边一圈的场」：只反弹落在场内的来袭（半径 = 技能 range，v4.2 起 4.0，
		// 再给 1 格实体碰撞宽度余量）。远处的近战/施法来源不在场内 → 正常吃伤害。
		// 远处的箭矢 / 投射物依旧会在飞进场边界时被「掉头改主」（那是投射物扫描的活）。
		double reach = field.radius + 1.0D;
		if (attacker.distanceToSqr(player) > reach * reach) {
			return true;
		}
		if (!(player.level() instanceof ServerLevel level)) {
			return true;
		}
		IN_REFLECT.set(Boolean.TRUE);
		try {
			float back = (float) Math.min(amount * REFLECTION_BACKLASH, REFLECTION_CAP);
			if (attacker instanceof LivingEntity living && living.isAlive()) {
				Entity direct = source.getDirectEntity();
				living.hurt(DshDamageTypes.vectorReflect(level, player,
						direct != null && direct != living ? direct : null), back);
				Vec3 push = living.position().subtract(player.position());
				if (push.lengthSqr() > 1.0E-4D) {
					push = push.normalize().scale(0.55D);
					living.push(push.x, 0.22D, push.z);
					living.hurtMarked = true;
				}
			}
			long now = level.getGameTime();
			if (now >= field.lastFeedback) {
				field.lastFeedback = now + 2;
				Vec3 at = attacker.position().add(0.0D, attacker.getBbHeight() * 0.55D, 0.0D);
				Vec3 out = at.subtract(player.getEyePosition());
				if (out.lengthSqr() < 1.0E-4D) {
					out = player.getLookAngle().scale(-1.0D);
				}
				SkillFxBroadcast.reflect(level, player, field.skill, field.type, at, out.normalize(), amount);
				level.playSound(null, player.getX(), player.getY(), player.getZ(),
						DshSounds.GUARD_PARRY, SoundSource.PLAYERS, 0.85F, 1.30F);
				Dushiyineng.LOGGER.debug("[vector] {} 反射 {} 点伤害 → {}", player.getName().getString(),
						Math.round(amount * 10.0D) / 10.0D, attacker.getName().getString());
			}
			return false;
		} finally {
			IN_REFLECT.set(Boolean.FALSE);
		}
	}
}
