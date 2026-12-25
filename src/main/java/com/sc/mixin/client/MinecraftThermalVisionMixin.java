package com.sc.mixin.client;

import com.sc.item.ArmorVisionHelperSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only hook for helmet Thermal Vision and Threat Scanner outlines.
 * Ensures only the local player wearing the active chip sees highlighted entities.
 */
@Mixin(Minecraft.class)
public class MinecraftThermalVisionMixin {

    @Shadow
    public LocalPlayer player;

    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void siliconage$helmetVisionGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        if (ArmorVisionHelperSC.classifyTarget(this.player, entity) != ArmorVisionHelperSC.VisionMode.NONE) {
            cir.setReturnValue(true);
        }
    }
}
