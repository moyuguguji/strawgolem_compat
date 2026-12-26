package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.crop.GolemCarryHelper;
import com.strawgolemcompat.crop.GolemStuckTracker;
import com.strawgolemcompat.crop.GrabCompatService;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.hero.strawgolem.golem.api.VisionHelper;
import org.hero.strawgolem.golem.goals.GolemGrabGoal;
import org.hero.strawgolem.golem.goals.GolemMoveToBlockGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = GolemGrabGoal.class, remap = false)
public abstract class GolemGrabGoalMixin extends GolemMoveToBlockGoal {
    @Shadow
    List<ItemEntity> items;

    @Shadow
    ItemEntity currentTarget;

    @Shadow
    StrawGolem golem;

    @Shadow
    int pickupTicks;

    @Shadow
    boolean pickUp;

    @Shadow
    boolean itemAcquired;

    @Shadow
    boolean stop;

    @Unique
    private long strawgolemCompat$nextScanTick = 0L;

    @Unique
    private int strawgolemCompat$walkTicks = 0;

    @Unique
    private int strawgolemCompat$stuckTicks = 0;

    @Unique
    private Vec3 strawgolemCompat$lastPos = Vec3.ZERO;

    protected GolemGrabGoalMixin() {
        super(null, 0.0, 0, 0);
    }

