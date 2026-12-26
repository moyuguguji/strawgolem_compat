package com.strawgolemcompat.config;

import com.strawgolemcompat.StrawGolemCompatMod;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class StrawGolemCompatConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final String PREFIX = StrawGolemCompatMod.MOD_ID + ".configuration.";

    public static final ModConfigSpec.BooleanValue ENABLE_ITEM_HANDLER_SUPPORT;
    public static final ModConfigSpec.BooleanValue CHECK_INSERTABLE_BEFORE_DELIVERY;
    public static final ModConfigSpec.BooleanValue IGNORE_VANILLA_NON_STORAGE_BLOCKS;
    public static final ModConfigSpec.BooleanValue FALLBACK_WHEN_PRIORITY_CANNOT_ACCEPT;
    public static final ModConfigSpec.BooleanValue ALLOW_MODDED_PRIORITY_BINDING;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> STORAGE_WHITELIST;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> STORAGE_BLACKLIST;

    public static final ModConfigSpec.BooleanValue ENABLE_MODDED_CROP_SUPPORT;
    public static final ModConfigSpec.BooleanValue ENABLE_RIGHT_CLICK_HARVEST_FALLBACK;
    public static final ModConfigSpec.BooleanValue HARVEST_COLUMN_CROPS;
    public static final ModConfigSpec.BooleanValue DROP_EXTRA_HARVEST_LOOT;
    public static final ModConfigSpec.BooleanValue DROP_EXTRA_SEEDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CROP_WHITELIST;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CROP_BLACKLIST;

    public static final ModConfigSpec.BooleanValue ENABLE_MODDED_ITEM_PICKUP;
    public static final ModConfigSpec.BooleanValue GRAB_TAGGED_CROP_ITEMS;
    public static final ModConfigSpec.BooleanValue GRAB_SEEDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GRAB_ITEM_WHITELIST;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GRAB_ITEM_BLACKLIST;

    public static final ModConfigSpec.BooleanValue FIX_GOLEM_FREEZE_BUGS;
    public static final ModConfigSpec.BooleanValue ENABLE_MULTI_HARVEST_CARRY;
    public static final ModConfigSpec.IntValue MAX_CARRY_COUNT;
    public static final ModConfigSpec.IntValue PRIORITY_STORAGE_RETURN_RANGE;

    public static final ModConfigSpec SPEC;

    private static volatile Set<ResourceLocation> storageWhitelistCache = Set.of();
    private static volatile Set<ResourceLocation> storageBlacklistCache = Set.of();
    private static volatile Set<ResourceLocation> cropWhitelistCache = Set.of();
    private static volatile Set<ResourceLocation> cropBlacklistCache = Set.of();
    private static volatile Set<ResourceLocation> grabWhitelistCache = Set.of();
    private static volatile Set<ResourceLocation> grabBlacklistCache = Set.of();

    static {
        BUILDER.translation(PREFIX + "category.storage").push("storage");

        ENABLE_ITEM_HANDLER_SUPPORT = BUILDER
                .comment("Allow Straw Golems to detect and deposit items into any block exposing NeoForge Capabilities.ItemHandler.BLOCK (Storage Drawers, Functional Storage, Sophisticated Storage, Create Item Vault, AE2, Iron Chests, etc.).")
                .translation(PREFIX + "enableItemHandlerSupport")
                .define("enableItemHandlerSupport", true);

        CHECK_INSERTABLE_BEFORE_DELIVERY = BUILDER
                .comment("Simulate item insertion before choosing a storage container so Straw Golems automatically skip full chests and filtered/locked drawers that cannot accept the held item.")
                .translation(PREFIX + "checkInsertableBeforeDelivery")
                .define("checkInsertableBeforeDelivery", true);

        IGNORE_VANILLA_NON_STORAGE_BLOCKS = BUILDER
                .comment("Exclude vanilla non-storage containers (composter, furnace, blast furnace, smoker, brewing stand, jukebox, chiseled bookshelf, crafter, decorated pot) from automatic delivery discovery. Players can still explicitly bind them via Shift+Right-Click.")
                .translation(PREFIX + "ignoreVanillaNonStorageBlocks")
                .define("ignoreVanillaNonStorageBlocks", true);

        FALLBACK_WHEN_PRIORITY_CANNOT_ACCEPT = BUILDER
                .comment("If a golem's Shift+Right-Click bound priority container is full or rejects the held item, allow the golem to deliver to another valid nearby container.")
                .translation(PREFIX + "fallbackWhenPriorityCannotAccept")
                .define("fallbackWhenPriorityCannotAccept", true);

        ALLOW_MODDED_PRIORITY_BINDING = BUILDER
                .comment("Allow players to Shift+Right-Click modded IItemHandler storage blocks while ordering a Straw Golem to bind them as the golem's priority container.")
                .translation(PREFIX + "allowModdedPriorityBinding")
                .define("allowModdedPriorityBinding", true);

        STORAGE_WHITELIST = BUILDER
                .comment("Extra block IDs always treated as valid storage blocks (e.g. [\"minecraft:composter\"]).")
                .translation(PREFIX + "storageWhitelist")
                .defineListAllowEmpty("storageWhitelist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        STORAGE_BLACKLIST = BUILDER
                .comment("Block IDs excluded from automatic storage delivery (e.g. [\"modid:machine_block\"]).")
                .translation(PREFIX + "storageBlacklist")
                .defineListAllowEmpty("storageBlacklist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        BUILDER.pop();

        BUILDER.translation(PREFIX + "category.crops").push("crops");

        ENABLE_MODDED_CROP_SUPPORT = BUILDER
                .comment("Enable enhanced modded crop harvesting (modded CropBlock subclasses, SweetBerryBushBlock, CaveVines, CocoaBlock, tagged crops, BonemealableBlock/BushBlock age & ripeness properties, double-height crops, and modded stem fruits).")
                .translation(PREFIX + "enableModdedCropSupport")
                .define("enableModdedCropSupport", true);

        ENABLE_RIGHT_CLICK_HARVEST_FALLBACK = BUILDER
                .comment("Allow Straw Golems to harvest blocks in #strawgolem_compat:right_click_harvest_crops (and fallback modded crops with empty loot drops) by simulating a safe right-click interaction.")
                .translation(PREFIX + "enableRightClickHarvestFallback")
                .define("enableRightClickHarvestFallback", true);

        HARVEST_COLUMN_CROPS = BUILDER
                .comment("Allow Straw Golems to harvest upper segments of vertically stacked column crops (#strawgolem_compat:column_crops, such as sugar cane, bamboo, and cactus) without breaking the root block.")
                .translation(PREFIX + "harvestColumnCrops")
                .define("harvestColumnCrops", false);

        DROP_EXTRA_HARVEST_LOOT = BUILDER
                .comment("When a modded crop drops multiple non-seed items, spawn the remaining items on the ground instead of discarding them.")
                .translation(PREFIX + "dropExtraHarvestLoot")
                .define("dropExtraHarvestLoot", true);

        DROP_EXTRA_SEEDS = BUILDER
                .comment("When a harvested crop also drops seeds, spawn surplus seeds on the ground for pickup.")
                .translation(PREFIX + "dropExtraSeeds")
                .define("dropExtraSeeds", false);

        CROP_WHITELIST = BUILDER
                .comment("Extra block IDs treated as harvestable crops (e.g. [\"modid:custom_crop\"]).")
                .translation(PREFIX + "cropWhitelist")
                .defineListAllowEmpty("cropWhitelist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        CROP_BLACKLIST = BUILDER
                .comment("Block IDs that Straw Golems should never harvest (e.g. [\"farmersdelight:budding_tomatoes\"]).")
                .translation(PREFIX + "cropBlacklist")
                .defineListAllowEmpty("cropBlacklist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        BUILDER.pop();

        BUILDER.translation(PREFIX + "category.grab").push("grab");

        ENABLE_MODDED_ITEM_PICKUP = BUILDER
                .comment("Enable enhanced ground item pickup so Straw Golems can pick up modded crop drops and tagged farm produce.")
                .translation(PREFIX + "enableModdedItemPickup")
                .define("enableModdedItemPickup", true);

        GRAB_TAGGED_CROP_ITEMS = BUILDER
                .comment("Allow Straw Golems to pick up ground items matching common farm tags (#c:crops, #c:foods/fruit, #c:foods/vegetable, #c:foods/berry, #c:grains).")
                .translation(PREFIX + "grabTaggedCropItems")
                .define("grabTaggedCropItems", true);

        GRAB_SEEDS = BUILDER
                .comment("Allow Straw Golems to pick up ground seed items (#c:seeds, #minecraft:villager_plantable_seeds, and seeds dropped by crops).")
                .translation(PREFIX + "grabSeeds")
                .define("grabSeeds", true);

        GRAB_ITEM_WHITELIST = BUILDER
                .comment("Extra item IDs that Straw Golems may pick up from the ground.")
                .translation(PREFIX + "grabItemWhitelist")
                .defineListAllowEmpty("grabItemWhitelist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        GRAB_ITEM_BLACKLIST = BUILDER
                .comment("Item IDs that Straw Golems should never pick up from the ground.")
                .translation(PREFIX + "grabItemBlacklist")
                .defineListAllowEmpty("grabItemBlacklist", List.of(), () -> "", StrawGolemCompatConfig::isValidResourceLocation);

        BUILDER.pop();

        BUILDER.translation(PREFIX + "category.ai").push("ai");

        FIX_GOLEM_FREEZE_BUGS = BUILDER
                .comment("Fix original Straw Golem AI bugs that cause golems to freeze or get stuck (GolemGrabGoal pickupTicks never resetting, MoveToBlockGoal targeting blockPos.above(), too-strict reach distance, missing walk stuck timeouts, and out-of-range priority containers).")
                .translation(PREFIX + "fixGolemFreezeBugs")
                .define("fixGolemFreezeBugs", true);

        ENABLE_MULTI_HARVEST_CARRY = BUILDER
                .comment("Allow Straw Golems to accumulate matching harvested crops and ground items up to maxCarryCount before walking back to deposit, instead of carrying only a single harvest per trip.")
                .translation(PREFIX + "enableMultiHarvestCarry")
                .define("enableMultiHarvestCarry", true);

        MAX_CARRY_COUNT = BUILDER
                .comment("Maximum number of stackable items a Straw Golem can hold in its hands per trip when enableMultiHarvestCarry is enabled (clamped to the item's max stack size).")
                .translation(PREFIX + "maxCarryCount")
                .defineInRange("maxCarryCount", 64, 1, 64);

        PRIORITY_STORAGE_RETURN_RANGE = BUILDER
                .comment("Maximum horizontal range (in blocks) within which a Straw Golem can still see and walk back to its Shift+Right-Click bound priority container.")
                .translation(PREFIX + "priorityStorageReturnRange")
                .defineInRange("priorityStorageReturnRange", 48, 16, 128);

        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private StrawGolemCompatConfig() {
    }

    private static boolean isValidResourceLocation(Object value) {
        return value instanceof String str && ResourceLocation.tryParse(str.trim()) != null;
    }

    public static void refreshCaches() {
        storageWhitelistCache = parseLocations(STORAGE_WHITELIST);
        storageBlacklistCache = parseLocations(STORAGE_BLACKLIST);
        cropWhitelistCache = parseLocations(CROP_WHITELIST);
        cropBlacklistCache = parseLocations(CROP_BLACKLIST);
        grabWhitelistCache = parseLocations(GRAB_ITEM_WHITELIST);
        grabBlacklistCache = parseLocations(GRAB_ITEM_BLACKLIST);
    }

    private static Set<ResourceLocation> parseLocations(ModConfigSpec.ConfigValue<List<? extends String>> configValue) {
        if (!SPEC.isLoaded()) {
            return Set.of();
        }
        Set<ResourceLocation> result = new HashSet<>();
        for (String raw : configValue.get()) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            ResourceLocation parsed = ResourceLocation.tryParse(raw.trim());
            if (parsed != null) {
                result.add(parsed);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public static boolean enableItemHandlerSupport() {
        return SPEC.isLoaded() ? ENABLE_ITEM_HANDLER_SUPPORT.get() : ENABLE_ITEM_HANDLER_SUPPORT.getDefault();
    }

    public static boolean checkInsertableBeforeDelivery() {
        return SPEC.isLoaded() ? CHECK_INSERTABLE_BEFORE_DELIVERY.get() : CHECK_INSERTABLE_BEFORE_DELIVERY.getDefault();
    }

    public static boolean ignoreVanillaNonStorageBlocks() {
        return SPEC.isLoaded() ? IGNORE_VANILLA_NON_STORAGE_BLOCKS.get() : IGNORE_VANILLA_NON_STORAGE_BLOCKS.getDefault();
    }

    public static boolean fallbackWhenPriorityCannotAccept() {
        return SPEC.isLoaded() ? FALLBACK_WHEN_PRIORITY_CANNOT_ACCEPT.get() : FALLBACK_WHEN_PRIORITY_CANNOT_ACCEPT.getDefault();
    }

    public static boolean allowModdedPriorityBinding() {
        return SPEC.isLoaded() ? ALLOW_MODDED_PRIORITY_BINDING.get() : ALLOW_MODDED_PRIORITY_BINDING.getDefault();
    }

    public static boolean enableModdedCropSupport() {
        return SPEC.isLoaded() ? ENABLE_MODDED_CROP_SUPPORT.get() : ENABLE_MODDED_CROP_SUPPORT.getDefault();
    }

    public static boolean enableRightClickHarvestFallback() {
        return SPEC.isLoaded() ? ENABLE_RIGHT_CLICK_HARVEST_FALLBACK.get() : ENABLE_RIGHT_CLICK_HARVEST_FALLBACK.getDefault();
    }

    public static boolean harvestColumnCrops() {
        return SPEC.isLoaded() ? HARVEST_COLUMN_CROPS.get() : HARVEST_COLUMN_CROPS.getDefault();
    }

    public static boolean dropExtraHarvestLoot() {
        return SPEC.isLoaded() ? DROP_EXTRA_HARVEST_LOOT.get() : DROP_EXTRA_HARVEST_LOOT.getDefault();
    }

    public static boolean dropExtraSeeds() {
        return SPEC.isLoaded() ? DROP_EXTRA_SEEDS.get() : DROP_EXTRA_SEEDS.getDefault();
    }

    public static boolean enableModdedItemPickup() {
        return SPEC.isLoaded() ? ENABLE_MODDED_ITEM_PICKUP.get() : ENABLE_MODDED_ITEM_PICKUP.getDefault();
    }

    public static boolean grabTaggedCropItems() {
        return SPEC.isLoaded() ? GRAB_TAGGED_CROP_ITEMS.get() : GRAB_TAGGED_CROP_ITEMS.getDefault();
    }

    public static boolean grabSeeds() {
        return SPEC.isLoaded() ? GRAB_SEEDS.get() : GRAB_SEEDS.getDefault();
    }

    public static boolean fixGolemFreezeBugs() {
        return SPEC.isLoaded() ? FIX_GOLEM_FREEZE_BUGS.get() : FIX_GOLEM_FREEZE_BUGS.getDefault();
    }

    public static boolean enableMultiHarvestCarry() {
        return SPEC.isLoaded() ? ENABLE_MULTI_HARVEST_CARRY.get() : ENABLE_MULTI_HARVEST_CARRY.getDefault();
    }

    public static int maxCarryCount() {
        return SPEC.isLoaded() ? MAX_CARRY_COUNT.get() : MAX_CARRY_COUNT.getDefault();
    }

    public static int priorityStorageReturnRange() {
        return SPEC.isLoaded() ? PRIORITY_STORAGE_RETURN_RANGE.get() : PRIORITY_STORAGE_RETURN_RANGE.getDefault();
    }

    public static Set<ResourceLocation> storageWhitelist() {
        return storageWhitelistCache;
    }

    public static Set<ResourceLocation> storageBlacklist() {
        return storageBlacklistCache;
    }

    public static Set<ResourceLocation> cropWhitelist() {
        return cropWhitelistCache;
    }

    public static Set<ResourceLocation> cropBlacklist() {
        return cropBlacklistCache;
    }

    public static Set<ResourceLocation> grabWhitelist() {
        return grabWhitelistCache;
    }

    public static Set<ResourceLocation> grabBlacklist() {
        return grabBlacklistCache;
    }
}
