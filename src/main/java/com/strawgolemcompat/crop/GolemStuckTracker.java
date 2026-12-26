package com.strawgolemcompat.crop;

import net.minecraft.core.BlockPos;
import org.hero.strawgolem.golem.StrawGolem;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class GolemStuckTracker {
    private static final long DEFAULT_COOLDOWN_TICKS = 100L;
    private static final Map<StrawGolem, CooldownState> TRACKERS = Collections.synchronizedMap(new WeakHashMap<>());

    private GolemStuckTracker() {
    }

    private static CooldownState stateFor(StrawGolem golem) {
        synchronized (TRACKERS) {
            return TRACKERS.computeIfAbsent(golem, ignored -> new CooldownState());
        }
    }

    public static void markCropCooldown(StrawGolem golem, BlockPos pos) {
        if (golem == null || pos == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            state.crops.put(pos.immutable(), golem.level().getGameTime() + DEFAULT_COOLDOWN_TICKS);
        }
    }

    public static boolean isCropOnCooldown(StrawGolem golem, BlockPos pos, long now) {
        if (golem == null || pos == null) {
            return false;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            Long until = state.crops.get(pos);
            if (until == null) {
                return false;
            }
            if (now >= until) {
                state.crops.remove(pos);
                return false;
            }
            return true;
        }
    }

    public static void pruneCrops(StrawGolem golem, long now) {
        if (golem == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            if (!state.crops.isEmpty()) {
                state.crops.entrySet().removeIf(entry -> now >= entry.getValue());
            }
        }
    }

    public static void markEntityCooldown(StrawGolem golem, UUID entityId) {
        if (golem == null || entityId == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            state.entities.put(entityId, golem.level().getGameTime() + DEFAULT_COOLDOWN_TICKS);
        }
    }

    public static boolean isEntityOnCooldown(StrawGolem golem, UUID entityId, long now) {
        if (golem == null || entityId == null) {
            return false;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            Long until = state.entities.get(entityId);
            if (until == null) {
                return false;
            }
            if (now >= until) {
                state.entities.remove(entityId);
                return false;
            }
            return true;
        }
    }

    public static void pruneEntities(StrawGolem golem, long now) {
        if (golem == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            if (!state.entities.isEmpty()) {
                state.entities.entrySet().removeIf(entry -> now >= entry.getValue());
            }
        }
    }

    public static void markStorageCooldown(StrawGolem golem, BlockPos pos) {
        if (golem == null || pos == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            state.storages.put(pos.immutable(), golem.level().getGameTime() + DEFAULT_COOLDOWN_TICKS);
        }
    }

    public static boolean isStorageOnCooldown(StrawGolem golem, BlockPos pos, long now) {
        if (golem == null || pos == null) {
            return false;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            Long until = state.storages.get(pos);
            if (until == null) {
                return false;
            }
            if (now >= until) {
                state.storages.remove(pos);
                return false;
            }
            return true;
        }
    }

    public static void pruneStorages(StrawGolem golem, long now) {
        if (golem == null) {
            return;
        }
        CooldownState state = stateFor(golem);
        synchronized (state) {
            if (!state.storages.isEmpty()) {
                state.storages.entrySet().removeIf(entry -> now >= entry.getValue());
            }
        }
    }

    private static final class CooldownState {
        final Map<BlockPos, Long> crops = new HashMap<>();
        final Map<UUID, Long> entities = new HashMap<>();
        final Map<BlockPos, Long> storages = new HashMap<>();
    }
}
