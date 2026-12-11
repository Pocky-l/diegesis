package com.pockyl.diegesis.impl.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;

import com.pockyl.diegesis.api.client.motion.BedMotion;
import com.pockyl.diegesis.impl.client.body.BodyCompat;
import com.pockyl.diegesis.impl.client.render.ShaderShadows;

/**
 * Players on their way to bed and out of it ({@link BedMotion}). What is drawn is always the game's own pose moved by what is left
 * of the way, so at its end nothing is moved at all, whatever the game or another mod draws there. Game thread only.
 */
public final class Beds {
    private static final Beds INSTANCE = new Beds();
    /** How long (seconds) a body and a view go to bed and get up. */
    private static final float LIES_DOWN = 1.5F;
    private static final float GETS_UP = 1.2F;
    private static final float VIEW_DOWN = 1.6F;
    private static final float VIEW_UP = 1.0F;
    /** A player this far (blocks) from the bed was brought there or away by something else. */
    private static final double NEAR = 4.0;
    /** The share of the way a body sits down in, and the one it begins to lie back at. */
    private static final float SEATED = 0.56F;
    private static final float LEANS_BACK = 0.42F;
    /** How high (blocks) the hips go over the edge of the bed. */
    private static final float HOP = 0.1F;
    /** How high (blocks) the hips of the game's model are, and how far from where a player sleeps its feet are, less their eyes. */
    private static final float HIP = 12.0F / 16.0F * 0.9375F;
    private static final float FEET = 0.1F;
    /** How far (radians) the legs are lifted on a seat, and the arms go back as the body leans on them. */
    private static final float LEGS = 1.5F;
    private static final float ARMS = 0.55F;
    private static final float ARMS_OUT = 0.14F;
    /** How much quicker one who walks away at once gets up, for each block. */
    private static final float HURRIES = 2.5F;
    /** The share of the way down the view is on the pillow at, and how far (degrees) it looks up as the body lies back. */
    private static final float ON_PILLOW = 0.72F;
    private static final float LOOKS_UP = 24.0F;

    private final List<BiFunction<AbstractClientPlayer, BlockState, BedMotion>> rules = new ArrayList<>();
    private final Map<AbstractClientPlayer, Sleeper> sleepers = new HashMap<>();
    /** What was read of a player on their way for drawing: the model is moved and posed from that alone, later in the frame. */
    private final Map<Object, AbstractClientPlayer> read = new WeakHashMap<>();
    private ClientLevel level;

    /** Where the player's own eyes last were, seen through; null when they were not. */
    private View eyes;
    /** Where the point a camera from outside looks at last was, and how it was turned. */
    private View pivot;
    /** The own view's way: where it comes from, how long it has gone (seconds); no way at null. */
    private View from;
    private View pivotFrom;
    private float viewTime;
    private float viewSpeed = 1.0F;
    private boolean viewDown;

    private record View(Vec3 at, float yaw, float pitch) {
        View to(View other, float share) {
            return new View(at.lerp(other.at, share), yaw + Mth.wrapDegrees(other.yaw - yaw) * share, Mth.lerp(share, pitch, other.pitch));
        }

        double[] values() {
            return new double[] {pitch, yaw, at.x, at.y, at.z};
        }
    }

    private static final class Sleeper {
        boolean asleep;
        /** Where the player last stood, and how turned; null when they never were seen to. */
        Vec3 stand;
        float standYaw;
        /** How their head was turned and bowed then, degrees. */
        float headYaw;
        float headPitch;
        /** Where they last slept, and the bed's way from its foot to its head. */
        Vec3 bed;
        Direction head = Direction.NORTH;
        /** Where they got up to. */
        Vec3 rose;
        /** 0 on the feet, 1 in bed. */
        float way;
        /** How they go now; null when they do not. */
        BedMotion going;
        /** Whether the swing of an arm is not shown: the game stops it half way for as long as a player sleeps. */
        boolean still;

        Sleeper(boolean asleep) {
            this.asleep = asleep;
            way = asleep ? 1.0F : 0.0F;
        }
    }

    private Beds() {
    }

    public static Beds get() {
        return INSTANCE;
    }

