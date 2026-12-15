package com.grimbral.admin.mission;

import com.grimbral.admin.AdminGrimbralMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

public class MissionManager {
    public static class Mission {
        public UUID id = UUID.randomUUID();
        public String name;
        public String type; // "crear", "matar", "minar", "obtener"
        public String targetId;
        public int requiredCount;
        public int durationHours;
        public long expiryTime;
        public NonNullList<ItemStack> rewards = NonNullList.withSize(27, ItemStack.EMPTY);
        public Map<UUID, Integer> progress = new HashMap<>();
        public Set<UUID> completed = new HashSet<>();
    }

    private static final MissionManager INSTANCE = new MissionManager();
    private final List<Mission> activeMissions = new ArrayList<>();
    private final Map<UUID, NonNullList<ItemStack>> claimedRewards = new HashMap<>();

    public static MissionManager get(MinecraftServer server) {
        return INSTANCE;
    }

    public List<Mission> getActiveMissions() {
        return activeMissions;
    }

    public void addMission(Mission m) {
        activeMissions.add(m);
    }

    public NonNullList<ItemStack> getClaimed(UUID player) {
        return claimedRewards.getOrDefault(player, NonNullList.withSize(27, ItemStack.EMPTY));
    }

    public void setClaimed(UUID player, NonNullList<ItemStack> list) {
        claimedRewards.put(player, list);
    }

    public void trackProgress(ServerPlayer player, String type, String targetId, int amount) {
        long now = player.level().getGameTime();
        for (Mission m : activeMissions) {
            if (m.expiryTime > now && m.type.equals(type) && m.targetId.equals(targetId)) {
                if (m.completed.contains(player.getUUID())) continue;

                int cur = m.progress.getOrDefault(player.getUUID(), 0) + amount;
                m.progress.put(player.getUUID(), cur);

                if (cur >= m.requiredCount) {
                    m.completed.add(player.getUUID());
                    player.getInventory().add(new ItemStack(AdminGrimbralMod.KI_MISSION, 1));
                    player.sendSystemMessage(Component.literal("¡Misión Completada! Ganaste una Moneda KI Misión (Celeste).")
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                    player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);

                    NonNullList<ItemStack> copyRewards = NonNullList.withSize(27, ItemStack.EMPTY);
                    for (int i = 0; i < 27; i++) copyRewards.set(i, m.rewards.get(i).copy());
                    setClaimed(player.getUUID(), copyRewards);
                }
            }
        }
    }

    public static Item iconForTarget(String targetId) {
        Identifier id = Identifier.tryParse(targetId.contains(":") ? targetId : "minecraft:" + targetId);
        if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item != Items.AIR) return item;
        }
        return Items.PAPER;
    }
}