package com.pockyl.diegesis.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A living entity's voice, for an entity station's {@code entity_sound}. */
@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {
    @Invoker("getHurtSound")
    SoundEvent diegesis$hurtSound(DamageSource source);

    @Invoker("getSoundVolume")
    float diegesis$soundVolume();

    @Invoker("getVoicePitch")
    float diegesis$voicePitch();
}