    public void add(BiFunction<AbstractClientPlayer, BlockState, BedMotion> rule) {
        rules.add(rule);
    }

    // ------------------------------------------------------------------------------------------------ who goes where

    /** Once a frame, before anything of it is drawn. */
    void frame(float dt) {
        if (rules.isEmpty()) {
            return;
        }
        watch();
        for (Map.Entry<AbstractClientPlayer, Sleeper> each : sleepers.entrySet()) {
            Sleeper sleeper = each.getValue();
            if (sleeper.going == null) {
                continue;
            }
            float step = dt * sleeper.going.speed();
            if (sleeper.asleep) {
                sleeper.way += step / LIES_DOWN;
            } else {
                double gone = sleeper.rose == null ? 0.0 : Math.min(each.getKey().position().distanceTo(sleeper.rose), 1.5);
                sleeper.way -= step / GETS_UP * (1.0F + HURRIES * (float) gone);
            }
            if (sleeper.way <= 0.0F || sleeper.way >= 1.0F) {
                sleeper.way = sleeper.asleep ? 1.0F : 0.0F;
                sleeper.going = null;
                sleeper.still &= sleeper.asleep;
            }
        }
        if (from != null || pivotFrom != null) {
            viewTime += dt * viewSpeed / (viewDown ? VIEW_DOWN : VIEW_UP);
            if (viewTime >= 1.0F) {
                from = null;
                pivotFrom = null;
            }
        }
    }

