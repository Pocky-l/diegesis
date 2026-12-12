package com.pockyl.diegesis.impl;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** The library's part in an entity's own life: a mob held still for its worker, the items of its stations dropped when it goes. */
public final class EntityKeep {
    /**
     * Degrees a held mob's head turns from its body at most. The game turns a body after a head that went past 75 degrees, and
     * a body turned under its scene leaves the scene's things beside it (Shots, 2026-12-12: the cow followed the player round).
     */
    static final float HEAD_TURN = 50.0F;

    /**
     * On a client, the body's yaw its entity station holds a mob at (the station open or watched there), or NaN; set by the
     * client runtime. Never asked on a dedicated server.
     */
    public static volatile java.util.function.ToDoubleFunction<Entity> clientHold = entity -> Double.NaN;

    private EntityKeep() {
    }

    /** The yaw a station holds the mob's body at now, or NaN when its body goes as the game turns it. */
    public static float heldBody(Mob mob) {
        if (mob.level().isClientSide()) {
            return (float) clientHold.applyAsDouble(mob);
        }
        EntityData data = EntityData.of(mob);
        return data.diegesis$worker() != null ? data.diegesis$holdYaw() : Float.NaN;
    }

    /**
     * Instead of the mob's own AI this tick, while a player works at its station: it stops, stands with its body as its scene
     * lies round it, and turns its head to them as far as a head turns without the body. False when nobody holds it: its AI runs.
     */
    public static boolean holdStill(Mob mob) {
        EntityData data = EntityData.of(mob);
        Entity worker = data.diegesis$worker();
        if (worker == null) {
            return false;
        }
        if (!worker.isAlive() || worker.isRemoved() || worker.level() != mob.level()) {
            EntityData.of(mob).diegesis$setWorker(null);
            return false;
        }
        mob.getNavigation().stop();
        mob.setXxa(0.0F);
        mob.setYya(0.0F);
        mob.setZza(0.0F);
        mob.setSpeed(0.0F);
        mob.setJumping(false);
        float body = data.diegesis$holdYaw();
        mob.setYRot(body);
        mob.setYBodyRot(body);
        mob.getLookControl().setLookAt(worker, 10.0F, mob.getMaxHeadXRot());
        mob.getLookControl().tick();
        mob.setYHeadRot(net.minecraft.util.Mth.rotateIfNecessary(mob.getYHeadRot(), body, HEAD_TURN));
        return true;
    }

    /**
     * The entity is gone for good (killed, discarded): what its stations kept (a saddlebag's items) falls where it was, as a
     * chest's content falls from a broken chest. Read from the saved slots, so a station whose mod is gone gives its items too.
     */
    public static void dropAll(Entity entity) {
        if (entity.level().isClientSide()) {
            return;
        }
        CompoundTag stations = EntityData.of(entity).diegesis$stations(false);
        if (stations == null || stations.isEmpty()) {
            return;
        }
        for (String id : stations.getAllKeys()) {
            CompoundTag slots = stations.getCompound(id).getCompound("slots");
            for (String group : slots.getAllKeys()) {
                ListTag list = slots.getList(group, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag entry = list.getCompound(i);
                    if (entry.contains("Count", Tag.TAG_BYTE) && !entry.contains("count")) {
                        entry.putInt("count", entry.getByte("Count"));
                    }
                    ItemStack stack = ItemStack.parseOptional(entity.registryAccess(), entry);
                    if (!stack.isEmpty()) {
                        entity.spawnAtLocation(stack);
                    }
                }
            }
        }
        EntityData.of(entity).diegesis$clearStations();
    }
}
