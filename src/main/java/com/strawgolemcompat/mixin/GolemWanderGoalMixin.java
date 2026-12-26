package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.goals.GolemWanderGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GolemWanderGoal.class, remap = false)
public abstract class GolemWanderGoalMixin extends WaterAvoidingRandomStrollGoal {
    @Unique
    private long strawgolemCompat$nextFullCheckTick = 0L;

    @Unique
    private boolean strawgolemCompat$cachedNoDeliverable = false;

    protected GolemWanderGoalMixin() {
        super(null, 0.0);
    }

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$allowWanderWhenNoStorageFound(CallbackInfoReturnable<Boolean> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (this.mob.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
            return;
        }
        if (!(this.mob instanceof StrawGolem golem)) {
            return;
        }

        long now = golem.level().getGameTime();
        if (now >= this.strawgolemCompat$nextFullCheckTick) {
            this.strawgolemCompat$nextFullCheckTick = now + 40L;
            this.strawgolemCompat$cachedNoDeliverable = golem.deliverer.getDeliverable() == null;
        }

        if (this.strawgolemCompat$cachedNoDeliverable) {
            cir.setReturnValue(super.canUse());
        }
    }
}
