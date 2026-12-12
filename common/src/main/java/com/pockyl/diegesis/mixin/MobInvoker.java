package com.pockyl.diegesis.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A mob's own sound, for an entity station's {@code entity_sound}. */
@Mixin(Mob.class)
public interface MobInvoker {
    @Invoker("getAmbientSound")
    SoundEvent diegesis$ambientSound();
}
