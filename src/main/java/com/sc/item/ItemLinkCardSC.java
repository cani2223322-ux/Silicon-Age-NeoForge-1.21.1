package com.sc.item;

import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.blockentity.BlockEntityWirelessSC.WirelessKind;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.LinkTarget;
import com.sc.energy.Tier;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class ItemLinkCardSC extends Item {

    private static final String TX_NODE_ID = "TxNodeId";

    public ItemLinkCardSC(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();

        if (player == null
                || !(level.getBlockEntity(pos) instanceof BlockEntityWirelessSC w)) {
            return InteractionResult.PASS;
        }

        if (level instanceof ServerLevel sl) {
            ItemStack stack = context.getItemInHand();

            switch (w.getKind()) {
                case QUANTUM -> tell(player, "sc.chat.wl.quantum");

                case TRANSMITTER -> {
                    stack.set(
                            SCDataComponents.LINK_TARGET.get(),
                            new LinkTarget(
                                    GlobalPos.of(sl.dimension(), pos),
                                    w.getTier().name()
                            )
                    );

                    CustomData.update(
                            DataComponents.CUSTOM_DATA,
                            stack,
                            tag -> tag.putLong(TX_NODE_ID, w.getNodeId())
                    );

                    tell(player, "sc.chat.wl.txsel",
                            w.getTier().name(), pos.getX(), pos.getY(), pos.getZ());
                }

                case RECEIVER -> linkReceiver(sl, player, stack, w);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void linkReceiver(
            ServerLevel sl,
            Player player,
            ItemStack stack,
            BlockEntityWirelessSC rx
    ) {
        LinkTarget selected = stack.get(SCDataComponents.LINK_TARGET.get());

        if (selected == null) {
            tell(player, "sc.chat.wl.notx");
            return;
        }

        GlobalPos target = selected.target();

        if (!sl.dimension().equals(target.dimension())) {
            tell(player, "sc.chat.wl.dimension");
            return;
        }

        CompoundTag tag = stack.getOrDefault(
                DataComponents.CUSTOM_DATA, CustomData.EMPTY
        ).copyTag();

        boolean hasNodeId = tag.contains(TX_NODE_ID, Tag.TAG_LONG);
        long txNodeId = tag.getLong(TX_NODE_ID);

        BlockEntityWirelessSC tx = hasNodeId
                ? BlockEntityWirelessSC.findLoaded(sl.getServer(), txNodeId)
                : null;

        if (tx == null
                && sl.hasChunkAt(target.pos())
                && sl.getBlockEntity(target.pos()) instanceof BlockEntityWirelessSC found
                && (!hasNodeId || found.getNodeId() == txNodeId)) {
            tx = found;
        }

        if (tx == null || tx.isRemoved()
                || tx.getKind() != WirelessKind.TRANSMITTER
                || (hasNodeId && tx.getNodeId() != txNodeId)) {
            tell(player, "sc.chat.wl.unloaded");
            return;
        }

        if (tx.getLevel() != sl) {
            tell(player, "sc.chat.wl.dimension");
            return;
        }

        Tier minTier = Tier.byOrdinal(
                Math.min(tx.getTier().ordinal(), rx.getTier().ordinal())
        );

        double distance = Math.sqrt(tx.getBlockPos().distSqr(rx.getBlockPos()));
        double range = BlockEntityWirelessSC.range(minTier);

        if (distance > range) {
            tell(player, "sc.chat.wl.range", format(distance), format(range));
            return;
        }

        BlockEntityWirelessSC.link(tx, rx);
        clearCard(stack);

        tell(player, "sc.chat.wl.linked",
                format(distance),
                format(BlockEntityWirelessSC.lossPct(distance, minTier)));
    }

    private static void clearCard(ItemStack stack) {
        stack.remove(SCDataComponents.LINK_TARGET.get());

        CompoundTag tag = stack.getOrDefault(
                DataComponents.CUSTOM_DATA, CustomData.EMPTY
        ).copyTag();

        tag.remove(TX_NODE_ID);

        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            clearCard(stack);
            tell(player, "sc.chat.wl.cleared");
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(SCDataComponents.LINK_TARGET.get());
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, tooltip, flag);

        LinkTarget selected = stack.get(SCDataComponents.LINK_TARGET.get());

        if (selected == null) {
            tooltip.add(Component.translatable("sc.tooltip.wl.empty")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }

        GlobalPos target = selected.target();
        BlockPos pos = target.pos();

        tooltip.add(Component.literal("TX [" + selected.label() + "]")
                .withStyle(ChatFormatting.AQUA));

        tooltip.add(Component.literal(target.dimension().location().toString())
                .withStyle(ChatFormatting.DARK_GRAY));

        tooltip.add(Component.literal(pos.toShortString())
                .withStyle(ChatFormatting.GRAY));

        tooltip.add(Component.translatable("sc.tooltip.wl.clear")
                .withStyle(ChatFormatting.YELLOW));
    }

    private static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
