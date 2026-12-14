package com.dushiyineng.client.gear;

import com.dushiyineng.gear.DshGear;
import com.dushiyineng.gear.DshWeaponItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * 武器 geo 渲染器接线。
 *
 * <p>GeckoLib 4.x 通过 {@code GeoItem.getRenderProvider()} 拿到渲染器。
 * 每把武器一个独立实例：geo 文件按物品 id 取，不能共用同一个 model。
 */
public final class DshWeaponGeoRenderer {
	private DshWeaponGeoRenderer() {
	}

	public static void init() {
		for (Item item : DshGear.all()) {
			if (item instanceof DshWeaponItem weapon) {
				bind(weapon);
			}
		}
	}

	private static void bind(DshWeaponItem item) {
		item.setRenderProvider(new GeoRenderProvider() {
			private GeoItemRenderer<DshWeaponItem> renderer;

			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				if (renderer == null) {
					renderer = new GeoItemRenderer<>(new DshWeaponGeoModel());
				}
				return renderer;
			}
		});
	}
}
