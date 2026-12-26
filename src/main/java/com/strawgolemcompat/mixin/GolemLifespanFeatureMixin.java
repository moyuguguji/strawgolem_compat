package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.features.GolemLifespanFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GolemLifespanFeature.class, remap = false)
public abstract class GolemLifespanFeatureMixin {
    @Shadow
    private int counter;

    @Shadow
    public abstract void reset();

    @Shadow
    public abstract void updateGolemHealth();

    @Inject(method = "refresh", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$fixInvertedLifespanCondition(CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        this.counter = 0;
        if (!Constants.Golem.lifespan) {
            this.reset();
        } else {
            this.updateGolemHealth();
        }
        ci.cancel();
    }
}
