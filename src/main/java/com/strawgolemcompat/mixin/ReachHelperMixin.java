package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ReachHelper.class, remap = false)
public abstract class ReachHelperMixin {
    private static final double HORIZONTAL_REACH_SQ = 1.95 * 1.95;

    @Inject(method = "canReach", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$canReach(Mob mob, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (mob == null || pos == null) {
            cir.setReturnValue(false);
            return;
        }
        double dx = mob.getX() - (pos.getX() + 0.5);
        double dz = mob.getZ() - (pos.getZ() + 0.5);
        double dy = pos.getY() - mob.getY();
        cir.setReturnValue(dx * dx + dz * dz <= HORIZONTAL_REACH_SQ && dy >= -1.5 && dy <= 2.25);
    }

    @Inject(method = "canPath", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$canPath(Mob mob, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (mob == null || pos == null) {
            cir.setReturnValue(false);
            return;
        }
        if (ReachHelper.canReach(mob, pos)) {
            cir.setReturnValue(true);
            return;
        }
        Path path = mob.getNavigation().createPath(pos, 1);
        cir.setReturnValue(path != null && path.canReach());
    }
}
