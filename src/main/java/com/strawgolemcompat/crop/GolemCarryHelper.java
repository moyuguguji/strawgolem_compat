package com.strawgolemcompat.crop;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.hero.strawgolem.golem.api.VisionHelper;

import java.util.ArrayList;
import java.util.List;

public final class GolemCarryHelper {
    private GolemCarryHelper() {
    }

    public static List<ItemStack> mergeStacks(List<ItemStack> rawDrops) {
        List<ItemStack> merged = new ArrayList<>();
        if (rawDrops == null || rawDrops.isEmpty()) {
            return merged;
        }
        for (ItemStack raw : rawDrops) {
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            ItemStack remaining = raw.copy();
            for (ItemStack existing : merged) {
                if (remaining.isEmpty()) {
                    break;
                }
                if (ItemStack.isSameItemSameComponents(existing, remaining)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    int space = existing.getMaxStackSize() - existing.getCount();
                    int move = Math.min(space, remaining.getCount());
                    existing.grow(move);
                    remaining.shrink(move);
                }
            }
            if (!remaining.isEmpty()) {
                merged.add(remaining);
            }
        }
        return merged;
    }

    public static int getMaxCarryFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        if (!StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return stack.getMaxStackSize();
        }
        return Math.max(1, Math.min(stack.getMaxStackSize(), StrawGolemCompatConfig.maxCarryCount()));
    }

    public static boolean canCarryMore(ItemStack held) {
        if (held == null || held.isEmpty()) {
            return true;
        }
        if (!StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return false;
        }
        return held.getCount() < getMaxCarryFor(held);
    }

    public static boolean canStackIntoHand(ItemStack held, ItemStack incoming) {
        if (incoming == null || incoming.isEmpty()) {
            return false;
        }
        if (held == null || held.isEmpty()) {
            return true;
        }
        if (!StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return false;
        }
        return ItemStack.isSameItemSameComponents(held, incoming)
                && held.getCount() < getMaxCarryFor(held);
    }

    public static void mergeIntoHand(StrawGolem golem, ItemStack incoming, ServerLevel level, BlockPos dropPos) {
        if (golem == null || incoming == null || incoming.isEmpty()) {
            return;
        }
        ItemStack held = golem.getMainHandItem();
        if (held.isEmpty()) {
            int maxCarry = getMaxCarryFor(incoming);
            if (incoming.getCount() <= maxCarry) {
                golem.setItemSlot(EquipmentSlot.MAINHAND, incoming.copy());
            } else {
                ItemStack toHold = incoming.copyWithCount(maxCarry);
                ItemStack overflow = incoming.copyWithCount(incoming.getCount() - maxCarry);
                golem.setItemSlot(EquipmentSlot.MAINHAND, toHold);
                if (level != null && dropPos != null) {
                    Block.popResource(level, dropPos, overflow);
                }
            }
            return;
        }

        if (ItemStack.isSameItemSameComponents(held, incoming)) {
            int maxCarry = getMaxCarryFor(held);
            int space = Math.max(0, maxCarry - held.getCount());
            int move = Math.min(space, incoming.getCount());
            if (move > 0) {
                ItemStack updated = held.copy();
                updated.grow(move);
                golem.setItemSlot(EquipmentSlot.MAINHAND, updated);
            }
            int leftover = incoming.getCount() - move;
            if (leftover > 0 && level != null && dropPos != null) {
                Block.popResource(level, dropPos, incoming.copyWithCount(leftover));
            }
            return;
        }

        // Different item rolled unexpectedly: never overwrite or delete the golem's held stack!
        if (level != null && dropPos != null) {
            Block.popResource(level, dropPos, incoming.copy());
        }
    }

    public static boolean mergeGroundEntityIntoHand(StrawGolem golem, ItemEntity entity) {
        if (golem == null || entity == null || !entity.isAlive()) {
            return false;
        }
        ItemStack groundStack = entity.getItem();
        if (groundStack.isEmpty()) {
            entity.discard();
            return false;
        }

        ItemStack held = golem.getMainHandItem();
        if (held.isEmpty()) {
            int maxCarry = getMaxCarryFor(groundStack);
            int take = Math.min(maxCarry, groundStack.getCount());
            golem.setItemSlot(EquipmentSlot.MAINHAND, groundStack.copyWithCount(take));
            if (take >= groundStack.getCount()) {
                entity.setItem(ItemStack.EMPTY);
                entity.discard();
            } else {
                entity.setItem(groundStack.copyWithCount(groundStack.getCount() - take));
            }
            return true;
        }

        if (!ItemStack.isSameItemSameComponents(held, groundStack)) {
            return false;
        }

        int maxCarry = getMaxCarryFor(held);
        int space = Math.max(0, maxCarry - held.getCount());
        if (space <= 0) {
            return false;
        }

        int take = Math.min(space, groundStack.getCount());
        ItemStack updated = held.copy();
        updated.grow(take);
        golem.setItemSlot(EquipmentSlot.MAINHAND, updated);

        if (take >= groundStack.getCount()) {
            entity.setItem(ItemStack.EMPTY);
            entity.discard();
        } else {
            entity.setItem(groundStack.copyWithCount(groundStack.getCount() - take));
        }
        return true;
    }

    public static boolean hasMoreStackableWorkNearby(StrawGolem golem) {
        if (golem == null || !(golem.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        ItemStack held = golem.getMainHandItem();
        if (held.isEmpty() || !canCarryMore(held)) {
            return false;
        }

        int range = Constants.Golem.searchRange;
        int vRange = Constants.Golem.searchRangeVertical;
        long now = serverLevel.getGameTime();

        // 1. Fast entity check: any nearby grabbable ground item matching the held stack?
        List<ItemEntity> groundItems = serverLevel.getEntitiesOfClass(
                ItemEntity.class,
                golem.getBoundingBox().inflate(range, vRange, range),
                entity -> entity.isAlive()
                        && !entity.hasPickUpDelay()
                        && !GolemStuckTracker.isEntityOnCooldown(golem, entity.getUUID(), now)
                        && canStackIntoHand(held, entity.getItem())
                        && GrabCompatService.isGrabbableItem(serverLevel, entity.getItem())
                        && VisionHelper.canSee(golem, entity.blockPosition())
        );
        for (ItemEntity itemEntity : groundItems) {
            if (ReachHelper.canPath(golem, itemEntity.blockPosition())) {
                return true;
            }
        }

        // 2. Scan nearby blocks for any mature crop whose drop stacks into the held item
        BlockPos origin = golem.blockPosition();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int maxDistanceSq = range * range;
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (dx * dx + dz * dz > maxDistanceSq) {
                    continue;
                }
                for (int dy = -vRange; dy <= vRange; dy++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!serverLevel.isLoaded(cursor)) {
                        continue;
                    }
                    if (GolemStuckTracker.isCropOnCooldown(golem, cursor, now)) {
                        continue;
                    }
                    if (!CropCompatService.isMatureCrop(serverLevel, cursor)) {
                        continue;
                    }
                    BlockPos candidate = cursor.immutable();
                    if (CropCompatService.canCropStackIntoHand(serverLevel, golem, candidate, held)
                            && ReachHelper.canPath(golem, candidate)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