    @Inject(method = "constructValidItems", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$skipBrokenStaticInit(CallbackInfo ci) {
        if (StrawGolemCompatConfig.enableModdedItemPickup()) {
            ci.cancel();
        }
    }

    @Inject(method = "isInValidItems", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$isInValidItems(Item item, CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.enableModdedItemPickup()) {
            return;
        }
        cir.setReturnValue(GrabCompatService.isGrabbableItem(this.golem.level(), item));
    }

    @Inject(method = "updateNearbyItems", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$updateNearbyItems(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ci.cancel();
        long now = this.golem.level().getGameTime();
        this.strawgolemCompat$pruneCooldowns(now);
        ItemStack held = this.golem.getMainHandItem();

        if (!GolemCarryHelper.canCarryMore(held)) {
            this.items = new ArrayList<>();
            return;
        }

        List<ItemEntity> found = this.golem.level().getEntitiesOfClass(
                ItemEntity.class,
                this.golem.getBoundingBox().inflate(
                        Constants.Golem.searchRange,
                        Constants.Golem.searchRangeVertical,
                        Constants.Golem.searchRange
                ),
                entity -> this.strawgolemCompat$isValidItemEntity(entity, held, now)
        );
        found.sort((a, b) -> Double.compare(a.distanceToSqr(this.golem), b.distanceToSqr(this.golem)));
        this.items = new ArrayList<>(found);
    }

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$canUse(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ItemStack held = this.golem.getMainHandItem();
        if (!GolemCarryHelper.canCarryMore(held)) {
            cir.setReturnValue(false);
            return;
        }

        long now = this.golem.level().getGameTime();
        if (now < this.strawgolemCompat$nextScanTick && (this.items == null || this.items.isEmpty())) {
            cir.setReturnValue(false);
            return;
        }

        this.strawgolemCompat$refreshItems(now, held);
        if (this.items == null || this.items.isEmpty()) {
            this.strawgolemCompat$nextScanTick = now + 10L;
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$start(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ci.cancel();
        // Reset ALL pickup state so the golem never freezes with stale pickupTicks >= 40
        this.pickupTicks = 0;
        this.pickUp = false;
        this.itemAcquired = false;
        this.stop = false;
        this.strawgolemCompat$walkTicks = 0;
        this.strawgolemCompat$stuckTicks = 0;
        this.strawgolemCompat$lastPos = this.golem.position();

        long now = this.golem.level().getGameTime();
        this.strawgolemCompat$refreshItems(now, this.golem.getMainHandItem());
        if (this.items != null && !this.items.isEmpty()) {
            this.currentTarget = this.items.getFirst();
            this.blockPos = this.currentTarget.blockPosition();
            this.moveMobToBlock();
        } else {
            this.currentTarget = null;
            this.stop = true;
        }
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void strawgolemCompat$stop(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        this.pickupTicks = 0;
        this.pickUp = false;
        this.itemAcquired = false;
        this.currentTarget = null;
        this.strawgolemCompat$walkTicks = 0;
        this.strawgolemCompat$stuckTicks = 0;
        this.golem.setPickupStatus(0);
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$canContinueToUse(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        if (this.stop) {
            cir.setReturnValue(false);
            return;
        }
        if (this.itemAcquired) {
            cir.setReturnValue(this.pickupTicks < 40);
            return;
        }
        if (this.currentTarget == null || !this.currentTarget.isAlive() || this.currentTarget.getItem().isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        // Immediately yield if another golem or player put a pickup delay on this item while we were walking to it
        if (!this.pickUp && this.currentTarget.hasPickUpDelay()) {
            cir.setReturnValue(false);
            return;
        }
        if (!GolemCarryHelper.canStackIntoHand(this.golem.getMainHandItem(), this.currentTarget.getItem())) {
            cir.setReturnValue(false);
            return;
        }
        if (!this.pickUp && (this.strawgolemCompat$walkTicks >= 200 || this.strawgolemCompat$stuckTicks >= 60)) {
            this.strawgolemCompat$markCooldown(this.currentTarget);
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(VisionHelper.canSee(this.golem, this.currentTarget.blockPosition()));
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$tick(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ci.cancel();

        if (this.stop) {
            return;
        }

        if (this.itemAcquired) {
            this.golem.getNavigation().stop();
            this.pickupTicks++;
            if (this.pickupTicks >= 40) {
                this.pickUp = false;
                this.golem.setPickupStatus(0);
                this.stop = true;
            }
            return;
        }

        if (this.currentTarget == null || !this.currentTarget.isAlive() || this.currentTarget.getItem().isEmpty()) {
            this.golem.setPickupStatus(0);
            this.stop = true;
            return;
        }

        boolean inReach = ReachHelper.canReach(this.golem, this.currentTarget.blockPosition())
                || this.golem.distanceToSqr(this.currentTarget) <= 3.24;

        if (!this.pickUp) {
            this.strawgolemCompat$walkTicks++;
            Vec3 currentPos = this.golem.position();
            if (currentPos.distanceToSqr(this.strawgolemCompat$lastPos) < 0.0025) {
                this.strawgolemCompat$stuckTicks++;
            } else {
                this.strawgolemCompat$stuckTicks = 0;
                this.strawgolemCompat$lastPos = currentPos;
            }

            if (inReach && !this.currentTarget.hasPickUpDelay() && this.golem.onGround()) {
                this.currentTarget.setPickUpDelay(40);
                this.golem.lookAt(this.currentTarget, 50.0F, 50.0F);
                this.golem.setPickupStatus(this.currentTarget.getItem());
                this.golem.getNavigation().stop();
                this.pickUp = true;
                this.pickupTicks = 0;
                this.strawgolemCompat$stuckTicks = 0;
            } else {
                if (this.golem.getNavigation().isDone() || this.strawgolemCompat$walkTicks % 15 == 0) {
                    this.mob.getNavigation().moveTo(
                            this.currentTarget.getX(),
                            this.currentTarget.getY(),
                            this.currentTarget.getZ(),
                            1,
                            this.speedModifier
                    );
                }
                if (this.strawgolemCompat$walkTicks % 10 == 0 && this.golemCollision(this.golem)) {
                    this.nudge(this.golem);
                }
            }
            return;
        }

        // Actively picking up item
        this.golem.getNavigation().stop();
        this.golem.lookAt(this.currentTarget, 50.0F, 50.0F);
        if (!inReach) {
            this.pickUp = false;
            this.pickupTicks = 0;
            this.golem.setPickupStatus(0);
            return;
        }

        if (this.pickupTicks == 5) {
            this.golem.stopInPlace();
        }
        if (this.pickupTicks == 20) {
            boolean merged = GolemCarryHelper.mergeGroundEntityIntoHand(this.golem, this.currentTarget);
            this.itemAcquired = merged;
            if (!merged) {
                this.golem.setPickupStatus(0);
                this.stop = true;
                return;
            }
        } else if (this.pickupTicks >= 40) {
            this.pickUp = false;
            this.golem.setPickupStatus(0);
            this.stop = true;
            return;
        }
        this.pickupTicks++;
    }

    @Unique
    private void strawgolemCompat$refreshItems(long now, ItemStack held) {
        this.strawgolemCompat$pruneCooldowns(now);
        if (!GolemCarryHelper.canCarryMore(held)) {
            this.items = new ArrayList<>();
            return;
        }
        List<ItemEntity> found = this.golem.level().getEntitiesOfClass(
                ItemEntity.class,
                this.golem.getBoundingBox().inflate(
                        Constants.Golem.searchRange,
                        Constants.Golem.searchRangeVertical,
                        Constants.Golem.searchRange
                ),
                entity -> this.strawgolemCompat$isValidItemEntity(entity, held, now)
        );
        found.sort((a, b) -> Double.compare(a.distanceToSqr(this.golem), b.distanceToSqr(this.golem)));
        this.items = new ArrayList<>(found);
    }

    @Unique
    private boolean strawgolemCompat$isValidItemEntity(ItemEntity entity, ItemStack held, long now) {
        if (entity == null || !entity.isAlive() || entity.hasPickUpDelay()) {
            return false;
        }
        if (GolemStuckTracker.isEntityOnCooldown(this.golem, entity.getUUID(), now)) {
            return false;
        }
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return false;
        }
        if (!GolemCarryHelper.canStackIntoHand(held, stack)) {
            return false;
        }
        if (!GrabCompatService.isGrabbableItem(this.golem.level(), stack)) {
            return false;
        }
        return VisionHelper.canSee(this.golem, entity.blockPosition())
                && ReachHelper.canPath(this.golem, entity.blockPosition());
    }

    @Unique
    private void strawgolemCompat$markCooldown(ItemEntity entity) {
        if (entity != null) {
            GolemStuckTracker.markEntityCooldown(this.golem, entity.getUUID());
        }
    }

    @Unique
    private void strawgolemCompat$pruneCooldowns(long now) {
        GolemStuckTracker.pruneEntities(this.golem, now);
    }
}
