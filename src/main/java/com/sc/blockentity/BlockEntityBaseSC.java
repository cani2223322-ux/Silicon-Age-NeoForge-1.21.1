package com.sc.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public abstract class BlockEntityBaseSC extends BlockEntity implements IDismantlableSC {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    protected int loadedSchemaVersion = CURRENT_SCHEMA_VERSION;

    protected BlockEntityBaseSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("SchemaVersion", CURRENT_SCHEMA_VERSION);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        loadedSchemaVersion = tag.contains("SchemaVersion")
                ? Math.max(1, tag.getInt("SchemaVersion"))
                : 1;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public void markDirtyAndSync() {
        setChanged();

        if (level != null && !level.isClientSide) {
            com.sc.manual.HandbookAndCommandsSC.recordBlockUpdate(level, worldPosition, getBlockState());
            level.sendBlockUpdated(
                    worldPosition,
                    getBlockState(),
                    getBlockState(),
                    Block.UPDATE_ALL
            );
        }
    }

    public void saveToItemStack(ItemStack stack) {
    }

    public void applyPlacedFromItem(ItemStack stack) {
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        ItemStack tmp = new ItemStack(getBlockState().getBlock());
        saveToItemStack(tmp);
        if (tmp.has(com.sc.component.SCDataComponents.SAVED_MACHINE.get())) {
            components.set(
                    com.sc.component.SCDataComponents.SAVED_MACHINE.get(),
                    tmp.get(com.sc.component.SCDataComponents.SAVED_MACHINE.get())
            );
        }
    }

    @Override
    public ItemStack createDismantledStack() {
        ItemStack stack = new ItemStack(getBlockState().getBlock());
        saveToItemStack(stack);
        return stack;
    }
}
