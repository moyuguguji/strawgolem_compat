package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.storage.StorageCompatService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.BiPredicate;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.hero.strawgolem.golem.api.VisionHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StrawGolem.Deliverer.class, remap = false)
public abstract class StrawGolemDelivererMixin {
    @Shadow
    @Final
    StrawGolem this$0;

    @Shadow
    BlockPos storagePos;

    @Shadow
    BiPredicate<BlockPos> predicate;

    @Inject(method = "getDeliverable", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$respectPriorityFallbackSetting(CallbackInfoReturnable<BlockPos> cir) {
        BlockPos priorityPos = this.this$0.getPriorityPos();
        if (priorityPos.getX() != Integer.MAX_VALUE
                && !StrawGolemCompatConfig.fallbackWhenPriorityCannotAccept()
                && VisionHelper.canSee(this.this$0, priorityPos)
                && StorageCompatService.isStorageBlock(this.this$0.level(), priorityPos, true)
                && ReachHelper.canPath(this.this$0, priorityPos)
                && !this.predicate.filter(this.this$0, priorityPos)) {
            // Priority container exists and is reachable, but cannot accept the held item and fallback is disabled.
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "deliver", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$deliverViaItemHandler(LevelReader level, BlockPos pos, CallbackInfo ci) {
        if (!StrawGolemCompatConfig.enableItemHandlerSupport()) {
            return;
        }
        boolean delivered = StorageCompatService.deliverItem(this.this$0, level, pos);
        if (!delivered && pos != null && pos.equals(this.storagePos)) {
            this.storagePos = null;
        }
        ci.cancel();
    }
}
