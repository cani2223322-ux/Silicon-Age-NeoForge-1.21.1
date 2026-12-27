package com.sc.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class LogisticsRouterSC {
    public static final int MAX_NODES = 1024;

    private static final Direction[] DIRECTIONS = Direction.values();

    private LogisticsRouterSC() {
    }

    private record Visit<N>(BlockPos pos, N node) {
    }

    private record Endpoint<N, H>(BlockPos pos, N node, Direction side, H handler) {
    }

    private record Network<N, H>(
            Map<BlockPos, BlockPos> parent,
            Map<BlockPos, N> nodes,
            List<Endpoint<N, H>> endpoints) {
    }

    private interface Channel<N, H> {
        @Nullable
        N asNode(@Nullable BlockEntity be);

        boolean connects(N node, Direction side);

        boolean inserts(N node, Direction side);

        @Nullable
        H handler(ServerLevel level, BlockPos pos, Direction side);
    }

    private static final Channel<ITubeNodeSC, IItemHandler> TUBES = new Channel<>() {
        @Override
        public ITubeNodeSC asNode(@Nullable BlockEntity be) {
            return be instanceof ITubeNodeSC tube ? tube : null;
        }

        @Override
        public boolean connects(ITubeNodeSC node, Direction side) {
            return node.canTubeConnect(side);
        }

        @Override
        public boolean inserts(ITubeNodeSC node, Direction side) {
            return node.getTubeMode(side).inserts(ConduitKind.TUBE);
        }

        @Override
        public IItemHandler handler(ServerLevel level, BlockPos pos, Direction side) {
            return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        }
    };

    private static Channel<IPipeNodeSC, IFluidHandler> pipes(PipeType type,
                                                            FluidStack fluid) {
        return new Channel<>() {
            @Override
            public IPipeNodeSC asNode(@Nullable BlockEntity be) {
                return be instanceof IPipeNodeSC pipe ? pipe : null;
            }

            @Override
            public boolean connects(IPipeNodeSC node, Direction side) {
                return node.getPipeType() == type && node.canPipeConnect(side);
            }

            @Override
            public boolean inserts(IPipeNodeSC node, Direction side) {
                return node.getPipeMode(side).inserts(ConduitKind.PIPE)
                        && node.allowsPipeFluid(side, fluid);
            }

            @Override
            public IFluidHandler handler(ServerLevel level, BlockPos pos, Direction side) {
                return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
            }
        };
    }

    private static <N, H> Network<N, H> scan(
            ServerLevel level, BlockPos startPos, N startNode,
            Channel<N, H> channel, @Nullable BlockPos sourcePos,
            @Nullable Direction sourceFace, int seed) {

        Map<BlockPos, BlockPos> parent = new HashMap<>();
        Map<BlockPos, N> nodes = new HashMap<>();
        List<Endpoint<N, H>> endpoints = new ArrayList<>();
        ArrayDeque<Visit<N>> queue = new ArrayDeque<>();

        BlockPos root = startPos.immutable();
        nodes.put(root, startNode);
        parent.put(root, null);
        queue.addLast(new Visit<>(root, startNode));

        while (!queue.isEmpty()) {
            int layerSize = queue.size();
            int first = endpoints.size();

            for (int i = 0; i < layerSize; i++) {
                Visit<N> current = queue.removeFirst();
                BlockPos pos = current.pos();
                N node = current.node();

                for (Direction dir : DIRECTIONS) {
                    if (!channel.connects(node, dir)) {
                        continue;
                    }

                    BlockPos next = pos.relative(dir);
                    if (nodes.containsKey(next) || !level.hasChunkAt(next)) {
                        continue;
                    }

                    Direction opposite = dir.getOpposite();
                    N neighbor = channel.asNode(level.getBlockEntity(next));

                    if (neighbor != null) {
                        if (nodes.size() < MAX_NODES
                                && channel.connects(neighbor, opposite)) {
                            nodes.put(next, neighbor);
                            parent.put(next, pos);
                            queue.addLast(new Visit<>(next, neighbor));
                        }
                        continue;
                    }

                    if (next.equals(sourcePos) && opposite == sourceFace) {
                        continue;
                    }
                    if (!channel.inserts(node, dir)) {
                        continue;
                    }

                    H handler = channel.handler(level, next, opposite);
                    if (handler != null) {
                        endpoints.add(new Endpoint<>(pos, node, dir, handler));
                    }
                }
            }

            int count = endpoints.size() - first;
            if (count > 1) {
                Collections.rotate(endpoints.subList(first, endpoints.size()),
                        -Math.floorMod(seed, count));
            }
        }

        return new Network<>(parent, nodes, endpoints);
    }

    public static int routeFluidFrom(
            ServerLevel level, BlockPos startPos, IPipeNodeSC startNode,
            Direction extractSide, int maxMb,
            @Nullable Predicate<FluidStack> extractFilter, int roundRobinSeed) {

        PipeType type = startNode.getPipeType();
        if (maxMb <= 0 || type == null
                || !startNode.getPipeMode(extractSide).extracts(ConduitKind.PIPE)) {
            return 0;
        }

        BlockPos sourcePos = startPos.relative(extractSide);
        Direction sourceFace = extractSide.getOpposite();

        if (!level.hasChunkAt(sourcePos)
                || level.getBlockEntity(sourcePos) instanceof IPipeNodeSC) {
            return 0;
        }

        IFluidHandler source = level.getCapability(
                Capabilities.FluidHandler.BLOCK, sourcePos, sourceFace);
        if (source == null) {
            return 0;
        }

        int tanks = source.getTanks();
        for (int t = 0; t < tanks; t++) {
            FluidStack inTank = source.getFluidInTank(t);
            if (inTank.isEmpty()) continue;
            FluidStack req = inTank.copyWithAmount(Math.min(maxMb, inTank.getAmount()));
            FluidStack sim = source.drain(req, FluidAction.SIMULATE);
            if (sim.isEmpty()
                    || (extractFilter != null && !extractFilter.test(sim))
                    || !startNode.allowsPipeFluid(extractSide, sim)) {
                continue;
            }
            int moved = distributeFluid(level, startPos, startNode, type, source,
                    sourcePos, sourceFace, sim, maxMb, roundRobinSeed);
            if (moved > 0) {
                return moved;
            }
        }
        return 0;
    }

    public static int pushInternalFluid(
            ServerLevel level, BlockPos startPos, IPipeNodeSC startNode,
            FluidTank internalTank, int maxMb, int roundRobinSeed) {

        PipeType type = startNode.getPipeType();
        if (maxMb <= 0 || type == null) {
            return 0;
        }

        FluidStack sim = internalTank.drain(maxMb, FluidAction.SIMULATE);
        if (sim.isEmpty()) {
            return 0;
        }

        return distributeFluid(level, startPos, startNode, type, internalTank,
                null, null, sim, maxMb, roundRobinSeed);
    }

    private static int distributeFluid(
            ServerLevel level, BlockPos startPos, IPipeNodeSC startNode,
            PipeType type, IFluidHandler source,
            @Nullable BlockPos sourcePos, @Nullable Direction sourceFace,
            FluidStack sim, int maxMb, int seed) {

        Network<IPipeNodeSC, IFluidHandler> network = scan(
                level, startPos, startNode, pipes(type, sim),
                sourcePos, sourceFace, seed);

        int remaining = Math.min(maxMb, sim.getAmount());
        int total = 0;

        for (Endpoint<IPipeNodeSC, IFluidHandler> end : network.endpoints()) {
            if (remaining <= 0) {
                break;
            }

            IFluidHandler target = end.handler();
            if (target == source) {
                continue;
            }
            if (sourcePos != null) {
                BlockPos targetPos = end.pos().relative(end.side());
                if (targetPos.equals(sourcePos)) {
                    continue;
                }
                if (level.getBlockEntity(sourcePos) instanceof com.sc.block.BlockFactoryPartSC.HatchBlockEntity sh
                        && level.getBlockEntity(targetPos) instanceof com.sc.block.BlockFactoryPartSC.HatchBlockEntity th) {
                    var sc = sh.resolveController();
                    if (sc != null && sc == th.resolveController()) {
                        continue;
                    }
                }
            }

            FluidStack offered = sim.copyWithAmount(remaining);
            int accepted = Math.min(remaining,
                    target.fill(offered, FluidAction.SIMULATE));
            if (accepted <= 0) {
                continue;
            }

            FluidStack drained = source.drain(
                    sim.copyWithAmount(accepted), FluidAction.EXECUTE);
            if (drained.isEmpty()) {
                break;
            }

            if (!FluidStack.isSameFluidSameComponents(sim, drained)
                    || drained.getAmount() > accepted) {
                source.fill(drained, FluidAction.EXECUTE);
                break;
            }

            int filled = Math.clamp(
                    target.fill(drained.copy(), FluidAction.EXECUTE),
                    0, drained.getAmount());

            int remainder = drained.getAmount() - filled;
            boolean restored = remainder == 0;
            if (!restored) {
                FluidStack remStack = drained.copyWithAmount(remainder);
                if (source instanceof FluidTank) {
                    int back = source.fill(remStack, FluidAction.EXECUTE);
                    remainder -= back;
                    restored = remainder <= 0;
                    remStack = remainder > 0 ? drained.copyWithAmount(remainder) : FluidStack.EMPTY;
                }
                if (!remStack.isEmpty()) {
                    FluidTank buf = null;
                    if (startNode instanceof com.sc.blockentity.BlockEntityConduitBundleSC b) {
                        buf = b.getInternalPipeTank();
                    } else if (startNode instanceof com.sc.blockentity.BlockEntityPipeSC p) {
                        buf = p.getInternalBufferTank();
                    }
                    if (buf != null) {
                        int stored = buf.fill(remStack, FluidAction.EXECUTE);
                        remainder -= stored;
                        restored = remainder <= 0;
                    }
                }
            }

            if (filled > 0) {
                total += filled;
                remaining -= filled;
                notifyPath(network, end.pos(), drained.copyWithAmount(filled));
            }

            // NeoForge handlers cannot guarantee rollback into an output-only source.
            if (!restored) {
                break;
            }
        }

        return total;
    }

    private static void notifyPath(
            Network<IPipeNodeSC, IFluidHandler> network,
            BlockPos endPos, FluidStack delivered) {

        ArrayDeque<IPipeNodeSC> path = new ArrayDeque<>();

        for (BlockPos pos = endPos; pos != null; pos = network.parent().get(pos)) {
            path.addFirst(network.nodes().get(pos));
        }

        for (IPipeNodeSC node : path) {
            node.notifyFluidPassed(delivered.copy());
        }
    }

    public static int routeItemsFrom(
            ServerLevel level, BlockPos startPos, ITubeNodeSC startNode,
            Direction extractSide, int maxItems,
            @Nullable Predicate<ItemStack> extractFilter, int roundRobinSeed) {

        if (maxItems <= 0 || !startNode.hasTube()
                || !startNode.getTubeMode(extractSide).extracts(ConduitKind.TUBE)) {
            return 0;
        }

        BlockPos sourcePos = startPos.relative(extractSide);
        Direction sourceFace = extractSide.getOpposite();

        if (!level.hasChunkAt(sourcePos)
                || level.getBlockEntity(sourcePos) instanceof ITubeNodeSC) {
            return 0;
        }

        IItemHandler source = level.getCapability(
                Capabilities.ItemHandler.BLOCK, sourcePos, sourceFace);
        if (source == null) {
            return 0;
        }

        Network<ITubeNodeSC, IItemHandler> network = null;
        java.util.HashSet<ItemStackKey> failedKeys = null;
        int total = 0;

        for (int slot = 0; slot < source.getSlots() && total < maxItems; slot++) {
            ItemStack candidate = source.extractItem(slot, maxItems - total, true);

            if (candidate.isEmpty()
                    || (extractFilter != null && !extractFilter.test(candidate))
                    || !startNode.allowsTubeItem(extractSide, candidate)) {
                continue;
            }

            ItemStackKey key = new ItemStackKey(candidate.getItem(), candidate.getComponentsPatch());
            if (failedKeys != null && failedKeys.contains(key)) {
                continue;
            }

            if (network == null) {
                network = scan(level, startPos, startNode, TUBES,
                        sourcePos, sourceFace, roundRobinSeed);
                if (network.endpoints().isEmpty()) {
                    return 0;
                }
            }

            int remaining = Math.min(candidate.getCount(), maxItems - total);
            int slotDelivered = 0;

            for (Endpoint<ITubeNodeSC, IItemHandler> end : network.endpoints()) {
                if (remaining <= 0) {
                    break;
                }

                IItemHandler target = end.handler();
                ItemStack offered = candidate.copyWithCount(remaining);

                if (target == source || !end.node().allowsTubeItem(end.side(), offered)) {
                    continue;
                }

                ItemStack simulatedRemainder =
                        ItemHandlerHelper.insertItem(target, offered, true);
                int accepted = remaining - simulatedRemainder.getCount();
                if (accepted <= 0) {
                    continue;
                }

                ItemStack extracted = source.extractItem(slot, accepted, false);
                if (extracted.isEmpty()) {
                    break;
                }

                if (!ItemStack.isSameItemSameComponents(candidate, extracted)
                        || extracted.getCount() > accepted) {
                    restoreItems(level, sourcePos, source, slot, extracted);
                    break;
                }

                int extractedCount = extracted.getCount();
                ItemStack remainder =
                        ItemHandlerHelper.insertItem(target, extracted, false);
                int delivered = extractedCount - remainder.getCount();

                if (!remainder.isEmpty()) {
                    restoreItems(level, sourcePos, source, slot, remainder);
                }

                total += delivered;
                slotDelivered += delivered;
                remaining -= delivered;
            }
            if (slotDelivered == 0) {
                if (failedKeys == null) failedKeys = new java.util.HashSet<>();
                failedKeys.add(key);
            }
        }

        return total;
    }

    private record ItemStackKey(net.minecraft.world.item.Item item,
                                net.minecraft.core.component.DataComponentPatch patch) {}

    private static void restoreItems(ServerLevel level, BlockPos sourcePos,
                                     IItemHandler source, int slot, ItemStack stack) {
        ItemStack remainder = source.insertItem(slot, stack, false);

        if (!remainder.isEmpty()) {
            remainder = ItemHandlerHelper.insertItem(source, remainder, false);
        }

        if (!remainder.isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(
                    level, sourcePos.getX() + 0.5,
                    sourcePos.getY() + 0.5, sourcePos.getZ() + 0.5, remainder);
        }
    }
}
