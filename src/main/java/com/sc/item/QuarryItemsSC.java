package com.sc.item;

import com.sc.init.SCContent1;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.QuarryModuleKind;
import com.sc.worldgen.OreEntry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class QuarryItemsSC {

    private static final TagKey<Block> ORES = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));

    private QuarryItemsSC() {}

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void save(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static class ItemQuarryModuleSC extends Item {
        private final QuarryModuleKind kind;

        public ItemQuarryModuleSC(QuarryModuleKind kind, Item.Properties props) {
            super(props.stacksTo(kind.maxCount()));
            this.kind = kind;
        }

        public QuarryModuleKind getKind() {
            return kind;
        }

        public static @Nullable QuarryModuleKind kindOf(ItemStack stack) {
            return stack.getItem() instanceof ItemQuarryModuleSC item ? item.kind : null;
        }
    }

    public static class ItemDrillHeadSC extends Item {
        private final DrillHeadKind kind;

        public ItemDrillHeadSC(DrillHeadKind kind, Item.Properties props) {
            super(kind.isUnbreakable() ? props.stacksTo(1)
                    : props.stacksTo(1).durability(kind.durability()));
            this.kind = kind;
        }

        public DrillHeadKind getKind() {
            return kind;
        }

        public static @Nullable DrillHeadKind kindOf(ItemStack stack) {
            return stack.getItem() instanceof ItemDrillHeadSC item ? item.kind : null;
        }
    }

    public static class ItemAreaCardSC extends Item {
        public ItemAreaCardSC(Item.Properties props) {
            super(props.stacksTo(1));
        }

        private static int[] coords(BlockPos pos) {
            return new int[]{pos.getX(), pos.getY(), pos.getZ()};
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            Player player = ctx.getPlayer();
            if (player == null) return InteractionResult.PASS;
            if (player.isShiftKeyDown()) {
                return use(level, player, ctx.getHand()).getResult();
            }

            if (!level.isClientSide) {
                ItemStack stack = ctx.getItemInHand();
                BlockPos pos = ctx.getClickedPos();
                CompoundTag tag = data(stack);
                String dim = level.dimension().location().toString();
                boolean first = !dim.equals(tag.getString("Dim"))
                        || tag.getIntArray("A").length != 3
                        || tag.getIntArray("B").length == 3;

                if (first) {
                    tag.putIntArray("A", coords(pos));
                    tag.putString("Dim", dim);
                    tag.remove("B");
                } else {
                    tag.putIntArray("B", coords(pos));
                }
                save(stack, tag);
                player.displayClientMessage(Component.translatable(
                        first ? "sc.areacard.first" : "sc.areacard.second",
                        pos.getX(), pos.getY(), pos.getZ()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(
                Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);

            if (!level.isClientSide) {
                stack.remove(DataComponents.CUSTOM_DATA);
                player.displayClientMessage(
                        Component.translatable("sc.areacard.cleared"), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        public static @Nullable BoundingBox getArea(
                ItemStack stack, ResourceKey<Level> dim) {
            CompoundTag tag = data(stack);
            if (!dim.location().toString().equals(tag.getString("Dim"))) return null;
            int[] a = tag.getIntArray("A");
            int[] b = tag.getIntArray("B");
            if (a.length != 3 || b.length != 3) return null;
            return BoundingBox.fromCorners(
                    new BlockPos(a[0], a[1], a[2]),
                    new BlockPos(b[0], b[1], b[2]));
        }

        public static ItemStack createWithArea(
                Item cardItem, ResourceKey<Level> dim, BlockPos a, BlockPos b) {
            ItemStack stack = new ItemStack(cardItem);
            CompoundTag tag = data(stack);
            tag.putString("Dim", dim.location().toString());
            tag.putIntArray("A", coords(a));
            tag.putIntArray("B", coords(b));
            save(stack, tag);
            return stack;
        }
    }

    public static class ItemOreScannerSC extends Item {
        public ItemOreScannerSC(Item.Properties props) {
            super(props.stacksTo(1));
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            Player player = ctx.getPlayer();
            if (player == null) return InteractionResult.PASS;

            if (!level.isClientSide) {
                BlockPos center = ctx.getClickedPos();
                BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                int count = 0;
                int bottom = level.getMinBuildHeight();

                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        int x = center.getX() + dx;
                        int z = center.getZ() + dz;
                        for (int y = center.getY(); y >= bottom; y--) {
                            if (level.getBlockState(cursor.set(x, y, z)).is(ORES)) count++;
                        }
                    }
                }
                player.displayClientMessage(Component.translatableWithFallback(
                        "sc.orescanner.result", "Ore blocks (9x9): %s", count), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    public static class ItemOreLensSC extends Item {
        private static final String TARGET = "TargetOre";

        public ItemOreLensSC(Item.Properties props) {
            super(props.stacksTo(1));
        }

        private static boolean accepts(BlockState state) {
            if (state.is(ORES) || state.is(SCContent1.LIMESTONE.get())) return true;
            for (OreEntry ore : OreEntry.values()) {
                if (state.is(SCContent1.stoneOre(ore).get())
                        || state.is(SCContent1.deepslateOre(ore).get())) return true;
            }
            return false;
        }

        private static void tune(ItemStack stack, Block block) {
            CompoundTag tag = data(stack);
            tag.putString(TARGET, BuiltInRegistries.BLOCK.getKey(block).toString());
            save(stack, tag);
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            Player player = ctx.getPlayer();
            BlockState state = level.getBlockState(ctx.getClickedPos());
            if (player == null || !accepts(state)) return InteractionResult.PASS;

            if (!level.isClientSide) {
                tune(ctx.getItemInHand(), state.getBlock());
                player.displayClientMessage(Component.translatableWithFallback(
                        "sc.orelens.tuned", "Lens tuned to %s",
                        state.getBlock().getName()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        public static @Nullable Block targetBlockOf(ItemStack stack) {
            ResourceLocation id = ResourceLocation.tryParse(data(stack).getString(TARGET));
            return id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        }

        public static boolean isForeignModOre(ItemStack stack) {
            Block block = targetBlockOf(stack);
            if (block == null) return false;
            String namespace = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
            return !"siliconage".equals(namespace) && !"minecraft".equals(namespace);
        }

        public static ItemStack ofBlock(Item lensItem, Block oreBlock) {
            ItemStack stack = new ItemStack(lensItem);
            tune(stack, oreBlock);
            return stack;
        }
    }
}
