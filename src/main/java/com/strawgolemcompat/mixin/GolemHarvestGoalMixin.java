package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import com.strawgolemcompat.crop.CropCompatService;
import com.strawgolemcompat.crop.GolemCarryHelper;
import com.strawgolemcompat.crop.GolemStuckTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.api.BiPredicate;
import org.hero.strawgolem.golem.api.ReachHelper;
import org.hero.strawgolem.golem.api.VisionHelper;
import org.hero.strawgolem.golem.goals.GolemHarvestGoal;
import org.hero.strawgolem.golem.goals.GolemMoveToBlockGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Queue;

@Mixin(value = GolemHarvestGoal.class, remap = false)
public abstract class GolemHarvestGoalMixin extends GolemMoveToBlockGoal {
    @Shadow
    private StrawGolem golem;

    @Shadow
    private Queue<BlockPos> queue;

    @Shadow
    private int harvestTimer;

    @Shadow
    private ItemStack item;

    @Shadow
    public abstract ItemStack harvest();

    @Shadow
    private void blockReset(Level level) {
    }

    @Unique
    private boolean strawgolemCompat$alreadyReset = false;

    @Unique
    private boolean strawgolemCompat$harvestCompleted = false;

    @Unique
    private long strawgolemCompat$nextScanTick = 0L;

    @Unique
    private int strawgolemCompat$walkTicks = 0;

    @Unique
    private int strawgolemCompat$stuckTicks = 0;

    @Unique
    private Vec3 strawgolemCompat$lastPos = Vec3.ZERO;

