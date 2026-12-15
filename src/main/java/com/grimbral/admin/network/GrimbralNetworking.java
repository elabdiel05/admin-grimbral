package com.grimbral.admin.network;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.bank.BankState;
import com.grimbral.admin.mission.MissionManager;
import com.grimbral.admin.mission.MissionMenuProvider;
import com.grimbral.admin.state.GrimbralServerState;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public class GrimbralNetworking {

    public record ShakePayload(float intensity, int durationTicks) implements CustomPacketPayload {
        public static final Type<ShakePayload> TYPE = new Type<>(AdminGrimbralMod.id("shake"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShakePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, ShakePayload::intensity,
                ByteBufCodecs.VAR_INT, ShakePayload::durationTicks,
                ShakePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncVisibilityPayload(List<String> spectralUuids, Map<String, String> disguisedMap) implements CustomPacketPayload {
        public static final Type<SyncVisibilityPayload> TYPE = new Type<>(AdminGrimbralMod.id("sync_vis"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncVisibilityPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), SyncVisibilityPayload::spectralUuids,
                ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), SyncVisibilityPayload::disguisedMap,
                SyncVisibilityPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncBankPayload(long gold, long purple, long black) implements CustomPacketPayload {
        public static final Type<SyncBankPayload> TYPE = new Type<>(AdminGrimbralMod.id("sync_bank"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncBankPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, SyncBankPayload::gold,
                ByteBufCodecs.VAR_LONG, SyncBankPayload::purple,
                ByteBufCodecs.VAR_LONG, SyncBankPayload::black,
                SyncBankPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record OpenScreenPayload(String screenType) implements CustomPacketPayload {
        public static final Type<OpenScreenPayload> TYPE = new Type<>(AdminGrimbralMod.id("open_screen"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreenPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, OpenScreenPayload::screenType,
                OpenScreenPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BankActionPayload(String action, String currency, int amount, String targetPlayer) implements CustomPacketPayload {
        public static final Type<BankActionPayload> TYPE = new Type<>(AdminGrimbralMod.id("bank_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BankActionPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BankActionPayload::action,
                ByteBufCodecs.STRING_UTF8, BankActionPayload::currency,
                ByteBufCodecs.VAR_INT, BankActionPayload::amount,
                ByteBufCodecs.STRING_UTF8, BankActionPayload::targetPlayer,
                BankActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record MissionCreatePayload(String mType, String targetId, int amount, int hours) implements CustomPacketPayload {
        public static final Type<MissionCreatePayload> TYPE = new Type<>(AdminGrimbralMod.id("mission_create"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MissionCreatePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, MissionCreatePayload::mType,
                ByteBufCodecs.STRING_UTF8, MissionCreatePayload::targetId,
                ByteBufCodecs.VAR_INT, MissionCreatePayload::amount,
                ByteBufCodecs.VAR_INT, MissionCreatePayload::hours,
                MissionCreatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(ShakePayload.TYPE, ShakePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncVisibilityPayload.TYPE, SyncVisibilityPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncBankPayload.TYPE, SyncBankPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenScreenPayload.TYPE, OpenScreenPayload.CODEC);

        PayloadTypeRegistry.serverboundPlay().register(BankActionPayload.TYPE, BankActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MissionCreatePayload.TYPE, MissionCreatePayload.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            GrimbralServerState state = GrimbralServerState.get(server);
            sendSync(handler.getPlayer(), state);
            syncBank(handler.getPlayer());
        });

        ServerPlayNetworking.registerGlobalReceiver(BankActionPayload.TYPE, (payload, ctx) -> {
            ServerPlayer sp = ctx.player();
            MinecraftServer server = sp.level().getServer();
            if (server == null) return;
            server.execute(() -> handleBankAction(sp, server, payload));
        });

        ServerPlayNetworking.registerGlobalReceiver(MissionCreatePayload.TYPE, (payload, ctx) -> {
            ServerPlayer sp = ctx.player();
            MinecraftServer server = sp.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (payload.mType().equals("open_active")) {
                    MissionMenuProvider.openActiveMissions(sp);
                } else {
                    MissionMenuProvider.openRewardSetup(sp, payload.mType(), payload.amount(), payload.hours(), payload.targetId());
                }
            });
        });
    }

    private static void handleBankAction(ServerPlayer sp, MinecraftServer server, BankActionPayload p) {
        BankState bs = BankState.get(server);
        int amt = Math.max(1, p.amount());

        switch (p.action()) {
            case "deposit" -> {
                Item targetItem = switch (p.currency()) {
                    case "purple" -> AdminGrimbralMod.KI_PURPLE;
                    case "black" -> AdminGrimbralMod.KI_BLACK;
                    default -> AdminGrimbralMod.KI_GOLD;
                };
                int removed = 0;
                for (int i = 0; i < sp.getInventory().getContainerSize() && removed < amt; i++) {
                    ItemStack st = sp.getInventory().getItem(i);
                    if (st.is(targetItem)) {
                        int take = Math.min(amt - removed, st.getCount());
                        st.shrink(take);
                        removed += take;
                    }
                }
                if (removed > 0) {
                    bs.addBalance(sp.getUUID(), p.currency(), removed);
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                }
            }
            case "withdraw" -> {
                Item targetItem = switch (p.currency()) {
                    case "purple" -> AdminGrimbralMod.KI_PURPLE;
                    case "black" -> AdminGrimbralMod.KI_BLACK;
                    default -> AdminGrimbralMod.KI_GOLD;
                };
                if (bs.removeBalance(sp.getUUID(), p.currency(), amt)) {
                    int left = amt;
                    while (left > 0) {
                        int stackSize = Math.min(100, left);
                        ItemStack out = new ItemStack(targetItem, stackSize);
                        if (!sp.getInventory().add(out)) sp.drop(out, false);
                        left -= stackSize;
                    }
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 1.1F);
                }
            }
            case "convert" -> {
                boolean ok = switch (p.currency()) {
                    case "g_to_p" -> bs.removeBalance(sp.getUUID(), "gold", 100L * amt) && addRet(bs, sp.getUUID(), "purple", amt);
                    case "p_to_g" -> bs.removeBalance(sp.getUUID(), "purple", amt) && addRet(bs, sp.getUUID(), "gold", 100L * amt);
                    case "p_to_b" -> bs.removeBalance(sp.getUUID(), "purple", 100L * amt) && addRet(bs, sp.getUUID(), "black", amt);
                    case "b_to_p" -> bs.removeBalance(sp.getUUID(), "black", amt) && addRet(bs, sp.getUUID(), "purple", 10L * amt);
                    case "b_to_g" -> bs.removeBalance(sp.getUUID(), "black", amt) && addRet(bs, sp.getUUID(), "gold", 1000L * amt);
                    default -> false;
                };
                if (ok) sp.level().playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.3F);
            }
            case "transfer" -> {
                ServerPlayer target = server.getPlayerList().getPlayerByName(p.targetPlayer().trim());
                if (target != null && target != sp && bs.removeBalance(sp.getUUID(), p.currency(), amt)) {
                    bs.addBalance(target.getUUID(), p.currency(), amt);
                    sp.sendSystemMessage(Component.literal("Transferiste " + amt + " KI (" + p.currency() + ") a " + target.getName().getString()).withStyle(ChatFormatting.GREEN));
                    target.sendSystemMessage(Component.literal("Recibiste " + amt + " KI (" + p.currency() + ") de " + sp.getName().getString()).withStyle(ChatFormatting.GOLD));
                    syncBank(target);
                }
            }
        }
        syncBank(sp);
    }

    private static boolean addRet(BankState bs, UUID id, String type, long amt) {
        bs.addBalance(id, type, amt);
        return true;
    }

    public static void syncBank(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        BankState bs = BankState.get(server);
        ServerPlayNetworking.send(player, new SyncBankPayload(
                bs.getBalance(player.getUUID(), "gold"),
                bs.getBalance(player.getUUID(), "purple"),
                bs.getBalance(player.getUUID(), "black")
        ));
    }

    public static void openClientScreen(ServerPlayer player, String screenType) {
        syncBank(player);
        ServerPlayNetworking.send(player, new OpenScreenPayload(screenType));
    }

    public static void sendShake(ServerPlayer player, float intensity, int durationTicks) {
        ServerPlayNetworking.send(player, new ShakePayload(intensity, durationTicks));
    }

    public static void syncAll(MinecraftServer server, GrimbralServerState state) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sendSync(p, state);
        }
    }

    private static void sendSync(ServerPlayer player, GrimbralServerState state) {
        List<String> specs = state.getSpectralPlayers().stream().map(UUID::toString).toList();
        Map<String, String> disgs = new HashMap<>();
        state.getDisguisedPlayers().forEach((k, v) -> disgs.put(k.toString(), v));
        ServerPlayNetworking.send(player, new SyncVisibilityPayload(specs, disgs));
    }
}