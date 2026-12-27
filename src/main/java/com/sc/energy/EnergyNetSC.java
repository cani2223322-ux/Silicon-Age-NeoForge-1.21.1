package com.sc.energy;

import com.sc.capability.SCCapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public final class EnergyNetSC {

    private static final EnergyNetSC INSTANCE = new EnergyNetSC();
    private static final int MAX_NETWORK_CABLES = 8192;
    private static final int MAX_LINE_SCAN_CABLES = 4096;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final Map<ServerLevel, LevelData> levels = new IdentityHashMap<>();
    private boolean registered;

    private EnergyNetSC() {
    }

    public static EnergyNetSC instance() {
        return INSTANCE;
    }

    public static void registerEvents(IEventBus forgeBus) {
        if (INSTANCE.registered) {
            return;
        }

        forgeBus.addListener(INSTANCE::onLevelTick);
        forgeBus.addListener(INSTANCE::onLevelUnload);
        forgeBus.addListener(INSTANCE::onServerStopped);
        INSTANCE.registered = true;
    }

    private static final class LevelData {
        final Set<BlockPos> nodes = new LinkedHashSet<>();
        final Set<BlockPos> liveBareCables = new HashSet<>();
        List<CableNetwork> networks = List.of();
        List<DirectPair> directPairs = List.of();
        long version;
        long builtVersion = -1;
        int cursor;
    }

    private record DirectPair(BlockPos from, BlockPos to, Direction direction) {
    }

    private record Endpoint(BlockPos pos, Direction face, BlockPos cable) {
    }

    private record CableNetwork(
            CableType cableType,
            Map<BlockPos, List<BlockPos>> edges,
            List<Endpoint> endpoints,
            Map<BlockPos, Map<BlockPos, Integer>> distanceCache
    ) {
        CableNetwork(CableType cableType, Map<BlockPos, List<BlockPos>> edges, List<Endpoint> endpoints) {
            this(cableType, edges, endpoints, new HashMap<>());
        }
    }

    private record Port(Endpoint endpoint, IEnergyHandlerSC handler) {
    }

    private record Route(Port supplier, long loss) {
    }

    private static final class Consumer {
        final Port port;
        final List<Route> routes;
        final Set<BlockPos> paidSources = new HashSet<>();
        long remaining;
        long delivered;

        Consumer(Port port, List<Route> routes, long remaining) {
            this.port = port;
            this.routes = routes;
            this.remaining = remaining;
        }

        long minimumUnpaidLoss() {
            long minimum = Long.MAX_VALUE;

            for (Route route : routes) {
                if (paidSources.contains(route.supplier().endpoint().pos())) {
                    return 0L;
                }

                minimum = Math.min(minimum, route.loss());
            }

            return minimum;
        }
    }

    public void addNode(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            LevelData data = levels.computeIfAbsent(server, ignored -> new LevelData());

            if (data.nodes.add(pos.immutable())) {
                data.version++;
            }
        }
    }

    public void removeNode(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            LevelData data = levels.get(server);

            if (data != null && data.nodes.remove(pos)) {
                data.version++;
            }
        }
    }

    public void invalidate(@Nullable Level level) {
        if (level == null) {
            levels.values().forEach(data -> data.version++);
        } else if (level instanceof ServerLevel server) {
            LevelData data = levels.get(server);

            if (data != null) {
                data.version++;
            }
        }
    }

    public void clearAll() {
        levels.clear();
    }

    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            levels.remove(level);
        }
    }

    private void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    private void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        LevelData data = levels.get(level);

        if (data == null) {
            return;
        }

        if (data.builtVersion != data.version) {
            rebuild(level, data);
        }

        long version = data.builtVersion;

        if (version != data.version) {
            return;
        }

        data.cursor++;
        data.liveBareCables.clear();

        for (DirectPair pair : data.directPairs) {
            transferDirect(level, pair);

            if (data.version != version) {
                return;
            }
        }

        for (CableNetwork network : data.networks) {
            transferNetwork(level, data, network);

            if (data.version != version) {
                return;
            }
        }
    }

    @Nullable
    private static ICableNodeSC cable(Level level, BlockPos pos, @Nullable Direction face) {
        return level.hasChunkAt(pos)
                ? level.getCapability(SCCapabilities.CABLE_BLOCK, pos, face)
                : null;
    }

    @Nullable
    private static IEnergyHandlerSC energy(Level level, BlockPos pos, Direction face) {
        return level.hasChunkAt(pos)
                ? level.getCapability(SCCapabilities.EU_BLOCK, pos, face)
                : null;
    }

    @Nullable
    private static ICableNodeSC findCable(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }

        ICableNodeSC node = cable(level, pos, null);

        if (node != null) {
            return node;
        }

        for (Direction face : DIRECTIONS) {
            node = cable(level, pos, face);

            if (node != null) {
                return node;
            }
        }

        return null;
    }

    private void rebuild(ServerLevel level, LevelData data) {
        long version = data.version;
        Set<BlockPos> visited = new HashSet<>();
        Set<DirectPair> pairs = new LinkedHashSet<>();
        List<CableNetwork> networks = new ArrayList<>();

        for (BlockPos pos : List.copyOf(data.nodes)) {
            if (!level.hasChunkAt(pos) || visited.contains(pos)) {
                continue;
            }

            ICableNodeSC node = findCable(level, pos);

            if (node != null) {
                networks.add(buildNetwork(level, pos, node.getCableType(), visited));
                continue;
            }

            for (Direction direction : DIRECTIONS) {
                BlockPos neighbor = pos.relative(direction);
                Direction opposite = direction.getOpposite();

                if (!level.hasChunkAt(neighbor)
                        || findCable(level, neighbor) != null) {
                    continue;
                }

                IEnergyHandlerSC first = energy(level, pos, direction);
                IEnergyHandlerSC second = energy(level, neighbor, opposite);

                if (first != null && second != null
                        && first.canConnectEnergy(direction)
                        && second.canConnectEnergy(opposite)) {
                    pairs.add(new DirectPair(pos, neighbor, direction));
                    pairs.add(new DirectPair(neighbor, pos, opposite));
                }
            }
        }

        data.networks = List.copyOf(networks);
        data.directPairs = List.copyOf(pairs);
        data.builtVersion = version;
    }

    private CableNetwork buildNetwork(
            ServerLevel level,
            BlockPos start,
            CableType type,
            Set<BlockPos> visited
    ) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Map<BlockPos, List<BlockPos>> edges = new LinkedHashMap<>();
        List<Endpoint> endpoints = new ArrayList<>();

        visited.add(start);
        edges.put(start, new ArrayList<>(6));
        queue.addLast(start);

        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();

            if (!level.hasChunkAt(pos)) {
                continue;
            }

            for (Direction direction : DIRECTIONS) {
                BlockPos neighbor = pos.relative(direction);
                Direction opposite = direction.getOpposite();

                if (!level.hasChunkAt(neighbor)) {
                    continue;
                }

                ICableNodeSC current = cable(level, pos, direction);

                if (current == null || current.getCableType() != type
                        || !current.canCableConnect(direction)) {
                    continue;
                }

                ICableNodeSC next = cable(level, neighbor, opposite);

                if (next != null) {
                    if (next.getCableType() != type
                            || !next.canCableConnect(opposite)) {
                        continue;
                    }

                    if (!edges.containsKey(neighbor)) {
                        if (edges.size() >= MAX_NETWORK_CABLES
                                || !visited.add(neighbor)) {
                            continue;
                        }

                        edges.put(neighbor, new ArrayList<>(6));
                        queue.addLast(neighbor);
                    }

                    edges.get(pos).add(neighbor);
                    continue;
                }

                if (findCable(level, neighbor) != null) {
                    continue;
                }

                IEnergyHandlerSC handler = energy(level, neighbor, opposite);

                if (handler != null && handler.canConnectEnergy(opposite)) {
                    endpoints.add(new Endpoint(neighbor, opposite, pos));
                }
            }
        }

        return new CableNetwork(type, edges, List.copyOf(endpoints));
    }

    private void transferDirect(ServerLevel level, DirectPair pair) {
        Direction direction = pair.direction();
        Direction opposite = direction.getOpposite();

        IEnergyHandlerSC src = energy(level, pair.from(), direction);
        IEnergyHandlerSC dst = energy(level, pair.to(), opposite);

        if (src == null || dst == null || src == dst
                || !src.canConnectEnergy(direction)
                || !dst.canConnectEnergy(opposite)
                || !src.isEnergySource(direction)
                || !dst.isEnergySink(opposite)) {
            return;
        }

        long offered = src.offerableEnergy();
        long demanded = dst.demandedEnergy();

        if (offered <= 0L || demanded <= 0L) {
            return;
        }

        Tier output = src.outputTier();

        if (overvoltage(level, pair.to(), dst, output)) {
            return;
        }

        int voltage = output.getVoltage();
        long amount = Math.min(offered, demanded);

        long simExtract = src.extractEnergy(amount, true);

        if (simExtract <= 0L) {
            return;
        }

        long simAccept = dst.receiveEnergy(opposite, voltage, simExtract, true);

        if (simAccept <= 0L
                || !level.hasChunkAt(pair.from())
                || !level.hasChunkAt(pair.to())) {
            return;
        }

        long extracted = src.extractEnergy(simAccept, false);

        if (extracted <= 0L || !level.hasChunkAt(pair.to())) {
            return;
        }

        // Any amount rejected after extraction is lost. Never credit unspent EU.
        dst.receiveEnergy(opposite, voltage, extracted, false);
    }

    private boolean overvoltage(
            ServerLevel level,
            BlockPos pos,
            IEnergyHandlerSC receiver,
            Tier packetTier
    ) {
        if (!level.hasChunkAt(pos) || receiver.demandedEnergy() <= 0L) {
            return false;
        }

        Tier input = receiver.inputTier();
        boolean acceptsAny = receiver.acceptsAnyVoltage();

        if (acceptsAny || input.excessTiersOf(packetTier) <= 0) {
            return false;
        }

        receiver.onOvervoltage(packetTier);

        // Transformer Circuit Breaker: safely trip power OFF instead of exploding on live cable overvoltage!
        if (receiver instanceof com.sc.blockentity.BlockEntityTransformerSC tr
                && tr.tripBreakerOnOvervoltage(packetTier)) {
            invalidate(level);
            return true;
        }

        if (level.hasChunkAt(pos)) {
            ExplosionLogic.checkOvervoltageAndExplode(
                    level, pos, level.getBlockEntity(pos),
                    input, acceptsAny, packetTier
            );
        }

        if (com.sc.config.SCConfig.explosions() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) == null) {
            invalidate(level);
        }
        return true;
    }

    private void transferNetwork(
            ServerLevel level,
            LevelData data,
            CableNetwork net
    ) {
        CableType type = net.cableType();
        List<Port> sources = new ArrayList<>();
        List<Port> sinks = new ArrayList<>();
        Set<BlockPos> sourcePositions = new HashSet<>();
        Set<BlockPos> sinkPositions = new HashSet<>();
        Tier activeSourceTier = null;

        for (Endpoint endpoint : net.endpoints()) {
            if (!level.hasChunkAt(endpoint.cable())) {
                continue;
            }

            Direction face = endpoint.face();
            IEnergyHandlerSC handler = energy(level, endpoint.pos(), face);

            if (handler == null || !handler.canConnectEnergy(face)) {
                continue;
            }

            Port port = new Port(endpoint, handler);

            if (handler.isEnergySource(face)) {
                sourcePositions.add(endpoint.pos());

                if (handler.offerableEnergy() > 0L) {
                    Tier output = handler.outputTier();

                    if (output.ordinal() > type.tier.ordinal()) {
                        ICableNodeSC touching = cable(
                                level, endpoint.cable(), face.getOpposite()
                        );

                        if (touching != null && touching.getCableType() == type) {
                            touching.burnOutCable("Overvolted by " + output);

                            if (level.hasChunkAt(endpoint.cable())) {
                                ExplosionLogic.fizzle(level, endpoint.cable());
                            }
                        }

                        invalidate(level);
                        return;
                    }

                    sources.add(port);

                    if (activeSourceTier == null
                            || output.ordinal() > activeSourceTier.ordinal()) {
                        activeSourceTier = output;
                    }
                }
            }

            if (handler.isEnergySink(face)) {
                sinkPositions.add(endpoint.pos());

                if (handler.demandedEnergy() > 0L) {
                    sinks.add(port);
                }
            }
        }

        if (activeSourceTier == null || sinks.isEmpty()) {
            return;
        }

        // Cable rating limits safe voltage. It never raises packet voltage.
        for (Port sink : sinks) {
            if (overvoltage(
                    level, sink.endpoint().pos(), sink.handler(), activeSourceTier
            )) {
                return;
            }
        }

        List<Port> generators = new ArrayList<>();
        List<Port> buffersOut = new ArrayList<>();
        List<Port> consumers = new ArrayList<>();
        List<Port> buffersIn = new ArrayList<>();

        for (Port source : sources) {
            (sinkPositions.contains(source.endpoint().pos())
                    ? buffersOut : generators).add(source);
        }

        for (Port sink : sinks) {
            (sourcePositions.contains(sink.endpoint().pos())
                    ? buffersIn : consumers).add(sink);
        }

        int voltage = activeSourceTier.getVoltage();
        long initialBudget = type.maxThroughput();
        long budget = initialBudget;

        budget -= distribute(
                level, data, net, generators, consumers, voltage, budget
        );

        if (data.version != data.builtVersion || budget <= 0L) {
            if (!type.insulated && budget < initialBudget) {
                data.liveBareCables.addAll(net.edges().keySet());
            }
            return;
        }

        long buffered = distribute(
                level, data, net, buffersOut, consumers, voltage, budget
        );

        budget -= buffered;

        if (data.version == data.builtVersion && budget > 0L && buffered == 0L) {
            budget -= distribute(level, data, net, generators, buffersIn, voltage, budget);
        }

        if (!type.insulated && budget < initialBudget) {
            data.liveBareCables.addAll(net.edges().keySet());
        }
    }

    public boolean isBareCableLive(ServerLevel level, BlockPos pos) {
        LevelData data = levels.get(level);
        return data != null && data.liveBareCables.contains(pos);
    }

    /**
     * Iterative BFS from one receiving cable.
     * Distance includes both endpoint cables, counting a shared cable once.
     */
    private static Map<BlockPos, Integer> distances(
            ServerLevel level,
            CableNetwork net,
            BlockPos start
    ) {
        Map<BlockPos, Integer> cached = net.distanceCache().get(start);
        if (cached != null) {
            return cached;
        }

        Map<BlockPos, Integer> distance = new HashMap<>();

        if (!level.hasChunkAt(start) || !net.edges().containsKey(start)) {
            return distance;
        }

        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        distance.put(start, 1);
        queue.addLast(start);

        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();

            if (!level.hasChunkAt(pos)) {
                continue;
            }

            int nextDistance = distance.get(pos) + 1;

            for (BlockPos next : net.edges().get(pos)) {
                if (level.hasChunkAt(next)
                        && distance.putIfAbsent(next, nextDistance) == null) {
                    queue.addLast(next);
                }
            }
        }

        net.distanceCache().put(start, distance);
        return distance;
    }

    /**
     * Select the shortest reachable connection for each physical supplier.
     * Stable sorting preserves round-robin ordering among equal-loss routes.
     */
    private static List<Route> routesFor(
            ServerLevel level,
            CableNetwork net,
            List<Port> suppliers,
            Port target
    ) {
        Map<BlockPos, Integer> distance = distances(
                level, net, target.endpoint().cable()
        );

        Map<BlockPos, Route> uniqueRoutes = new LinkedHashMap<>();

        for (Port supplier : suppliers) {
            Endpoint endpoint = supplier.endpoint();

            if (supplier.handler() == target.handler()
                    || endpoint.pos().equals(target.endpoint().pos())
                    || !level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())) {
                continue;
            }

            Integer length = distance.get(endpoint.cable());

            if (length == null) {
                continue;
            }

            long loss = (long) length * net.cableType().lossPerBlock;
            Route previous = uniqueRoutes.get(endpoint.pos());

            if (previous == null || loss < previous.loss()) {
                uniqueRoutes.put(endpoint.pos(), new Route(supplier, loss));
            }
        }

        List<Route> routes = new ArrayList<>(uniqueRoutes.values());
        routes.sort(Comparator.comparingLong(Route::loss));

        return routes;
    }

    private long distribute(
            ServerLevel level,
            LevelData data,
            CableNetwork net,
            List<Port> suppliers,
            List<Port> targets,
            int voltage,
            long budget
    ) {
        if (budget <= 0L || suppliers.isEmpty() || targets.isEmpty()) {
            return 0L;
        }

        List<Port> active = new ArrayList<>();
        Set<BlockPos> uniqueSources = new HashSet<>();
        long available = 0L;

        for (Port supplier : suppliers) {
            Endpoint endpoint = supplier.endpoint();

            if (!level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())) {
                continue;
            }

            IEnergyHandlerSC handler = supplier.handler();
            long offer = Math.min(budget, handler.offerableEnergy());

            if (offer <= 0L) {
                continue;
            }

            long simulated = handler.extractEnergy(offer, true);

            if (simulated <= 0L) {
                continue;
            }

            active.add(supplier);

            if (uniqueSources.add(endpoint.pos())) {
                available += Math.min(budget - available, simulated);
            }
        }

        if (available <= 0L) {
            return 0L;
        }

        Collections.rotate(active, Math.floorMod(data.cursor, active.size()));

        Map<BlockPos, Consumer> uniqueTargets = new LinkedHashMap<>();

        for (Port target : targets) {
            Endpoint endpoint = target.endpoint();

            if (!level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())
                    || uniqueSources.contains(endpoint.pos())) {
                continue;
            }

            long demand = Math.min(available, target.handler().demandedEnergy());

            if (demand <= 0L) {
                continue;
            }

            List<Route> routes = routesFor(level, net, active, target);

            if (routes.isEmpty()) {
                continue;
            }

            long minimumLoss = Long.MAX_VALUE;

            for (Route route : routes) {
                IEnergyHandlerSC supplier = route.supplier().handler();
                long offer = Math.min(available, supplier.offerableEnergy());

                if (offer > route.loss()
                        && supplier.extractEnergy(offer, true) > route.loss()) {
                    minimumLoss = route.loss();
                    break;
                }
            }

            if (minimumLoss >= available) {
                continue;
            }

            long accepted = target.handler().receiveEnergy(
                    endpoint.face(),
                    voltage,
                    Math.min(demand, available - minimumLoss),
                    true
            );

            if (accepted <= 0L) {
                continue;
            }

            Consumer previous = uniqueTargets.get(endpoint.pos());

            if (previous == null || minimumLoss < previous.minimumUnpaidLoss()) {
                uniqueTargets.put(
                        endpoint.pos(),
                        new Consumer(target, routes, accepted)
                );
            }
        }

        List<Consumer> pending = new ArrayList<>(uniqueTargets.values());

        if (pending.isEmpty()) {
            return 0L;
        }

        Collections.rotate(pending, Math.floorMod(data.cursor, pending.size()));

        long spent = 0L;

        while (!pending.isEmpty()
                && spent < available
                && data.version == data.builtVersion) {
            long remaining = available - spent;
            long share = Math.max(1L, remaining / pending.size());
            boolean progressed = false;

            Iterator<Consumer> iterator = pending.iterator();

            while (iterator.hasNext() && spent < available) {
                Consumer consumer = iterator.next();
                Endpoint endpoint = consumer.port.endpoint();

                if (!level.hasChunkAt(endpoint.pos())
                        || !level.hasChunkAt(endpoint.cable())
                        || consumer.remaining <= 0L
                        || consumer.port.handler().demandedEnergy() <= 0L) {
                    iterator.remove();
                    continue;
                }

                long gross = Math.min(share, available - spent);

                if (gross <= consumer.minimumUnpaidLoss()) {
                    continue;
                }

                long used = send(level, data, consumer, voltage, gross);

                if (used > 0L) {
                    spent += used;
                    progressed = true;
                }

                if (data.version != data.builtVersion) {
                    return spent;
                }

                if (consumer.remaining <= 0L
                        || !level.hasChunkAt(endpoint.pos())
                        || !level.hasChunkAt(endpoint.cable())
                        || consumer.port.handler().demandedEnergy() <= 0L) {
                    iterator.remove();
                }
            }

            if (!progressed && !pending.isEmpty()) {
                // A fair share may be too small to cover a viable route.
                // Retry one consumer with the entire remaining gross budget.
                Consumer consumer = pending.removeFirst();

                spent += send(
                        level, data, consumer, voltage, available - spent
                );
            }
        }

        return spent;
    }

    /**
     * Each physical supplier pays its own shortest-path loss once per
     * consumer in this distribution pass. A nearby depleted supplier
     * cannot subsidize delivery from a more distant supplier.
     *
     * Returns actual gross extraction, including line loss and any EU
     * rejected by the receiver after a successful simulation.
     */
    private static long send(
            ServerLevel level,
            LevelData data,
            Consumer consumer,
            int voltage,
            long grossBudget
    ) {
        Port target = consumer.port;
        Endpoint endpoint = target.endpoint();

        if (grossBudget <= 0L
                || consumer.remaining <= 0L
                || !level.hasChunkAt(endpoint.pos())
                || !level.hasChunkAt(endpoint.cable())) {
            return 0L;
        }

        IEnergyHandlerSC receiver = target.handler();
        long spent = 0L;

        for (Route route : consumer.routes) {
            if (spent >= grossBudget
                    || consumer.remaining <= 0L
                    || data.version != data.builtVersion
                    || !level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())) {
                break;
            }

            Port supplier = route.supplier();
            Endpoint source = supplier.endpoint();
            IEnergyHandlerSC handler = supplier.handler();

            if (handler == receiver
                    || source.pos().equals(endpoint.pos())
                    || !level.hasChunkAt(source.pos())
                    || !level.hasChunkAt(source.cable())) {
                continue;
            }

            long loss = consumer.paidSources.contains(source.pos())
                    ? 0L : route.loss();

            long remainingBudget = grossBudget - spent;

            if (remainingBudget <= loss) {
                continue;
            }

            long requested = Math.min(
                    consumer.remaining, receiver.demandedEnergy()
            );

            if (requested <= 0L) {
                break;
            }

            long maxNet = Math.min(requested, remainingBudget - loss);
            long offer = Math.min(
                    maxNet + loss, handler.offerableEnergy()
            );

            if (offer <= loss) {
                continue;
            }

            long simExtract = handler.extractEnergy(offer, true);

            if (simExtract <= loss) {
                continue;
            }

            long maxNetDeliverable = Math.min(maxNet, simExtract - loss);

            long simAccept = receiver.receiveEnergy(
                    endpoint.face(), voltage, maxNetDeliverable, true
            );

            if (simAccept <= 0L) {
                continue;
            }

            if (data.version != data.builtVersion
                    || !level.hasChunkAt(source.pos())
                    || !level.hasChunkAt(source.cable())
                    || !level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())) {
                break;
            }

            // Debit the supplier before committing any receiver credit.
            long actuallyExtracted = handler.extractEnergy(
                    simAccept + loss, false
            );

            if (actuallyExtracted <= 0L) {
                continue;
            }

            spent += actuallyExtracted;

            if (actuallyExtracted <= loss) {
                // The entire extraction was consumed by line loss.
                continue;
            }

            consumer.paidSources.add(source.pos());

            if (data.version != data.builtVersion
                    || !level.hasChunkAt(endpoint.pos())
                    || !level.hasChunkAt(endpoint.cable())) {
                break;
            }

            long netToDeliver = actuallyExtracted - loss;

            long accepted = receiver.receiveEnergy(
                    endpoint.face(), voltage, netToDeliver, false
            );

            if (accepted > 0L) {
                consumer.delivered += accepted;
                consumer.remaining -= accepted;
            }

            // A changed receiver may reject previously simulated energy.
            // Rejected EU stays spent and is never recreated.
            if (accepted < netToDeliver) {
                break;
            }
        }

        return spent;
    }

    public @Nullable Tier strongestAdjacentLineTier(Level level, BlockPos pos) {
        Tier strongest = null;

        for (Direction direction : DIRECTIONS) {
            BlockPos neighbor = pos.relative(direction);

            if (!level.hasChunkAt(neighbor)) {
                continue;
            }

            Direction opposite = direction.getOpposite();
            IEnergyHandlerSC handler = energy(level, neighbor, opposite);

            if (handler != null && handler.isEnergySource(opposite)) {
                Tier candidate = handler.outputTier();

                if (strongest == null || candidate.ordinal() > strongest.ordinal()) {
                    strongest = candidate;
                }
            }

            ICableNodeSC node = cable(level, neighbor, opposite);

            if (node != null && node.canCableConnect(opposite)) {
                Tier candidate = strongestConnectedSourceTier(
                        level, neighbor, node.getCableType(), pos
                );

                if (candidate != null
                        && (strongest == null
                        || candidate.ordinal() > strongest.ordinal())) {
                    strongest = candidate;
                }
            }

            if (strongest == Tier.max()) {
                return strongest;
            }
        }

        return strongest;
    }

    /**
     * Bounded, iterative inspection of a connected cable line.
     * The queried machine is excluded from traversal and source detection.
     * An unpowered cable without connected sources has no voltage tier.
     */
    @Nullable
    private static Tier strongestConnectedSourceTier(
            Level level,
            BlockPos start,
            CableType type,
            BlockPos excluded
    ) {
        if (start.equals(excluded) || !level.hasChunkAt(start)) {
            return null;
        }

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        visited.add(start);
        queue.addLast(start);

        Tier strongest = null;

        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();

            if (!level.hasChunkAt(pos)) {
                continue;
            }

            for (Direction direction : DIRECTIONS) {
                BlockPos neighbor = pos.relative(direction);

                if (neighbor.equals(excluded)
                        || !level.hasChunkAt(neighbor)) {
                    continue;
                }

                ICableNodeSC current = cable(level, pos, direction);

                if (current == null
                        || current.getCableType() != type
                        || !current.canCableConnect(direction)) {
                    continue;
                }

                Direction opposite = direction.getOpposite();
                ICableNodeSC next = cable(level, neighbor, opposite);

                if (next != null) {
                    if (next.getCableType() == type
                            && next.canCableConnect(opposite)
                            && visited.size() < MAX_LINE_SCAN_CABLES
                            && visited.add(neighbor)) {
                        queue.addLast(neighbor);
                    }

                    continue;
                }

                if (findCable(level, neighbor) != null) {
                    continue;
                }

                IEnergyHandlerSC handler = energy(level, neighbor, opposite);

                if (handler == null
                        || !handler.canConnectEnergy(opposite)
                        || !handler.isEnergySource(opposite)) {
                    continue;
                }

                Tier candidate = handler.outputTier();

                if (strongest == null || candidate.ordinal() > strongest.ordinal()) {
                    strongest = candidate;

                    if (strongest == Tier.max()) {
                        return strongest;
                    }
                }
            }
        }

        return strongest;
    }

    /**
     * Inspects a single output face for ADAPTIVE_TRANSFORMER:
     * returns the weakest consumer input tier (clamped by cable tier), or null if no consumers exist.
     */
    @Nullable
    public Tier weakestConnectedConsumerTier(Level level, BlockPos sourcePos, Direction outFace) {
        BlockPos neighbor = sourcePos.relative(outFace);
        if (!level.hasChunkAt(neighbor)) {
            return null;
        }
        Direction opposite = outFace.getOpposite();
        if (findCable(level, neighbor) == null) {
            IEnergyHandlerSC direct = energy(level, neighbor, opposite);
            if (direct != null && direct.canConnectEnergy(opposite) && direct.isEnergySink(opposite)) {
                return direct.acceptsAnyVoltage() ? Tier.max() : direct.inputTier();
            }
            return null;
        }
        ICableNodeSC start = cable(level, neighbor, opposite);
        if (start == null || !start.canCableConnect(opposite)) {
            return null;
        }
        CableType type = start.getCableType();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(neighbor);
        queue.addLast(neighbor);
        Tier weakest = null;

        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            if (!level.hasChunkAt(pos)) {
                return null;
            }
            for (Direction dir : DIRECTIONS) {
                BlockPos nextPos = pos.relative(dir);
                if (nextPos.equals(sourcePos)) {
                    continue;
                }
                if (!level.hasChunkAt(nextPos)) {
                    return null;
                }
                ICableNodeSC current = cable(level, pos, dir);
                if (current == null || current.getCableType() != type || !current.canCableConnect(dir)) {
                    continue;
                }
                Direction opp = dir.getOpposite();
                ICableNodeSC nextCable = cable(level, nextPos, opp);
                if (nextCable != null) {
                    if (nextCable.getCableType() == type && nextCable.canCableConnect(opp)) {
                        if (!visited.contains(nextPos)) {
                            if (visited.size() >= MAX_LINE_SCAN_CABLES) {
                                return null;
                            }
                            visited.add(nextPos);
                            queue.addLast(nextPos);
                        }
                    }
                    continue;
                }
                if (findCable(level, nextPos) != null) {
                    continue;
                }
                IEnergyHandlerSC handler = energy(level, nextPos, opp);
                if (handler == null || !handler.canConnectEnergy(opp) || !handler.isEnergySink(opp)) {
                    continue;
                }
                Tier candidate = handler.acceptsAnyVoltage() ? Tier.max() : handler.inputTier();
                if (weakest == null || candidate.ordinal() < weakest.ordinal()) {
                    weakest = candidate;
                }
            }
        }
        if (weakest == null) {
            return null;
        }
        return type.tier.ordinal() < weakest.ordinal() ? type.tier : weakest;
    }

    /**
     * Returns true if {@code sourcePos.relative(outFace)} hosts a Silicon Age cable connecting to {@code outFace}.
     */
    public boolean hasModCableOnFace(Level level, BlockPos sourcePos, Direction outFace) {
        BlockPos neighbor = sourcePos.relative(outFace);
        if (!level.hasChunkAt(neighbor)) {
            return false;
        }
        ICableNodeSC node = cable(level, neighbor, outFace.getOpposite());
        return node != null && node.canCableConnect(outFace.getOpposite());
    }
}
