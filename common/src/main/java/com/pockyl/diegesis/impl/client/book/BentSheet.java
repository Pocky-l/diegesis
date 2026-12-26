package com.pockyl.diegesis.impl.client.book;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A page bent as it goes over. What is drawn on it stays flat in units of the page; every corner on its way to the game's buffer is
 * laid on the bent sheet. The sheet's angle changes evenly from the fold to the outer edge, an arc of a circle, so where a point
 * lies has an answer without steps: both ends between the two open pages, the whole sheet is, and never sinks into one.
 */
public final class BentSheet {
    /** Pieces of a page wider than this many units show their corners when bent. */
    public static final float STRIP = 6.0F;
    /** An arc this flat is a straight line. */
    private static final float FLAT = 1.0E-3F;
    /** How bright the sheet is where it stands upright; lying it has all its light. */
    private static final float UPRIGHT_LIGHT = 0.74F;

    private final float width;
    private final float height;
    private float root;
    private float tip;
    private float corner;

    public BentSheet(float width, float height) {
        this.width = width;
        this.height = height;
    }

    /**
     * Angles as the book turns its right page: about the fold, 0 lying to the right, a quarter turn back upright, half a turn back
     * lying to the left.
     *
     * @param newRoot   at the fold
     * @param newTip    at the outer edge
     * @param newCorner how much further the outer edge has gone at the foot of the page than at its head
     */
    public void turn(float newRoot, float newTip, float newCorner) {
        root = newRoot;
        tip = newTip;
        corner = newCorner;
    }

    /** One face of the sheet to draw on: the right page's, or the {@code left} page's on its back. */
    public Face face(PoseStack.Pose book, MultiBufferSource buffers, boolean left, float unit, float halfHeight) {
        return new Face(book, buffers, left, unit, halfHeight);
    }

    /** Buffers that take corners in units of the page, right and down from its top left corner and up off the paper. */
    public final class Face implements MultiBufferSource {
        private final Matrix4f book;
        private final PoseStack pose = new PoseStack();
        private final MultiBufferSource buffers;
        private final boolean left;
        private final float unit;
        private final float halfHeight;

        private Face(PoseStack.Pose book, MultiBufferSource buffers, boolean left, float unit, float halfHeight) {
            this.book = new Matrix4f(book.pose());
            this.buffers = buffers;
            this.left = left;
            this.unit = unit;
            this.halfHeight = halfHeight;
            pose.last().normal().set(book.normal());
        }

        /** The pose to draw with: the page itself. */
        public PoseStack pose() {
            return pose;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            return new Corners(buffers.getBuffer(type));
        }

        /** Where a point of the page is on the bent sheet, pixels of the book; returns the sheet's angle there. */
        private float lay(float x, float y, float lift, Vector3f to) {
            float out = left ? width - x : x;
            float edge = Mth.lerp(Mth.clamp(y / height, 0.0F, 1.0F), tip - corner / 2.0F, tip + corner / 2.0F);
            float low = Math.min(root, tip);
            float high = Math.max(root, tip);
            float bend = (Mth.clamp(edge, low, high) - root) / width;
            float angle = root + bend * out;
            float along;
            float up;
            if (Math.abs(bend * out) < FLAT) {
                along = out * Mth.cos(angle);
                up = out * Mth.sin(angle);
            } else {
                along = (float) ((Math.sin(angle) - Math.sin(root)) / bend);
                up = (float) ((Math.cos(root) - Math.cos(angle)) / bend);
            }
            float off = left ? -lift : lift;
            to.set((-along - off * Mth.sin(angle)) * unit, (-up + off * Mth.cos(angle)) * unit, halfHeight - y * unit);
            return angle;
        }

        private final class Corners implements VertexConsumer {
            private final VertexConsumer buffer;
            private final Vector3f at = new Vector3f();
            private float light = 1.0F;

            private Corners(VertexConsumer buffer) {
                this.buffer = buffer;
            }

            @Override
            public VertexConsumer vertex(double x, double y, double z) {
                float angle = lay((float) x, (float) y, (float) z, at);
                light = Mth.lerp(Math.abs(Mth.cos(angle)), UPRIGHT_LIGHT, 1.0F);
                book.transformPosition(at);
                buffer.vertex(at.x, at.y, at.z);
                return this;
            }

            @Override
            public VertexConsumer color(int red, int green, int blue, int alpha) {
                buffer.color((int) (red * light), (int) (green * light), (int) (blue * light), alpha);
                return this;
            }

            @Override
            public VertexConsumer uv(float u, float v) {
                buffer.uv(u, v);
                return this;
            }

            @Override
            public VertexConsumer overlayCoords(int u, int v) {
                buffer.overlayCoords(u, v);
                return this;
            }

            @Override
            public VertexConsumer uv2(int u, int v) {
                buffer.uv2(u, v);
                return this;
            }

            @Override
            public VertexConsumer normal(float x, float y, float z) {
                buffer.normal(x, y, z);
                return this;
            }

            @Override
            public void endVertex() {
                buffer.endVertex();
            }

            @Override
            public void defaultColor(int red, int green, int blue, int alpha) {
                buffer.defaultColor(red, green, blue, alpha);
            }

            @Override
            public void unsetDefaultColor() {
                buffer.unsetDefaultColor();
            }
        }
    }
}
