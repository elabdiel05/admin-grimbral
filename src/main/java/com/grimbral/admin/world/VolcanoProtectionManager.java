package com.grimbral.admin.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class VolcanoProtectionManager {
    public record VolcanoZone(ResourceKey<Level> dimension, BlockPos center, int radius, int minY, int maxY) {
        public boolean contains(ResourceKey<Level> dim, BlockPos pos) {
            if (!this.dimension.equals(dim)) return false;
            if (pos.getY() < minY || pos.getY() > maxY) return false;
            double dx = pos.getX() - center.getX();
            double dz = pos.getZ() - center.getZ();
            return (dx * dx + dz * dz) <= (radius * radius);
        }
    }

    private static final Map<BlockPos, VolcanoZone> ACTIVE_ZONES = new ConcurrentHashMap<>();

    public static void registerZone(Level level, BlockPos center, int radius, int minY, int maxY) {
        ACTIVE_ZONES.put(center.immutable(), new VolcanoZone(level.dimension(), center.immutable(), radius, minY, maxY));
    }

    public static void unregisterZone(BlockPos center) {
        ACTIVE_ZONES.remove(center);
    }

    public static boolean isProtected(Level level, BlockPos pos) {
        ResourceKey<Level> dim = level.dimension();
        for (VolcanoZone zone : ACTIVE_ZONES.values()) {
            if (zone.contains(dim, pos)) {
                return true;
            }
        }
        return false;
    }
}