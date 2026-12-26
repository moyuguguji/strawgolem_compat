package com.strawgolemcompat.storage;

import com.strawgolemcompat.StrawGolemCompatMod;
import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.tag.CompatTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import org.hero.strawgolem.golem.StrawGolem;

import java.util.ArrayList;
import java.util.List;

public final class StorageCompatService {
    private static final Direction[] STANDARD_SIDES = new Direction[]{
            null,
            Direction.UP,
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST,
            Direction.DOWN
    };

    private static final Direction[] WORLDLY_SIDES = new Direction[]{
            Direction.UP,
            Direction.NORTH,
            Direction.SOUTH,
            Direction.EAST,
            Direction.WEST,
            Direction.DOWN,
            null
    };

    private StorageCompatService() {
    }

    public static boolean isStorageBlock(LevelReader levelReader, BlockPos pos) {
        return isStorageBlock(levelReader, pos, false);
    }

    public static boolean isStorageBlock(LevelReader levelReader, BlockPos pos, boolean isExplicitPriority) {
        if (levelReader == null || pos == null) {
            return false;
        }
        if (!(levelReader instanceof Level level)) {
            return levelReader.getBlockEntity(pos) instanceof Container;
        }
        if (!level.isLoaded(pos)) {
            return false;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }

        if (!isExplicitPriority && isBlacklisted(state)) {
            return false;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        boolean whitelisted = isWhitelisted(state);
        if (!isExplicitPriority
                && !whitelisted
                && StrawGolemCompatConfig.ignoreVanillaNonStorageBlocks()
                && isDefaultIgnoredVanillaBlock(state, blockEntity)) {
            return false;
        }

        if (StrawGolemCompatConfig.enableItemHandlerSupport()) {
            if (hasAnyItemHandler(level, pos, state, blockEntity)) {
                return true;
            }
        }

        return blockEntity instanceof Container;
    }

    public static boolean isStorageAvailableForMob(Mob mob, BlockPos pos) {
        if (mob == null || pos == null) {
            return false;
        }
        Level level = mob.level();
        boolean isExplicitPriority = mob instanceof StrawGolem golem && pos.equals(golem.getPriorityPos());
        if (!isStorageBlock(level, pos, isExplicitPriority)) {
            return false;
        }

        if (StrawGolemCompatConfig.checkInsertableBeforeDelivery()) {
            ItemStack held = mob.getMainHandItem();
            if (!held.isEmpty()) {
                return canInsertAny(level, pos, held);
            }
        }
        return true;
    }

    public static boolean canBindPriorityStorage(Level level, BlockPos pos) {
        if (!StrawGolemCompatConfig.allowModdedPriorityBinding()) {
            return false;
        }
        return isStorageBlock(level, pos, true);
    }

    public static boolean canInsertAny(Level level, BlockPos pos, ItemStack stack) {
        if (level == null || pos == null || stack.isEmpty() || !level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<IItemHandler> handlers = getCandidateHandlers(level, pos, state, blockEntity);
        for (IItemHandler handler : handlers) {
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(handler, stack.copy(), true);
            if (remainder.getCount() < stack.getCount()) {
                return true;
            }
        }
        return false;
    }

    public static boolean deliverItem(StrawGolem golem, LevelReader levelReader, BlockPos pos) {
        if (golem == null || levelReader == null || pos == null) {
            return false;
        }
        ItemStack held = golem.getMainHandItem();
        if (held.isEmpty()) {
            return false;
        }
        if (!(levelReader instanceof Level level) || !level.isLoaded(pos)) {
            return false;
        }

        boolean isExplicitPriority = pos.equals(golem.getPriorityPos());
        if (!isStorageBlock(level, pos, isExplicitPriority)) {
            return false;
        }

        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        List<IItemHandler> handlers = getCandidateHandlers(level, pos, state, blockEntity);
        if (handlers.isEmpty()) {
            return false;
        }

        ItemStack remaining = held.copy();
        for (IItemHandler handler : handlers) {
            if (remaining.isEmpty()) {
                break;
            }
            remaining = ItemHandlerHelper.insertItemStacked(handler, remaining, false);
        }

        if (remaining.getCount() < held.getCount()) {
            golem.setItemSlot(EquipmentSlot.MAINHAND, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
            return true;
        }
        return false;
    }

    private static final Direction[] NON_BE_SIDES = new Direction[]{
            null,
            Direction.UP
    };

    public static boolean hasAnyItemHandler(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        Direction[] sides;
        if (blockEntity == null && !isSidedContainer(state, null) && !isWhitelisted(state)) {
            sides = NON_BE_SIDES;
        } else {
            sides = isSidedContainer(state, blockEntity) ? WORLDLY_SIDES : STANDARD_SIDES;
        }
        for (Direction side : sides) {
            IItemHandler handler = safeGetItemHandler(level, pos, state, blockEntity, side);
            if (handler != null && handler.getSlots() > 0) {
                return true;
            }
        }
        return false;
    }

    public static List<IItemHandler> getCandidateHandlers(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        List<IItemHandler> result = new ArrayList<>(2);
        if (StrawGolemCompatConfig.enableItemHandlerSupport()) {
            Direction[] sides = isSidedContainer(state, blockEntity) ? WORLDLY_SIDES : STANDARD_SIDES;
            for (Direction side : sides) {
                IItemHandler handler = safeGetItemHandler(level, pos, state, blockEntity, side);
                if (handler != null && handler.getSlots() > 0 && !containsIdentity(result, handler)) {
                    result.add(handler);
                }
            }
        }

        if (result.isEmpty()) {
            IItemHandler fallback = createContainerFallback(level, pos, state, blockEntity);
            if (fallback != null && fallback.getSlots() > 0) {
                result.add(fallback);
            }
        }
        return result;
    }

    private static IItemHandler safeGetItemHandler(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity, Direction side) {
        try {
            return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, blockEntity, side);
        } catch (Throwable throwable) {
            StrawGolemCompatMod.LOGGER.debug("Failed to query IItemHandler at {} (side {}): {}", pos, side, throwable.getMessage());
            return null;
        }
    }

    private static IItemHandler createContainerFallback(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        Block block = state.getBlock();
        if (block instanceof ChestBlock chestBlock) {
            Container chestContainer = ChestBlock.getContainer(chestBlock, state, level, pos, true);
            if (chestContainer != null) {
                return new InvWrapper(chestContainer);
            }
        }
        if (blockEntity instanceof WorldlyContainer worldlyContainer) {
            return new SidedInvWrapper(worldlyContainer, Direction.UP);
        }
        if (blockEntity instanceof Container container) {
            return new InvWrapper(container);
        }
        if (block instanceof WorldlyContainerHolder holder) {
            WorldlyContainer container = holder.getContainer(state, level, pos);
            if (container != null) {
                return new SidedInvWrapper(container, Direction.UP);
            }
        }
        return null;
    }

    private static boolean containsIdentity(List<IItemHandler> list, IItemHandler target) {
        for (IItemHandler existing : list) {
            if (existing == target) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSidedContainer(BlockState state, BlockEntity blockEntity) {
        return blockEntity instanceof WorldlyContainer || state.getBlock() instanceof WorldlyContainerHolder;
    }

    private static boolean isWhitelisted(BlockState state) {
        if (state.is(CompatTags.Blocks.STORAGE_WHITELIST)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return StrawGolemCompatConfig.storageWhitelist().contains(id);
    }

    private static boolean isBlacklisted(BlockState state) {
        if (state.is(CompatTags.Blocks.STORAGE_BLACKLIST)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return StrawGolemCompatConfig.storageBlacklist().contains(id);
    }

    private static boolean isDefaultIgnoredVanillaBlock(BlockState state, BlockEntity blockEntity) {
        if (state.getBlock() instanceof ComposterBlock) {
            return true;
        }
        return blockEntity instanceof AbstractFurnaceBlockEntity
                || blockEntity instanceof BrewingStandBlockEntity
                || blockEntity instanceof JukeboxBlockEntity
                || blockEntity instanceof ChiseledBookShelfBlockEntity
                || blockEntity instanceof CrafterBlockEntity
                || blockEntity instanceof DecoratedPotBlockEntity;
    }
}
