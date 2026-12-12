package com.pockyl.diegesis.impl.client.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.scene.entity.EntityGesture;
import com.pockyl.diegesis.api.scene.entity.EntityOptions;
import com.pockyl.diegesis.api.scene.fx.EffectDefinition;
import com.pockyl.diegesis.api.scene.fx.EffectStep;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.platform.ClientPlatform;
import com.pockyl.diegesis.impl.network.Packets;

/**
 * What an entity station's effects do to its entity on this client (its own sound, an event the game shows at it, a gesture of
 * its model), and the cue that lets the players around see the same: sent through the server, played by their clients at the
 * entity whether or not they have the station's mod.
 */
public final class EntityCues {
    /** Cue keys: the step, and a gesture's own keys for those who do not have the scene. */
    private static final String STEP = "step";
    private static final String GESTURE = "gesture";

    private EntityCues() {
    }

    /** Whether the step is one that acts on the station's entity. */
    public static boolean isEntityStep(EffectStep step) {
        return step instanceof EffectStep.EntitySound || step instanceof EffectStep.EntityEvent || step instanceof EffectStep.Gesture;
    }

    /** Plays an entity step of a station's effect at its entity, if it has one this client sees. */
    public static void play(ClientStation station, EffectStep step) {
        Entity entity = station.entity().orElse(null);
        if (entity == null) {
            return;
        }
        EntityOptions options = station.scene() != null ? station.scene().definition().entity() : EntityOptions.DEFAULT;
        play(entity, step, step instanceof EffectStep.Gesture gesture ? options.gesture(gesture.gesture()).orElse(null) : null);
    }

    /** Plays an entity step at {@code entity}; {@code gesture} is the gesture a gesture step names, null when there is none. */
    public static void play(Entity entity, EffectStep step, EntityGesture gesture) {
        if (step instanceof EffectStep.EntitySound sound) {
            sound(entity, sound);
        } else if (step instanceof EffectStep.EntityEvent event) {
            event(entity, event);
        } else if (step instanceof EffectStep.Gesture named) {
            if ("stop".equals(named.gesture())) {
                EntityPoses.get().stop(entity);
            } else if (gesture != null) {
                EntityPoses.get().play(entity, named.gesture(), gesture);
            } else {
                DiegesisMod.LOGGER.warn("No entity gesture \"{}\"", named.gesture());
            }
        }
    }

    private static void sound(Entity entity, EffectStep.EntitySound step) {
        SoundEvent sound = step.sound().map(BuiltInRegistries.SOUND_EVENT::getValue).orElse(null);
        float volume = 1.0F;
        float pitch = 1.0F;
        if (entity instanceof LivingEntity living) {
            com.pockyl.diegesis.mixin.LivingEntityInvoker voice = (com.pockyl.diegesis.mixin.LivingEntityInvoker) living;
            volume = voice.diegesis$soundVolume();
            pitch = voice.diegesis$voicePitch();
            if (sound == null && step.sound().isEmpty()) {
                sound = step.voice() == EffectStep.Voice.HURT ? voice.diegesis$hurtSound(living.damageSources().generic())
                        : living instanceof Mob mob ? ((com.pockyl.diegesis.mixin.MobInvoker) mob).diegesis$ambientSound() : null;
            }
        }
        if (sound == null || entity.isSilent()) {
            return;
        }
        entity.level().playLocalSound(entity.getX(), entity.getY(), entity.getZ(), sound, entity.getSoundSource(),
                volume * step.volume(), pitch * step.pitch(), false);
    }

