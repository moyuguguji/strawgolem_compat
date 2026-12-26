package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.crop.GolemCarryHelper;
import com.strawgolemcompat.crop.GolemStuckTracker;
import com.strawgolemcompat.storage.StorageCompatService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.BiPredicate;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.hero.strawgolem.golem.api.VisionHelper;
import org.hero.strawgolem.golem.goals.GolemDepositGoal;
import org.hero.strawgolem.golem.goals.GolemMoveToBlockGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GolemDepositGoal.class, remap = false)
public abstract class GolemDepositGoalMixin extends GolemMoveToBlockGoal {
    @Shadow
    private StrawGolem golem;

    @Shadow
    private boolean done;

    @Shadow
    private void tryPlaySound() {
    }

    @Unique
    private int strawgolemCompat$walkTicks = 0;

    @Unique
    private int strawgolemCompat$stuckTicks = 0;

    @Unique
    private Vec3 strawgolemCompat$lastPos = Vec3.ZERO;

    @Unique
    private long strawgolemCompat$nextWorkCheckTick = 0L;

    @Unique
    private boolean strawgolemCompat$cachedHasMoreWork = false;

    protected GolemDepositGoalMixin() {
        super(null, 0.0, 0, 0);
    }

    @Override
    protected BlockPos getMoveToTarget() {
        return StrawGolemCompatConfig.fixGolemFreezeBugs() && this.blockPos != null
                ? this.blockPos
                : super.getMoveToTarget();
    }

    @Inject(method = "moveMobToBlock", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$moveMobToBlock(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() || this.blockPos == null) {
            return;
        }
        this.mob.getNavigation().moveTo(
                this.blockPos.getX() + 0.5,
                this.blockPos.getY(),
                this.blockPos.getZ() + 0.5,
                1,
                this.speedModifier
        );
        ci.cancel();
    }

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$canUse(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ItemStack held = this.golem.getMainHandItem();
        if (held.isEmpty()) {
            cir.setReturnValue(false);
            return;
        }

        long now = this.golem.level().getGameTime();
        this.strawgolemCompat$pruneCooldowns(now);

        if (StrawGolemCompatConfig.enableMultiHarvestCarry() && GolemCarryHelper.canCarryMore(held)) {
            if (now >= this.strawgolemCompat$nextWorkCheckTick) {
                this.strawgolemCompat$nextWorkCheckTick = now + 10L;
                this.strawgolemCompat$cachedHasMoreWork = GolemCarryHelper.hasMoreStackableWorkNearby(this.golem);
            }
            if (this.strawgolemCompat$cachedHasMoreWork) {
                cir.setReturnValue(false);
                return;
            }
        }

        if (this.blockPos == null
                || this.strawgolemCompat$isOnCooldown(this.blockPos, now)
                || !StorageCompatService.isStorageAvailableForMob(this.golem, this.blockPos)
                || !VisionHelper.canSee(this.golem, this.blockPos)
                || this.golem.deliverer.shouldChangeDeliverable(this.blockPos)) {
            this.blockPos = this.golem.deliverer.getDeliverable();
        }

        if (this.blockPos != null && this.strawgolemCompat$isOnCooldown(this.blockPos, now)) {
            BiPredicate<BlockPos> filter = (gol, pos) -> !this.strawgolemCompat$isOnCooldown(pos, now)
                    && VisionHelper.canSee(gol, pos)
                    && StorageCompatService.isStorageAvailableForMob(gol, pos)
                    && ReachHelper.canPath(gol, pos);
            this.blockPos = VisionHelper.findNearestBlock(this.golem, filter);
        }

        cir.setReturnValue(this.blockPos != null);
    }

    @Inject(method = "start", at = @At("HEAD"))
    private void strawgolemCompat$resetStateOnStart(CallbackInfo ci) {
        this.done = false;
        this.strawgolemCompat$walkTicks = 0;
        this.strawgolemCompat$stuckTicks = 0;
        this.strawgolemCompat$lastPos = this.golem.position();
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$canContinueToUse(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (this.done || this.blockPos == null || !this.mob.hasItemInSlot(EquipmentSlot.MAINHAND)) {
            cir.setReturnValue(false);
            return;
        }
        if (this.strawgolemCompat$walkTicks >= 200 || this.strawgolemCompat$stuckTicks >= 60) {
            this.strawgolemCompat$markCooldown(this.blockPos);
            this.blockPos = null;
            cir.setReturnValue(false);
            return;
        }
        boolean valid = StorageCompatService.isStorageAvailableForMob(this.golem, this.blockPos)
                && VisionHelper.canSee(this.golem, this.blockPos);
        cir.setReturnValue(valid);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$tick(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        ci.cancel();

        if (this.blockPos == null || this.done) {
            return;
        }

        this.strawgolemCompat$walkTicks++;
        Vec3 currentPos = this.golem.position();
        if (currentPos.distanceToSqr(this.strawgolemCompat$lastPos) < 0.0025) {
            this.strawgolemCompat$stuckTicks++;
        } else {
            this.strawgolemCompat$stuckTicks = 0;
            this.strawgolemCompat$lastPos = currentPos;
        }

        if (this.mob.hasItemInSlot(EquipmentSlot.MAINHAND) && ReachHelper.canReach(this.mob, this.blockPos)) {
            int countBefore = this.golem.getMainHandItem().getCount();
            this.golem.deliverer.deliver(this.golem.level(), this.blockPos);
            int countAfter = this.golem.getMainHandItem().getCount();
            if (countAfter < countBefore) {
                this.tryPlaySound();
            } else {
                this.strawgolemCompat$markCooldown(this.blockPos);
                this.blockPos = null;
            }
            this.golem.getNavigation().stop();
            this.done = true;
            return;
        }

        if (this.golem.getNavigation().isDone() || this.strawgolemCompat$walkTicks % 20 == 0) {
            this.moveMobToBlock();
        }
        if (this.strawgolemCompat$walkTicks % 10 == 0 && this.golemCollision(this.golem)) {
            this.nudge(this.golem);
        }
    }

    @Inject(method = "isValidTarget", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$isValidTarget(LevelReader levelReader, BlockPos blockPos, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(StorageCompatService.isStorageAvailableForMob(this.golem, blockPos) && VisionHelper.canSee(this.golem, blockPos));
    }

    @Unique
    private boolean strawgolemCompat$isOnCooldown(BlockPos pos, long now) {
        return GolemStuckTracker.isStorageOnCooldown(this.golem, pos, now);
    }

    @Unique
    private void strawgolemCompat$markCooldown(BlockPos pos) {
        GolemStuckTracker.markStorageCooldown(this.golem, pos);
    }

    @Unique
    private void strawgolemCompat$pruneCooldowns(long now) {
        GolemStuckTracker.pruneStorages(this.golem, now);
    }
}
