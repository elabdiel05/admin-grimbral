package com.grimbral.admin;

import com.grimbral.admin.area.AreaManager;
import com.grimbral.admin.auction.AuctionManager;
import com.grimbral.admin.bank.BankState;
import com.grimbral.admin.block.*;
import com.grimbral.admin.command.GrimbralCommands;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.event.GrimbralEventManager;
import com.grimbral.admin.item.*;
import com.grimbral.admin.network.GrimbralNetworking;
import com.grimbral.admin.util.RoleplayerItemHelper;
import com.grimbral.admin.world.VolcanoProtectionManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

public class AdminGrimbralMod implements ModInitializer {
    public static final String MOD_ID = "admin_grimbral";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static SoundEvent SOUND_DROP_RUMBLE;
    public static SoundEvent SOUND_DROP_SCREAM;
    public static SoundEvent SOUND_DROP_OPEN;
    public static SoundEvent SOUND_SPECTRAL_PULSE;
    public static SoundEvent SOUND_STORM_ZAP;
    public static SoundEvent SOUND_SIREN_ALARM;
    public static SoundEvent SOUND_VOICE_15S;
    public static SoundEvent SOUND_VOICE_10;
    public static SoundEvent SOUND_VOICE_9;
    public static SoundEvent SOUND_VOICE_8;
    public static SoundEvent SOUND_VOICE_7;
    public static SoundEvent SOUND_VOICE_6;
    public static SoundEvent SOUND_VOICE_5;
    public static SoundEvent SOUND_VOICE_4;
    public static SoundEvent SOUND_VOICE_3;
    public static SoundEvent SOUND_VOICE_2;
    public static SoundEvent SOUND_VOICE_1;
    public static SoundEvent SOUND_VOICE_EXPLODED;

    public static Item TP_COMPASS;
    public static Item HEAL_WAND;
    public static Item SPECTRAL_EYE;
    public static Item MASTER_KEY;
    public static Item LOCK_PADLOCK;
    public static Item CARRY_HARNESS;
    public static Item STORM_SCEPTER;
    public static Item AREA_WAND;
    public static Item JUDGE_HAMMER;
    public static Item KI_GOLD;
    public static Item KI_PURPLE;
    public static Item KI_BLACK;
    public static Item KI_CASINO;
    public static Item KI_MISSION;

    public static Block DROP_COMMON_BLOCK;
    public static Block DROP_EPIC_BLOCK;
    public static Block DROP_CURSED_BLOCK;
    public static Block EXHIBIDOR_BLOCK;
    public static Block ATM_BLOCK;
    public static Block RECLAMADOR_BLOCK;
    public static BlockEntityType<GrimbralDropBlockEntity> DROP_BLOCK_ENTITY;
    public static BlockEntityType<ExhibidorBlockEntity> EXHIBIDOR_BLOCK_ENTITY;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        SOUND_DROP_RUMBLE = registerSound("drop_rumble");
        SOUND_DROP_SCREAM = registerSound("drop_scream");
        SOUND_DROP_OPEN = registerSound("drop_open");
        SOUND_SPECTRAL_PULSE = registerSound("spectral_pulse");
        SOUND_STORM_ZAP = registerSound("storm_zap");
        SOUND_SIREN_ALARM = registerSound("siren_alarm");
        SOUND_VOICE_15S = registerSound("voice_15s");
        SOUND_VOICE_10 = registerSound("voice_10");
        SOUND_VOICE_9 = registerSound("voice_9");
        SOUND_VOICE_8 = registerSound("voice_8");
        SOUND_VOICE_7 = registerSound("voice_7");
        SOUND_VOICE_6 = registerSound("voice_6");
        SOUND_VOICE_5 = registerSound("voice_5");
        SOUND_VOICE_4 = registerSound("voice_4");
        SOUND_VOICE_3 = registerSound("voice_3");
        SOUND_VOICE_2 = registerSound("voice_2");
        SOUND_VOICE_1 = registerSound("voice_1");
        SOUND_VOICE_EXPLODED = registerSound("voice_exploded");

