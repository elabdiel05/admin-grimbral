package com.grimbral.admin.area;

import com.grimbral.admin.AdminGrimbralMod;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AreaManager {
    public record Selection(BlockPos pos1, BlockPos pos2) {
        public int minX() { return Math.min(pos1.getX(), pos2.getX()); }
        public int minY() { return Math.min(pos1.getY(), pos2.getY()); }
        public int minZ() { return Math.min(pos1.getZ(), pos2.getZ()); }
        public int maxX() { return Math.max(pos1.getX(), pos2.getX()); }
        public int maxY() { return Math.max(pos1.getY(), pos2.getY()); }
        public int maxZ() { return Math.max(pos1.getZ(), pos2.getZ()); }

        public boolean containsBlock(BlockPos p) {
            return p.getX() >= minX() && p.getX() <= maxX()
                && p.getY() >= minY() && p.getY() <= maxY()
                && p.getZ() >= minZ() && p.getZ() <= maxZ();
        }

        public boolean containsPos(Vec3 v) {
            return v.x >= minX() && v.x <= (maxX() + 1.0)
                && v.y >= minY() && v.y <= (maxY() + 1.0)
                && v.z >= minZ() && v.z <= (maxZ() + 1.0);
        }
    }

    private static final Map<UUID, BlockPos> pendingPos1 = new HashMap<>();
    private static final Map<UUID, BlockPos> pendingPos2 = new HashMap<>();

    private static boolean active = false;
    private static ResourceKey<Level> activeDimension = null;
    private static Selection activeBox = null;

    // Particula cian brillante estilo Litematica / vidrio translúcido
    private static final DustParticleOptions LITEMATICA_BORDER = new DustParticleOptions(0x38F2FF, 1.15F);
    private static final DustParticleOptions GLASS_WALL_TINT = new DustParticleOptions(0x7CE8FF, 1.45F);

    public static void setPos1(ServerPlayer admin, BlockPos pos) {
        pendingPos1.put(admin.getUUID(), pos.immutable());
        admin.sendSystemMessage(Component.literal("[Área] ")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .append(Component.literal("Punto 1 fijado en X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ())
                        .withStyle(ChatFormatting.GREEN)));
        notifyDimensionsIfComplete(admin);
    }

    public static void setPos2(ServerPlayer admin, BlockPos pos) {
        pendingPos2.put(admin.getUUID(), pos.immutable());
        admin.sendSystemMessage(Component.literal("[Área] ")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .append(Component.literal("Punto 2 fijado en X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ())
                        .withStyle(ChatFormatting.GREEN)));
        notifyDimensionsIfComplete(admin);
    }

    private static void notifyDimensionsIfComplete(ServerPlayer admin) {
        BlockPos p1 = pendingPos1.get(admin.getUUID());
        BlockPos p2 = pendingPos2.get(admin.getUUID());
        if (p1 != null && p2 != null) {
            Selection sel = new Selection(p1, p2);
            int dx = (sel.maxX() - sel.minX()) + 1;
            int dy = (sel.maxY() - sel.minY()) + 1;
            int dz = (sel.maxZ() - sel.minZ()) + 1;
            admin.sendSystemMessage(Component.literal("Cubo 3D listo: " + dx + "x" + dy + "x" + dz + " bloques. Usa ")
                    .withStyle(ChatFormatting.GRAY)
                    .append(Component.literal("/evento area iniciar").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        }
    }

    public static boolean startArea(ServerPlayer admin) {
        BlockPos p1 = pendingPos1.get(admin.getUUID());
        BlockPos p2 = pendingPos2.get(admin.getUUID());
        if (p1 == null || p2 == null) {
            admin.sendSystemMessage(Component.literal("Primero selecciona Punto 1 (clic izq.) y Punto 2 (clic der.) con la Varita de Área.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        active = true;
        activeDimension = admin.level().dimension();
        activeBox = new Selection(p1, p2);

        if (admin.level().getServer() != null) {
            for (ServerPlayer sp : admin.level().getServer().getPlayerList().getPlayers()) {
                sp.sendOverlayMessage(Component.literal("❖ ZONA SEGURA GRIMBRAL ACTIVADA ❖")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            }
        }
        return true;
    }

    public static void stopArea(MinecraftServer server) {
        active = false;
        activeDimension = null;
        activeBox = null;
        if (server != null) {
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                sp.sendOverlayMessage(Component.literal("❖ ZONA SEGURA DESACTIVADA ❖")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }

    public static boolean isActive() {
        return active && activeBox != null;
    }

    public static boolean isInsideActiveArea(Level level, BlockPos pos) {
        return isActive() && activeDimension != null && activeDimension.equals(level.dimension()) && activeBox.containsBlock(pos);
    }

    public static boolean isInsideActiveArea(ServerPlayer player) {
        return isActive() && activeDimension != null && activeDimension.equals(player.level().dimension())
                && activeBox.containsPos(player.position());
    }

    public static boolean isAdmin(ServerPlayer player) {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack());
    }

    /**
     * Permite abrir cofres, barriles, shulkers, puertas, camas, mesas y muebles dentro del area protegida.
     */
    public static boolean isAllowedInteractiveBlock(BlockState state) {
        Block b = state.getBlock();
        return b instanceof ChestBlock
                || b instanceof BarrelBlock
                || b instanceof ShulkerBoxBlock
                || b instanceof EnderChestBlock
                || b instanceof BedBlock
                || b instanceof DoorBlock
                || b instanceof TrapDoorBlock
                || b instanceof FenceGateBlock
                || b instanceof ButtonBlock
                || b instanceof LeverBlock
                || b instanceof CraftingTableBlock
                || b instanceof AbstractFurnaceBlock
                || b instanceof EnchantingTableBlock
                || b instanceof AnvilBlock
                || b instanceof GrindstoneBlock
                || b instanceof LoomBlock
                || b instanceof StonecutterBlock
                || b instanceof CartographyTableBlock
                || b instanceof BellBlock
                || b instanceof NoteBlock
                || b instanceof JukeboxBlock
                || state.is(BlockTags.DOORS)
                || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.BEDS)
                || state.is(BlockTags.BUTTONS);
    }

    public static void tick(MinecraftServer server) {
        // 1. Render de previsualizacion tipo Litematica para admins sosteniendo la Varita de Area
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.getMainHandItem().is(AdminGrimbralMod.AREA_WAND) || sp.getOffhandItem().is(AdminGrimbralMod.AREA_WAND)) {
                BlockPos p1 = pendingPos1.get(sp.getUUID());
                BlockPos p2 = pendingPos2.get(sp.getUUID());
                if (p1 != null && p2 != null && sp.level() instanceof ServerLevel sl) {
                    renderWireframeForPlayer(sl, sp, new Selection(p1, p2), false);
                } else if (p1 != null && sp.level() instanceof ServerLevel sl) {
                    renderWireframeForPlayer(sl, sp, new Selection(p1, p1), false);
                }
            }
        }

        // 2. Logica del Area Activa (Godmode, hambre, contorno y paredes de vidrio visibles SOLO desde afuera)
        if (!isActive() || activeDimension == null) return;
        ServerLevel level = server.getLevel(activeDimension);
        if (level == null) return;

        long time = level.getGameTime();

        for (ServerPlayer player : level.players()) {
            boolean inside = activeBox.containsPos(player.position());

            // Godmode y hambre infinita dentro del cubo para Survival
            if (inside && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL) {
                if (player.getHealth() < player.getMaxHealth()) {
                    player.setHealth(player.getMaxHealth());
                }
                if (player.getFoodData().getFoodLevel() < 20) {
                    player.getFoodData().setFoodLevel(20);
                }
                player.getFoodData().setSaturation(5.0F);
                player.clearFire();
            }

            // Render visual cada 4 ticks:
            // - Si esta AFUERA: ve el contorno Litematica + las paredes de vidrio translúcido en las 6 caras del cubo
            // - Si esta ADENTRO: las paredes son 100% invisibles (solo ve si sostiene la varita)
            if (time % 4 == 0 && !inside) {
                renderWireframeForPlayer(level, player, activeBox, true);
            }
        }
    }

    private static void renderWireframeForPlayer(ServerLevel level, ServerPlayer viewer, Selection box, boolean renderGlassWalls) {
        double x1 = box.minX();
        double y1 = box.minY();
        double z1 = box.minZ();
        double x2 = box.maxX() + 1.0;
        double y2 = box.maxY() + 1.0;
        double z2 = box.maxZ() + 1.0;

        // Limitar densidad segun tamano para evitar lag en cubos enormes
        double step = 0.75;

        // 12 aristas del cubo 3D (estilo Litematica)
        for (double x = x1; x <= x2; x += step) {
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x, y1, z1);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x, y1, z2);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x, y2, z1);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x, y2, z2);
        }
        for (double y = y1; y <= y2; y += step) {
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x1, y, z1);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x2, y, z1);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x1, y, z2);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x2, y, z2);
        }
        for (double z = z1; z <= z2; z += step) {
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x1, y1, z);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x2, y1, z);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x1, y2, z);
            spawnForViewer(level, viewer, LITEMATICA_BORDER, x2, y2, z);
        }

        // Paredes de vidrio translúcido vistas SOLO desde afuera del cubo
        if (renderGlassWalls) {
            double wallStep = 1.6;
            // Caras Norte / Sur (Z = z1 y Z = z2)
            for (double x = x1 + 0.8; x < x2; x += wallStep) {
                for (double y = y1 + 0.8; y < y2; y += wallStep) {
                    spawnForViewer(level, viewer, GLASS_WALL_TINT, x, y, z1);
                    spawnForViewer(level, viewer, GLASS_WALL_TINT, x, y, z2);
                }
            }
            // Caras Oeste / Este (X = x1 y X = x2)
            for (double z = z1 + 0.8; z < z2; z += wallStep) {
                for (double y = y1 + 0.8; y < y2; y += wallStep) {
                    spawnForViewer(level, viewer, GLASS_WALL_TINT, x1, y, z);
                    spawnForViewer(level, viewer, GLASS_WALL_TINT, x2, y, z);
                }
            }
        }
    }

    private static void spawnForViewer(ServerLevel level, ServerPlayer viewer, DustParticleOptions particle, double x, double y, double z) {
        if (viewer.distanceToSqr(x, y, z) <= 64.0 * 64.0) {
            level.sendParticles(viewer, particle, true, false, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}