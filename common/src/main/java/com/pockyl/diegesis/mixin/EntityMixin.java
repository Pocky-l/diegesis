package com.pockyl.diegesis.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
    private void diegesis$saveStations(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (diegesis$stations != null && !diegesis$stations.isEmpty()) {
            cir.getReturnValue().put(EntityStations.KEY, diegesis$stations.copy());
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void diegesis$loadStations(CompoundTag tag, CallbackInfo ci) {
        diegesis$stations = tag.contains(EntityStations.KEY, Tag.TAG_COMPOUND) ? tag.getCompound(EntityStations.KEY).copy() : null;
    }

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void diegesis$dropStations(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason.shouldDestroy() && diegesis$stations != null) {
            EntityKeep.dropAll((Entity) (Object) this);
        }
    }
}