        TP_COMPASS = registerItem("tp_compass", p -> new TpCompassItem(p.stacksTo(1).rarity(Rarity.RARE)));
        HEAL_WAND = registerItem("heal_wand", p -> new HealWandItem(p.stacksTo(1).rarity(Rarity.UNCOMMON)));
        SPECTRAL_EYE = registerItem("spectral_eye", p -> new SpectralEyeItem(p.stacksTo(1).rarity(Rarity.UNCOMMON)));
        MASTER_KEY = registerItem("master_key", p -> new MasterKeyItem(p.stacksTo(1).rarity(Rarity.EPIC)));
        LOCK_PADLOCK = registerItem("lock_padlock", p -> new LockPadlockItem(p.stacksTo(16).rarity(Rarity.UNCOMMON)));
        CARRY_HARNESS = registerItem("carry_harness", p -> new CarryHarnessItem(p.stacksTo(1).rarity(Rarity.RARE)));
        STORM_SCEPTER = registerItem("storm_scepter", p -> new StormScepterItem(p.stacksTo(1).rarity(Rarity.EPIC)));
        AREA_WAND = registerItem("area_wand", p -> new AreaWandItem(p.stacksTo(1).rarity(Rarity.EPIC)));
        JUDGE_HAMMER = registerItem("judge_hammer", p -> new JudgeHammerItem(p.stacksTo(1).rarity(Rarity.EPIC)));
        KI_GOLD = registerItem("ki_gold", p -> new KiCoinItem(p.stacksTo(100).rarity(Rarity.UNCOMMON), 1, ChatFormatting.GOLD));
        KI_PURPLE = registerItem("ki_purple", p -> new KiCoinItem(p.stacksTo(100).rarity(Rarity.RARE), 100, ChatFormatting.DARK_PURPLE));
        KI_BLACK = registerItem("ki_black", p -> new KiCoinItem(p.stacksTo(100).rarity(Rarity.EPIC), 1000, ChatFormatting.DARK_RED));
        KI_CASINO = registerItem("ki_casino", p -> new KiCoinItem(p.stacksTo(100).rarity(Rarity.RARE), 1, ChatFormatting.GOLD));
        KI_MISSION = registerItem("ki_mission", p -> new KiCoinItem(p.stacksTo(100).rarity(Rarity.EPIC), 1, ChatFormatting.AQUA));

        DROP_COMMON_BLOCK = registerDropBlock("drop_common", DropLootConfig.Tier.COMMON);
        DROP_EPIC_BLOCK = registerDropBlock("drop_epic", DropLootConfig.Tier.EPIC);
        DROP_CURSED_BLOCK = registerDropBlock("drop_cursed", DropLootConfig.Tier.CURSED);
        EXHIBIDOR_BLOCK = registerExhibidorBlock("exhibidor");
        ATM_BLOCK = registerATMBlock("atm");
        RECLAMADOR_BLOCK = registerReclamadorBlock("reclamador");