    private static void event(Entity entity, EffectStep.EntityEvent step) {
        if (step.id() >= 0) {
            entity.handleEntityEvent((byte) step.id());
            return;
        }
        switch (step.event()) {
            case "hearts" -> particles(entity, ParticleTypes.HEART, step.count());
            case "happy" -> particles(entity, ParticleTypes.HAPPY_VILLAGER, step.count());
            case "angry" -> particles(entity, ParticleTypes.ANGRY_VILLAGER, step.count());
            case "smoke" -> particles(entity, ParticleTypes.SMOKE, step.count());
            // The sheep's grazing and the wolf's shake, as the game starts them from the server.
            case "eat" -> {
                if (entity instanceof net.minecraft.world.entity.animal.sheep.Sheep) {
                    entity.handleEntityEvent((byte) 10);
                }
            }
            case "shake" -> {
                if (entity instanceof net.minecraft.world.entity.animal.wolf.Wolf) {
                    entity.handleEntityEvent((byte) 8);
                }
            }
            default -> {
            }
        }
    }

    /** Particles round the entity, as the game shows love and taming. */
    private static void particles(Entity entity, ParticleOptions particle, int count) {
        RandomSource random = entity.level().getRandom();
        for (int i = 0; i < count; i++) {
            entity.level().addParticle(particle, entity.getRandomX(1.0), entity.getRandomY() + 0.5, entity.getRandomZ(1.0),
                    random.nextGaussian() * 0.02, random.nextGaussian() * 0.02, random.nextGaussian() * 0.02);
        }
    }

    /**
     * Sends the entity steps of {@code effect} played at {@code station} to the players around, when the station's server
     * passes effects of no station of its own on (a client-only station).
     */
    public static void share(ClientStation station, EffectDefinition effect) {
        for (EffectStep step : effect.steps()) {
            if (isEntityStep(step)) {
                share(station, step);
            }
        }
    }

    /** Sends one entity step played at {@code station} to the players around, while the local player works there. */
    public static void share(ClientStation station, EffectStep step) {
        Entity entity = station.entity().orElse(null);
        if (entity == null || !station.isFocused()) {
            return;
        }
        EntityGesture gesture = null;
        if (step instanceof EffectStep.Gesture named && station.scene() != null) {
            // The scene's own: those around may not have the scene, so it goes with the cue.
            gesture = station.scene().definition().entity().gestures().get(named.gesture());
        }
        share(entity, step, gesture);
    }

    /**
     * Sends one entity step played at {@code entity} to the players around, with the gesture it names when that is not one
     * of the library's ({@code gesture}; null for none): only to a server with the library, and only near the entity.
     */
    public static void share(Entity entity, EffectStep step, EntityGesture gesture) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.distanceToSqr(entity) > 14.0 * 14.0 || !ClientPlatform.INSTANCE.serverHasChannel()
                || !ClientStations.get().serverHasFeature(Packets.FEATURE_ENTITY)) {
            return;
        }
        CompoundTag cue = new CompoundTag();
        EffectStep.CODEC.encodeStart(NbtOps.INSTANCE, step).result().ifPresent(tag -> cue.put(STEP, tag));
        if (!cue.contains(STEP)) {
            return;
        }
        if (gesture != null) {
            EntityGesture.CODEC.encodeStart(NbtOps.INSTANCE, gesture).result().ifPresent(tag -> cue.put(GESTURE, tag));
        }
        if (Packets.EntityCue.sizeOf(cue) <= Packets.EntityCue.MAX_BYTES) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.EntityCue(entity.getId(), cue));
        }
    }

    /** A cue another player's client sent: played at the entity when this client sees it. */
    public static void receive(int entityId, CompoundTag cue) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity entity = minecraft.level == null ? null : minecraft.level.getEntity(entityId);
        if (entity == null || !cue.contains(STEP)) {
            return;
        }
        EffectStep step = EffectStep.CODEC.parse(NbtOps.INSTANCE, cue.get(STEP)).result().orElse(null);
        if (step == null || !isEntityStep(step)) {
            return;
        }
        EntityGesture gesture = null;
        if (step instanceof EffectStep.Gesture named) {
            gesture = cue.getCompound(GESTURE).isPresent()
                    ? EntityGesture.CODEC.parse(NbtOps.INSTANCE, cue.get(GESTURE)).result().orElse(null)
                    : EntityGesture.preset(named.gesture()).orElse(null);
        }
        play(entity, step, gesture);
    }
}
