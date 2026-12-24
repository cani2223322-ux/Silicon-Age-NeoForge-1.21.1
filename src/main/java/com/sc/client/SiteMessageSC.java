package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.config.SCConfig;
import com.sc.util.UpdateCheckSC;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-side welcome message on every world / server join (matches 1.7.10 SiteMessageSC):
 * displays clickable links to silicon-age.site ([Открыть сайт] [Гайды] [Справочник])
 * a few seconds after entering the world (right after UpdateClientSC, if any update is announced).
 * Can be disabled with site.message = false in client config.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SiteMessageSC {

    public static final String SITE = "https://silicon-age.site/";
    private static final int DELAY_TICKS = 120;
    private static final int MAX_WAIT_TICKS = 400;

    private static boolean told;
    private static int inWorld;

    private SiteMessageSC() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            inWorld = 0;
            told = false;
            return;
        }
        if (told || ++inWorld < DELAY_TICKS || (!UpdateClientSC.settled() && inWorld < MAX_WAIT_TICKS)) {
            return;
        }
        told = true;
        if (!SCConfig.siteMessage()) {
            return;
        }

        MutableComponent title = Component.literal("[Silicon Age] ")
                .withStyle(ChatFormatting.LIGHT_PURPLE);
        title.append(Component.translatable("sc.site.msg.title").withStyle(ChatFormatting.YELLOW));
        title.append(Component.literal(" "));
        title.append(UpdateCheckSC.link("sc.site.msg.address", SITE));
        mc.player.sendSystemMessage(title);

        mc.player.sendSystemMessage(
                Component.translatable("sc.site.msg.desc").withStyle(ChatFormatting.GRAY));

        MutableComponent links = Component.literal(" ");
        links.append(UpdateCheckSC.link("sc.site.msg.open", SITE));
        links.append(Component.literal("  "));
        links.append(UpdateCheckSC.link("sc.site.msg.guides", SITE + "guides.html"));
        links.append(Component.literal("  "));
        links.append(UpdateCheckSC.link("sc.site.msg.wiki", SITE + "wiki.html"));
        mc.player.sendSystemMessage(links);
    }
}
