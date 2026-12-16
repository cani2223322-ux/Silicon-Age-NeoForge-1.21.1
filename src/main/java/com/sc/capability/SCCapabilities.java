package com.sc.capability;

import com.sc.SiliconAgeMod;
import com.sc.energy.ICableNodeSC;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.energy.IEnergyItemSC;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import org.jetbrains.annotations.Nullable;

public final class SCCapabilities {

    public static final BlockCapability<IEnergyHandlerSC, @Nullable Direction>
            EU_BLOCK = BlockCapability.createSided(
                    SiliconAgeMod.id("eu_block"),
                    IEnergyHandlerSC.class
            );

    public static final BlockCapability<ICableNodeSC, @Nullable Direction>
            CABLE_BLOCK = BlockCapability.createSided(
                    SiliconAgeMod.id("cable_block"),
                    ICableNodeSC.class
            );

    public static final ItemCapability<IEnergyItemSC, @Nullable Void>
            EU_ITEM = ItemCapability.createVoid(
                    SiliconAgeMod.id("eu_item"),
                    IEnergyItemSC.class
            );

    private SCCapabilities() {
    }
}
