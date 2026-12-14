package com.grimbral.admin.command;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.block.GrimbralDropBlockEntity;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.util.RoleplayerItemHelper;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Collection;
import java.util.List;

public class GrimbralCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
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