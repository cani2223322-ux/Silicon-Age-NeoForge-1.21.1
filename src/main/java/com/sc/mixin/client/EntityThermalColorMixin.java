package com.sc.mixin.client;

import com.sc.item.ArmorVisionHelperSC;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Colors client-only helmet vision outlines (red for players, orange for hostiles, cyan for neutral).
 * Never overrides real team / spectral glowing colors.
 */
@Mixin(Entity.class)
public class EntityThermalColorMixin {

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void siliconage$helmetVisionColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() == null || !self.level().isClientSide || self.isCurrentlyGlowing() || self.getTeam() != null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        ArmorVisionHelperSC.VisionMode mode = ArmorVisionHelperSC.classifyTarget(mc.player, self);
        if (mode != ArmorVisionHelperSC.VisionMode.NONE) {
            int color = ArmorVisionHelperSC.outlineColor(mode, self);
            if (color >= 0) cir.setReturnValue(color);
        }
    }
}
