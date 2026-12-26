package com.strawgolemcompat.mixin;

import com.strawgolemcompat.storage.StorageCompatService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelReader;
import org.hero.strawgolem.golem.api.ContainerHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ContainerHelper.class, remap = false)
public abstract class ContainerHelperMixin {
    @Inject(method = "isContainer(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$isContainerLevel(LevelReader levelReader, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(StorageCompatService.isStorageBlock(levelReader, pos));
    }

    @Inject(method = "isContainer(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$isContainerMob(Mob mob, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(StorageCompatService.isStorageAvailableForMob(mob, pos));
    }
}
