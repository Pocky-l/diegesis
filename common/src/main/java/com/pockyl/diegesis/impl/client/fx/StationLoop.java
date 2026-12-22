package com.pockyl.diegesis.impl.client.fx;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** A sound that goes on at a station for as long as it is wanted, gliding to the volume and pitch asked for and fading out at the end. */
public final class StationLoop extends AbstractTickableSoundInstance {
    /** How much of the way to what is wanted goes by in a tick. */
    private static final float GLIDE = 0.12F;
    private static final float SILENT = 0.004F;

    private final BooleanSupplier alive;
    /** Where the station is: one on the player's hand goes about with it. */
    private final Supplier<Vec3> place;
    private float wantedVolume;
    private float wantedPitch;

    public StationLoop(SoundEvent sound, Supplier<Vec3> place, float pitch, BooleanSupplier alive) {
        super(sound, SoundSource.BLOCKS, RandomSource.create());
        this.alive = alive;
        this.place = place;
        move();
        this.looping = true;
        this.delay = 0;
        this.volume = SILENT;
        this.pitch = pitch;
        wantedPitch = pitch;
    }

    private void move() {
        Vec3 at = place.get();
        x = at.x;
        y = at.y;
        z = at.z;
    }

    public void want(float newVolume, float newPitch) {
        wantedVolume = newVolume;
        wantedPitch = newPitch;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (!alive.getAsBoolean()) {
            wantedVolume = 0.0F;
        }
        move();
        volume += (wantedVolume - volume) * GLIDE;
        pitch += (wantedPitch - pitch) * GLIDE;
        if (wantedVolume <= 0.0F && volume < SILENT) {
            stop();
        }
    }
}
