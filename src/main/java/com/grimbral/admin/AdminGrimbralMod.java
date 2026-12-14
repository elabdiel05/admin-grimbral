package com.grimbral.admin;

import com.grimbral.admin.block.GrimbralDropBlock;
import com.grimbral.admin.block.GrimbralDropBlockEntity;
import com.grimbral.admin.command.GrimbralCommands;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.item.*;
import com.grimbral.admin.network.GrimbralNetworking;
import com.grimbral.admin.state.GrimbralServerState;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class AdminGrimbralMod implements ModInitializer {
    public static final String MOD_ID = "admin_grimbral";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static final SoundEvent SOUND_DROP_RUMBLE = registerSound("drop_rumble");
    public static final SoundEvent SOUND_DROP_SCREAM = registerSound("drop_scream");
    public static final SoundEvent SOUND_DROP_OPEN = registerSound("drop_open");

    public static final Item TP_COMPASS = registerItem("tp_compass", new TpCompassItem(itemProps("tp_compass").stacksTo(1).rarity(Rarity.EPIC)));
    public static final Item HEAL_WAND = registerItem("heal_wand", new HealWandItem(itemProps("heal_wand").stacksTo(1).rarity(Rarity.RARE)));
    public static final Item SPECTRAL_EYE = registerItem("spectral_eye", new SpectralEyeItem(itemProps("spectral_eye").stacksTo(1).rarity(Rarity.EPIC)));
    public static final Item MASTER_KEY = registerItem("master_key", new MasterKeyItem(itemProps("master_key").stacksTo(1).rarity(Rarity.EPIC)));
    public static final Item LOCK_PADLOCK = registerItem("lock_padlock", new LockPadlockItem(itemProps("lock_padlock").stacksTo(16).rarity(Rarity.UNCOMMON)));
    public static final Item CARRY_HARNESS = registerItem("carry_harness", new CarryHarnessItem(itemProps("carry_harness").stacksTo(1).rarity(Rarity.RARE)));
    public static final Item STORM_SCEPTER = registerItem("storm_scepter", new StormScepterItem(itemProps("storm_scepter").stacksTo(1).rarity(Rarity.EPIC)));

    public static final Block DROP_COMMON = registerBlock("drop_common", new GrimbralDropBlock(blockProps("drop_common"), DropLootConfig.Tier.COMMON));
    public static final Block DROP_EPIC = registerBlock("drop_epic", new GrimbralDropBlock(blockProps("drop_epic"), DropLootConfig.Tier.EPIC));
    public static final Block DROP_CURSED = registerBlock("drop_cursed", new GrimbralDropBlock(blockProps("drop_cursed"), DropLootConfig.Tier.CURSED));

    public static final BlockEntityType<GrimbralDropBlockEntity> DROP_BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("grimbral_drop_be"),
            FabricBlockEntityTypeBuilder.create(GrimbralDropBlockEntity::new, DROP_COMMON, DROP_EPIC, DROP_CURSED).build()
    );

    public static final CreativeModeTab GRIMBRAL_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            id("main"),
            FabricCreativeModeTab.builder()
                    .icon(() -> new ItemStack(STORM_SCEPTER))
                    .title(Component.translatable("itemGroup.admin_grimbral.main"))
                    .displayItems((ctx, entries) -> {
                        entries.accept(TP_COMPASS);
                        entries.accept(HEAL_WAND);
                        entries.accept(SPECTRAL_EYE);
                        entries.accept(MASTER_KEY);
                        entries.accept(LOCK_PADLOCK);
                        entries.accept(CARRY_HARNESS);
                        entries.accept(STORM_SCEPTER);
                        entries.accept(DROP_COMMON);
                        entries.accept(DROP_EPIC);
                        entries.accept(DROP_CURSED);
                    })
                    .build()
    );

    @Override
    public void onInitialize() {
        DropLootConfig.load();
        GrimbralNetworking.registerPayloads();
        GrimbralNetworking.registerServerReceivers();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                GrimbralCommands.register(dispatcher));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GrimbralServerState state = GrimbralServerState.get(server);
            for (UUID id : state.getSpectralPlayers()) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, false));
                    player.setSilent(true);
                }
            }
        });

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel sl)) return InteractionResult.PASS;
            var pos = hitResult.getBlockPos();
            GrimbralServerState state = GrimbralServerState.get(sl.getServer());
            String key = level.dimension().identifier() + "@" + pos.asLong();
            if (state.isLocked(key)) {
                ItemStack held = player.getItemInHand(hand);
                if (held.is(MASTER_KEY) || (player instanceof ServerPlayer sp && sp.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))) {
                    if (level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container) {
                        player.openMenu(container);
                        return InteractionResult.SUCCESS;
                    }
                }
                player.sendOverlayMessage(Component.literal("Este contenedor está sellado con un Candado Sombrío.").withStyle(ChatFormatting.DARK_RED));
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, blockState, blockEntity) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel sl)) return true;
            GrimbralServerState state = GrimbralServerState.get(sl.getServer());
            String key = level.dimension().identifier() + "@" + pos.asLong();
            if (state.isLocked(key)) {
                boolean isOp = player instanceof ServerPlayer sp && sp.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
                if (isOp || player.getMainHandItem().is(MASTER_KEY)) {
                    state.unlock(key);
                    return true;
                }
                player.sendOverlayMessage(Component.literal("No puedes romper un bloque sellado.").withStyle(ChatFormatting.RED));
                return false;
            }
            return true;
        });
    }

    private static Item.Properties itemProps(String name) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(name)));
    }

    private static BlockBehaviour.Properties blockProps(String name) {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST)
                .strength(-1.0F, 3600000.0F)
                .sound(SoundType.SCULK)
                .lightLevel(s -> 7)
                .setId(ResourceKey.create(Registries.BLOCK, id(name)));
    }

    private static Item registerItem(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, id(name), item);
    }

    private static Block registerBlock(String name, Block block) {
        Identifier blockId = id(name);
        Registry.register(BuiltInRegistries.BLOCK, blockId, block);
        Registry.register(BuiltInRegistries.ITEM, blockId, new BlockItem(block, itemProps(name).rarity(Rarity.EPIC)));
        return block;
    }

    private static SoundEvent registerSound(String name) {
        Identifier soundId = id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, soundId, SoundEvent.createVariableRangeEvent(soundId));
    }
}