package com.grimbral.admin.mission;

import com.grimbral.admin.AdminGrimbralMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

public class MissionManager extends SavedData {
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

    private final List<Mission> activeMissions = new ArrayList<>();
    private final Map<UUID, NonNullList<ItemStack>> claimedRewards = new HashMap<>();

    public static MissionManager get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(MissionManager::new, MissionManager::load, null),
                "grimbral_missions"
        );
    }

    public List<Mission> getActiveMissions() {
        return activeMissions;
    }

    public void addMission(Mission m) {
        activeMissions.add(m);
        setDirty();
    }

    public NonNullList<ItemStack> getClaimed(UUID player) {
        return claimedRewards.getOrDefault(player, NonNullList.withSize(27, ItemStack.EMPTY));
    }

    public void setClaimed(UUID player, NonNullList<ItemStack> list) {
        claimedRewards.put(player, list);
        setDirty();
    }

    public void trackProgress(ServerPlayer player, String type, String targetId, int amount) {
        for (Mission m : activeMissions) {
            if (m.expiryTime > player.server.getGameTime() && m.type.equals(type) && m.targetId.equals(targetId)) {
                if (m.completed.contains(player.getUUID())) continue;

                int cur = m.progress.getOrDefault(player.getUUID(), 0) + amount;
                m.progress.put(player.getUUID(), cur);
                setDirty();

                if (cur >= m.requiredCount) {
                    m.completed.add(player.getUUID());
                    player.getInventory().add(new ItemStack(AdminGrimbralMod.KI_MISSION, 1));
                    player.sendSystemMessage(Component.literal("¡Misión Completada! Ganaste una Moneda KI Misión (Celeste).")
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                    player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);

                    // Guardar premio
                    setClaimed(player.getUUID(), m.rewards);
                }
            }
        }
    }

    public static MissionManager load(CompoundTag nbt, HolderLookup.Provider p) {
        MissionManager mm = new MissionManager();
        ListTag list = nbt.getList("Missions", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            Mission m = new Mission();
            m.id = c.getUUID("Id");
            m.name = c.getString("Name");
            m.type = c.getString("Type");
            m.targetId = c.getString("Target");
            m.requiredCount = c.getInt("Req");
            m.durationHours = c.getInt("Dur");
            m.expiryTime = c.getLong("Expiry");
            ContainerHelper.loadAllItems(c, m.rewards);
            mm.activeMissions.add(m);
        }
        return mm;
    }

    @Override
    public CompoundTag save(CompoundTag nbt, HolderLookup.Provider p) {
        ListTag list = new ListTag();
        for (Mission m : activeMissions) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Id", m.id);
            c.putString("Name", m.name);
            c.putString("Type", m.type);
            c.putString("Target", m.targetId);
            c.putInt("Req", m.requiredCount);
            c.putInt("Dur", m.durationHours);
            c.putLong("Expiry", m.expiryTime);
            ContainerHelper.saveAllItems(c, m.rewards);
            list.add(c);
        }
        nbt.put("Missions", list);
        return nbt;
    }
}