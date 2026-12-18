package com.sc.network;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

public interface ISyncedMenuSC {

    /**
     * Возвращает позицию блока, которому принадлежит открытое меню.
     */
    BlockPos getMenuBlockPos();

    /**
     * Применяет полученное от сервера состояние открытого меню.
     * Вызывается в основном потоке клиента.
     */
    void applySyncedState(long[] longs, List<SimpleFluidContent> fluids);

    /**
     * Обрабатывает действие клиента в основном потоке сервера.
     * Реализация обязана проверить принадлежность позиции текущему меню,
     * допустимость buttonId, диапазон arg и права игрока.
     */
    void handleClientButton(ServerPlayer player, BlockPos pos, int buttonId, int arg);

    default void handleConduitFilterAction(
            ServerPlayer player,
            BlockPos pos,
            int kindOrd,
            int sideOrd,
            int action,
            int slot,
            ItemStack sample
    ) {}

    default void applySyncedExtras(List<String> strings, List<ItemStack> ghostItems) {}

    default void handleExtraAction(
            ServerPlayer player,
            BlockPos pos,
            int action,
            int slot,
            String text,
            ItemStack sample
    ) {}
}
