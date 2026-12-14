package com.grimbral.admin.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

public class StormScepterItem extends Item {
    public StormScepterItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        user.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        int elapsed = getUseDuration(stack, user) - remainingUseTicks;
        if (elapsed % 2 != 0) return;

        double maxDist = 140.0;
        Vec3 start = user.getEyePosition(1.0F);
        Vec3 dir = user.getViewVector(1.0F);

        HitResult blockHit = user.pick(maxDist, 1.0F, false);
        double distLimit = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceTo(start) : maxDist;
        Vec3 searchEnd = start.add(dir.scale(distLimit));
        AABB searchBox = user.getBoundingBox().expandTowards(dir.scale(distLimit)).inflate(1.5);

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(user, start, searchEnd, searchBox, e -> !e.isSpectator() && e.isAlive(), distLimit * distLimit);
        Vec3 targetPos = entityHit != null ? entityHit.getLocation() : blockHit.getLocation();

        LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.TRIGGERED);
        if (lightning != null) {
            lightning.snapTo(targetPos.x, targetPos.y, targetPos.z);
            serverLevel.addFreshEntity(lightning);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Mantén clic derecho: Tormenta continua de rayos").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.literal("Concentra descargas en el punto que miras").withStyle(ChatFormatting.GRAY));
    }
}