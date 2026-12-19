package com.pockyl.diegesis.impl.client.entity;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.scene.entity.EntityGesture;
import com.pockyl.diegesis.api.scene.entity.EntityOptions;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.focus.FocusInput;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What an entity at an entity station does with its own model on this client: the gestures playing on it (turns and moves of
 * its model's parts by name, over what the game's animation does) and where its head looks (what a player holds out to it).
 * The entity is read into a render state first: {@link #beginDraw} turns its head before that and {@link #extracted} puts it
 * back after, so the state carries the turned head. Its models are set up from that state later, and {@link #pose} turns their
 * parts after each set-up (its own model and a layer's, as the sheep's wool); {@link #endPose} puts them back.
 */
public final class EntityPoses {
    private static final EntityPoses INSTANCE = new EntityPoses();
    /** Degrees the head turns at most from the body, and down and up. */
    private static final float MAX_TURN = 65.0F;
    private static final float MAX_DOWN = 50.0F;
    private static final float MAX_UP = 40.0F;
    /** How fast the head follows (per second) and comes in and goes back. */
    private static final float FOLLOW = 7.0F;
    private static final float BLEND = 4.0F;

    /** Every model part made, with the name its parent gives it. */
    private static final Map<ModelPart, String> PART_NAMES = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Model<?>, Map<String, ModelPart>> modelParts = new WeakHashMap<>();
    /** Render states an entity with a gesture was read into: whose, and at which partial tick. */
    private final Map<Object, Drawn> drawn = new WeakHashMap<>();

    private final Map<Integer, Playing> playing = new HashMap<>();
    private final Map<Integer, Attention> attention = new HashMap<>();
    private final Map<Integer, Look> looks = new HashMap<>();
    /** Looks asked by code with no station: until which tick, at what. */
    private final Map<Integer, CodeLook> codeLooks = new HashMap<>();
    private long ticks;

    /** Saved while one entity is read into its render state (its head's turn), and the parts posed while a model is drawn. */
    private Entity drawing;
    private float savedHeadYaw;
    private float savedHeadYawO;
    private float savedPitch;
    private float savedPitchO;
    private boolean headTurned;
    private final Map<ModelPart, PartPose> posed = new IdentityHashMap<>();

    private EntityPoses() {
    }

    public static EntityPoses get() {
        return INSTANCE;
    }

    /** A part made with this name under its parent: the model part constructor tells it. */
    public static void named(Map<String, ModelPart> children) {
        if (children.isEmpty()) {
            return;
        }
        for (Map.Entry<String, ModelPart> child : children.entrySet()) {
            PART_NAMES.put(child.getValue(), child.getKey());
        }
    }

    private record Drawn(int entity, float partialTick) {
    }

    private record Playing(String name, EntityGesture gesture, float start, boolean idle, float stopAt) {
        Playing stopped(float now) {
            return stopAt >= 0.0F ? this : new Playing(name, gesture, start, idle, now);
        }
    }

    private record Attention(EntityOptions.Look look, Vec3 target) {
    }

    private record CodeLook(java.util.function.Supplier<Vec3> target, long until) {
    }

    /** Turns the entity's head to {@code target} for {@code seconds}, with no station. */
    public void lookAt(Entity entity, java.util.function.Supplier<Vec3> target, float seconds) {
        codeLooks.put(entity.getId(), new CodeLook(target, ticks + Math.max(1L, Math.round(seconds * 20.0F))));
    }

    private static final class Look {
        float yaw;
        float pitch;
        float weight;
        long last;
    }

    private float now(float partialTick) {
        return (ticks + partialTick) / 20.0F;
    }

    /** Plays {@code gesture} on {@code entity} in place of the one playing. */
    public void play(Entity entity, String name, EntityGesture gesture) {
        playing.put(entity.getId(), new Playing(name, gesture, now(0.0F), false, -1.0F));
    }

    /** Ends the gesture playing on {@code entity}: it goes back over its fade. */
    public void stop(Entity entity) {
        Playing current = playing.get(entity.getId());
        if (current != null) {
            playing.put(entity.getId(), current.stopped(now(0.0F)));
        }
    }

    /** The name of the gesture playing on {@code entity} and not ending, or null. */
    public String playingOn(Entity entity) {
        Playing current = playing.get(entity.getId());
        return current == null || current.stopAt >= 0.0F ? null : current.name;
    }

    /**
     * Once a tick, from the stations this client shows: which entities look at what and which idle gestures run; finished
     * gestures go.
     */
    public void tick(Collection<ClientStation> stations) {
        ticks++;
        attention.clear();
        Map<Integer, EntityGesture> idleNow = new HashMap<>();
        Map<Integer, String> idleNames = new HashMap<>();
        for (ClientStation station : stations) {
            if (!station.isEntity() || !station.isInSession() || station.scene() == null) {
                continue;
            }
            Entity entity = station.entity().orElse(null);
            if (entity == null) {
                continue;
            }
            EntityOptions options = station.scene().definition().entity();
            try {
                Vec3 target = target(station, entity, options.look());
                if (target != null || options.look() == EntityOptions.Look.AHEAD) {
                    attention.put(entity.getId(), new Attention(options.look(), target));
                }
            } catch (RuntimeException e) {
                DiegesisMod.LOGGER.error("Look of entity station {} failed", station.type().id(), e);
            }
            if (options.idle().isPresent()) {
                options.gesture(options.idle().get()).ifPresent(gesture -> {
                    idleNow.put(entity.getId(), gesture);
                    idleNames.put(entity.getId(), options.idle().get());
                });
            }
        }
        if (!codeLooks.isEmpty()) {
            Iterator<Map.Entry<Integer, CodeLook>> looking = codeLooks.entrySet().iterator();
            while (looking.hasNext()) {
                Map.Entry<Integer, CodeLook> entry = looking.next();
                Vec3 target = null;
                if (ticks <= entry.getValue().until) {
                    try {
                        target = entry.getValue().target.get();
                    } catch (RuntimeException e) {
                        DiegesisMod.LOGGER.error("Entity look asked by code failed", e);
                    }
                }
                if (target == null) {
                    looking.remove();
                } else {
                    attention.put(entry.getKey(), new Attention(EntityOptions.Look.HELD, target));
                }
            }
        }
        float time = now(0.0F);
        Iterator<Map.Entry<Integer, Playing>> iterator = playing.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Playing> entry = iterator.next();
            Playing current = entry.getValue();
            float age = time - current.start;
            boolean over = current.stopAt >= 0.0F ? time - current.stopAt > current.gesture.fade()
                    : !current.gesture.loop() && age > current.gesture.seconds();
            if (over || current.idle && current.stopAt < 0.0F && !idleNow.containsKey(entry.getKey())) {
                if (over) {
                    iterator.remove();
                } else {
                    entry.setValue(current.stopped(time));
                }
            }
        }
        for (Map.Entry<Integer, EntityGesture> idle : idleNow.entrySet()) {
            if (!playing.containsKey(idle.getKey())) {
                playing.put(idle.getKey(), new Playing(idleNames.get(idle.getKey()), idle.getValue(), time, true, -1.0F));
            }
        }
        if (looks.size() > attention.size()) {
            looks.keySet().removeIf(id -> !attention.containsKey(id) && looks.get(id).weight <= 0.01F);
        }
    }

    /** Forgets every entity: another level. */
    public void reset() {
        playing.clear();
        drawn.clear();
        codeLooks.clear();
        attention.clear();
        looks.clear();
    }

    /** Where the head of the station's entity looks now, or null for where the game turns it. */
    private static Vec3 target(ClientStation station, Entity entity, EntityOptions.Look look) {
        switch (look) {
            case FREE, AHEAD -> {
                return null;
            }
            case HELD -> {
                Vec3 held = heldOut(station);
                if (held != null) {
                    return held;
                }
            }
            default -> {
            }
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (station.isFocused() && minecraft.player != null) {
            return minecraft.player.getEyePosition();
        }
        return BodyAnimator.get().workerEyes(station);
    }

    /** What a player holds out at the station: the local player's carried thing or cursor stack, else another user's. */
    private static Vec3 heldOut(ClientStation station) {
        Minecraft minecraft = Minecraft.getInstance();
        if (station.isFocused() && minecraft.player != null) {
            boolean carrying = !minecraft.player.containerMenu.getCarried().isEmpty();
            FocusInput.Work work = FocusInput.get().work(station);
            if (work != null && (work.worked() || carrying)) {
                return station.toWorld(work.point().x(), work.point().y(), work.point().z());
            }
            if (carrying) {
                float plane = station.scene().definition().workPlane();
                return FocusInput.get().cursorOn(station, plane).map(at -> station.toWorld(at.x(), at.y(), at.z())).orElse(null);
            }
            return null;
        }
        return BodyAnimator.get().heldOut(station);
    }

    private static boolean idle() {
        return INSTANCE.playing.isEmpty() && INSTANCE.attention.isEmpty() && INSTANCE.looks.isEmpty();
    }

    /** Before {@code entity} is read into its render state: its head turned to what it looks at. */
    public void beginDraw(LivingEntity entity, float partialTick) {
        drawing = null;
        headTurned = false;
        if (idle()) {
            return;
        }
        drawing = entity;
        Attention wanted = attention.get(entity.getId());
        Look look = looks.get(entity.getId());
        if (wanted == null && look == null) {
            return;
        }
        float ownYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float ownPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float body = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        long time = System.nanoTime();
        if (look == null) {
            look = new Look();
            look.yaw = ownYaw;
            look.pitch = ownPitch;
            look.last = time;
            looks.put(entity.getId(), look);
        }
        float dt = Math.min((time - look.last) / 1.0e9F, 0.1F);
        look.last = time;
        float targetYaw = body;
        float targetPitch = 0.0F;
        if (wanted != null && wanted.target != null) {
            Vec3 eyes = entity.getEyePosition(partialTick);
            Vec3 to = wanted.target.subtract(eyes);
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            targetYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
            targetPitch = (float) -(Mth.atan2(to.y, flat) * Mth.RAD_TO_DEG);
        }
        targetYaw = body + Clamp.clamp(Mth.wrapDegrees(targetYaw - body), -MAX_TURN, MAX_TURN);
        targetPitch = Clamp.clamp(targetPitch, -MAX_UP, MAX_DOWN);
        float follow = 1.0F - (float) Math.exp(-FOLLOW * dt);
        look.yaw += Mth.wrapDegrees(targetYaw - look.yaw) * follow;
        look.pitch += (targetPitch - look.pitch) * follow;
        float blend = 1.0F - (float) Math.exp(-BLEND * dt);
        look.weight += ((wanted != null ? 1.0F : 0.0F) - look.weight) * blend;
        savedHeadYaw = entity.yHeadRot;
        savedHeadYawO = entity.yHeadRotO;
        savedPitch = entity.getXRot();
        savedPitchO = entity.xRotO;
        float yaw = ownYaw + Mth.wrapDegrees(look.yaw - ownYaw) * look.weight;
        float pitch = Mth.lerp(look.weight, ownPitch, look.pitch);
        entity.yHeadRot = yaw;
        entity.yHeadRotO = yaw;
        entity.setXRot(pitch);
        entity.xRotO = pitch;
        headTurned = true;
    }

    /**
     * After {@code entity} was read into {@code state}: its head as it was, and the state remembered when a gesture plays on it,
     * for the models set up from it.
     */
    public void extracted(Entity entity, Object state, float partialTick) {
        if (entity != drawing) {
            return;
        }
        if (headTurned) {
            LivingEntity living = (LivingEntity) entity;
            living.yHeadRot = savedHeadYaw;
            living.yHeadRotO = savedHeadYawO;
            living.setXRot(savedPitch);
            living.xRotO = savedPitchO;
            headTurned = false;
        }
        if (state != null && playing.containsKey(entity.getId())) {
            drawn.put(state, new Drawn(entity.getId(), partialTick));
        }
        drawing = null;
    }

    /** After a model is set up from {@code state} (the entity's own, or a layer's): the playing gesture turns its parts. */
    public void pose(Object state, Model<?> model) {
        if (playing.isEmpty() || drawn.isEmpty()) {
            return;
        }
        Drawn of = drawn.get(state);
        Playing current = of == null ? null : playing.get(of.entity());
        if (current == null) {
            return;
        }
        float time = now(of.partialTick());
        float age = time - current.start;
        EntityGesture gesture = current.gesture;
        float weight = 1.0F;
        if (gesture.fade() > 0.0F) {
            weight = Math.min(weight, age / gesture.fade());
            if (!gesture.loop()) {
                weight = Math.min(weight, (gesture.seconds() - age) / gesture.fade());
            }
            if (current.stopAt >= 0.0F) {
                weight = Math.min(weight, 1.0F - (time - current.stopAt) / gesture.fade());
            }
        } else if (current.stopAt >= 0.0F) {
            weight = 0.0F;
        }
        weight = Clamp.clamp(weight, 0.0F, 1.0F);
        if (weight <= 0.0F) {
            return;
        }
        float at = gesture.loop() ? age % gesture.seconds() : Math.min(age, gesture.seconds());
        Map<String, ModelPart> parts = parts(model);
        Vector3f value = new Vector3f();
        for (Map.Entry<String, EntityGesture.Track> track : gesture.parts().entrySet()) {
            ModelPart part = parts.get(track.getKey());
            if (part == null) {
                continue;
            }
            posed.putIfAbsent(part, part.storePose());
            if (!track.getValue().rotate().isEmpty()) {
                EntityGesture.sample(track.getValue().rotate(), at, value).mul(weight * Mth.DEG_TO_RAD);
                part.xRot += value.x;
                part.yRot += value.y;
                part.zRot += value.z;
            }
            if (!track.getValue().move().isEmpty()) {
                EntityGesture.sample(track.getValue().move(), at, value).mul(weight);
                part.x += value.x;
                part.y -= value.y;
                part.z += value.z;
            }
        }
    }

    /** After a model posed by {@link #pose} is drawn (or its layers were handed over): its parts as they were. */
    public void endPose() {
        if (!posed.isEmpty()) {
            posed.forEach(ModelPart::loadPose);
            posed.clear();
        }
    }

    /** The parts of {@code model} by name: those it keeps in its fields and all under them. */
    private Map<String, ModelPart> parts(Model<?> model) {
        Map<String, ModelPart> parts = modelParts.get(model);
        if (parts != null) {
            return parts;
        }
        parts = new HashMap<>();
        List<ModelPart> found = new ArrayList<>();
        for (Class<?> type = model.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !ModelPart.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(model);
                    if (value instanceof ModelPart part) {
                        found.add(part);
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // A field this runtime keeps closed: its part is not one a gesture can find.
                }
            }
        }
        for (ModelPart part : found) {
            collect(part, PART_NAMES.get(part), parts, 0);
        }
        modelParts.put(model, parts);
        return parts;
    }

    private static void collect(ModelPart part, String name, Map<String, ModelPart> parts, int depth) {
        if (depth > 8) {
            return;
        }
        if (name != null) {
            parts.putIfAbsent(name, part);
        }
        Map<String, ModelPart> children = ((com.pockyl.diegesis.mixin.client.ModelPartAccessor) (Object) part).diegesis$children();
        for (Map.Entry<String, ModelPart> child : children.entrySet()) {
            collect(child.getValue(), child.getKey(), parts, depth + 1);
        }
    }
}
