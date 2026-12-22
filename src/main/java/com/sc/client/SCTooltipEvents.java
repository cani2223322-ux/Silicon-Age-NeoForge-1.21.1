package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.util.SCTooltipProviderSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-side ItemTooltipEvent listener: injects 1.7.10-style Shift/Ctrl tooltips for every
 * SiliconAge item and block across Inventory, Creative Tabs, JEI, and EMI automatically.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SCTooltipEvents {

    private SCTooltipEvents() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getInstance();
        RecipeManager recipes = (mc.level != null) ? mc.level.getRecipeManager() : null;
        SCTooltipProviderSC.appendTooltip(
                event.getItemStack(),
                Screen.hasShiftDown(),
                Screen.hasControlDown(),
                recipes,
                event.getToolTip()
        );
    }
}
