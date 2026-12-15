package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

public class ExhibidorBlockEntity extends BlockEntity {
    private final NonNullList<ItemStack> slot = NonNullList.withSize(1, ItemStack.EMPTY);
    private UUID displayEntityUuid = null;
    private float spinAngle = 0.0F;

    public ExhibidorBlockEntity(BlockPos pos, BlockState state) {
        super(AdminGrimbralMod.EXHIBIDOR_BLOCK_ENTITY, pos, state);
    }

    public ItemStack getDisplayedItem() {
        return slot.get(0);
    }

    public void setDisplayedItem(ItemStack stack) {
        slot.set(0, stack);
        setChanged();
        if (this.level instanceof ServerLevel sl) {
            syncDisplayEntity(sl);
        }
    }

    public void removeDisplayEntity(ServerLevel level) {
        if (displayEntityUuid != null) {
            Entity e = level.getEntity(displayEntityUuid);
            if (e != null) e.discard();
            displayEntityUuid = null;
        }
        AABB box = new AABB(worldPosition).inflate(1.5, 2.5, 1.5);
        for (Display.ItemDisplay d : level.getEntitiesOfClass(Display.ItemDisplay.class, box)) {
            if (d.getTags().contains("grimbral_exhibidor")) {
                d.discard();
            }
        }
    }

    private void syncDisplayEntity(ServerLevel level) {
        ItemStack stack = getDisplayedItem();
        if (stack.isEmpty()) {
            removeDisplayEntity(level);
            return;
        }

        Display.ItemDisplay display = null;
        if (displayEntityUuid != null && level.getEntity(displayEntityUuid) instanceof Display.ItemDisplay existing) {
            display = existing;
        } else {
            removeDisplayEntity(level);
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
            if (type != null && type.create(level, EntitySpawnReason.COMMAND) instanceof Display.ItemDisplay created) {
                created.setPos(worldPosition.getX() + 0.5, worldPosition.getY() + 1.55, worldPosition.getZ() + 0.5);
                created.addTag("grimbral_exhibidor");
                created.setItemTransform(ItemDisplayContext.GROUND);
                created.setBillboardConstraints(Display.BillboardConstraints.FIXED);
                created.setTransformationInterpolationDuration(2);
                level.addFreshEntity(created);
                display = created;
                displayEntityUuid = created.getUUID();
            }
        }

        if (display != null) {
            display.setItemStack(stack.copy());
            display.setCustomName(stack.getHoverName());
            display.setCustomNameVisible(true);
            Quaternionf rot = new Quaternionf().rotateY(spinAngle);
            display.setTransformation(new Transformation(
                    new Vector3f(0.0F, 0.0F, 0.0F),
                    rot,
                    new Vector3f(1.55F, 1.55F, 1.55F),
                    new Quaternionf()
            ));
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ExhibidorBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        if (be.getDisplayedItem().isEmpty()) return;

        be.spinAngle += 0.05F;
        if (be.spinAngle > (float) (Math.PI * 2.0)) {
            be.spinAngle -= (float) (Math.PI * 2.0);
        }
        if (sl.getGameTime() % 2 == 0) {
            be.syncDisplayEntity(sl);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, slot);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, slot);
    }
}