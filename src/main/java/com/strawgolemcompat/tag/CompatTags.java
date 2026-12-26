package com.strawgolemcompat.tag;

import com.strawgolemcompat.StrawGolemCompatMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class CompatTags {
    private CompatTags() {
    }

    public static final class Blocks {
        public static final TagKey<Block> STORAGE_WHITELIST = blockTag(StrawGolemCompatMod.MOD_ID, "storage_whitelist");
        public static final TagKey<Block> STORAGE_BLACKLIST = blockTag(StrawGolemCompatMod.MOD_ID, "storage_blacklist");

        public static final TagKey<Block> CROP_WHITELIST = blockTag(StrawGolemCompatMod.MOD_ID, "crop_whitelist");
        public static final TagKey<Block> CROP_BLACKLIST = blockTag(StrawGolemCompatMod.MOD_ID, "crop_blacklist");
        public static final TagKey<Block> RIGHT_CLICK_HARVEST_CROPS = blockTag(StrawGolemCompatMod.MOD_ID, "right_click_harvest_crops");
        public static final TagKey<Block> COLUMN_CROPS = blockTag(StrawGolemCompatMod.MOD_ID, "column_crops");
        public static final TagKey<Block> STEM_FRUITS = blockTag(StrawGolemCompatMod.MOD_ID, "stem_fruits");

        public static final TagKey<Block> COMMON_CROPS = blockTag("c", "crops");
        public static final TagKey<Block> STRAWGOLEM_CROPS = blockTag("strawgolem", "crops");

        private Blocks() {
        }
    }

    public static final class Items {
        public static final TagKey<Item> GRABBABLE_ITEMS = itemTag(StrawGolemCompatMod.MOD_ID, "grabbable_items");
        public static final TagKey<Item> GRAB_BLACKLIST = itemTag(StrawGolemCompatMod.MOD_ID, "grab_blacklist");

        public static final TagKey<Item> COMMON_CROPS = itemTag("c", "crops");
        public static final TagKey<Item> COMMON_SEEDS = itemTag("c", "seeds");
        public static final TagKey<Item> COMMON_FRUITS = itemTag("c", "foods/fruit");
        public static final TagKey<Item> COMMON_VEGETABLES = itemTag("c", "foods/vegetable");
        public static final TagKey<Item> COMMON_BERRIES = itemTag("c", "foods/berry");
        public static final TagKey<Item> COMMON_GRAINS = itemTag("c", "grains");

        private Items() {
        }
    }

    private static TagKey<Block> blockTag(String namespace, String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static TagKey<Item> itemTag(String namespace, String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }
}
