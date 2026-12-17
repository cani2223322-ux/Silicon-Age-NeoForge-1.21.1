package com.sc.init;

import com.sc.manual.HandbookAndCommandsSC.ItemManualSC;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent11 {
    private SCContent11() {}

    public static final DeferredItem<ItemManualSC> MANUAL =
            SCRegistries.ITEMS.register(
                    "manual",
                    () -> new ItemManualSC(new Item.Properties().stacksTo(1))
            );

    static {
        SCBookLinks.bind(MANUAL, "intro.handbook");
    }

    public static void init() {}
}
