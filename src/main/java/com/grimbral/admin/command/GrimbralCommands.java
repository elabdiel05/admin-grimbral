package com.grimbral.admin.command;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.area.AreaManager;
import com.grimbral.admin.auction.AuctionManager;
import com.grimbral.admin.block.GrimbralDropBlockEntity;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.config.EventKitConfig;
import com.grimbral.admin.event.GrimbralEventManager;
import com.grimbral.admin.util.RoleplayerItemHelper;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Collection;
import java.util.List;

public class GrimbralCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess) {
        // Comando /encantar <encantamiento> <nivel> sin limite vanilla (1 a 255)
        dispatcher.register(Commands.literal("encantar")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("encantamiento", ResourceArgument.resource(registryAccess, Registries.ENCHANTMENT))
                        .then(Commands.argument("nivel", IntegerArgumentType.integer(1, 255))
                                .executes(ctx -> {
                                    ServerPlayer admin = ctx.getSource().getPlayerOrException();
                                    ItemStack held = admin.getMainHandItem();
                                    if (held.isEmpty()) {
                                        ctx.getSource().sendFailure(Component.literal("Debes tener un objeto en la mano principal."));
                                        return 0;
                                    }
                                    Holder.Reference<Enchantment> ench = ResourceArgument.getEnchantment(ctx, "encantamiento");
                                    int lvl = IntegerArgumentType.getInteger(ctx, "nivel");
                                    held.enchant(ench, lvl);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Objeto encantado con ")
                                            .withStyle(ChatFormatting.GREEN)
                                            .append(ench.value().description().copy().withStyle(ChatFormatting.AQUA))
                                            .append(Component.literal(" nivel " + lvl).withStyle(ChatFormatting.GOLD)), true);
                                    return 1;
                                }))));

        dispatcher.register(Commands.literal("grimbraldrop")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn")
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    builder.suggest("common");
                                    builder.suggest("epic");
                                    builder.suggest("cursed");
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    String t = StringArgumentType.getString(ctx, "tier").toUpperCase();
                                    DropLootConfig.Tier tier;
                                    try { tier = DropLootConfig.Tier.valueOf(t); } catch (Exception e) { tier = DropLootConfig.Tier.COMMON; }
                                    ServerLevel level = ctx.getSource().getLevel();
                                    BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
                                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
                                    BlockPos pos = new BlockPos(origin.getX(), y, origin.getZ());

                                    Block dropBlock = switch (tier) {
                                        case COMMON -> AdminGrimbralMod.DROP_COMMON_BLOCK;
                                        case EPIC -> AdminGrimbralMod.DROP_EPIC_BLOCK;
                                        case CURSED -> AdminGrimbralMod.DROP_CURSED_BLOCK;
                                    };
                                    level.setBlockAndUpdate(pos, dropBlock.defaultBlockState());
                                    if (level.getBlockEntity(pos) instanceof GrimbralDropBlockEntity be) {
                                        be.prepareSetup(tier);
                                        be.fillDefaultLoot();
                                        be.startSequence(level);
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("timer")
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(3, 600))
                                .executes(ctx -> {
                                    int sec = IntegerArgumentType.getInteger(ctx, "seconds");
                                    DropLootConfig.setSequenceSeconds(sec);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Duración del Drop ajustada a " + sec + "s.").withStyle(ChatFormatting.GREEN), true);
                                    return 1;
                                }))));

        dispatcher.register(Commands.literal("roleplayer")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("items")
                        .executes(ctx -> giveRoleplayerKit(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("target", EntityArgument.players())
                                .executes(ctx -> giveRoleplayerKit(ctx.getSource(), EntityArgument.getPlayers(ctx, "target"))))));

        dispatcher.register(Commands.literal("mision")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> {
                    ServerPlayer admin = ctx.getSource().getPlayerOrException();
                    com.grimbral.admin.mission.MissionMenuProvider.openCreator(admin, "crear", 10, 12, "zombie");
                    return 1;
                }));

        dispatcher.register(Commands.literal("evento")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("estado")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal("[Evento] " + GrimbralEventManager.getStatusText()).withStyle(ChatFormatting.AQUA), false);
                            return 1;
                        }))
                .then(Commands.literal("detener")
                        .executes(ctx -> {
                            GrimbralEventManager.stopEvent(ctx.getSource().getServer(), true);
                            ctx.getSource().sendSuccess(() -> Component.literal("Evento detenido.").withStyle(ChatFormatting.YELLOW), true);
                            return 1;
                        }))
                .then(Commands.literal("caceria")
                        .then(Commands.argument("jugador", EntityArgument.player())
                                .executes(ctx -> openCaceriaChest(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador"), 5))
                                .then(Commands.argument("tiempo", IntegerArgumentType.integer(1, 60))
                                        .executes(ctx -> openCaceriaChest(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador"), IntegerArgumentType.getInteger(ctx, "tiempo"))))))
                .then(Commands.literal("lluvia_drops")
                        .then(Commands.argument("cantidad", IntegerArgumentType.integer(2, 12))
                                .then(Commands.argument("tier", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            builder.suggest("common");
                                            builder.suggest("epic");
                                            builder.suggest("cursed");
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> runLluvia(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "cantidad"), StringArgumentType.getString(ctx, "tier"), 90))
                                        .then(Commands.argument("radio", IntegerArgumentType.integer(30, 400))
                                                .executes(ctx -> runLluvia(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "cantidad"), StringArgumentType.getString(ctx, "tier"), IntegerArgumentType.getInteger(ctx, "radio")))))))
                .then(Commands.literal("area")
                        .then(Commands.literal("iniciar")
                                .executes(ctx -> {
                                    ServerPlayer admin = ctx.getSource().getPlayerOrException();
                                    return AreaManager.startArea(admin) ? 1 : 0;
                                }))
                        .then(Commands.literal("detener")
                                .executes(ctx -> {
                                    AreaManager.stopArea(ctx.getSource().getServer());
                                    return 1;
                                })))
                .then(Commands.literal("subasta")
                        .then(Commands.literal("minimo")
                                .then(Commands.argument("cantidad", IntegerArgumentType.integer(1, 1000000))
                                        .executes(ctx -> {
                                            int min = IntegerArgumentType.getInteger(ctx, "cantidad");
                                            AuctionManager.setMinimumBid(min);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Precio mínimo de subasta fijado en " + min + " KI.").withStyle(ChatFormatting.GOLD), true);
                                            return 1;
                                        })))
                        .then(Commands.literal("detener")
                                .executes(ctx -> {
                                    AuctionManager.forceStop(ctx.getSource().getServer());
                                    ctx.getSource().sendSuccess(() -> Component.literal("Subasta cancelada.").withStyle(ChatFormatting.YELLOW), true);
                                    return 1;
                                })))
                .then(Commands.literal("kit")
                        .then(Commands.literal("listar")
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() -> Component.literal("Kits disponibles: " + String.join(", ", EventKitConfig.getKitNames())).withStyle(ChatFormatting.GOLD), false);
                                    return 1;
                                }))
                        .then(Commands.literal("guardar")
                                .then(Commands.argument("nombre", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ServerPlayer admin = ctx.getSource().getPlayerOrException();
                                            String name = StringArgumentType.getString(ctx, "nombre");
                                            EventKitConfig.saveFromPlayer(name, admin);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Kit '" + name + "' guardado con tu inventario y armadura actual.").withStyle(ChatFormatting.GREEN), true);
                                            return 1;
                                        })))
                        .then(Commands.literal("dar")
                                .then(Commands.argument("jugador", EntityArgument.player())
                                        .then(Commands.argument("nombre", StringArgumentType.word())
                                                .suggests((ctx, builder) -> {
                                                    for (String k : EventKitConfig.getKitNames()) builder.suggest(k);
                                                    return builder.buildFuture();
                                                })
                                                .executes(ctx -> {
                                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "jugador");
                                                    String name = StringArgumentType.getString(ctx, "nombre");
                                                    EventKitConfig.KitData kit = EventKitConfig.getKit(name);
                                                    if (kit == null) {
                                                        ctx.getSource().sendFailure(Component.literal("Ese kit no existe."));
                                                        return 0;
                                                    }
                                                    kit.applyTo(target);
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Kit '" + name + "' aplicado a " + target.getName().getString()).withStyle(ChatFormatting.GREEN), true);
                                                    return 1;
                                                }))))));
    }

    private static int openCaceriaChest(CommandSourceStack source, ServerPlayer prey, int minutes) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer admin = source.getPlayerOrException();
        GrimbralEventManager.openCaceriaRewardSetup(admin, source.getLevel(), prey, minutes);
        return 1;
    }

    private static int runLluvia(CommandSourceStack source, int count, String tierStr, int radius) {
        DropLootConfig.Tier tier;
        try { tier = DropLootConfig.Tier.valueOf(tierStr.toUpperCase()); } catch (Exception e) { tier = DropLootConfig.Tier.COMMON; }
        GrimbralEventManager.startLluviaDrops(source.getLevel(), BlockPos.containing(source.getPosition()), count, tier, radius);
        return 1;
    }

    private static int giveRoleplayerKit(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            ItemStack compass = RoleplayerItemHelper.makeRoleplayerLocked(new ItemStack(AdminGrimbralMod.TP_COMPASS));
            ItemStack wand = RoleplayerItemHelper.makeRoleplayerLocked(new ItemStack(AdminGrimbralMod.HEAL_WAND));
            ItemStack invis = RoleplayerItemHelper.makeRoleplayerLocked(new ItemStack(AdminGrimbralMod.SPECTRAL_EYE));
            ItemStack harness = RoleplayerItemHelper.makeRoleplayerLocked(new ItemStack(AdminGrimbralMod.CARRY_HARNESS));

            player.getInventory().add(compass);
            player.getInventory().add(wand);
            player.getInventory().add(invis);
            player.getInventory().add(harness);
            player.sendSystemMessage(Component.literal("[Roleplayer] Has recibido tu kit de rol (no dropeable).").withStyle(ChatFormatting.DARK_PURPLE));
        }
        source.sendSuccess(() -> Component.literal("Kit de Roleplayer entregado a " + targets.size() + " jugador(es).").withStyle(ChatFormatting.GREEN), true);
        return targets.size();
    }
}