        DROP_BLOCK_ENTITY = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                id("grimbral_drop_be"),
                FabricBlockEntityTypeBuilder.create(GrimbralDropBlockEntity::new,
                        DROP_COMMON_BLOCK, DROP_EPIC_BLOCK, DROP_CURSED_BLOCK).build()
        );

        EXHIBIDOR_BLOCK_ENTITY = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                id("exhibidor_be"),
                FabricBlockEntityTypeBuilder.create(ExhibidorBlockEntity::new, EXHIBIDOR_BLOCK).build()
        );

        CreativeModeTab tab = FabricCreativeModeTab.builder()
                .icon(() -> new ItemStack(STORM_SCEPTER))
                .title(Component.literal("Admin Grimbral"))
                .displayItems((params, output) -> {
                    output.accept(TP_COMPASS);
                    output.accept(HEAL_WAND);
                    output.accept(SPECTRAL_EYE);
                    output.accept(MASTER_KEY);
                    output.accept(LOCK_PADLOCK);
                    output.accept(CARRY_HARNESS);
                    output.accept(STORM_SCEPTER);
                    output.accept(AREA_WAND);
                    output.accept(JUDGE_HAMMER);
                    output.accept(EXHIBIDOR_BLOCK);
                    output.accept(ATM_BLOCK);
                    output.accept(RECLAMADOR_BLOCK);
                    output.accept(KI_GOLD);
                    output.accept(KI_PURPLE);
                    output.accept(KI_BLACK);
                    output.accept(KI_CASINO);
                    output.accept(KI_MISSION);
                    output.accept(DROP_COMMON_BLOCK);
                    output.accept(DROP_EPIC_BLOCK);
                    output.accept(DROP_CURSED_BLOCK);
                })
                .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), tab);

        // Varita de Area en modo Creativo: capturar clic izquierdo sobre bloque para fijar Punto 1
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (!world.isClientSide() && player instanceof ServerPlayer sp
                    && sp.getMainHandItem().is(AREA_WAND) && AreaManager.isAdmin(sp)) {
                AreaManager.setPos1(sp, pos);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // Proteccion de bloques: Volcan del Drop + Area Activa
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer sp && !Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(sp.createCommandSourceStack())) {
                if (VolcanoProtectionManager.isProtected(world, pos)) {
                    player.sendOverlayMessage(Component.literal("¡No puedes romper los bloques del Volcán Grimbral!").withStyle(ChatFormatting.DARK_RED));
                    return false;
                }
                if (AreaManager.isInsideActiveArea(world, pos)) {
                    player.sendOverlayMessage(Component.literal("Zona protegida: no puedes romper bloques aquí.").withStyle(ChatFormatting.AQUA));
                    return false;
                }
            }
            return true;
        });

        // Dentro del Area Activa: permitir cofres/muebles/camas/puertas, bloquear colocar bloques
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClientSide() && player instanceof ServerPlayer sp && !AreaManager.isAdmin(sp)) {
                if (AreaManager.isInsideActiveArea(world, hitResult.getBlockPos())) {
                    BlockState targetState = world.getBlockState(hitResult.getBlockPos());
                    if (AreaManager.isAllowedInteractiveBlock(targetState)) {
                        return InteractionResult.PASS;
                    }
                    ItemStack held = sp.getItemInHand(hand);
                    if (held.getItem() instanceof BlockItem) {
                        sp.sendOverlayMessage(Component.literal("Zona protegida: no puedes colocar bloques aquí.").withStyle(ChatFormatting.AQUA));
                        return InteractionResult.FAIL;
                    }
                }
            }
            return InteractionResult.PASS;
        });

        // Bloquear tirado de items de evento
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemEntity itemEntity) {
                ItemStack stack = itemEntity.getItem();
                if (RoleplayerItemHelper.isRoleplayerLocked(stack)
                        || GrimbralEventManager.isCaceriaKitItem(stack)) {
                    if (itemEntity.getOwner() instanceof ServerPlayer owner && owner.isAlive()) {
                        if (!GrimbralEventManager.isCaceriaKitItem(stack) || GrimbralEventManager.isPrey(owner)) {
                            owner.getInventory().add(stack.copy());
                            owner.sendOverlayMessage(Component.literal("No puedes tirar este objeto de evento.").withStyle(ChatFormatting.RED));
                        }
                    }
                    itemEntity.discard();
                }
            }
        });

        // Detectar muerte de la presa en Caceria
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer deadPlayer) {
                GrimbralEventManager.onPlayerDeath(deadPlayer, damageSource);
            }
        });

        // Bloquear dano en Survival dentro del Area Activa
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer sp && AreaManager.isInsideActiveArea(sp) && !AreaManager.isAdmin(sp)) {
                return false;
            }
            return true;
        });

        // Bloquear PvP si atacante o victima estan dentro del Area Activa
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClientSide() && player instanceof ServerPlayer attacker && entity instanceof ServerPlayer target) {
                if (!AreaManager.isAdmin(attacker) && (AreaManager.isInsideActiveArea(attacker) || AreaManager.isInsideActiveArea(target))) {
                    attacker.sendOverlayMessage(Component.literal("El combate PvP está desactivado dentro de esta zona.").withStyle(ChatFormatting.AQUA));
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.PASS;
        });

        // Interceptor de chat para pujas de subasta
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            if (AuctionManager.tryProcessChatBid(sender, message.signedContent())) {
                return false;
            }
            return true;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GrimbralEventManager.tick(server);
            AreaManager.tick(server);

            // HUD de saldo en ActionBar permanente
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                BankState bs = BankState.get(server);
                long g = bs.getBalance(sp.getUUID(), "gold");
                long p = bs.getBalance(sp.getUUID(), "purple");
                long b = bs.getBalance(sp.getUUID(), "black");
                long c = bs.getBalance(sp.getUUID(), "casino");
                sp.sendOverlayMessage(Component.literal("Saldo Bancario ➔ " + b + "⬛ " + p + "🟪 " + g + "🟨 " + c + "🟧")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
        });

        GrimbralNetworking.registerPayloads();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> GrimbralCommands.register(dispatcher, registryAccess));
    }

    private static SoundEvent registerSound(String name) {
        Identifier soundId = id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, soundId, SoundEvent.createVariableRangeEvent(soundId));
    }

    private static Item registerItem(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        Item item = factory.apply(new Item.Properties().setId(key));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static Block registerDropBlock(String name, DropLootConfig.Tier tier) {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id(name));
        Block block = new GrimbralDropBlock(
                BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .strength(-1.0F, 3600000.0F)
                        .sound(SoundType.NETHERITE_BLOCK)
                        .lightLevel(state -> 12),
                tier
        );
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
        BlockItem blockItem = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, blockItem);
        return block;
    }

    private static Block registerExhibidorBlock(String name) {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id(name));
        Block block = new ExhibidorBlock(
                BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .strength(3.0F, 3600000.0F)
                        .sound(SoundType.NETHERITE_BLOCK)
                        .lightLevel(state -> 10)
        );
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
        BlockItem blockItem = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, blockItem);
        return block;
    }

    private static Block registerATMBlock(String name) {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id(name));
        Block block = new ATMBlock(
                BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .strength(4.0F, 3600000.0F)
                        .sound(SoundType.NETHERITE_BLOCK)
        );
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
        BlockItem blockItem = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, blockItem);
        return block;
    }

    private static Block registerReclamadorBlock(String name) {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id(name));
        Block block = new ReclamadorBlock(
                BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .strength(4.0F, 3600000.0F)
                        .sound(SoundType.NETHERITE_BLOCK)
        );
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
        BlockItem blockItem = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, blockItem);
        return block;
    }
}