package com.pockyl.diegesis.impl.client.motion;

import com.pockyl.diegesis.impl.Clamp;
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
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;

import com.pockyl.diegesis.api.client.motion.BedMotion;
import com.pockyl.diegesis.impl.client.body.OtherAnimations;
import com.pockyl.diegesis.impl.client.render.ShaderShadows;

/**
 * Players on their way to bed and out of it ({@link BedMotion}). What is drawn is always the game's own pose moved by what is left
 * of the way, so at its end nothing is moved at all, whatever the game or another mod draws there. Game thread only.
 *
 * <p>Into bed: the player steps to the side of the bed they came from, sits down on its edge with their back to it, swings the legs
 * up onto it while turning and lies back onto the pillow. Out of it: they sit up first, swing the legs off the same side and stand up
 * leaning forward. The own view is the eyes of that body all the way, so the first person and the third agree.
 */
public final class Beds {
    private static final Beds INSTANCE = new Beds();
    /** How long (seconds) a body goes to bed and gets up. */
    private static final float LIES_DOWN = 1.8F;
    private static final float GETS_UP = 1.4F;
    /** A player this far (blocks) from the bed was brought there or away by something else. */
    private static final double NEAR = 4.0;
    /** How high (blocks) the hips of the game's model are, and how far from where a player sleeps its feet are, less their eyes. */
    private static final float HIP = 12.0F / 16.0F * 0.9375F;
    private static final float FEET = 0.1F;
    /** How far (blocks) from the bed's middle line a sitter's hips are on its edge. */
    private static final float EDGE = 0.3F;
    /** How far (radians) the legs hang forward from a seat on the edge: the feet go towards the floor. */
    private static final float DANGLE = 1.05F;
    /** How far (radians) the body bends forward as it sits down and as it stands up. */
    private static final float SIT_LEAN = 0.2F;
    private static final float RISE_LEAN = 0.38F;
    /** How far (radians) the arms go back to take the weight as the body lies back or sits up, out to the sides, and forward. */
    private static final float ARMS = 0.6F;
    private static final float ARMS_OUT = 0.16F;
    private static final float ARMS_FORWARD = 0.4F;
    /** How much quicker one who walks away at once gets up, for each block. */
    private static final float HURRIES = 2.5F;
    /** How much of the body's lying back the eyes follow on the way down: they look up, never straight up. */
    private static final float HEAD_BACK = 0.5F;
    /** The shares of the way the own view leaves where the eyes were in, and goes into the game's own view in. */
    private static final float VIEW_LEAVES = 0.3F;
    private static final float VIEW_ARRIVES = 0.8F;
    /** The share of the way down from which the own body, lying where the game has it, may be seen. */
    private static final float SELF_SHOWN = 0.9F;

    private final List<BiFunction<AbstractClientPlayer, BlockState, BedMotion>> rules = new ArrayList<>();
    private final Map<AbstractClientPlayer, Sleeper> sleepers = new HashMap<>();
    /** What was read of a player on their way for drawing: the model is moved and posed from that alone, later in the frame. */
    private final Map<Object, AbstractClientPlayer> read = new WeakHashMap<>();
    private ClientLevel level;

    /** Where the player's own eyes last were, seen through; null when they were not. */
    private View eyes;
    /** Where the point a camera from outside looks at last was, and how it was turned. */
    private View pivot;
    /** Where the own view or the camera from outside set off from; null when it does not move. */
    private View from;
    private View pivotFrom;

    private record View(Vec3 at, float yaw, float pitch) {
        View to(View other, float share) {
            return new View(at.lerp(other.at, share), yaw + Mth.wrapDegrees(other.yaw - yaw) * share, Mth.lerp(share, pitch, other.pitch));
        }

        double[] values() {
            return new double[] {pitch, yaw, at.x, at.y, at.z};
        }
    }

    /**
     * One moment of the way: where the body is ({@code body}: a model with its feet at the origin, to where it stands now, relative to
     * the player's position), the move from the game's pose to it, the bend of the head, and the limbs.
     */
    private record Frame(Matrix4f body, Matrix4f moved, Matrix4f head, float legs, float legsHeld, float armsBack, float armsForward,
            float look) {
    }

    private static final class Sleeper {
        boolean asleep;
        /** Where the player last stood, and how turned; null when they never were seen to. */
        Vec3 stand;
        float standYaw;
        /** How their head was turned and bowed then, degrees. */
        float headYaw;
        float headPitch;
        /** Where they last slept, the bed's way from its foot to its head, and the side of it they sit on. */
        Vec3 bed;
        Direction head = Direction.NORTH;
        Direction side = Direction.EAST;
        /** Where they got up to. */
        Vec3 rose;
        /** 0 on the feet, 1 in bed. */
        float way;
        /** How they go now; null when they do not. */
        BedMotion going;
        /** Whether the model moves on the way (else only the own view does). */
        boolean body;
        /** Whether the swing of an arm is not shown: the game stops it half way for as long as a player sleeps. */
        boolean still;

