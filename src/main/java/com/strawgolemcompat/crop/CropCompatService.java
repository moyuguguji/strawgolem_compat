package com.strawgolemcompat.crop;

import com.mojang.authlib.GameProfile;
import com.strawgolemcompat.StrawGolemCompatMod;
import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.mixin.CropBlockAccessor;
import com.strawgolemcompat.tag.CompatTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DeadBushBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.GrowingPlantBodyBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.RootsBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.StrawGolem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CropCompatService {
    private static final GameProfile HARVEST_FAKE_PROFILE = new GameProfile(
            UUID.nameUUIDFromBytes("strawgolem_compat:harvester".getBytes()),
            "[StrawGolem]"
    );

    private static final Set<String> AGE_PROPERTY_NAMES = Set.of(
            "age", "stage", "growth", "maturity", "berries", "ripe"
    );

    private static final Set<String> RIPE_BOOLEAN_NAMES = Set.of(
            "berries", "ripe", "mature", "has_berries", "has_fruit"
    );

    private static final Map<Block, CropDescriptor> DESCRIPTOR_CACHE = new ConcurrentHashMap<>();
    private static final Map<Block, ItemStack> PREVIEW_DROP_CACHE = new ConcurrentHashMap<>();

    private CropCompatService() {
    }

    public static void invalidateCache() {
        DESCRIPTOR_CACHE.clear();
        PREVIEW_DROP_CACHE.clear();
    }

    public static boolean isMatureCrop(LevelReader levelReader, BlockPos pos) {
        if (levelReader == null || pos == null) {
            return false;
        }
        if (levelReader instanceof Level level && !level.isLoaded(pos)) {
            return false;
        }

        BlockState state = levelReader.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        Block block = state.getBlock();

        if (Constants.Golem.whitelistHarvest && !Constants.Golem.whitelist.contains(block)) {
            return false;
        }

        if (isBlacklisted(state)) {
            return false;
        }

        CropDescriptor descriptor = getDescriptor(block, state);
        return switch (descriptor.kind()) {
            case NONE -> isStemFruit(levelReader, pos, state);
            case CROP_BLOCK -> isMatureDoubleSafe(state, () -> ((CropBlock) block).isMaxAge(state));
            case SWEET_BERRY_BUSH -> isMaxIntProperty(state, descriptor.intProperty(), descriptor.maxInt());
            case CAVE_VINES -> state.hasProperty(CaveVines.BERRIES) && state.getValue(CaveVines.BERRIES);
            case COCOA -> state.hasProperty(CocoaBlock.AGE) && state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
            case INT_AGE_CROP -> isMatureDoubleSafe(state, () -> isMaxIntProperty(state, descriptor.intProperty(), descriptor.maxInt()));
            case BOOL_RIPE_CROP -> isMatureDoubleSafe(state, () ->
                    descriptor.boolProperty() != null
                            && state.hasProperty(descriptor.boolProperty())
                            && state.getValue(descriptor.boolProperty()));
            case COLUMN_CROP -> StrawGolemCompatConfig.harvestColumnCrops() && isHarvestableColumnSegment(levelReader, pos, state);
            case SINGLE_STAGE -> isMatureDoubleSafe(state, () -> true);
        };
    }

    public static ItemStack previewHarvestDrop(ServerLevel level, StrawGolem golem, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) {
            return ItemStack.EMPTY;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return ItemStack.EMPTY;
        }

        if (state.getBlock() instanceof SweetBerryBushBlock) {
            ItemStack cached = PREVIEW_DROP_CACHE.get(state.getBlock());
            if (cached != null) {
                return cached.copy();
            }
            List<ItemStack> drops = collectLootDrops(level, golem, pos, state);
            ItemStack primary = selectPrimaryDrop(drops, state);
            ItemStack resolved = primary.isEmpty() ? new ItemStack(Items.SWEET_BERRIES) : primary;
            PREVIEW_DROP_CACHE.put(state.getBlock(), resolved.copy());
            return resolved;
        }
        if (state.hasProperty(CaveVines.BERRIES)) {
            return new ItemStack(Items.GLOW_BERRIES);
        }

        boolean cacheable = !state.hasBlockEntity();
        if (cacheable) {
            ItemStack cached = PREVIEW_DROP_CACHE.get(state.getBlock());
            if (cached != null) {
                return cached.copy();
            }
        }

        List<ItemStack> drops = collectLootDrops(level, golem, pos, state);
        ItemStack primary = selectPrimaryDrop(drops, state);
        if (!primary.isEmpty()) {
            if (cacheable) {
                PREVIEW_DROP_CACHE.put(state.getBlock(), primary.copy());
            }
            return primary;
        }

        // For right-click-only crops whose loot table is empty, return a non-empty placeholder for animation preview
        if (shouldTryRightClickHarvest(state)) {
            ItemStack pickItem = state.getBlock().asItem() != Items.AIR
                    ? new ItemStack(state.getBlock().asItem())
                    : new ItemStack(Items.WHEAT);
            if (cacheable) {
                PREVIEW_DROP_CACHE.put(state.getBlock(), pickItem.copy());
            }
            return pickItem;
        }
        return ItemStack.EMPTY;
    }

    public static HarvestResult performHarvest(ServerLevel level, StrawGolem golem, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) {
            return HarvestResult.EMPTY;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return HarvestResult.EMPTY;
        }

        // Right-click harvest priority for berry bushes, cave vines, and tagged right-click crops
        if (StrawGolemCompatConfig.enableRightClickHarvestFallback() && prefersRightClickHarvest(state)) {
            HarvestResult rightClickResult = tryRightClickHarvest(level, golem, pos, state);
            if (rightClickResult != null) {
                return rightClickResult;
            }
        }

        // Standard loot-table harvest
        List<ItemStack> drops = GolemCarryHelper.mergeStacks(collectLootDrops(level, golem, pos, state));
        if (drops.isEmpty() && StrawGolemCompatConfig.enableRightClickHarvestFallback() && shouldTryRightClickHarvest(state)) {
            HarvestResult rightClickResult = tryRightClickHarvest(level, golem, pos, state);
            if (rightClickResult != null) {
                return rightClickResult;
            }
        }

        if (drops.isEmpty()) {
            return HarvestResult.EMPTY;
        }

        int primaryIndex = selectPrimaryDropIndex(drops, state);
        ItemStack primary = primaryIndex >= 0 ? drops.remove(primaryIndex) : ItemStack.EMPTY;
        if (!primary.isEmpty()) {
            GrabCompatService.recordHarvestedItem(primary.getItem());
            if (!state.hasBlockEntity()) {
                PREVIEW_DROP_CACHE.put(state.getBlock(), primary.copyWithCount(1));
            }
        }

        spawnExtraDrops(level, pos, state, drops);
        return new HarvestResult(primary, false);
    }

    public static boolean canCropStackIntoHand(ServerLevel level, StrawGolem golem, BlockPos pos, ItemStack held) {
        if (held == null || held.isEmpty()) {
            return true;
        }
        if (!GolemCarryHelper.canCarryMore(held)) {
            return false;
        }
        ItemStack preview = previewHarvestDrop(level, golem, pos);
        return GolemCarryHelper.canStackIntoHand(held, preview);
    }

    public static void resetCropBlock(Level level, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        Block block = state.getBlock();
        CropDescriptor descriptor = getDescriptor(block, state);

        level.playSound(null, pos, state.getSoundType(level, pos, null).getBreakSound(), SoundSource.BLOCKS);

        if (block instanceof SweetBerryBushBlock && state.hasProperty(SweetBerryBushBlock.AGE)) {
            level.setBlockAndUpdate(pos, state.setValue(SweetBerryBushBlock.AGE, 1));
            return;
        }

        if (state.hasProperty(CaveVines.BERRIES)) {
            level.setBlockAndUpdate(pos, state.setValue(CaveVines.BERRIES, false));
            return;
        }

        if (descriptor.intProperty() != null && state.hasProperty(descriptor.intProperty())) {
            int resetAge = descriptor.minInt();
            BlockState resetState = state.setValue(descriptor.intProperty(), resetAge);
            resetDoubleCropAware(level, pos, state, resetState);
            return;
        }

        if (descriptor.boolProperty() != null && state.hasProperty(descriptor.boolProperty())) {
            BlockState resetState = state.setValue(descriptor.boolProperty(), false);
            resetDoubleCropAware(level, pos, state, resetState);
            return;
        }

        // Stem fruit, column crop, or single-stage whitelisted crop -> remove block cleanly (preserving water if waterlogged)
        BlockState replacement = state.getFluidState().createLegacyBlock();
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            BlockPos above = pos.above();
            BlockState aboveState = level.getBlockState(above);
            if (aboveState.is(block)
                    && aboveState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && aboveState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
                level.setBlock(above, aboveState.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        level.setBlockAndUpdate(pos, replacement);
    }

    private static void resetDoubleCropAware(Level level, BlockPos pos, BlockState originalState, BlockState resetState) {
        if (originalState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && originalState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            BlockPos above = pos.above();
            BlockState aboveState = level.getBlockState(above);
            // Set lower half first with UPDATE_KNOWN_SHAPE so removing upper half does not pop lower half
            level.setBlock(pos, resetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (aboveState.is(originalState.getBlock())
                    && aboveState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && aboveState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
                level.setBlock(above, aboveState.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
            }
            level.sendBlockUpdated(pos, originalState, resetState, Block.UPDATE_ALL);
            return;
        }
        level.setBlockAndUpdate(pos, resetState);
    }

    private static HarvestResult tryRightClickHarvest(ServerLevel level, StrawGolem golem, BlockPos pos, BlockState state) {
        try {
            FakePlayer fakePlayer = FakePlayerFactory.get(level, HARVEST_FAKE_PROFILE);
            fakePlayer.setPos(golem.getX(), golem.getY(), golem.getZ());
            fakePlayer.getInventory().clearContent();

            AABB captureBox = new AABB(pos).inflate(2.5);
            Set<UUID> existingEntities = new HashSet<>();
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, captureBox)) {
                existingEntities.add(entity.getUUID());
            }

            BlockHitResult hitResult = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            InteractionResult result = state.useWithoutItem(level, fakePlayer, hitResult);
            BlockState afterState = level.getBlockState(pos);

            boolean stateChanged = !afterState.equals(state);
            List<ItemStack> collected = new ArrayList<>();

            for (int i = 0; i < fakePlayer.getInventory().getContainerSize(); i++) {
                ItemStack invStack = fakePlayer.getInventory().removeItemNoUpdate(i);
                if (!invStack.isEmpty()) {
                    collected.add(invStack);
                }
            }

            List<ItemEntity> newlySpawned = new ArrayList<>();
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, captureBox)) {
                if (!existingEntities.contains(entity.getUUID()) && entity.isAlive() && !entity.getItem().isEmpty()) {
                    newlySpawned.add(entity);
                }
            }

            if (!stateChanged && collected.isEmpty() && newlySpawned.isEmpty()) {
                return null;
            }

            for (ItemEntity entity : newlySpawned) {
                collected.add(entity.getItem().copy());
                entity.discard();
            }

            List<ItemStack> mergedCollected = GolemCarryHelper.mergeStacks(collected);
            if (mergedCollected.isEmpty()) {
                if (!result.consumesAction() && !stateChanged) {
                    return null;
                }
                return new HarvestResult(ItemStack.EMPTY, stateChanged);
            }

            int primaryIndex = selectPrimaryDropIndex(mergedCollected, state);
            ItemStack primary = primaryIndex >= 0 ? mergedCollected.remove(primaryIndex) : ItemStack.EMPTY;
            if (!primary.isEmpty()) {
                GrabCompatService.recordHarvestedItem(primary.getItem());
                if (!state.hasBlockEntity()) {
                    PREVIEW_DROP_CACHE.put(state.getBlock(), primary.copyWithCount(1));
                }
            }
            spawnExtraDrops(level, pos, state, mergedCollected);
            return new HarvestResult(primary, stateChanged);
        } catch (Throwable throwable) {
            StrawGolemCompatMod.LOGGER.debug("Right-click harvest fallback failed at {}: {}", pos, throwable.getMessage());
            return null;
        }
    }

    private static List<ItemStack> collectLootDrops(ServerLevel level, StrawGolem golem, BlockPos pos, BlockState state) {
        LootParams.Builder builder = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, golem)
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, level.getBlockEntity(pos));
        return new ArrayList<>(state.getDrops(builder));
    }

    private static void spawnExtraDrops(ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> remainingDrops) {
        if (remainingDrops.isEmpty()) {
            return;
        }
        boolean dropExtraLoot = StrawGolemCompatConfig.dropExtraHarvestLoot();
        boolean dropExtraSeeds = StrawGolemCompatConfig.dropExtraSeeds();
        for (ItemStack extra : remainingDrops) {
            if (extra.isEmpty()) {
                continue;
            }
            boolean seedLike = isSeedLike(extra, state);
            if ((!seedLike && dropExtraLoot) || (seedLike && dropExtraSeeds)) {
                GrabCompatService.recordHarvestedItem(extra.getItem());
                Block.popResource(level, pos, extra);
            }
        }
    }

    public static ItemStack selectPrimaryDrop(List<ItemStack> drops, BlockState state) {
        int index = selectPrimaryDropIndex(drops, state);
        return index >= 0 ? drops.get(index) : ItemStack.EMPTY;
    }

    private static int selectPrimaryDropIndex(List<ItemStack> drops, BlockState state) {
        int firstNonEmpty = -1;
        for (int i = 0; i < drops.size(); i++) {
            ItemStack stack = drops.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (firstNonEmpty == -1) {
                firstNonEmpty = i;
            }
            if (!isSeedLike(stack, state)) {
                return i;
            }
        }
        return firstNonEmpty;
    }

    public static boolean isSeedLike(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getItem().components().has(DataComponents.FOOD)) {
            return false;
        }
        if (stack.is(CompatTags.Items.COMMON_SEEDS) || stack.is(ItemTags.VILLAGER_PLANTABLE_SEEDS)) {
            return true;
        }
        if (stack.getItem() instanceof ItemNameBlockItem) {
            return true;
        }
        if (stack.getItem() instanceof BlockItem blockItem && state != null && blockItem.getBlock() == state.getBlock()) {
            // Single-stage blocks like pumpkins/melons/column crops drop themselves as the produce
            CropDescriptor descriptor = getDescriptor(state.getBlock(), state);
            return descriptor.kind() == CropKind.CROP_BLOCK
                    || descriptor.kind() == CropKind.INT_AGE_CROP
                    || descriptor.kind() == CropKind.BOOL_RIPE_CROP;
        }
        return false;
    }

    private static boolean prefersRightClickHarvest(BlockState state) {
        return state.getBlock() instanceof SweetBerryBushBlock
                || state.hasProperty(CaveVines.BERRIES)
                || state.is(CompatTags.Blocks.RIGHT_CLICK_HARVEST_CROPS);
    }

    private static boolean shouldTryRightClickHarvest(BlockState state) {
        if (prefersRightClickHarvest(state)) {
            return true;
        }
        return !(state.getBlock() instanceof CropBlock)
                && (state.getBlock() instanceof BushBlock
                || state.getBlock() instanceof BonemealableBlock
                || isTaggedCropBlock(state));
    }

    private static boolean isStemFruit(LevelReader levelReader, BlockPos pos, BlockState state) {
        if (!Constants.Golem.blockHarvest) {
            return false;
        }
        boolean explicitlyFruit = state.is(Blocks.PUMPKIN)
                || state.is(Blocks.MELON)
                || state.is(CompatTags.Blocks.STEM_FRUITS);

        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos stemPos = pos.relative(dir);
            if (levelReader instanceof Level level && !level.isLoaded(stemPos)) {
                continue;
            }
            BlockState adjacent = levelReader.getBlockState(stemPos);
            if (adjacent.getBlock() instanceof AttachedStemBlock && adjacent.hasProperty(AttachedStemBlock.FACING)) {
                Direction facing = adjacent.getValue(AttachedStemBlock.FACING);
                if (stemPos.relative(facing).equals(pos)) {
                    return true;
                }
            }
            if (explicitlyFruit && adjacent.getBlock() instanceof StemBlock) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHarvestableColumnSegment(LevelReader levelReader, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        // Harvest the first segment above the root so the root remains intact and the golem can always reach it
        BlockState below = levelReader.getBlockState(pos.below());
        if (!below.is(block)) {
            return false;
        }
        BlockState twoBelow = levelReader.getBlockState(pos.below(2));
        return !twoBelow.is(block);
    }

    private static boolean isMatureDoubleSafe(BlockState state, java.util.function.BooleanSupplier maturityCheck) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER) {
            return false;
        }
        return maturityCheck.getAsBoolean();
    }

    private static boolean isMaxIntProperty(BlockState state, IntegerProperty property, int maxValue) {
        return property != null && state.hasProperty(property) && state.getValue(property) >= maxValue;
    }

    private static CropDescriptor getDescriptor(Block block, BlockState state) {
        return DESCRIPTOR_CACHE.computeIfAbsent(block, b -> analyzeBlock(b, state));
    }

    private static CropDescriptor analyzeBlock(Block block, BlockState sampleState) {
        if (isExplicitlyExcludedBlockType(block) && !isWhitelisted(sampleState)) {
            return CropDescriptor.NONE;
        }

        if (block instanceof CropBlock crop) {
            IntegerProperty ageProp = resolveCropAgeProperty(crop, sampleState);
            if (ageProp != null) {
                int min = Collections.min(ageProp.getPossibleValues());
                int max = Collections.max(ageProp.getPossibleValues());
                return new CropDescriptor(CropKind.CROP_BLOCK, ageProp, min, max, null);
            }
            return new CropDescriptor(CropKind.CROP_BLOCK, null, 0, 0, null);
        }

        if (block instanceof SweetBerryBushBlock) {
            IntegerProperty ageProp = SweetBerryBushBlock.AGE;
            int min = Collections.min(ageProp.getPossibleValues());
            int max = Collections.max(ageProp.getPossibleValues());
            return new CropDescriptor(CropKind.SWEET_BERRY_BUSH, ageProp, min, max, null);
        }

        if (sampleState.hasProperty(CaveVines.BERRIES)) {
            return new CropDescriptor(CropKind.CAVE_VINES, null, 0, 0, CaveVines.BERRIES);
        }

        if (block instanceof CocoaBlock) {
            return new CropDescriptor(CropKind.COCOA, CocoaBlock.AGE, 0, CocoaBlock.MAX_AGE, null);
        }

        if (sampleState.is(CompatTags.Blocks.COLUMN_CROPS)) {
            return new CropDescriptor(CropKind.COLUMN_CROP, null, 0, 0, null);
        }

        boolean taggedOrWhitelisted = isTaggedCropBlock(sampleState)
                || isWhitelisted(sampleState)
                || sampleState.is(CompatTags.Blocks.RIGHT_CLICK_HARVEST_CROPS);

        boolean eligibleHeuristic = taggedOrWhitelisted
                || isEligibleBush(block)
                || isEligibleBonemealable(block);

        if (eligibleHeuristic) {
            IntegerProperty ageProp = findMaturityIntProperty(sampleState);
            if (ageProp != null) {
                int min = Collections.min(ageProp.getPossibleValues());
                int max = Collections.max(ageProp.getPossibleValues());
                if (max > min) {
                    return new CropDescriptor(CropKind.INT_AGE_CROP, ageProp, min, max, null);
                }
            }

            BooleanProperty ripeProp = findRipeBoolProperty(sampleState);
            if (ripeProp != null) {
                return new CropDescriptor(CropKind.BOOL_RIPE_CROP, null, 0, 0, ripeProp);
            }

            if (isWhitelisted(sampleState) || sampleState.is(CompatTags.Blocks.RIGHT_CLICK_HARVEST_CROPS)) {
                return new CropDescriptor(CropKind.SINGLE_STAGE, null, 0, 0, null);
            }
        }

        return CropDescriptor.NONE;
    }

    private static IntegerProperty resolveCropAgeProperty(CropBlock crop, BlockState sampleState) {
        try {
            IntegerProperty property = ((CropBlockAccessor) crop).strawgolemCompat$getAgeProperty();
            if (property != null && sampleState.hasProperty(property)) {
                return property;
            }
        } catch (Throwable ignored) {
            // Fall back to property scan
        }
        return findMaturityIntProperty(sampleState);
    }

    private static IntegerProperty findMaturityIntProperty(BlockState state) {
        IntegerProperty fallback = null;
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof IntegerProperty intProp) {
                String name = intProp.getName().toLowerCase(Locale.ROOT);
                if (name.equals("age")) {
                    return intProp;
                }
                if (fallback == null && AGE_PROPERTY_NAMES.contains(name)) {
                    fallback = intProp;
                }
            }
        }
        return fallback;
    }

    private static BooleanProperty findRipeBoolProperty(BlockState state) {
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof BooleanProperty boolProp) {
                String name = boolProp.getName().toLowerCase(Locale.ROOT);
                if (RIPE_BOOLEAN_NAMES.contains(name)) {
                    return boolProp;
                }
            }
        }
        return null;
    }

    private static boolean isEligibleBush(Block block) {
        return block instanceof BushBlock
                && !(block instanceof StemBlock)
                && !(block instanceof AttachedStemBlock)
                && !(block instanceof SaplingBlock)
                && !(block instanceof BambooSaplingBlock)
                && !(block instanceof FlowerBlock)
                && !(block instanceof TallGrassBlock)
                && !(block instanceof DeadBushBlock)
                && !(block instanceof RootsBlock);
    }

    private static boolean isEligibleBonemealable(Block block) {
        return block instanceof BonemealableBlock
                && !(block instanceof SaplingBlock)
                && !(block instanceof BambooSaplingBlock)
                && !(block instanceof BambooStalkBlock)
                && !(block instanceof StemBlock)
                && !(block instanceof AttachedStemBlock)
                && !(block instanceof GrowingPlantHeadBlock)
                && !(block instanceof GrowingPlantBodyBlock);
    }

    private static boolean isExplicitlyExcludedBlockType(Block block) {
        return block instanceof FireBlock
                || block instanceof FrostedIceBlock
                || block instanceof ChorusFlowerBlock
                || block instanceof SaplingBlock
                || block instanceof BambooSaplingBlock
                || block instanceof StemBlock
                || block instanceof AttachedStemBlock;
    }

    public static boolean isTaggedCropBlock(BlockState state) {
        return state.is(BlockTags.CROPS)
                || state.is(CompatTags.Blocks.COMMON_CROPS)
                || state.is(CompatTags.Blocks.STRAWGOLEM_CROPS);
    }

    private static boolean isWhitelisted(BlockState state) {
        if (state.is(CompatTags.Blocks.CROP_WHITELIST)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return StrawGolemCompatConfig.cropWhitelist().contains(id);
    }

    private static boolean isBlacklisted(BlockState state) {
        if (state.is(CompatTags.Blocks.CROP_BLACKLIST)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return StrawGolemCompatConfig.cropBlacklist().contains(id);
    }

    public record HarvestResult(ItemStack primaryDrop, boolean blockAlreadyReset) {
        public static final HarvestResult EMPTY = new HarvestResult(ItemStack.EMPTY, false);
    }

    private enum CropKind {
        NONE,
        CROP_BLOCK,
        SWEET_BERRY_BUSH,
        CAVE_VINES,
        COCOA,
        INT_AGE_CROP,
        BOOL_RIPE_CROP,
        COLUMN_CROP,
        SINGLE_STAGE
    }

    private record CropDescriptor(
            CropKind kind,
            IntegerProperty intProperty,
            int minInt,
            int maxInt,
            BooleanProperty boolProperty
    ) {
        private static final CropDescriptor NONE = new CropDescriptor(CropKind.NONE, null, 0, 0, null);
    }
}
