package com.strawgolemcompat.event;

import com.strawgolemcompat.StrawGolemCompatMod;
import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.crop.CropCompatService;
import com.strawgolemcompat.crop.GrabCompatService;
import com.strawgolemcompat.storage.StorageCompatService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.mixinInterfaces.GolemOrderer;

public final class CompatEvents {
    private CompatEvents() {
    }

    public static void onConfigLoaded(ModConfigEvent.Loading event) {
        if (event.getConfig().getModId().equals(StrawGolemCompatMod.MOD_ID)) {
            refreshAllCaches();
        }
    }

    public static void onConfigReloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getModId().equals(StrawGolemCompatMod.MOD_ID)) {
            refreshAllCaches();
        }
    }

    public static void onTagsUpdated(TagsUpdatedEvent event) {
        CropCompatService.invalidateCache();
        GrabCompatService.invalidateCache();
    }

    private static void refreshAllCaches() {
        StrawGolemCompatConfig.refreshCaches();
        CropCompatService.invalidateCache();
        GrabCompatService.invalidateCache();
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!StrawGolemCompatConfig.allowModdedPriorityBinding()) {
            return;
        }
        Level level = event.getLevel();
        if (level.isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
            return;
        }
        if (!(player instanceof GolemOrderer orderer)) {
            return;
        }
        StrawGolem golem = orderer.strawgolemRewrite$getGolem();
        if (golem == null) {
            return;
        }

        BlockPos pos = event.getPos();
        if (!StorageCompatService.canBindPriorityStorage(level, pos)) {
            return;
        }

        if (golem.isAlive()) {
            golem.setPriorityPos(pos);
            player.displayClientMessage(Component.translatable("strawgolem.ordering.complete"), true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        } else {
            player.displayClientMessage(Component.translatable("strawgolem.ordering.failure"), true);
        }
        orderer.strawgolemRewrite$setGolem(null);
    }
}