        Sleeper(boolean asleep) {
            this.asleep = asleep;
            way = asleep ? 1.0F : 0.0F;
        }

        /** How far along the way they are, 0 where it began to 1 where it ends. */
        float progress() {
            return asleep ? way : 1.0F - way;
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
                sleeper.body = false;
                sleeper.still &= sleeper.asleep;
                if (each.getKey() == Minecraft.getInstance().player) {
                    from = null;
                    pivotFrom = null;
                }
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
                sleeper.body = false;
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
                    set(player, sleeper, stood, stood);
                }
            } else {
                boolean now = sleeper.asleep;
                Vec3 slept = sleeper.bed;
                sleeper.asleep = false;
                if (now) {
                    sleeper.rose = player.position();
                    set(player, sleeper, slept, sleeper.rose);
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

    /** Sends a player on the way to where they are now, from {@code before}; {@code stood} is where they are on their feet. */
    private void set(AbstractClientPlayer player, Sleeper sleeper, Vec3 before, Vec3 stood) {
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
        if (sleeper.bed != null && stood != null) {
            // The side of the bed they came from or got out to.
            Direction right = sleeper.head.getClockWise();
            Vec3 off = stood.subtract(sleeper.bed);
            sleeper.side = off.x * right.getStepX() + off.z * right.getStepZ() >= 0.0 ? right : right.getOpposite();
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean own = player == minecraft.player;
        // Giving way: another mod's model (or its animation) lies down its own way; another mod's view (Real Camera) follows the
        // head already.
        boolean body = motion != null && motion.model() && !(motion.givesWay() && OtherAnimations.takesFromBed(player));
        boolean view = motion != null && motion.view() && own && minecraft.getCameraEntity() == player
                && !(motion.givesWay() && OtherAnimations.movesOwnView());
        sleeper.going = body || view ? motion : null;
        sleeper.body = body;
        sleeper.still = body;
        if (sleeper.going == null) {
            sleeper.way = sleeper.asleep ? 1.0F : 0.0F;
        }
        if (own) {
            from = null;
            pivotFrom = null;
            if (view) {
                Vec3 to = sleeper.asleep ? player.position().add(0.0, 0.5, 0.0) : player.getEyePosition();
                from = eyes != null && isClear(player, eyes.at(), to) ? eyes : null;
                pivotFrom = pivot != null && eyes == null ? pivot : null;
                if (from == null && pivotFrom == null) {
                    // Nothing to go from that may be seen: the game's own jump.
                    sleeper.going = body ? motion : null;
                    if (!body) {
                        sleeper.way = sleeper.asleep ? 1.0F : 0.0F;
                    }
                }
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

    /** The own player's way while their view goes with it; null when it does not. */
    private Sleeper own() {
        Minecraft minecraft = Minecraft.getInstance();
        Sleeper sleeper = minecraft.player == null || sleepers.isEmpty() ? null : sleepers.get(minecraft.player);
        return sleeper == null || sleeper.going == null || sleeper.bed == null || sleeper.stand == null ? null : sleeper;
    }

    // ------------------------------------------------------------------------------------------------ the way

    /** Softer than a smoothstep: it sets off and arrives without a push. */
    private static float soft(float share) {
        float t = Clamp.clamp(share, 0.0F, 1.0F);
        return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
    }

    private static float soft(float begin, float end, float share) {
        return soft((share - begin) / (end - begin));
    }

    private static float turn(float from, float to, float share) {
        return from + Mth.wrapDegrees(to - from) * share;
    }

    private static float bump(float share) {
        return Mth.sin(share * Mth.PI);
    }

    /** Where {@code player}'s body is on its way now. */
    private static Frame frame(Sleeper sleeper, AbstractClientPlayer player, float partialTick) {
        float hip = HIP * player.getScale();
        Vec3 at = player.getPosition(partialTick);
        Vec3 stand = (sleeper.asleep ? sleeper.stand : at).subtract(at).add(0.0, hip, 0.0);
        float standYaw = sleeper.asleep ? sleeper.standYaw : yaw(player, partialTick);
        // As the game lays a sleeper: the feet so far from where they sleep to the bed's foot.
        double hips = player.getEyeHeight(Pose.STANDING) - FEET - hip;
        Vec3 bed = (sleeper.asleep ? at : sleeper.bed).subtract(at).subtract(Vec3.atLowerCornerOf(sleeper.head.getUnitVec3i()).scale(hips));
        float bedYaw = sleeper.head.getOpposite().toYRot();
        // On the edge, the back to the bed; the hips there are as high as a lying body's middle.
        Vec3 edge = bed.add(Vec3.atLowerCornerOf(sleeper.side.getUnitVec3i()).scale(EDGE));
        float edgeYaw = sleeper.side.toYRot();
        float share = sleeper.way;

        Vec3 now;
        float yaw;
        float back;
        float legs;
        float legsHeld;
        float armsBack;
        float armsForward;
        float look;
        float headBack;
        if (sleeper.asleep) {
            float walk = soft(0.0F, 0.35F, share);
            float sit = soft(0.12F, 0.45F, share);
            float swing = soft(0.4F, 0.85F, share);
            float lie = soft(0.5F, 0.96F, share);
            Vec3 flat = lerpFlat(lerpFlat(stand, edge, walk), bed, swing);
            now = new Vec3(flat.x, Mth.lerp(sit, stand.y, edge.y), flat.z);
            yaw = turn(turn(standYaw, edgeYaw, walk), bedYaw, swing);
            back = lie - SIT_LEAN * bump(sit) * (1.0F - lie);
            // Down from the seat towards the floor, then up along the bed; the lying back takes them with it.
            legs = (DANGLE * sit + (Mth.HALF_PI - DANGLE) * swing) * (1.0F - lie);
            legsHeld = soft(0.0F, 0.12F, share);
            armsBack = bump(lie);
            armsForward = bump(sit);
            look = soft(0.0F, 0.35F, share);
            // The eyes go up with the lying back, then to the feet, as the game has them in bed.
            headBack = Math.max(back, 0.0F) * HEAD_BACK * (1.0F - soft(0.78F, 1.0F, share));
        } else {
            float progress = 1.0F - share;
            float rise = soft(0.0F, 0.4F, progress);
            float swing = soft(0.28F, 0.65F, progress);
            float up = soft(0.6F, 1.0F, progress);
            Vec3 flat = lerpFlat(lerpFlat(bed, edge, swing), stand, up);
            now = new Vec3(flat.x, Mth.lerp(up, edge.y, stand.y), flat.z);
            yaw = turn(turn(bedYaw, edgeYaw, swing), standYaw, up);
            back = 1.0F - rise - RISE_LEAN * bump(up);
            legs = Mth.lerp(swing, Mth.HALF_PI, DANGLE) * (1.0F - up) * rise;
            legsHeld = 1.0F - soft(0.85F, 1.0F, progress);
            armsBack = 0.6F * bump(rise);
            armsForward = bump(up);
            // Getting up, the eyes look ahead, and come round to where the player looks as they stand.
            look = up;
            headBack = 0.0F;
        }
        Matrix4f body = placed(now, yaw, back, hip);
        Matrix4f moved = new Matrix4f(body).mul((sleeper.asleep ? placed(bed, bedYaw, 1.0F, hip) : placed(stand, standYaw, 0.0F, hip)).invert());
        Matrix4f head = placed(now, yaw, headBack, hip);
        return new Frame(body, moved, head, legs, legsHeld, armsBack, armsForward, look);
    }

    /** From {@code one} to {@code other} across, as high as {@code one}. */
    private static Vec3 lerpFlat(Vec3 one, Vec3 other, float share) {
        return new Vec3(Mth.lerp(share, one.x, other.x), one.y, Mth.lerp(share, one.z, other.z));
    }

    /** A model whose hips are there, turned by {@code yaw} and lying {@code back}, 0 upright to 1 flat, below 0 bent forward. */
    private static Matrix4f placed(Vec3 hips, float yaw, float back, float hip) {
        return new Matrix4f().translate((float) hips.x, (float) hips.y, (float) hips.z)
                .rotateY((180.0F - yaw) * Mth.DEG_TO_RAD)
                .rotateX(back * Mth.HALF_PI)
                .translate(0.0F, -hip, 0.0F);
    }

    // ------------------------------------------------------------------------------------------------ the own view

    /**
     * The point a camera looks at from outside, as the game has it, and how it is turned: where it is instead on the way (pitch and
     * yaw, x, y, z). Before the camera is moved back from it, so that stops at walls as ever.
     */
    public double[] pivot(Entity entity, Vec3 point, float yaw, float pitch, boolean detached) {
        if (rules.isEmpty() || entity != Minecraft.getInstance().player) {
            return null;
        }
        watch();
        Sleeper sleeper = own();
        View moved = detached && pivotFrom != null && sleeper != null ? pivotFrom.to(new View(point, yaw, pitch), soft(sleeper.progress())) : null;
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
        Sleeper sleeper = own();
        View game = new View(at, yaw, pitch);
        if (from == null || sleeper == null) {
            eyes = game;
            return null;
        }
        AbstractClientPlayer player = (AbstractClientPlayer) entity;
        float partialTick = Motions.partialTick();
        float progress = sleeper.progress();
        View path = eyesOf(sleeper, player, partialTick);
        eyes = from.to(path, soft(progress / VIEW_LEAVES)).to(game, soft(VIEW_ARRIVES, 1.0F, progress));
        return eyes.values();
    }

    /** Where the eyes of the body on its way are, and where they look. */
    private static View eyesOf(Sleeper sleeper, AbstractClientPlayer player, float partialTick) {
        Frame frame = frame(sleeper, player, partialTick);
        Vector3f eye = frame.body().transformPosition(new Vector3f(0.0F, player.getEyeHeight(Pose.STANDING), 0.0F));
        Vector3f ahead = frame.head().transformDirection(new Vector3f(0.0F, 0.0F, -1.0F)).normalize();
        float yaw = (float) (Mth.atan2(-ahead.x, ahead.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Math.asin(Clamp.clamp(ahead.y, -1.0F, 1.0F)) * Mth.RAD_TO_DEG);
        if (sleeper.asleep) {
            // The head comes round from where it looked.
            yaw += sleeper.headYaw * (1.0F - frame.look());
            pitch += sleeper.headPitch * (1.0F - frame.look());
        } else {
            yaw += Mth.wrapDegrees(player.getViewYRot(partialTick) - yaw(player, partialTick)) * frame.look();
            pitch += player.getViewXRot(partialTick) * frame.look();
        }
        return new View(player.getPosition(partialTick).add(eye.x, eye.y, eye.z), yaw, pitch);
    }

    /** Whether the own body, which the game draws in bed, is not yet to be seen: the eyes are not where it is. */
    boolean hides(Entity entity) {
        Sleeper sleeper = from == null || entity != Minecraft.getInstance().player ? null : own();
        return sleeper != null && sleeper.asleep && sleeper.way < SELF_SHOWN && !ShaderShadows.isDrawing();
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
        return sleeper == null || sleeper.going == null || !sleeper.body || sleeper.asleep != asleep || PlayingMotion.firstPerson(player)
                || sleeper.bed == null || sleeper.stand == null ? null : sleeper;
    }

    /** Whether the arms of {@code entity} show no swing of the game's. */
    boolean stills(Entity entity) {
        Sleeper sleeper = sleepers.isEmpty() ? null : sleepers.get(entity);
        return sleeper != null && sleeper.still;
    }

    /** Moves the model read into {@code state}, which the game is about to draw where it is, to where it is on its way. */
    public void lay(Object state, PoseStack pose) {
        AbstractClientPlayer player = read.isEmpty() ? null : read.get(state);
        Sleeper sleeper = player == null ? null : drawn(player);
        if (sleeper == null) {
            return;
        }
        pose.mulPose(frame(sleeper, player, Motions.partialTick()).moved());
    }

    /** Lays the sitter's legs and arms over the pose of a model read into {@code state}. */
    void pose(HumanoidModel<?> model, Object state) {
        AbstractClientPlayer player = read.isEmpty() ? null : read.get(state);
        Sleeper sleeper = player == null ? null : drawn(player);
        if (sleeper == null) {
            return;
        }
        Frame frame = frame(sleeper, player, Motions.partialTick());
        if (sleeper.asleep) {
            // The head comes from how it was: the game has a sleeper look straight ahead at once.
            model.head.xRot = Mth.lerp(frame.look(), sleeper.headPitch * Mth.DEG_TO_RAD, model.head.xRot);
            model.head.yRot = Mth.lerp(frame.look(), sleeper.headYaw * Mth.DEG_TO_RAD, model.head.yRot);
        }
        // Hat, sleeves and trousers are children of their parts here.
        fold(model.rightLeg, frame.legs(), frame.legsHeld(), 1.0F);
        fold(model.leftLeg, frame.legs(), frame.legsHeld(), -1.0F);
        model.rightArm.xRot += ARMS * frame.armsBack() - ARMS_FORWARD * frame.armsForward();
        model.leftArm.xRot += ARMS * frame.armsBack() - ARMS_FORWARD * frame.armsForward();
        model.rightArm.zRot += ARMS_OUT * frame.armsBack();
        model.leftArm.zRot -= ARMS_OUT * frame.armsBack();
    }

    /** Lays a leg {@code forward} (radians) from the body, a little apart from the other, over the game's swing by {@code held}. */
    private static void fold(ModelPart leg, float forward, float held, float side) {
        leg.xRot = Mth.lerp(held, leg.xRot, -forward);
        leg.yRot = Mth.lerp(held, leg.yRot, 0.0F);
        leg.zRot = Mth.lerp(held, leg.zRot, side * 0.05F * Math.min(forward, 1.0F));
    }
}
