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

    private static final int MAX_LONGS = 64;
    private static final int MAX_FLUIDS = 16;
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
}
