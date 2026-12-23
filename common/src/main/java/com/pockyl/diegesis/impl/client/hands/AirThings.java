package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.AirThing;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The things mods have hanging in the air for tracked hands ({@link AirThing}): asked once a frame, so that both eyes agree. */
public final class AirThings {
    private static final List<Named> THINGS = new CopyOnWriteArrayList<>();

    private static final class Named {
        private final ResourceLocation id;
        private final AirThing thing;
        private boolean shown;
        /** It threw: told of once and not asked any more. */
        private boolean failed;

        private Named(ResourceLocation id, AirThing thing) {
            this.id = id;
            this.thing = thing;
        }

        private void run(Runnable work) {
            try {
                work.run();
            } catch (RuntimeException e) {
                failed = true;
                shown = false;
                DiegesisMod.LOGGER.error("Thing in the air {} failed and is not used any more", id, e);
            }
        }
    }

    private AirThings() {
    }

    public static synchronized void register(ResourceLocation id, AirThing thing) {
        if (THINGS.stream().anyMatch(named -> named.id.equals(id))) {
            throw new IllegalStateException("Thing in the air " + id + " is registered twice");
        }
        THINGS.add(new Named(id, thing));
    }

    /** Once a frame, before any eye is drawn. */
    static void frame(float partialTick) {
        for (Named named : THINGS) {
            if (!named.failed) {
                named.run(() -> {
                    named.shown = named.thing.isShown();
                    if (named.shown) {
                        named.thing.frame(partialTick);
                    }
                });
            }
        }
    }

    /** Whether there is anything to draw this frame. */
    public static boolean isAny() {
        for (Named named : THINGS) {
            if (named.shown) {
                return true;
            }
        }
        return false;
    }

    /** Draws them for one eye; the pose stack is the level's (camera at the origin). */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        for (Named named : THINGS) {
            if (named.shown) {
                PoseStack own = new PoseStack();
                own.last().pose().set(poseStack.last().pose());
                own.last().normal().set(poseStack.last().normal());
                named.run(() -> named.thing.draw(own, camera, buffers, partialTick));
            }
        }
    }
}
