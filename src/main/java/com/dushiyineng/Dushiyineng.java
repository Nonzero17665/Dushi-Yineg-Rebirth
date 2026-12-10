package com.dushiyineng;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.net.DshNetworking;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模组主入口。
 *
 * <p>只负责装配，不承载规则：世界规则住在 {@code core} 包的注册表与状态机里。
 */
public final class Dushiyineng implements ModInitializer {
	public static final String MOD_ID = "dushiyineng";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		DshAttachments.init();
		DshNetworking.init();
		SkillTable.register();
		LOGGER.info("[{}] 世界规则装载", MOD_ID);
	}
}
