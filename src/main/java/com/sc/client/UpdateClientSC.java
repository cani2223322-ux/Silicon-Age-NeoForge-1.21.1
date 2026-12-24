package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.config.SCConfig;
import com.sc.util.UpdateCheckSC;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-side update notifier: once per game session, a few seconds after entering a world,
 * displays a clickable download link in chat if a newer Silicon Age (1.21.1) release is available.
 * Silent when already up-to-date, offline, or disabled in config (updates.check = false).
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class UpdateClientSC {

    private static final int DELAY_TICKS = 100;

    private static boolean told;
    private static int inWorld;

    private UpdateClientSC() {}

    /** True once the update check will no longer print anything this session; SiteMessageSC prints right after it. */
    public static boolean settled() {
        return told || !SCConfig.updateCheck();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (told) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            inWorld = 0;
            return;
        }
        UpdateCheckSC.startClient();
        if (++inWorld < DELAY_TICKS || !UpdateCheckSC.done()) {
            return;
        }
        told = true;
        UpdateCheckSC.Info i = UpdateCheckSC.newer();
        if (i == null) {
            return;
        }
        mc.player.sendSystemMessage(UpdateCheckSC.message(i));
        String lang = mc.getLanguageManager() != null ? mc.getLanguageManager().getSelected() : "en_us";
        boolean ru = lang != null && lang.toLowerCase().startsWith("ru");
        String[] notes = (ru && i.ru.length > 0) ? i.ru : i.en;
        for (String line : notes) {
            mc.player.sendSystemMessage(Component.literal(" - " + line).withStyle(ChatFormatting.GRAY));
        }
    }
}
