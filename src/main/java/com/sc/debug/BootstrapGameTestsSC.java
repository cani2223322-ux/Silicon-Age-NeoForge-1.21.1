package com.sc.debug;

import com.sc.SiliconAgeMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class BootstrapGameTestsSC {

    private BootstrapGameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void modLoadsCleanly(GameTestHelper helper) {
        if (!"siliconage".equals(SiliconAgeMod.MODID)) {
            helper.fail("Unexpected MODID: " + SiliconAgeMod.MODID);
            return;
        }
        helper.succeed();
    }
}