    protected GolemHarvestGoalMixin() {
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
        if (!GolemCarryHelper.canCarryMore(held)) {
            cir.setReturnValue(false);
            return;
        }

        long now = this.golem.level().getGameTime();
        this.strawgolemCompat$pruneCooldowns(now);

        if (this.queue == null || this.queue.isEmpty()) {
            if (now < this.strawgolemCompat$nextScanTick) {
                cir.setReturnValue(false);
                return;
            }
            BiPredicate<BlockPos> filter = (gol, pos) -> this.strawgolemCompat$isEligibleTarget(gol, pos, now);
            this.queue = VisionHelper.nearbyBlocks(this.golem, filter);
            if (this.queue == null || this.queue.isEmpty()) {
                this.strawgolemCompat$nextScanTick = now + 15L;
                cir.setReturnValue(false);
                return;
            }
        }

        while (this.queue != null && !this.queue.isEmpty()) {
            BlockPos candidate = this.queue.poll();
            if (candidate != null && this.strawgolemCompat$isEligibleTarget(this.golem, candidate, now)) {
                this.blockPos = candidate;
                cir.setReturnValue(true);
                return;
            }
        }

        this.strawgolemCompat$nextScanTick = now + 15L;
        cir.setReturnValue(false);
    }

    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$onStart(CallbackInfo ci) {
        this.strawgolemCompat$alreadyReset = false;
        this.strawgolemCompat$harvestCompleted = false;
        this.strawgolemCompat$walkTicks = 0;
        this.strawgolemCompat$stuckTicks = 0;
        this.strawgolemCompat$lastPos = this.golem.position();

        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (this.blockPos == null && this.queue != null) {
            this.blockPos = this.queue.poll();
        }
        this.tryTicks = 0;
        this.harvestTimer = 0;
        this.item = null;
        if (this.blockPos != null) {
            this.moveMobToBlock();
        }
        ci.cancel();
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void strawgolemCompat$onStop(CallbackInfo ci) {
        this.strawgolemCompat$alreadyReset = false;
        this.strawgolemCompat$harvestCompleted = false;
        this.strawgolemCompat$walkTicks = 0;
        this.strawgolemCompat$stuckTicks = 0;
        this.harvestTimer = 0;
        this.item = null;
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$canContinueToUse(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        if (this.blockPos == null || this.strawgolemCompat$harvestCompleted || this.harvestTimer > 38) {
            cir.setReturnValue(false);
            return;
        }

        if (!GolemCarryHelper.canCarryMore(this.golem.getMainHandItem())) {
            cir.setReturnValue(false);
            return;
        }

        if (this.item != null) {
            boolean stillValid = CropCompatService.isMatureCrop(this.golem.level(), this.blockPos)
                    && ReachHelper.canReach(this.golem, this.blockPos);
            cir.setReturnValue(stillValid);
            return;
        }

        if (this.strawgolemCompat$walkTicks >= 200 || this.strawgolemCompat$stuckTicks >= 60) {
            this.strawgolemCompat$markTargetCooldown(this.blockPos);
            cir.setReturnValue(false);
            return;
        }

        boolean valid = VisionHelper.canSee(this.golem, this.blockPos)
                && CropCompatService.isMatureCrop(this.golem.level(), this.blockPos);
        cir.setReturnValue(valid);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$tick(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs() && !StrawGolemCompatConfig.enableMultiHarvestCarry()) {
            return;
        }
        ci.cancel();

        if (this.blockPos == null || this.strawgolemCompat$harvestCompleted) {
            return;
        }

        if (this.item == null) {
            this.strawgolemCompat$walkTicks++;
            Vec3 currentPos = this.golem.position();
            if (currentPos.distanceToSqr(this.strawgolemCompat$lastPos) < 0.0025) {
                this.strawgolemCompat$stuckTicks++;
            } else {
                this.strawgolemCompat$stuckTicks = 0;
                this.strawgolemCompat$lastPos = currentPos;
            }

            if (ReachHelper.canReach(this.golem, this.blockPos)) {
                ItemStack preview = this.harvest();
                if (preview == null || preview.isEmpty()) {
                    this.strawgolemCompat$markTargetCooldown(this.blockPos);
                    this.strawgolemCompat$harvestCompleted = true;
                    this.stop();
                    return;
                }
                this.item = preview;
                this.golem.setPickupStatus(this.item);
                this.golem.getNavigation().stop();
                this.strawgolemCompat$stuckTicks = 0;
            } else {
                if (this.golem.getNavigation().isDone() || this.strawgolemCompat$walkTicks % 20 == 0) {
                    this.moveMobToBlock();
                }
                if (this.strawgolemCompat$walkTicks % 10 == 0 && this.golemCollision(this.golem)) {
                    this.nudge(this.golem);
                }
            }
            return;
        }

        // Actively harvesting: keep still and face the crop
        this.golem.getNavigation().stop();
        Vec3 center = this.blockPos.getCenter();
        this.golem.getLookControl().setLookAt(center.x, center.y, center.z, 180.0F, 180.0F);
        this.harvestTimer++;

        if (this.harvestTimer >= 20) {
            if (CropCompatService.isMatureCrop(this.golem.level(), this.blockPos)
                    && ReachHelper.canReach(this.golem, this.blockPos)) {
                ItemStack harvested = this.harvest();
                this.blockReset(this.golem.level());
                if (this.golem.level() instanceof ServerLevel serverLevel) {
                    GolemCarryHelper.mergeIntoHand(this.golem, harvested, serverLevel, this.blockPos);
                }
            } else {
                this.golem.forceAnimationReset();
            }
            this.golem.setPickupStatus(0);
            this.strawgolemCompat$harvestCompleted = true;
        } else if (!CropCompatService.isMatureCrop(this.golem.level(), this.blockPos)) {
            this.golem.forceAnimationReset();
            this.golem.setPickupStatus(0);
            this.strawgolemCompat$harvestCompleted = true;
        }
    }

    @Inject(method = "isGrownPlant", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$isGrownPlant(LevelReader levelReader, BlockPos blockPos, CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.enableModdedCropSupport()) {
            return;
        }
        cir.setReturnValue(CropCompatService.isMatureCrop(levelReader, blockPos));
    }

    @Inject(method = "harvest", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$harvest(CallbackInfoReturnable<ItemStack> cir) {
        if (!StrawGolemCompatConfig.enableModdedCropSupport()) {
            return;
        }
        if (!(this.golem.level() instanceof ServerLevel serverLevel)) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }

        if (this.harvestTimer < 20) {
            cir.setReturnValue(CropCompatService.previewHarvestDrop(serverLevel, this.golem, this.blockPos));
            return;
        }

        CropCompatService.HarvestResult result = CropCompatService.performHarvest(serverLevel, this.golem, this.blockPos);
        this.strawgolemCompat$alreadyReset = result.blockAlreadyReset();
        cir.setReturnValue(result.primaryDrop());
    }

    @Inject(method = "blockReset", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$blockReset(Level level, CallbackInfo ci) {
        if (!StrawGolemCompatConfig.enableModdedCropSupport()) {
            return;
        }
        if (this.strawgolemCompat$alreadyReset) {
            this.strawgolemCompat$alreadyReset = false;
            ci.cancel();
            return;
        }
        CropCompatService.resetCropBlock(level, this.blockPos);
        ci.cancel();
    }

    @Unique
    private boolean strawgolemCompat$isEligibleTarget(StrawGolem golem, BlockPos pos, long now) {
        if (pos == null || this.strawgolemCompat$isOnCooldown(pos, now)) {
            return false;
        }
        if (!VisionHelper.canSee(golem, pos)) {
            return false;
        }
        if (!CropCompatService.isMatureCrop(golem.level(), pos)) {
            return false;
        }
        ItemStack held = golem.getMainHandItem();
        if (!held.isEmpty() && golem.level() instanceof ServerLevel serverLevel) {
            if (!CropCompatService.canCropStackIntoHand(serverLevel, golem, pos, held)) {
                return false;
            }
        }
        return ReachHelper.canPath(golem, pos);
    }

    @Unique
    private boolean strawgolemCompat$isOnCooldown(BlockPos pos, long now) {
        return GolemStuckTracker.isCropOnCooldown(this.golem, pos, now);
    }

    @Unique
    private void strawgolemCompat$markTargetCooldown(BlockPos pos) {
        GolemStuckTracker.markCropCooldown(this.golem, pos);
    }

    @Unique
    private void strawgolemCompat$pruneCooldowns(long now) {
        GolemStuckTracker.pruneCrops(this.golem, now);
    }
}
