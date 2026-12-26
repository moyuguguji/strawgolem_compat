package com.strawgolemcompat.mixin;

import com.strawgolemcompat.config.StrawGolemCompatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.hero.strawgolem.Constants;
import org.hero.strawgolem.golem.StrawGolem;
import org.hero.strawgolem.golem.features.GolemHungerFeature;
import org.hero.strawgolem.golem.features.GolemLifespanFeature;
import org.hero.strawgolem.mixinInterfaces.GolemOrderer;
import org.hero.strawgolem.registry.ItemRegistry;
import org.hero.strawgolem.registry.SoundRegistry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StrawGolem.class, remap = false)
public abstract class StrawGolemMixin extends AbstractGolem {
    @Unique
    private static final String HAS_PRIORITY_TAG = "strawgolemCompatHasPriorityPos";

    @Unique
    private static final BlockPos UNBOUND_PRIORITY_POS = new BlockPos(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);

    @Unique
    private static final BlockPos CORRUPT_UNBOUND_POS = BlockPos.of(UNBOUND_PRIORITY_POS.asLong());

    @Shadow
    @Final
    private GolemHungerFeature hunger;

    @Shadow
    @Final
    private GolemLifespanFeature lifeSpan;

    @Shadow
    @Final
    private static EntityDataAccessor<Boolean> HAT;

    @Shadow
    @Final
    private static EntityDataAccessor<Boolean> FESTIVE;

    @Shadow
    @Final
    private static EntityDataAccessor<Integer> BARREL;

    @Shadow
    public abstract BlockPos getPriorityPos();

    @Shadow
    public abstract void setPriorityPos(BlockPos pos);

    @Shadow
    public abstract int barrelHP();

    @Shadow
    public abstract int healthStatus();

    @Shadow
    public abstract int getLifeSpan();

    @Shadow
    public abstract void setLifeSpan(int life);

    @Shadow
    public abstract int getHunger();

    @Shadow
    public abstract void setHunger(int hunger);

    @Shadow
    public abstract boolean hasHat();

    protected StrawGolemMixin(EntityType<? extends AbstractGolem> entityType, Level level) {
        super(entityType, level);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void strawgolemCompat$savePriorityPosSafely(CompoundTag tag, CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        BlockPos pos = this.getPriorityPos();
        if (pos == null || pos.equals(UNBOUND_PRIORITY_POS)) {
            tag.remove("priorityPos");
            tag.putBoolean(HAS_PRIORITY_TAG, false);
        } else {
            tag.putBoolean(HAS_PRIORITY_TAG, true);
            tag.putLong("priorityPos", pos.asLong());
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void strawgolemCompat$readPriorityPosSafely(CompoundTag tag, CallbackInfo ci) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (tag.contains(HAS_PRIORITY_TAG)) {
            if (!tag.getBoolean(HAS_PRIORITY_TAG)) {
                this.setPriorityPos(UNBOUND_PRIORITY_POS);
            }
            return;
        }
        // Migrate legacy saves or /summon entities where BlockPos.of(MAX_VALUE.asLong()) became (-1, -1, -1) or (0, 0, 0)
        if (!tag.contains("priorityPos") || CORRUPT_UNBOUND_POS.equals(this.getPriorityPos())) {
            this.setPriorityPos(UNBOUND_PRIORITY_POS);
        }
    }

    @Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
    private void strawgolemCompat$mobInteract(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!StrawGolemCompatConfig.fixGolemFreezeBugs()) {
            return;
        }
        if (this.level().isClientSide) {
            return;
        }

        if (hand != InteractionHand.MAIN_HAND) {
            return;
        }

        ItemStack item = player.getMainHandItem();
        if (!item.isEmpty()) {
            boolean handled = false;
            boolean creative = player.getAbilities().instabuild;

            if (item.is(Items.BARREL) && this.barrelHP() != Constants.Golem.barrelHealth) {
                this.entityData.set(BARREL, Constants.Golem.barrelHealth);
                this.playSound(SoundRegistry.GOLEM_HAPPY.get());
                if (!creative) {
                    item.shrink(1);
                }
                handled = true;
            } else if (Constants.Golem.repairItem.contains(item.getItem()) && this.healthStatus() != 0) {
                this.setLifeSpan(Math.max(0, this.getLifeSpan() - Constants.Golem.maxLife / 3));
                this.lifeSpan.refresh();
                if (this.getMaxHealth() - this.getHealth() < 3.0F) {
                    this.setHealth(this.getMaxHealth());
                } else {
                    this.setHealth(this.getHealth() + 3.0F);
                }
                this.playSound(SoundRegistry.GOLEM_INTERESTED.get());
                if (!creative) {
                    item.shrink(1);
                }
                handled = true;
            } else if (Constants.Golem.foodItem.contains(item.getItem()) && this.getHunger() > Constants.Golem.maxHunger / 5) {
                this.setHunger(Math.max(0, this.getHunger() - Constants.Golem.maxHunger / 3));
                this.hunger.refresh();
                this.playSound(SoundRegistry.GOLEM_INTERESTED.get());
                if (!creative) {
                    item.shrink(1);
                }
                handled = true;
            } else if (item.is(ItemRegistry.STRAW_HAT.get()) && !this.hasHat()) {
                this.entityData.set(HAT, true);
                this.playSound(SoundRegistry.GOLEM_INTERESTED.get());
                if (!creative) {
                    item.shrink(1);
                }
                handled = true;
            } else if (item.is(Items.BRUSH)) {
                this.playSound(SoundRegistry.GOLEM_HAPPY.get());
                this.entityData.set(FESTIVE, false);
                handled = true;
            }

            if (handled) {
                cir.setReturnValue(InteractionResult.SUCCESS);
            } else {
                // Allow Name Tags, Leads, and modded tools to work normally via super.mobInteract
                cir.setReturnValue(super.mobInteract(player, hand));
            }
            return;
        }

        if (player.isCrouching() && player instanceof GolemOrderer orderer) {
            StrawGolem self = (StrawGolem) (Object) this;
            this.playSound(SoundRegistry.GOLEM_HAPPY.get());
            if (orderer.strawgolemRewrite$getGolem() != null && orderer.strawgolemRewrite$getGolem().equals(self)) {
                orderer.strawgolemRewrite$setGolem(null);
                player.displayClientMessage(Component.translatable("strawgolem.ordering.stop"), true);
            } else {
                orderer.strawgolemRewrite$setGolem(self);
                player.displayClientMessage(Component.translatable("strawgolem.ordering.start"), true);
            }
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
