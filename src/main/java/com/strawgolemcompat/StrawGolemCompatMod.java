package com.strawgolemcompat;

import com.mojang.logging.LogUtils;
import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.event.CompatEvents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(StrawGolemCompatMod.MOD_ID)
public final class StrawGolemCompatMod {
    public static final String MOD_ID = "strawgolem_compat";
    public static final Logger LOGGER = LogUtils.getLogger();

    public StrawGolemCompatMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, StrawGolemCompatConfig.SPEC);
        modEventBus.addListener(CompatEvents::onConfigLoaded);
        modEventBus.addListener(CompatEvents::onConfigReloaded);

        NeoForge.EVENT_BUS.addListener(CompatEvents::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(CompatEvents::onTagsUpdated);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
