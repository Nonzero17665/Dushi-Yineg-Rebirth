package com.dushiyineng.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 广告牌数据：ad 选择客户端预置广告图，尺寸固定 3×2 格。 */
public class CityBillboardBlockEntity extends BlockEntity {
	private int ad;

	public CityBillboardBlockEntity(BlockPos pos, BlockState state) {
		super(DshBlockEntities.CITY_BILLBOARD, pos, state);
	}

	public int ad() {
		return this.ad;
	}

	public void setAd(int ad) {
		this.ad = ad;
		this.setChanged();
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putInt("ad", this.ad);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.ad = tag.getInt("ad");
	}
}
