package com.pockyl.diegesis.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.api.state.EntityStations;
import com.pockyl.diegesis.impl.EntityData;
import com.pockyl.diegesis.impl.EntityKeep;

/**
 * Entity stations keep their state on the entity: saved and loaded with it under {@link EntityStations#KEY} (only when it has
 * one), so it goes with the entity through chunks, dimensions and restarts, and the items in it fall when the entity is gone.
 */
@Mixin(Entity.class)
abstract class EntityMixin implements EntityData {
    @Unique
    private CompoundTag diegesis$stations;
    @Unique
    private Entity diegesis$worker;
    @Unique
    private float diegesis$holdYaw;

    @Override
    public CompoundTag diegesis$stations(boolean create) {
        if (diegesis$stations == null && create) {
            diegesis$stations = new CompoundTag();
        }
        return diegesis$stations;
    }

    @Override
    public void diegesis$clearStations() {
        diegesis$stations = null;
    }

    @Override
    public Entity diegesis$worker() {
        return diegesis$worker;
    }

    @Override
    public void diegesis$setWorker(Entity worker) {
        diegesis$worker = worker;
    }

    @Override
    public float diegesis$holdYaw() {
        return diegesis$holdYaw;
    }

    @Override
    public void diegesis$setHoldYaw(float yaw) {
        diegesis$holdYaw = yaw;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void diegesis$saveStations(ValueOutput output, CallbackInfo ci) {
        if (diegesis$stations != null && !diegesis$stations.isEmpty()) {
            output.store(EntityStations.KEY, CompoundTag.CODEC, diegesis$stations.copy());
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void diegesis$loadStations(ValueInput input, CallbackInfo ci) {
        diegesis$stations = input.read(EntityStations.KEY, CompoundTag.CODEC).map(CompoundTag::copy).orElse(null);
    }

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void diegesis$dropStations(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason.shouldDestroy() && diegesis$stations != null) {
            EntityKeep.dropAll((Entity) (Object) this);
        }
    }
}
