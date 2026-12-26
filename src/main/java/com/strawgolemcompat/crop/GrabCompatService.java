package com.strawgolemcompat.crop;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.tag.CompatTags;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.hero.strawgolem.mixinInterfaces.StemFruit;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class GrabCompatService {
    private static final Set<Item> VANILLA_BASE_PRODUCE = Set.of(
            Items.WHEAT,
            Items.WHEAT_SEEDS,
            Items.CARROT,
            Items.POTATO,
            Items.POISONOUS_POTATO,
            Items.BEETROOT,
            Items.BEETROOT_SEEDS,
            Items.MELON,
            Items.MELON_SLICE,
            Items.MELON_SEEDS,
            Items.PUMPKIN,
            Items.PUMPKIN_SEEDS,
            Items.SWEET_BERRIES,
            Items.GLOW_BERRIES,
            Items.COCOA_BEANS,
            Items.NETHER_WART,
            Items.TORCHFLOWER,
            Items.TORCHFLOWER_SEEDS,
            Items.PITCHER_PLANT,
            Items.PITCHER_POD
    );

    private static final Set<Item> RUNTIME_HARVESTED_ITEMS = ConcurrentHashMap.newKeySet();
    private static volatile Set<Item> derivedCropDropsCache = null;

    private GrabCompatService() {
    }

    public static void invalidateCache() {
        derivedCropDropsCache = null;
    }

    public static void recordHarvestedItem(Item item) {
        if (item != null && item != Items.AIR) {
            RUNTIME_HARVESTED_ITEMS.add(item);
        }
    }

    public static boolean isGrabbableItem(Level level, Item item) {
        if (item == null || item == Items.AIR) {
            return false;
        }
        return isGrabbableItem(level, new ItemStack(item));
    }

    public static boolean isGrabbableItem(Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();

        if (isBlacklisted(stack)) {
            return false;
        }

        if (isWhitelisted(stack)) {
            return true;
        }

        if (RUNTIME_HARVESTED_ITEMS.contains(item)) {
            return true;
        }

        if (StrawGolemCompatConfig.grabTaggedCropItems()) {
            if (stack.is(CompatTags.Items.COMMON_CROPS)
                    || stack.is(CompatTags.Items.COMMON_FRUITS)
                    || stack.is(CompatTags.Items.COMMON_VEGETABLES)
                    || stack.is(CompatTags.Items.COMMON_BERRIES)
                    || stack.is(CompatTags.Items.COMMON_GRAINS)) {
                return true;
            }
        }

        if (StrawGolemCompatConfig.grabSeeds()) {
            if (stack.is(CompatTags.Items.COMMON_SEEDS) || stack.is(ItemTags.VILLAGER_PLANTABLE_SEEDS)) {
                return true;
            }
        }

        if (VANILLA_BASE_PRODUCE.contains(item)) {
            if (!StrawGolemCompatConfig.grabSeeds() && CropCompatService.isSeedLike(stack, null)) {
                return false;
            }
            return true;
        }

        if (level instanceof ServerLevel serverLevel) {
            Set<Item> derived = getOrBuildDerivedCropDrops(serverLevel);
            if (derived.contains(item)) {
                if (!StrawGolemCompatConfig.grabSeeds() && CropCompatService.isSeedLike(stack, null)) {
                    return false;
                }
                return true;
            }
        }

        return false;
    }

    private static Set<Item> getOrBuildDerivedCropDrops(ServerLevel level) {
        Set<Item> cached = derivedCropDropsCache;
        if (cached != null) {
            return cached;
        }

        Set<Item> built = new HashSet<>(VANILLA_BASE_PRODUCE);
        Set<Block> candidateBlocks = new HashSet<>();

        collectTagBlocks(BlockTags.CROPS, candidateBlocks);
        collectTagBlocks(CompatTags.Blocks.COMMON_CROPS, candidateBlocks);
        collectTagBlocks(CompatTags.Blocks.STRAWGOLEM_CROPS, candidateBlocks);
        collectTagBlocks(CompatTags.Blocks.CROP_WHITELIST, candidateBlocks);
        collectTagBlocks(CompatTags.Blocks.STEM_FRUITS, candidateBlocks);
        if (StrawGolemCompatConfig.harvestColumnCrops()) {
            collectTagBlocks(CompatTags.Blocks.COLUMN_CROPS, candidateBlocks);
        }

        // Also include all registered CropBlocks and StemFruits even if their mod forgot block tags
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof CropBlock || block instanceof StemFruit) {
                candidateBlocks.add(block);
            }
        }

        LootParams.Builder lootBuilder = new LootParams.Builder(level)
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO);

        for (Block block : candidateBlocks) {
            try {
                if (block instanceof StemFruit stemFruit) {
                    Block fruit = stemFruit.strawgolemRewrite$getFruit();
                    if (fruit != null && fruit.asItem() != Items.AIR) {
                        built.add(fruit.asItem());
                    }
                    continue;
                }

                if (block instanceof CropBlock crop) {
                    BlockState mature = crop.getStateForAge(crop.getMaxAge());
                    for (ItemStack drop : mature.getDrops(lootBuilder)) {
                        if (!drop.isEmpty()) {
                            built.add(drop.getItem());
                        }
                    }
                } else {
                    BlockState state = block.defaultBlockState();
                    for (ItemStack drop : state.getDrops(lootBuilder)) {
                        if (!drop.isEmpty()) {
                            built.add(drop.getItem());
                        }
                    }
                }

                if (block.asItem() != Items.AIR) {
                    built.add(block.asItem());
                }
            } catch (Throwable ignored) {
                // Skip blocks whose loot tables require world-specific context
            }
        }

        derivedCropDropsCache = built;
        return built;
    }

    private static void collectTagBlocks(TagKey<Block> tag, Set<Block> out) {
        BuiltInRegistries.BLOCK.getTag(tag).ifPresent(named -> {
            for (Holder<Block> holder : named) {
                out.add(holder.value());
            }
        });
    }

    private static boolean isWhitelisted(ItemStack stack) {
        if (stack.is(CompatTags.Items.GRABBABLE_ITEMS)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return StrawGolemCompatConfig.grabWhitelist().contains(id);
    }

    private static boolean isBlacklisted(ItemStack stack) {
        if (stack.is(CompatTags.Items.GRAB_BLACKLIST)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return StrawGolemCompatConfig.grabBlacklist().contains(id);
    }
}
