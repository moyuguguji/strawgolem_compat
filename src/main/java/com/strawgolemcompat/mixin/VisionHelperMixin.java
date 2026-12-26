package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.BiPredicate;
import org.hero.strawgolem.golem.api.VisionHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Queue;

@Mixin(value = VisionHelper.class, remap = false)
public abstract class VisionHelperMixin {
    @Inject(method = "canSee", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$canSee(Entity entity, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (entity == null || pos == null) {
            cir.setReturnValue(false);
            return;
        }

        double maxHorizontal = Constants.Golem.searchRange;
        double maxVertical = Constants.Golem.searchRangeVertical;

        if (entity instanceof StrawGolem golem && pos.equals(golem.getPriorityPos())) {
            maxHorizontal = Math.max(maxHorizontal, StrawGolemCompatConfig.priorityStorageReturnRange());
            maxVertical = Math.max(maxVertical * 2.0, 8.0);
        }

        if (Math.abs(entity.getY() - pos.getY()) > maxVertical) {
            cir.setReturnValue(false);
            return;
        }

        double dx = entity.getX() - (pos.getX() + 0.5);
        double dz = entity.getZ() - (pos.getZ() + 0.5);
        cir.setReturnValue(dx * dx + dz * dz <= maxHorizontal * maxHorizontal);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "findNearestBlock", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$findNearestBlock(StrawGolem golem, BiPredicate test, CallbackInfoReturnable<BlockPos> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (golem == null || test == null) {
            cir.setReturnValue(null);
            return;
        }

        int range = Constants.Golem.searchRange;
        int vRange = Constants.Golem.searchRangeVertical;
        int maxDistSq = range * range;
        Level level = golem.level();
        BlockPos query = golem.blockPosition();
        BlockPos closest = null;
        int closestDist = Integer.MAX_VALUE;

        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (dx * dx + dz * dz > maxDistSq) {
                    continue;
                }
                for (int dy = -vRange; dy <= vRange; dy++) {
                    BlockPos pos = query.offset(dx, dy, dz);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    int manhattan = query.distManhattan(pos);
                    if (manhattan >= closestDist) {
                        continue;
                    }
                    if (test.filter(golem, pos)) {
                        closest = pos;
                        closestDist = manhattan;
                    }
                }
            }
        }
        cir.setReturnValue(closest);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "nearbyBlocks", at = @At("HEAD"), cancellable = true)
    private static void strawgolemCompat$nearbyBlocks(StrawGolem golem, BiPredicate test, CallbackInfoReturnable<Queue<BlockPos>> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        Queue<BlockPos> queue = new PriorityQueue<>(Comparator.comparingInt(pos -> pos.distManhattan(golem.blockPosition())));
        if (golem == null || test == null) {
            cir.setReturnValue(queue);
            return;
        }

        int range = Constants.Golem.searchRange;
        int vRange = Constants.Golem.searchRangeVertical;
        int maxDistSq = range * range;
        Level level = golem.level();
        BlockPos query = golem.blockPosition();

        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (dx * dx + dz * dz > maxDistSq) {
                    continue;
                }
                for (int dy = -vRange; dy <= vRange; dy++) {
                    BlockPos pos = query.offset(dx, dy, dz);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    if (test.filter(golem, pos)) {
                        queue.add(pos);
                    }
                }
            }
        }
        cir.setReturnValue(queue);
    }
}
