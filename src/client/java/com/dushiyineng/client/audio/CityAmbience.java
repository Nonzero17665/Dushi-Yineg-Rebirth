package com.dushiyineng.client.audio;

import com.dushiyineng.city.CityService;
import com.dushiyineng.core.DshSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * 城市维度环境声。
 *
 * <p>进入城市维度时起一个循环的环境音（程序合成的车流底噪 + 远处车声 + 极轻鸣笛），
 * 离开维度就停。它不是服务端音效事件：只在这里本地播放，不占网络，也不随区块加载来回启停。
 */
public final class CityAmbience {
	private static final float VOLUME = 0.32F;
	private static SoundInstance instance;
	private static int inactiveTicks;

	private CityAmbience() {
	}

	public static void tick(Minecraft client) {
		Player player = client.player;
		boolean inCity = player != null && player.level() != null
				&& player.level().dimension().location().equals(CityService.CITY_KEY.location());
		if (!inCity) {
			if (instance != null) {
				client.getSoundManager().stop(instance);
				instance = null;
			}
			inactiveTicks = 0;
			return;
		}
		if (instance == null) {
			play(client);
			return;
		}
		if (client.getSoundManager().isActive(instance)) {
			inactiveTicks = 0;
			return;
		}
		// 音效资源重载/暂停可能让循环停掉；留一点宽限再重起，避免每 tick 重复排队。
		if (++inactiveTicks > 40) {
			play(client);
		}
	}

	private static void play(Minecraft client) {
		instance = new CityAmbienceSound();
		client.getSoundManager().play(instance);
		inactiveTicks = 0;
	}

	private static final class CityAmbienceSound extends SimpleSoundInstance {
		private CityAmbienceSound() {
			super(DshSounds.CITY_AMBIENCE, SoundSource.AMBIENT, VOLUME, 1.0F,
					SoundInstance.createUnseededRandom(), BlockPos.ZERO);
			this.looping = true;
			this.relative = true;
			this.attenuation = SoundInstance.Attenuation.NONE;
		}
	}
}