    /** Looks who has gone to bed or got up since it last did. */
    private void watch() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != level) {
            level = minecraft.level;
            sleepers.clear();
            read.clear();
            eyes = null;
            pivot = null;
            from = null;
            pivotFrom = null;
        }
        if (level == null) {
            return;
        }
        sleepers.keySet().removeIf(Entity::isRemoved);
        float partialTick = Motions.partialTick();
        for (AbstractClientPlayer player : level.players()) {
            boolean asleep = player.isSleeping();
            if (asleep != player.hasPose(Pose.SLEEPING)) {
                // Half of the news is here.
                continue;
            }
            Sleeper sleeper = sleepers.computeIfAbsent(player, one -> new Sleeper(asleep));
            Direction head = asleep ? player.getBedOrientation() : null;
            boolean stands = !asleep && !player.isPassenger() && !player.isDeadOrDying() && !player.isFallFlying()
                    && (player.hasPose(Pose.STANDING) || player.hasPose(Pose.CROUCHING));
            if (!stands && head == null) {
                sleeper.asleep = asleep;
                sleeper.way = asleep ? 1.0F : 0.0F;
                sleeper.going = null;
                sleeper.still = false;
                sleeper.stand = null;
                sleeper.bed = null;
                continue;
            }
            if (asleep) {
                boolean now = !sleeper.asleep;
                Vec3 stood = sleeper.stand;
                sleeper.asleep = true;
                sleeper.bed = player.position();
                sleeper.head = head;
                if (now) {
                    set(player, sleeper, stood);
                }
            } else {
                boolean now = sleeper.asleep;
                Vec3 slept = sleeper.bed;
                sleeper.asleep = false;
                if (now) {
                    sleeper.rose = player.position();
                    set(player, sleeper, slept);
                }
                sleeper.stand = player.getPosition(partialTick);
                sleeper.standYaw = yaw(player, partialTick);
                if (sleeper.going == null) {
                    sleeper.headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot) - sleeper.standYaw);
                    sleeper.headPitch = player.getViewXRot(partialTick);
                }
            }
        }
    }

    /** Sends a player on the way to where they are now, from {@code before}. */
    private void set(AbstractClientPlayer player, Sleeper sleeper, Vec3 before) {
        BedMotion motion = null;
        if (before != null && before.distanceToSqr(player.position()) < NEAR * NEAR) {
            BlockPos bed = sleeper.bed == null ? player.blockPosition() : BlockPos.containing(sleeper.bed);
            BlockState state = level.getBlockState(bed);
            for (var rule : rules) {
                motion = rule.apply(player, state);
                if (motion != null) {
                    break;
                }
            }
        }
        sleeper.going = motion != null && motion.model() && !(motion.givesWay() && BodyCompat.playsAnimation(player)) ? motion : null;
        sleeper.still = sleeper.going != null;
        if (sleeper.going == null) {
            sleeper.way = sleeper.asleep ? 1.0F : 0.0F;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (player == minecraft.player) {
            from = null;
            pivotFrom = null;
            if (motion != null && motion.view() && minecraft.getCameraEntity() == player) {
                viewTime = 0.0F;
                viewSpeed = motion.speed();
                viewDown = sleeper.asleep;
                Vec3 to = sleeper.asleep ? player.position().add(0.0, 0.5, 0.0) : player.getEyePosition();
                from = eyes != null && isClear(player, eyes.at(), to) ? eyes : null;
                pivotFrom = pivot != null && eyes == null ? pivot : null;
            }
        }
    }

    /** Whether nothing is between two points: the view does not go through a wall. */
    private boolean isClear(AbstractClientPlayer player, Vec3 one, Vec3 other) {
        return one.distanceToSqr(other) < NEAR * NEAR && level.clip(new ClipContext(one, other, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    private static float yaw(AbstractClientPlayer player, float partialTick) {
        return Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
    }

    // ------------------------------------------------------------------------------------------------ the own view

    /** Softer than a smoothstep: it sets off and arrives without a push. */
    private static float soft(float share) {
        float t = Mth.clamp(share, 0.0F, 1.0F);
        return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
    }

    private static float soft(float begin, float end, float share) {
        return soft((share - begin) / (end - begin));
    }

    /**
     * The point a camera looks at from outside, as the game has it, and how it is turned: where it is instead on the way (pitch and
     * yaw, x, y, z). Before the camera is moved back from it, so that stops at walls as ever.
     */
    public double[] pivot(Entity entity, Vec3 point, float yaw, float pitch, boolean detached) {
        if (rules.isEmpty() || entity != Minecraft.getInstance().player) {
            return null;
        }
        watch();
        View moved = detached && pivotFrom != null ? pivotFrom.to(new View(point, yaw, pitch), soft(viewTime)) : null;
        if (detached) {
            eyes = null;
            from = null;
        } else {
            pivotFrom = null;
        }
        pivot = moved == null ? new View(point, yaw, pitch) : moved;
        return moved == null ? null : moved.values();
    }

    /** Where the player's own eyes are on the way: pitch and yaw (degrees), x, y, z; null when they are where the game has them. */
    public double[] view(Entity entity, Vec3 at, float yaw, float pitch, boolean detached) {
        if (rules.isEmpty() || entity != Minecraft.getInstance().player || detached) {
            return null;
        }
        if (from == null) {
            eyes = new View(at, yaw, pitch);
            return null;
        }
        eyes = from.to(new View(at, yaw, pitch), soft(viewDown ? viewTime / ON_PILLOW : viewTime));
        if (viewDown) {
            float up = LOOKS_UP * soft(0.25F, ON_PILLOW, viewTime) * (1.0F - soft(ON_PILLOW, 1.0F, viewTime));
            eyes = new View(eyes.at(), eyes.yaw(), eyes.pitch() - up);
        }
        return eyes.values();
    }

    /** Whether the own body, which the game draws in bed, is not yet to be seen: the eyes are not where it is. */
    boolean hides(Entity entity) {
        return from != null && viewDown && viewTime < ON_PILLOW && entity == Minecraft.getInstance().player && !ShaderShadows.isDrawing();
    }

    // ------------------------------------------------------------------------------------------------ the body

    /** After the game read {@code entity} into {@code state}. */
    void extracted(Entity entity, Object state) {
        if (!sleepers.isEmpty() && entity instanceof AbstractClientPlayer player && drawn(player) != null) {
            read.put(state, player);
        }
    }

    /** The way of the player's model that is drawn now; null when it has none. */
    private Sleeper drawn(AbstractClientPlayer player) {
        Sleeper sleeper = sleepers.get(player);
        boolean asleep = player.hasPose(Pose.SLEEPING);
        return sleeper == null || sleeper.going == null || sleeper.asleep != asleep || PlayingMotion.firstPerson(player)
                || sleeper.bed == null || sleeper.stand == null ? null : sleeper;
    }

    /** Whether the arms of {@code entity} show no swing of the game's. */
    boolean stills(Entity entity) {
        Sleeper sleeper = sleepers.isEmpty() ? null : sleepers.get(entity);
        return sleeper != null && sleeper.still;
    }

    private static float seated(float way) {
        return soft(way / SEATED);
    }

    private static float back(float way) {
        return soft(LEANS_BACK, 1.0F, way);
    }

    /** Moves the model read into {@code state}, which the game is about to draw where it is, to where it is on its way. */
    public void lay(Object state, PoseStack pose) {
        AbstractClientPlayer player = read.isEmpty() ? null : read.get(state);
        Sleeper sleeper = player == null ? null : drawn(player);
        if (sleeper == null) {
            return;
        }
        float partialTick = Motions.partialTick();
        float hip = HIP * player.getScale();
        Vec3 at = player.getPosition(partialTick);
        Vec3 stand = (sleeper.asleep ? sleeper.stand : at).subtract(at).add(0.0, hip, 0.0);
        float standYaw = sleeper.asleep ? sleeper.standYaw : yaw(player, partialTick);
        // As the game lays a sleeper: the feet so far from where they sleep to the bed's foot.
        double hips = player.getEyeHeight(Pose.STANDING) - FEET - hip;
        Vec3 bed = (sleeper.asleep ? at : sleeper.bed).subtract(at).subtract(Vec3.atLowerCornerOf(sleeper.head.getUnitVec3i()).scale(hips));
        float bedYaw = sleeper.head.getOpposite().toYRot();
        float seated = seated(sleeper.way);
        Vec3 now = stand.lerp(bed, seated).add(0.0, HOP * Mth.sin(seated * Mth.PI), 0.0);
        Matrix4f moved = placed(now, standYaw + Mth.wrapDegrees(bedYaw - standYaw) * seated, back(sleeper.way), hip);
        moved.mul((sleeper.asleep ? placed(bed, bedYaw, 1.0F, hip) : placed(stand, standYaw, 0.0F, hip)).invert());
        pose.mulPose(moved);
    }

    /** A model whose hips are there, turned by {@code yaw} and lying {@code back}, 0 upright to 1 flat. */
    private static Matrix4f placed(Vec3 hips, float yaw, float back, float hip) {
        return new Matrix4f().translate((float) hips.x, (float) hips.y, (float) hips.z)
                .rotateY((180.0F - yaw) * Mth.DEG_TO_RAD)
                .rotateX(back * Mth.HALF_PI)
                .translate(0.0F, -hip, 0.0F);
    }

    /** Lays the sitter's legs and arms over the pose of a model read into {@code state}. */
    void pose(HumanoidModel<?> model, Object state) {
        AbstractClientPlayer player = read.isEmpty() ? null : read.get(state);
        Sleeper sleeper = player == null ? null : drawn(player);
        if (sleeper == null) {
            return;
        }
        float back = back(sleeper.way);
        // The head comes from how it was: the game has a sleeper look straight ahead at once.
        float look = soft(sleeper.way / SEATED);
        if (sleeper.asleep) {
            model.head.xRot = Mth.lerp(look, sleeper.headPitch * Mth.DEG_TO_RAD, model.head.xRot);
            model.head.yRot = Mth.lerp(look, sleeper.headYaw * Mth.DEG_TO_RAD, model.head.yRot);
        }
        // The legs are up before the body is over the bed, and until it is off it.
        float legs = soft(sleeper.way / SEATED * (sleeper.asleep ? 1.25F : 1.7F)) * (1.0F - back);
        fold(model.rightLeg, legs);
        fold(model.leftLeg, legs);
        float lean = Mth.sin(back * Mth.PI);
        model.rightArm.xRot += ARMS * lean;
        model.leftArm.xRot += ARMS * lean;
        model.rightArm.zRot += ARMS_OUT * lean;
        model.leftArm.zRot -= ARMS_OUT * lean;
    }

    private static void fold(ModelPart leg, float share) {
        leg.xRot = Mth.lerp(share, leg.xRot, -LEGS);
        leg.yRot *= 1.0F - share;
        leg.zRot *= 1.0F - share;
    }
}
