package com.pockyl.diegesis.impl.client.body;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.util.Mth;

import com.pockyl.diegesis.api.scene.player.PlayerGait;

/**
 * One way round a round station walked lively ({@code walk.lively}): a path that bends off the circle by its own amount, and a
 * pace that waits while the eyes find the thing, sets off softly, keeps the gait's speed, may stop half way for a look, and
 * slows down to stand exactly at the end. Angles in degrees round the station's middle, lengths in blocks.
 */
final class LivelyWay {
    /** How quickly (blocks a second, a second) it gets going and how quickly it slows down. */
    private static final float SETTING_OFF = 2.4F;
    private static final float SLOWING = 2.1F;
    /** Points along the path its length is measured at. */
    private static final int SAMPLES = 24;

    private float fromAngle;
    private float span;
    private float fromRadius;
    private float toRadius;
    private float bend;
    private float length;
    private final float[] along = new float[SAMPLES + 1];
    private float travelled;
    private float speed;
    private float top;
    private float waitLeft;
    private float pauseAt = -1.0F;
    private float pauseLeft;
    private PlayerGait gait = PlayerGait.WALK;

    /**
     * A new way from {@code fromAngle} over {@code span} degrees, from {@code fromRadius} to {@code toRadius} blocks out,
     * bending {@code bend} blocks off the straight change of radius at its middle (positive: outwards).
     */
    void plan(float fromAngle, float span, float fromRadius, float toRadius, float bend, PlayerGait gait, float top, float wait) {
        this.fromAngle = fromAngle;
        this.span = span;
        this.fromRadius = fromRadius;
        this.toRadius = toRadius;
        this.bend = bend;
        this.gait = gait;
        this.top = top;
        this.waitLeft = wait;
        this.travelled = 0.0F;
        this.pauseAt = -1.0F;
        this.pauseLeft = 0.0F;
        // Going on from a walk already under way, it keeps its pace: no stop between two ways.
        this.speed = Math.min(speed, top);
        float sum = 0.0F;
        along[0] = 0.0F;
        double lastX = x(0.0F);
        double lastZ = z(0.0F);
        for (int i = 1; i <= SAMPLES; i++) {
            float u = i / (float) SAMPLES;
            double x = x(u);
            double z = z(u);
            sum += (float) Math.hypot(x - lastX, z - lastZ);
            along[i] = sum;
            lastX = x;
            lastZ = z;
        }
        length = sum;
    }

    /** It stops at the way's middle for {@code seconds}, for a look. */
    void pauseHalfWay(float seconds) {
        pauseAt = length * 0.5F;
        pauseLeft = seconds;
    }

    /** Walks on for {@code dt} seconds; returns how far (blocks) it went. */
    float advance(float dt) {
        if (waitLeft > 0.0F) {
            waitLeft -= dt;
            return 0.0F;
        }
        float left = length - travelled;
        if (left <= 1.0e-4F) {
            travelled = length;
            speed = 0.0F;
            return 0.0F;
        }
        float stopAt = left;
        if (pauseAt >= 0.0F && travelled < pauseAt) {
            stopAt = pauseAt - travelled;
        } else if (pauseAt >= 0.0F && pauseLeft > 0.0F && travelled >= pauseAt - 1.0e-3F) {
            pauseLeft -= dt;
            speed = 0.0F;
            if (pauseLeft <= 0.0F) {
                pauseAt = -1.0F;
            }
            return 0.0F;
        }
        // Up to its pace softly, and down again in time to stand where it is to stand.
        float wanted = Math.min(top, (float) Math.sqrt(2.0F * SLOWING * Math.max(stopAt, 0.0F)) + 0.08F);
        speed = speed < wanted ? Math.min(wanted, speed + SETTING_OFF * dt) : Math.max(wanted, speed - SLOWING * 1.6F * dt);
        float step = Math.min(speed * dt, Math.min(left, stopAt + 1.0e-4F));
        travelled += step;
        return step;
    }

    boolean done() {
        return travelled >= length - 1.0e-4F && waitLeft <= 0.0F;
    }

    /** Whether it stands half way for a look now. */
    boolean pausing() {
        return pauseAt >= 0.0F && pauseLeft > 0.0F && travelled >= pauseAt - 1.0e-3F;
    }

    /** Whether its eyes are still finding the thing before it sets off. */
    boolean noticing() {
        return waitLeft > 0.0F;
    }

    /** How much of the way is behind it, 0 to 1. */
    float share() {
        return length <= 1.0e-4F ? 1.0F : Clamp.clamp(travelled / length, 0.0F, 1.0F);
    }

    float length() {
        return length;
    }

    float speed() {
        return speed;
    }

    float top() {
        return top;
    }

    PlayerGait gait() {
        return gait;
    }

    /** Degrees round the middle where it is now. */
    float angle() {
        return fromAngle + span * u();
    }

    /** Blocks from the middle where it is now. */
    float radius() {
        return radius(u());
    }

    private float u() {
        if (length <= 1.0e-4F) {
            return 1.0F;
        }
        for (int i = 1; i <= SAMPLES; i++) {
            if (along[i] >= travelled) {
                float piece = along[i] - along[i - 1];
                float into = piece <= 1.0e-6F ? 1.0F : (travelled - along[i - 1]) / piece;
                return (i - 1 + into) / SAMPLES;
            }
        }
        return 1.0F;
    }

    private float radius(float u) {
        float eased = u * u * (3.0F - 2.0F * u);
        return Mth.lerp(eased, fromRadius, toRadius) + bend * Mth.sin((float) Math.PI * u);
    }

    private double x(float u) {
        return Mth.cos((fromAngle + span * u) * Mth.DEG_TO_RAD) * radius(u);
    }

    private double z(float u) {
        return Mth.sin((fromAngle + span * u) * Mth.DEG_TO_RAD) * radius(u);
    }
}
