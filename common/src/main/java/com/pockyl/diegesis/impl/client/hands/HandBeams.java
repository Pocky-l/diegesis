package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import com.pockyl.diegesis.impl.client.vr.VrSupport;

import java.util.function.Predicate;

/** The beam of a hand that points at a display ({@code api.client.HandBeam}): what stands in its way, and how it is drawn. */
public final class HandBeams {
    /** Sizes in metres of the player's: half the beam's width, how far before the hand it begins, the dot's radius. */
    private static final double HALF = 0.0016;
    private static final double AHEAD = 0.02;
    private static final double DOT = 0.006;
    private static final double DOT_PRESSED = 0.0045;
    /** The dot grows with the distance from the eyes past this many metres, so that it stays seen. */
    private static final double DOT_FROM = 0.8;
    /** The dot stands this far off the display to the eye, not to sink into one seen at a slant. */
    private static final double OFF = 0.006;
    private static final int DOT_CORNERS = 14;
    /** The beam is faint at the hand and strong at the display (ARGB). */
    private static final int AT_HAND = 0x3080D8FF;
    private static final int AT_END = 0xC0C8F0FF;
    private static final int PRESSED_AT_HAND = 0x7080D8FF;
    private static final int DOT_COLOR = 0xF0FFFFFF;
    private static final int DOT_PRESSED_COLOR = 0xFF70D0FF;
    private static final int RIM_COLOR = 0xB0103040;
    private static final double RIM = 1.45;
    /** What is hit this near the end is the display itself, blocks. */
    private static final double AT_THE_END = 0.02;

    private HandBeams() {
    }

    /** @param own the blocks that do not count: the display's own, whose glass may lie in a recess of it */
    public static boolean isClear(Vec3 from, Vec3 to, Predicate<BlockPos> own) {
        ClientLevel level = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        if (level == null || player == null) {
            return false;
        }
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceTo(to) > AT_THE_END && !own.test(hit.getBlockPos())) {
            return false;
        }
        for (Entity entity : level.getEntities(player, new AABB(from, to), entity -> entity.isPickable() && !entity.isSpectator()
                && entity != player.getVehicle() && !entity.hasPassenger(player))) {
            if (entity.getBoundingBox().contains(from) || entity.getBoundingBox().clip(from, to).isPresent()) {
                return false;
            }
        }
        return true;
    }

    public static void draw(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, Vec3 hand, Vec3 end, boolean pressed) {
        double scale = VrSupport.worldScale();
        Vec3 from = hand.subtract(camera);
        Vec3 to = end.subtract(camera);
        Vec3 along = to.subtract(from);
        double length = along.length();
        double far = to.length();
        if (length < 1.0e-4 || far < 1.0e-4) {
            return;
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.gui());
        Matrix4f pose = poseStack.last().pose();
        Vec3 toEye = to.scale(-1.0 / far);
        Vec3 stop = to.add(toEye.scale(Math.min(OFF * scale, far * 0.5)));
        Vec3 side = along.cross(from.add(to));
        if (length > AHEAD * scale && side.lengthSqr() > 1.0e-10) {
            // Looked right along it, the beam is only its dot.
            side = side.normalize().scale(HALF * scale);
            Vec3 start = from.add(along.scale(AHEAD * scale / length));
            quad(buffer, pose, start.subtract(side), start.add(side), stop.add(side), stop.subtract(side), pressed ? PRESSED_AT_HAND : AT_HAND, AT_END);
        }
        double radius = (pressed ? DOT_PRESSED : DOT) * scale * Math.max(1.0, far / (DOT_FROM * scale));
        disc(buffer, pose, stop, toEye, radius * RIM, RIM_COLOR);
        disc(buffer, pose, stop.add(toEye.scale(0.001 * scale)), toEye, radius, pressed ? DOT_PRESSED_COLOR : DOT_COLOR);
    }

    private static void disc(VertexConsumer buffer, Matrix4f pose, Vec3 middle, Vec3 toEye, double radius, int color) {
        Vec3 right = toEye.cross(Math.abs(toEye.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize().scale(radius);
        Vec3 up = right.cross(toEye).normalize().scale(radius);
        for (int i = 0; i < DOT_CORNERS; i += 2) {
            quad(buffer, pose, middle, corner(middle, right, up, i), corner(middle, right, up, i + 1), corner(middle, right, up, i + 2), color, color);
        }
    }

    private static Vec3 corner(Vec3 middle, Vec3 right, Vec3 up, int i) {
        double angle = Math.PI * 2.0 * i / DOT_CORNERS;
        return middle.add(right.scale(Math.cos(angle))).add(up.scale(Math.sin(angle)));
    }

    /** Seen from both sides: the first two corners in one colour, the others in the second. */
    private static void quad(VertexConsumer buffer, Matrix4f pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int second) {
        Vec3[] corners = {a, b, c, d};
        for (int turn = 0; turn < 2; turn++) {
            for (int i = 0; i < 4; i++) {
                int at = turn == 0 ? i : 3 - i;
                buffer.vertex(pose, (float) corners[at].x, (float) corners[at].y, (float) corners[at].z).color(at < 2 ? first : second).endVertex();
            }
        }
    }
}
