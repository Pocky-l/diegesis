package com.pockyl.diegesis.impl;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * What the library keeps on every entity ({@code mixin.EntityMixin}): the states of its entity stations, saved with the entity,
 * and the player a mob is held still for while they work at its station (never saved).
 */
public interface EntityData {
    /** The states by station id; null when it has none and {@code create} is false. */
    CompoundTag diegesis$stations(boolean create);

    /** Forgets every state, after the items in them were dropped. */
    void diegesis$clearStations();

    /** The one the mob is held still for and looks at; null when it goes its own way. */
    Entity diegesis$worker();

    void diegesis$setWorker(Entity worker);

    /** The body's turn (an entity's yaw) the mob is held at: where its scene was laid round it. */
    float diegesis$holdYaw();

    void diegesis$setHoldYaw(float yaw);

    static EntityData of(Entity entity) {
        return (EntityData) entity;
    }
}
