package com.sc.network;

import com.sc.SiliconAgeMod;
import io.netty.handler.codec.DecoderException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SCNetwork {

    private static final int MAX_LONGS = 128;
    private static final int MAX_FLUIDS = 24;
    private static final int MAX_STRINGS = 128;
    private static final int MAX_GHOSTS = 32;
    private static final int MAX_STRING_LEN = 128;
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;

    private SCNetwork() {}

    @SubscribeEvent
    public static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                MenuStateSyncPayload.TYPE,
                MenuStateSyncPayload.STREAM_CODEC,
                SCNetwork::handleMenuState
        );

        registrar.playToServer(
                MenuButtonClickPayload.TYPE,
                MenuButtonClickPayload.STREAM_CODEC,
                SCNetwork::handleButtonClick
        );

        registrar.playToServer(
                ConduitFilterActionPayload.TYPE,
                ConduitFilterActionPayload.STREAM_CODEC,
                SCNetwork::handleConduitFilterAction
        );

        registrar.playToClient(
                MenuExtrasSyncPayload.TYPE,
                MenuExtrasSyncPayload.STREAM_CODEC,
                SCNetwork::handleMenuExtras
        );

        registrar.playToServer(
                MenuExtraActionPayload.TYPE,
                MenuExtraActionPayload.STREAM_CODEC,
                SCNetwork::handleMenuExtraAction
        );

        registrar.playToServer(
                ArmorActionPayload.TYPE,
                ArmorActionPayload.STREAM_CODEC,
                SCNetwork::handleArmorAction
        );

        registrar.playToServer(
                ShieldFieldConfigPayload.TYPE,
                ShieldFieldConfigPayload.STREAM_CODEC,
                SCNetwork::handleShieldFieldConfig
        );

        registrar.playToClient(
                StormStatePayload.TYPE,
                StormStatePayload.STREAM_CODEC,
                SCNetwork::handleStormState
        );

        registrar.playToClient(
                EmpFxPayload.TYPE,
                EmpFxPayload.STREAM_CODEC,
                SCNetwork::handleEmpFx
        );
    }

    public record MenuStateSyncPayload(
            int containerId,
            long[] longs,
            List<SimpleFluidContent> fluids
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<MenuStateSyncPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("menu_state_sync"));

        private static final StreamCodec<RegistryFriendlyByteBuf, List<SimpleFluidContent>>
                FLUIDS_CODEC = SimpleFluidContent.STREAM_CODEC.apply(
                        ByteBufCodecs.list(MAX_FLUIDS)
                );

        public static final StreamCodec<RegistryFriendlyByteBuf, MenuStateSyncPayload>
                STREAM_CODEC = StreamCodec.of(
                        MenuStateSyncPayload::encode,
                        MenuStateSyncPayload::decode
                );

        public MenuStateSyncPayload {
            Objects.requireNonNull(longs, "longs");
            Objects.requireNonNull(fluids, "fluids");

            if (longs.length > MAX_LONGS) {
                throw new IllegalArgumentException(
                        "Too many menu values: " + longs.length
                );
            }

            if (fluids.size() > MAX_FLUIDS) {
                throw new IllegalArgumentException(
                        "Too many menu fluids: " + fluids.size()
                );
            }

            longs = longs.clone();
            fluids = List.copyOf(fluids);
        }

        @Override
        public long[] longs() {
            return longs.clone();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            return o instanceof MenuStateSyncPayload that
                    && this.containerId == that.containerId
                    && Arrays.equals(this.longs, that.longs)
                    && this.fluids.equals(that.fluids);
        }

        @Override
        public int hashCode() {
            int result = Integer.hashCode(this.containerId);
            result = 31 * result + Arrays.hashCode(this.longs);
            result = 31 * result + this.fluids.hashCode();
            return result;
        }

        @Override
        public CustomPacketPayload.Type<MenuStateSyncPayload> type() {
            return TYPE;
        }

        private static void encode(
                RegistryFriendlyByteBuf buf,
                MenuStateSyncPayload payload
        ) {
            ByteBufCodecs.VAR_INT.encode(buf, payload.containerId());
            ByteBufCodecs.VAR_INT.encode(buf, payload.longs.length);

            for (long value : payload.longs) {
                ByteBufCodecs.VAR_LONG.encode(buf, value);
            }

            FLUIDS_CODEC.encode(buf, payload.fluids());
        }

        private static MenuStateSyncPayload decode(RegistryFriendlyByteBuf buf) {
            int containerId = ByteBufCodecs.VAR_INT.decode(buf);
            int length = ByteBufCodecs.VAR_INT.decode(buf);

            if (length < 0 || length > MAX_LONGS) {
                throw new DecoderException(
                        "Invalid menu value count: " + length
                );
            }

            long[] longs = new long[length];

            for (int i = 0; i < length; i++) {
                longs[i] = ByteBufCodecs.VAR_LONG.decode(buf);
            }

            List<SimpleFluidContent> fluids = FLUIDS_CODEC.decode(buf);

            return new MenuStateSyncPayload(containerId, longs, fluids);
        }
    }

    public record MenuButtonClickPayload(
            int containerId,
            BlockPos pos,
            int buttonId,
            int arg
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<MenuButtonClickPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("menu_button_click"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MenuButtonClickPayload>
                STREAM_CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, MenuButtonClickPayload::containerId,
                        BlockPos.STREAM_CODEC, MenuButtonClickPayload::pos,
                        ByteBufCodecs.VAR_INT, MenuButtonClickPayload::buttonId,
                        ByteBufCodecs.VAR_INT, MenuButtonClickPayload::arg,
                        MenuButtonClickPayload::new
                );

        public MenuButtonClickPayload {
            pos = Objects.requireNonNull(pos, "pos").immutable();
        }

        @Override
        public CustomPacketPayload.Type<MenuButtonClickPayload> type() {
            return TYPE;
        }
    }

    public record ConduitFilterActionPayload(
            int containerId,
            BlockPos pos,
            int kindOrd,
            int sideOrd,
            int action,
            int slot,
            ItemStack sample
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<ConduitFilterActionPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("conduit_filter_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ConduitFilterActionPayload>
                STREAM_CODEC = StreamCodec.of(
                        (buf, p) -> {
                            ByteBufCodecs.VAR_INT.encode(buf, p.containerId);
                            BlockPos.STREAM_CODEC.encode(buf, p.pos);
                            ByteBufCodecs.VAR_INT.encode(buf, p.kindOrd);
                            ByteBufCodecs.VAR_INT.encode(buf, p.sideOrd);
                            ByteBufCodecs.VAR_INT.encode(buf, p.action);
                            ByteBufCodecs.VAR_INT.encode(buf, p.slot);
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample);
                        },
                        buf -> new ConduitFilterActionPayload(
                                ByteBufCodecs.VAR_INT.decode(buf),
                                BlockPos.STREAM_CODEC.decode(buf),
                                ByteBufCodecs.VAR_INT.decode(buf),
                                ByteBufCodecs.VAR_INT.decode(buf),
                                ByteBufCodecs.VAR_INT.decode(buf),
                                ByteBufCodecs.VAR_INT.decode(buf),
                                ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)
                        )
                );

        public ConduitFilterActionPayload {
            pos = Objects.requireNonNull(pos, "pos").immutable();
            sample = Objects.requireNonNull(sample, "sample").copy();
        }

        @Override
        public ItemStack sample() {
            return sample.copy();
        }

        @Override
        public CustomPacketPayload.Type<ConduitFilterActionPayload> type() {
            return TYPE;
        }
    }

    public record MenuExtrasSyncPayload(
            int containerId,
            List<String> strings,
            List<ItemStack> ghostItems
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<MenuExtrasSyncPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("menu_extras_sync"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MenuExtrasSyncPayload>
                STREAM_CODEC = StreamCodec.of(
                        (buf, p) -> {
                            ByteBufCodecs.VAR_INT.encode(buf, p.containerId);
                            ByteBufCodecs.VAR_INT.encode(buf, p.strings.size());
                            for (String s : p.strings) {
                                ByteBufCodecs.STRING_UTF8.encode(buf, s);
                            }
                            ByteBufCodecs.VAR_INT.encode(buf, p.ghostItems.size());
                            for (ItemStack st : p.ghostItems) {
                                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, st);
                            }
                        },
                        buf -> {
                            int cid = ByteBufCodecs.VAR_INT.decode(buf);
                            int sc = ByteBufCodecs.VAR_INT.decode(buf);
                            if (sc < 0 || sc > MAX_STRINGS) {
                                throw new DecoderException("Invalid string count: " + sc);
                            }
                            java.util.ArrayList<String> ss = new java.util.ArrayList<>(sc);
                            for (int i = 0; i < sc; i++) {
                                String s = ByteBufCodecs.STRING_UTF8.decode(buf);
                                ss.add(s.length() > MAX_STRING_LEN ? s.substring(0, MAX_STRING_LEN) : s);
                            }
                            int gc = ByteBufCodecs.VAR_INT.decode(buf);
                            if (gc < 0 || gc > MAX_GHOSTS) {
                                throw new DecoderException("Invalid ghost item count: " + gc);
                            }
                            java.util.ArrayList<ItemStack> gs = new java.util.ArrayList<>(gc);
                            for (int i = 0; i < gc; i++) {
                                gs.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
                            }
                            return new MenuExtrasSyncPayload(cid, ss, gs);
                        }
                );

        public MenuExtrasSyncPayload {
            Objects.requireNonNull(strings, "strings");
            Objects.requireNonNull(ghostItems, "ghostItems");
            strings = List.copyOf(strings);
            java.util.ArrayList<ItemStack> copy = new java.util.ArrayList<>(ghostItems.size());
            for (ItemStack st : ghostItems) {
                copy.add(st == null ? ItemStack.EMPTY : st.copy());
            }
            ghostItems = List.copyOf(copy);
        }

        @Override
        public CustomPacketPayload.Type<MenuExtrasSyncPayload> type() {
            return TYPE;
        }
    }

    public record MenuExtraActionPayload(
            int containerId,
            BlockPos pos,
            int action,
            int slot,
            String text,
            ItemStack sample
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<MenuExtraActionPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("menu_extra_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MenuExtraActionPayload>
                STREAM_CODEC = StreamCodec.of(
                        (buf, p) -> {
                            ByteBufCodecs.VAR_INT.encode(buf, p.containerId);
                            BlockPos.STREAM_CODEC.encode(buf, p.pos);
                            ByteBufCodecs.VAR_INT.encode(buf, p.action);
                            ByteBufCodecs.VAR_INT.encode(buf, p.slot);
                            ByteBufCodecs.stringUtf8(MAX_STRING_LEN).encode(buf, p.text);
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample);
                        },
                        buf -> {
                            int cid = ByteBufCodecs.VAR_INT.decode(buf);
                            BlockPos p = BlockPos.STREAM_CODEC.decode(buf);
                            int a = ByteBufCodecs.VAR_INT.decode(buf);
                            int s = ByteBufCodecs.VAR_INT.decode(buf);
                            String t = ByteBufCodecs.stringUtf8(MAX_STRING_LEN).decode(buf);
                            if (t.length() > MAX_STRING_LEN) t = t.substring(0, MAX_STRING_LEN);
                            ItemStack st = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                            return new MenuExtraActionPayload(cid, p, a, s, t, st);
                        }
                );

        public MenuExtraActionPayload {
            pos = Objects.requireNonNull(pos, "pos").immutable();
            text = text == null ? "" : (text.length() > MAX_STRING_LEN ? text.substring(0, MAX_STRING_LEN) : text);
            sample = sample == null ? ItemStack.EMPTY : sample.copy();
        }

        @Override
        public ItemStack sample() {
            return sample.copy();
        }

        @Override
        public CustomPacketPayload.Type<MenuExtraActionPayload> type() {
            return TYPE;
        }
    }

    private static void handleMenuState(
            MenuStateSyncPayload payload,
            IPayloadContext context
    ) {
        AbstractContainerMenu current = context.player().containerMenu;

        if (current != null
                && current.containerId == payload.containerId()
                && current instanceof ISyncedMenuSC menu) {
            menu.applySyncedState(payload.longs(), payload.fluids());
        }
    }

    private static void handleButtonClick(
            MenuButtonClickPayload payload,
            IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer sp)) {
            return;
        }

        AbstractContainerMenu current = sp.containerMenu;

        if (current == null
                || current.containerId != payload.containerId()
                || !(current instanceof ISyncedMenuSC menu)
                || !Objects.equals(menu.getMenuBlockPos(), payload.pos())
                || !sp.mayBuild()
                || sp.isSpectator()
                || !sp.level().isLoaded(payload.pos())
                || !current.stillValid(sp)
                || !(sp.distanceToSqr(Vec3.atCenterOf(payload.pos()))
                        <= MAX_DISTANCE_SQR)) {
            return;
        }

        menu.handleClientButton(
                sp,
                payload.pos(),
                payload.buttonId(),
                payload.arg()
        );
    }

    private static void handleConduitFilterAction(
            ConduitFilterActionPayload payload,
            IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer sp)) {
            return;
        }

        AbstractContainerMenu current = sp.containerMenu;
        BlockPos pos = payload.pos();

        if (current == null
                || current.containerId != payload.containerId()
                || !(current instanceof ISyncedMenuSC menu)
                || !Objects.equals(menu.getMenuBlockPos(), pos)
                || !sp.mayBuild()
                || sp.isSpectator()
                || !sp.level().isLoaded(pos)
                || !current.stillValid(sp)
                || !(sp.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR)
                || payload.kindOrd() < 0
                || payload.kindOrd() >= com.sc.logistics.ConduitKind.values().length
                || payload.sideOrd() < 0 || payload.sideOrd() >= 6) {
            return;
        }

        menu.handleConduitFilterAction(
                sp, pos, payload.kindOrd(), payload.sideOrd(),
                payload.action(), payload.slot(), payload.sample()
        );
    }

    private static void handleMenuExtras(
            MenuExtrasSyncPayload payload,
            IPayloadContext context
    ) {
        AbstractContainerMenu current = context.player().containerMenu;
        if (current != null
                && current.containerId == payload.containerId()
                && current instanceof ISyncedMenuSC menu) {
            menu.applySyncedExtras(payload.strings(), payload.ghostItems());
        }
    }

    private static void handleMenuExtraAction(
            MenuExtraActionPayload payload,
            IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer sp)) {
            return;
        }
        AbstractContainerMenu current = sp.containerMenu;
        BlockPos pos = payload.pos();
        if (current == null
                || current.containerId != payload.containerId()
                || !(current instanceof ISyncedMenuSC menu)
                || !Objects.equals(menu.getMenuBlockPos(), pos)
                || !sp.mayBuild()
                || sp.isSpectator()
                || !sp.level().isLoaded(pos)
                || !current.stillValid(sp)
                || !(sp.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR)) {
            return;
        }
        menu.handleExtraAction(
                sp, pos, payload.action(), payload.slot(), payload.text(), payload.sample()
        );
    }

    public static void sendMenuState(
            ServerPlayer player,
            int containerId,
            long[] longs,
            List<SimpleFluidContent> fluids
    ) {
        PacketDistributor.sendToPlayer(
                player,
                new MenuStateSyncPayload(containerId, longs, fluids)
        );
    }

    public static void sendButtonClick(
            int containerId,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        PacketDistributor.sendToServer(
                new MenuButtonClickPayload(containerId, pos, buttonId, arg)
        );
    }

    public static void sendConduitFilterAction(
            int containerId,
            BlockPos pos,
            int kindOrd,
            int sideOrd,
            int action,
            int slot,
            ItemStack sample
    ) {
        PacketDistributor.sendToServer(
                new ConduitFilterActionPayload(
                        containerId, pos, kindOrd, sideOrd, action, slot, sample
                )
        );
    }

    public static void sendMenuExtras(
            ServerPlayer player,
            int containerId,
            List<String> strings,
            List<ItemStack> ghostItems
    ) {
        PacketDistributor.sendToPlayer(
                player,
                new MenuExtrasSyncPayload(containerId, strings, ghostItems)
        );
    }

    public static void sendMenuExtraAction(
            int containerId,
            BlockPos pos,
            int action,
            int slot,
            String text,
            ItemStack sample
    ) {
        PacketDistributor.sendToServer(
                new MenuExtraActionPayload(containerId, pos, action, slot, text, sample)
        );
    }

    // ---- Armor Console [K] & Hotkey C2S Payload ----

    public static final int ARMOR_ACT_TOGGLE_CHIP = 1;
    public static final int ARMOR_ACT_CORE_MODE = 2;
    public static final int ARMOR_ACT_POWER_MODE = 3;
    public static final int ARMOR_ACT_GLOW_COLOR = 4;
    public static final int ARMOR_ACT_DASH = 5;
    public static final int ARMOR_ACT_QUICK_NV = 6;
    public static final int ARMOR_ACT_SKILL = 7;
    public static final int ARMOR_ACT_TOOL_TOGGLE = 8;
    public static final int ARMOR_ACT_TOOL_TRIGGER = 9;
    public static final int ARMOR_ACT_TOOL_MODE = 10;

    public record ArmorActionPayload(int action, int slotIdx, int arg) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ArmorActionPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("armor_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ArmorActionPayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, ArmorActionPayload::action,
                        ByteBufCodecs.VAR_INT, ArmorActionPayload::slotIdx,
                        ByteBufCodecs.VAR_INT, ArmorActionPayload::arg,
                        ArmorActionPayload::new
                );

        @Override
        public CustomPacketPayload.Type<ArmorActionPayload> type() {
            return TYPE;
        }
    }

    public static void sendArmorAction(int action, int slotIdx, int arg) {
        PacketDistributor.sendToServer(new ArmorActionPayload(action, slotIdx, arg));
    }

    private static void handleArmorAction(ArmorActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp) || sp.isSpectator()) return;
            net.minecraft.world.entity.EquipmentSlot[] eqs = {
                    net.minecraft.world.entity.EquipmentSlot.HEAD,
                    net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS,
                    net.minecraft.world.entity.EquipmentSlot.FEET
            };
            switch (payload.action()) {
                case ARMOR_ACT_TOGGLE_CHIP -> {
                    int idx = payload.slotIdx();
                    int ord = payload.arg();
                    if (idx < 0 || idx >= 4 || ord < 0 || ord >= com.sc.equipment.ArmorChipKind.values().length) return;
                    ItemStack piece = sp.getItemBySlot(eqs[idx]);
                    var chip = com.sc.equipment.ArmorChipKind.byOrdinal(ord);
                    if (piece.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC
                            && com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.hasChip(piece, chip)) {
                        boolean curOff = com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isChipDisabled(piece, chip);
                        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setChipDisabled(piece, chip, !curOff);
                    }
                }
                case ARMOR_ACT_CORE_MODE -> {
                    ItemStack chest = sp.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
                    if (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getCore(chest) != null) {
                        int next = payload.arg() >= 0 && payload.arg() <= 2
                                ? payload.arg()
                                : (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getCoreMode(chest) + 1) % 3;
                        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setCoreMode(chest, next);
                    }
                }
                case ARMOR_ACT_POWER_MODE -> {
                    int next = payload.arg() >= 0 && payload.arg() <= 2
                            ? payload.arg()
                            : (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getPowerMode(
                                    sp.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)) + 1) % 3;
                    for (var eq : eqs) {
                        ItemStack piece = sp.getItemBySlot(eq);
                        if (piece.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC) {
                            com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setPowerMode(piece, next);
                        }
                    }
                }
                case ARMOR_ACT_GLOW_COLOR -> {
                    int colorIdx = Math.clamp(payload.arg(), 0, com.sc.item.EnergyArmorAndPasteSC.GLOW_COLORS.length - 1);
                    for (var eq : eqs) {
                        ItemStack piece = sp.getItemBySlot(eq);
                        if (piece.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC) {
                            com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setGlowColorIndex(piece, colorIdx);
                        }
                    }
                }
                case ARMOR_ACT_DASH -> com.sc.item.ArmorLogicHandlerSC.triggerDash(sp);
                case ARMOR_ACT_QUICK_NV -> {
                    ItemStack head = sp.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
                    if (head.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC
                            && com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.hasChip(head, com.sc.equipment.ArmorChipKind.SENSOR)) {
                        boolean off = com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isChipDisabled(head, com.sc.equipment.ArmorChipKind.SENSOR);
                        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setChipDisabled(head, com.sc.equipment.ArmorChipKind.SENSOR, !off);
                    }
                }
                case ARMOR_ACT_SKILL -> {
                    int ord = payload.arg();
                    if (ord < 0 || ord >= com.sc.equipment.ArmorChipKind.values().length) return;
                    var chip = com.sc.equipment.ArmorChipKind.byOrdinal(ord);
                    switch (chip) {
                        case DASH -> com.sc.item.ArmorLogicHandlerSC.triggerDash(sp);
                        case ANNIHILATION -> com.sc.item.ArmorLogicHandlerSC.triggerAnnihilation(sp);
                        case TIME_SLOW -> com.sc.item.ArmorLogicHandlerSC.triggerTimeSlow(sp);
                        case GRAV_DOME -> com.sc.item.ArmorLogicHandlerSC.triggerGravDome(sp);
                        case GRAV_WELL -> com.sc.item.ArmorLogicHandlerSC.triggerGravWell(sp);
                        default -> {}
                    }
                }
                case ARMOR_ACT_TOOL_TOGGLE -> {
                    int ord = payload.arg();
                    if (ord < 0 || ord >= com.sc.equipment.ToolChipKind.values().length) return;
                    ItemStack held = payload.slotIdx() == 1 ? sp.getOffhandItem() : sp.getMainHandItem();
                    var chip = com.sc.equipment.ToolChipKind.byOrdinal(ord);
                    if (com.sc.item.ToolModulesSC.hasChip(held, chip) && chip.toggleable()) {
                        boolean curOff = com.sc.item.ToolModulesSC.isChipDisabled(held, chip);
                        com.sc.item.ToolModulesSC.setChipDisabled(held, chip, !curOff);
                    }
                }
                case ARMOR_ACT_TOOL_TRIGGER -> {
                    int ord = payload.arg();
                    if (ord < 0 || ord >= com.sc.equipment.ToolChipKind.values().length) return;
                    ItemStack held = payload.slotIdx() == 1 ? sp.getOffhandItem() : sp.getMainHandItem();
                    var chip = com.sc.equipment.ToolChipKind.byOrdinal(ord);
                    if (!com.sc.item.ToolModulesSC.isChipActive(held, chip)) return;
                    var sl = sp.serverLevel();
                    if (held.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemDrillSC d
                            && chip == com.sc.equipment.ToolChipKind.DRILL_LASER) {
                        d.fireLaser(sl, sp, held);
                    } else if (held.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemSawSC sw
                            && chip == com.sc.equipment.ToolChipKind.SAW_LASER) {
                        sw.fireLaser(sl, sp, held);
                    } else if (held.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                            && chip == com.sc.equipment.ToolChipKind.SHIELD_BASH) {
                        com.sc.item.EnergyShieldSC.triggerShieldBash(sp, payload.slotIdx());
                    } else if (held.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC gs
                            && (chip == com.sc.equipment.ToolChipKind.GREATSWORD_SEISMIC_SLAM
                                || chip == com.sc.equipment.ToolChipKind.GREATSWORD_FISSURE
                                || chip == com.sc.equipment.ToolChipKind.GREATSWORD_TITAN_COLLAPSE
                                || chip == com.sc.equipment.ToolChipKind.GREATSWORD_VORTEX_WHIRLWIND)) {
                        net.minecraft.world.InteractionHand hand = payload.slotIdx() == 1
                                ? net.minecraft.world.InteractionHand.OFF_HAND
                                : net.minecraft.world.InteractionHand.MAIN_HAND;
                        gs.performGreatswordAction(sl, sp, held, chip, hand);
                    } else if (held.getItem() instanceof com.sc.item.PoweredCombatToolsSC.ItemBladeSC b) {
                        var bf = switch (chip) {
                            case BLADE_SWEEP -> com.sc.equipment.BladeFeature.SWEEP;
                            case BLADE_WAVE -> com.sc.equipment.BladeFeature.WAVE;
                            case BLADE_LUNGE -> com.sc.equipment.BladeFeature.LUNGE;
                            case BLADE_SINGULAR -> sp.isShiftKeyDown()
                                    ? com.sc.equipment.BladeFeature.GRAV_PULL
                                    : com.sc.equipment.BladeFeature.RIFT_STEP;
                            default -> null;
                        };
                        if (bf != null) b.performAction(sl, sp, held, bf);
                    }
                }
                case ARMOR_ACT_TOOL_MODE -> {
                    ItemStack held = payload.slotIdx() == 1 ? sp.getOffhandItem() : sp.getMainHandItem();
                    if (held.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC gs) {
                        if (payload.arg() == 1) {
                            String nextName = com.sc.item.GreatswordCombatSC.cycleSelectedGreatswordAction(held);
                            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Приём двуручника: " + nextName), true);
                        } else {
                            boolean next = !com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(held);
                            if (next && (com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isJammed(held) || gs.getEnergy(held) <= 0L)) {
                                sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Нет энергии или подавление ЭМИ"), true);
                                return;
                            }
                            com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setActive(held, next);
                            sp.displayClientMessage(net.minecraft.network.chat.Component.literal(next ? "Двуручник включён" : "Двуручник выключен"), true);
                        }
                    } else if (held.getItem() instanceof com.sc.item.PoweredCombatToolsSC.ItemBladeSC b) {
                        if (payload.arg() == 1) {
                            var form = com.sc.item.PoweredCombatToolsSC.ItemBladeSC.cycleForm(held);
                            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Форма клинка: " + form.ruName()), true);
                        } else {
                            boolean next = !com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(held);
                            if (next && (com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isJammed(held) || b.getEnergy(held) <= 0L)) {
                                sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Нет энергии или подавление ЭМИ"), true);
                                return;
                            }
                            com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setActive(held, next);
                            sp.displayClientMessage(net.minecraft.network.chat.Component.literal(next ? "Клинок включён" : "Клинок выключен"), true);
                        }
                    } else if (held.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemDrillSC d) {
                        int maxR = d.maxUnlockedRadius(held);
                        if (maxR > 0) {
                            int r = (d.getAreaRadius(held) + 1) % (maxR + 1);
                            d.setAreaRadius(held, r);
                            int sz = 2 * r + 1;
                            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Бур: " + sz + "x" + sz), true);
                        }
                    } else if (held.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemSawSC sw
                            && com.sc.item.ToolModulesSC.hasChip(held, com.sc.equipment.ToolChipKind.SAW_FELL)) {
                        boolean next = !sw.isTreeMode(held);
                        sw.setTreeMode(held, next);
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Пила — Валка дерева: " + (next ? "ВКЛ" : "ВЫКЛ")), true);
                    } else if (held.getItem() instanceof com.sc.item.EmpEquipmentSC.ItemEmpGunSC gun) {
                        var next = gun.cycleMode(held);
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal("ПЭ-1: " + next.ruName), true);
                    } else if (held.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                            && com.sc.item.ToolModulesSC.hasChip(held, com.sc.equipment.ToolChipKind.SHIELD_ENERGY_FIELD)) {
                        boolean curOff = com.sc.item.ToolModulesSC.isChipDisabled(held, com.sc.equipment.ToolChipKind.SHIELD_ENERGY_FIELD);
                        com.sc.item.ToolModulesSC.setChipDisabled(held, com.sc.equipment.ToolChipKind.SHIELD_ENERGY_FIELD, !curOff);
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Энергетическое поле: " + (curOff ? "ВКЛ" : "ВЫКЛ")), true);
                    } else if (held.getItem() instanceof com.sc.item.EnergyBowSC.ItemEnergyBowSC) {
                        String nextMode = com.sc.item.EnergyBowSC.ItemEnergyBowSC.cycleFireMode(held);
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Энерголук: " + nextMode), true);
                    }
                }
                default -> {}
            }
        });
    }

    // ---- Shield Energy Field Chip Config C2S Payload ----

    public static final int FIELD_CFG_CYCLE_RADIUS = 1;
    public static final int FIELD_CFG_TOGGLE_PRIVATE = 2;
    public static final int FIELD_CFG_ADD_TRUSTED = 3;
    public static final int FIELD_CFG_REMOVE_TRUSTED = 4;

    public record ShieldFieldConfigPayload(int handIdx, int action, int intArg, String textArg)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ShieldFieldConfigPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("shield_field_cfg"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ShieldFieldConfigPayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, ShieldFieldConfigPayload::handIdx,
                        ByteBufCodecs.VAR_INT, ShieldFieldConfigPayload::action,
                        ByteBufCodecs.VAR_INT, ShieldFieldConfigPayload::intArg,
                        ByteBufCodecs.stringUtf8(64), ShieldFieldConfigPayload::textArg,
                        ShieldFieldConfigPayload::new
                );

        @Override
        public CustomPacketPayload.Type<ShieldFieldConfigPayload> type() {
            return TYPE;
        }
    }

    public static void sendShieldFieldConfig(int handIdx, int action, int intArg, String textArg) {
        PacketDistributor.sendToServer(new ShieldFieldConfigPayload(
                handIdx, action, intArg, textArg == null ? "" : textArg));
    }

    private static void handleShieldFieldConfig(ShieldFieldConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp) || sp.isSpectator()) return;
            ItemStack held = payload.handIdx() == 1 ? sp.getOffhandItem() : sp.getMainHandItem();
            if (!(held.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC)) return;
            if (!com.sc.item.ToolModulesSC.hasChip(held, com.sc.equipment.ToolChipKind.SHIELD_ENERGY_FIELD)) return;
            switch (payload.action()) {
                case FIELD_CFG_CYCLE_RADIUS -> {
                    int next = com.sc.item.EnergyShieldSC.cycleFieldRadius(held);
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "Поле щита: радиус " + next + " бл. ("
                                    + com.sc.item.EnergyShieldSC.fieldEuPerTick(held) + " EU/t)"), true);
                }
                case FIELD_CFG_TOGGLE_PRIVATE -> {
                    boolean next = !com.sc.item.EnergyShieldSC.isFieldPrivate(held);
                    com.sc.item.EnergyShieldSC.setFieldPrivate(held, next);
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "Приватная зона щита: " + (next ? "ВКЛ" : "ВЫКЛ")), true);
                }
                case FIELD_CFG_ADD_TRUSTED -> {
                    String name = payload.textArg() == null ? "" : payload.textArg().trim();
                    if (com.sc.item.EnergyShieldSC.addFieldTrusted(held, name)) {
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Доверенный в поле щита: +" + name), true);
                    }
                }
                case FIELD_CFG_REMOVE_TRUSTED -> {
                    String name = payload.textArg() == null ? "" : payload.textArg().trim();
                    if (com.sc.item.EnergyShieldSC.removeFieldTrusted(held, name)) {
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Удалён из поля щита: -" + name), true);
                    }
                }
                default -> {}
            }
        });
    }

    // ---- Substrate EMP Storm S2C Payload ----

    public record StormStatePayload(int phase, int remainingTicks, boolean pulse, boolean covered)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<StormStatePayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("emp_storm_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, StormStatePayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, StormStatePayload::phase,
                        ByteBufCodecs.VAR_INT, StormStatePayload::remainingTicks,
                        ByteBufCodecs.BOOL, StormStatePayload::pulse,
                        ByteBufCodecs.BOOL, StormStatePayload::covered,
                        StormStatePayload::new
                );

        @Override
        public CustomPacketPayload.Type<StormStatePayload> type() {
            return TYPE;
        }
    }

    private static volatile java.util.function.Consumer<StormStatePayload> clientStormHandler = p -> {};

    public static void setClientStormHandler(java.util.function.Consumer<StormStatePayload> handler) {
        clientStormHandler = handler != null ? handler : p -> {};
    }

    public static void sendStormState(ServerPlayer player, int phase, int remainingTicks, boolean pulse, boolean covered) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new StormStatePayload(phase, remainingTicks, pulse, covered));
    }

    private static void handleStormState(StormStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientStormHandler.accept(payload));
    }

    // ---- PE-1 / PE-1M 3D Lightning & Shockwave Ring S2C Payload ----

    public record EmpFxPayload(int shooterId, int kind, double x, double y, double z)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<EmpFxPayload> TYPE =
                new CustomPacketPayload.Type<>(SiliconAgeMod.id("emp_fx"));

        public static final StreamCodec<RegistryFriendlyByteBuf, EmpFxPayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, EmpFxPayload::shooterId,
                        ByteBufCodecs.VAR_INT, EmpFxPayload::kind,
                        ByteBufCodecs.DOUBLE, EmpFxPayload::x,
                        ByteBufCodecs.DOUBLE, EmpFxPayload::y,
                        ByteBufCodecs.DOUBLE, EmpFxPayload::z,
                        EmpFxPayload::new
                );

        @Override
        public CustomPacketPayload.Type<EmpFxPayload> type() {
            return TYPE;
        }
    }

    private static volatile java.util.function.Consumer<EmpFxPayload> clientEmpFxHandler = p -> {};

    public static void setClientEmpFxHandler(java.util.function.Consumer<EmpFxPayload> handler) {
        clientEmpFxHandler = handler != null ? handler : p -> {};
    }

    public static void sendEmpFxNear(net.minecraft.server.level.ServerLevel level, int shooterId, int kind, Vec3 hit) {
        if (level == null || hit == null) return;
        final double maxDistSq = 96.0 * 96.0;
        EmpFxPayload payload = new EmpFxPayload(shooterId, kind, hit.x, hit.y, hit.z);
        for (ServerPlayer sp : level.players()) {
            if (sp.distanceToSqr(hit) <= maxDistSq) {
                PacketDistributor.sendToPlayer(sp, payload);
            }
        }
    }

    private static void handleEmpFx(EmpFxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientEmpFxHandler.accept(payload));
    }
}
