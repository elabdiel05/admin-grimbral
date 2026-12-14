package com.grimbral.admin.command;

import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.state.GrimbralServerState;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class GrimbralCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("identidad")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("ocultar")
                        .then(Commands.argument("jugador", EntityArgument.player())
                                .executes(ctx -> setAlias(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador"), "Desconocido"))
                                .then(Commands.argument("alias", StringArgumentType.greedyString())
                                        .executes(ctx -> setAlias(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador"), StringArgumentType.getString(ctx, "alias"))))))
                .then(Commands.literal("mostrar")
                        .then(Commands.argument("jugador", EntityArgument.player())
                                .executes(ctx -> clearAlias(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador")))))
        );

        dispatcher.register(Commands.literal("grimbraldrop")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("guardar")
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .executes(ctx -> saveLootFromHotbar(ctx.getSource(), StringArgumentType.getString(ctx, "tier")))))
                .then(Commands.literal("recargar")
                        .executes(ctx -> {
                            DropLootConfig.load();
                            ctx.getSource().sendSuccess(() -> Component.literal("Configuración de drops recargada.").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
        );
    }

    private static int setAlias(CommandSourceStack src, ServerPlayer target, String alias) {
        GrimbralServerState state = GrimbralServerState.get(src.getServer());
        state.setDisguise(target.getUUID(), alias, src.getServer());
        src.sendSuccess(() -> Component.literal("Identidad de " + target.getGameProfile().name() + " ocultada como '" + alias + "'.").withStyle(ChatFormatting.DARK_PURPLE), true);
        return 1;
    }

    private static int clearAlias(CommandSourceStack src, ServerPlayer target) {
        GrimbralServerState state = GrimbralServerState.get(src.getServer());
        state.setDisguise(target.getUUID(), null, src.getServer());
        src.sendSuccess(() -> Component.literal("Identidad real restaurada para " + target.getGameProfile().name() + ".").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int saveLootFromHotbar(CommandSourceStack src, String tierStr) {
        ServerPlayer player = src.getPlayer();
        if (player == null) return 0;
        DropLootConfig.Tier tier;
        try {
            tier = DropLootConfig.Tier.valueOf(tierStr.toUpperCase());
        } catch (Exception e) {
            src.sendFailure(Component.literal("Tier inválido. Usa: COMMON, EPIC o CURSED."));
            return 0;
        }
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.isEmpty()) items.add(s.copy());
        }
        DropLootConfig.setTierLoot(tier, items);
        src.sendSuccess(() -> Component.literal("Loot guardado en tier " + tier.name() + " desde tu barra rápida.").withStyle(ChatFormatting.GOLD), true);
        return 1;
    }
}