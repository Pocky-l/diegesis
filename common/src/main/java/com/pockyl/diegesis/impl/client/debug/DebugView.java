package com.pockyl.diegesis.impl.client.debug;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pockyl.diegesis.api.client.SceneBuffers;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.InventoryLayout;
import com.pockyl.diegesis.api.scene.NodeDefinition;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * The debug view for scene authors: the hit box of everything that can be hit, coloured by what it does, with node
 * ids, the laid-out inventory slots, the work plane and the camera target. On while vanilla hit boxes are (F3+B), with
 * {@code /diegesis debug}, or from code.
 */
public final class DebugView {
    private static final float[] SLOT = {0.3F, 1.0F, 0.3F};
    private static final float[] OUTPUT = {1.0F, 0.9F, 0.2F};
    private static final float[] CONTROL = {1.0F, 0.55F, 0.1F};
    private static final float[] GRABBABLE = {0.2F, 0.9F, 1.0F};
    private static final float[] CLICKABLE = {1.0F, 1.0F, 1.0F};
    private static final float[] DECOR = {0.55F, 0.55F, 0.55F};
    private static final float[] INVENTORY = {0.35F, 0.5F, 1.0F};
    private static final float[] PLANE = {1.0F, 0.3F, 1.0F};
    private static final float[] HOVERED = {1.0F, 0.2F, 0.2F};
    /** Pixels per font pixel of the node id labels. */
    private static final float LABEL_SCALE = 0.0045F;

    private static boolean forced;

    private DebugView() {
    }

    public static boolean isOn() {
        return forced || Minecraft.getInstance().debugEntries.isCurrentlyEnabled(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES);
    }

    public static void set(boolean on) {
        forced = on;
    }

    /** Switches the view and says so in the action bar. */
    public static void toggle() {
        forced = !forced;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable(forced ? "diegesis.debug.on" : "diegesis.debug.off"), true);
        }
    }

    /**
     * Draws a station's debug lines; the pose stack is in the station's space (pixels).
     *
     * @param world the station-to-world matrix, for the labels
     */
    public static void render(ClientStation station, PoseStack poseStack, SceneBuffers buffers, Camera camera, PoseStack levelPose,
            Vec3 cameraPos) {
        SceneInstance scene = station.scene();
        // Lines first, labels after: they share the buffer source, and switching render types mid-box breaks a vertex.
        List<Runnable> labels = new ArrayList<>();
        NodeInstance hovered = FocusInput.get().hovered();
        for (NodeInstance node : scene.nodes()) {
            Box box = node.collider();
            if (box == null || !node.isVisible()) {
                continue;
            }
            float[] color = node == hovered ? HOVERED : colorOf(node.definition());
            poseStack.pushPose();
            multiply(poseStack, node.matrix());
            box(poseStack, buffers, box.from(), box.to(), color);
            poseStack.popPose();
            Vector3f top = node.matrix().transformPosition(new Vector3f((box.from().x() + box.to().x()) / 2.0F, box.to().y() + 0.6F,
                    (box.from().z() + box.to().z()) / 2.0F));
            Vec3 at = station.toWorld(top.x, top.y, top.z);
            labels.add(() -> label(node.id(), at, levelPose, buffers, camera, cameraPos, color));
        }
        InventoryLayout layout = scene.inventoryLayout();
        if (layout != null && FocusInput.get().isInventoryShown()) {
            float half = layout.spacing() / 2.0F;
            int hoveredSlot = FocusInput.get().hoveredInventorySlot();
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                poseStack.pushPose();
                multiply(poseStack, scene.inventorySlot(slot));
                box(poseStack, buffers, new Vector3f(-half, 0.0F, -half), new Vector3f(half, 0.6F, half),
                        slot == hoveredSlot ? HOVERED : INVENTORY);
                poseStack.popPose();
            }
        }
        float plane = scene.definition().workPlane();
        box(poseStack, buffers, new Vector3f(0.0F, plane, 0.0F), new Vector3f(16.0F, plane, 16.0F), PLANE);
        CameraRig rig = scene.definition().camera();
        Vector3fc target = rig.target();
        float r = 0.6F;
        box(poseStack, buffers, new Vector3f(target).sub(r, r, r), new Vector3f(target).add(r, r, r), HOVERED);
        hands(station, poseStack, buffers);
        labels.forEach(Runnable::run);
    }

    /** The tracked hands near the station: the palm, and a thin box as far as it reaches; red at a node, white when shut. */
    private static void hands(ClientStation station, PoseStack poseStack, SceneBuffers buffers) {
        Matrix4f toStation = new Matrix4f();
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            if (pose == null || station.isHeld() && station != com.pockyl.diegesis.impl.client.hands.HandsSession.heldStation() || !Hands.isNear(station, pose)) {
                continue;
            }
            Vector3f palm = Hands.palmAt(station, pose, toStation);
            Vector3f tip = toStation.transformDirection(pose.direction()).normalize().mul(Hands.reach()).add(palm);
            float[] color = Hands.isClosed(hand) ? CLICKABLE : Hands.at(hand) != null ? HOVERED : GRABBABLE;
            float r = 0.5F;
            box(poseStack, buffers, new Vector3f(palm).sub(r, r, r), new Vector3f(palm).add(r, r, r), color);
            r = 0.15F;
            box(poseStack, buffers, new Vector3f(tip).sub(r, r, r), new Vector3f(tip).add(r, r, r), color);
        }
    }

    private static float[] colorOf(NodeDefinition node) {
        if (node.slot().isPresent()) {
            return SLOT;
        }
        if (node.output().isPresent()) {
            return OUTPUT;
        }
        if (node.control().isPresent()) {
            return CONTROL;
        }
        if (node.grabbable().isPresent()) {
            return GRABBABLE;
        }
        return node.collider().isPresent() ? CLICKABLE : DECOR;
    }

    /** The twelve edges of a box, in lines (the game has no helper for it since Minecraft 26.x). */
    private static void box(PoseStack poseStack, SceneBuffers buffers, Vector3fc from, Vector3fc to, float[] color) {
        VertexConsumer lines = buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.lines());
        PoseStack.Pose pose = poseStack.last();
        float[] xs = {from.x(), to.x()};
        float[] ys = {from.y(), to.y()};
        float[] zs = {from.z(), to.z()};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                edge(lines, pose, xs[0], ys[a], zs[b], xs[1], ys[a], zs[b], color);
                edge(lines, pose, xs[a], ys[0], zs[b], xs[a], ys[1], zs[b], color);
                edge(lines, pose, xs[a], ys[b], zs[0], xs[a], ys[b], zs[1], color);
            }
        }
    }

    private static void edge(VertexConsumer lines, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1,
            float[] color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        lines.addVertex(pose, x0, y0, z0).setColor(color[0], color[1], color[2], 1.0F).setNormal(pose, dx, dy, dz).setLineWidth(1.0F);
        lines.addVertex(pose, x1, y1, z1).setColor(color[0], color[1], color[2], 1.0F).setNormal(pose, dx, dy, dz).setLineWidth(1.0F);
    }

    /** A node id facing the camera, like a name tag. */
    private static void label(String text, Vec3 at, PoseStack levelPose, SceneBuffers buffers, Camera camera, Vec3 cameraPos,
            float[] color) {
        Font font = Minecraft.getInstance().font;
        levelPose.pushPose();
        levelPose.translate(at.x - cameraPos.x, at.y - cameraPos.y, at.z - cameraPos.z);
        levelPose.mulPose(camera.rotation());
        float scale = LABEL_SCALE * (float) Math.max(1.0, cameraPos.distanceTo(at) * 0.5);
        levelPose.scale(-scale, -scale, scale);
        Matrix4f matrix = levelPose.last().pose();
        int rgb = (int) (color[0] * 255) << 16 | (int) (color[1] * 255) << 8 | (int) (color[2] * 255);
        com.pockyl.diegesis.impl.client.render.SceneDraw.text(buffers, text, -font.width(text) / 2.0F, 0.0F, 0xFF000000 | rgb, matrix,
                Font.DisplayMode.SEE_THROUGH, 0x80000000, LightTexture.FULL_BRIGHT);
        levelPose.popPose();
    }

    private static void multiply(PoseStack poseStack, Matrix4f matrix) {
        PoseStack.Pose last = poseStack.last();
        last.pose().mul(matrix);
        last.normal().mul(matrix.normalize3x3(new Matrix3f()));
    }
}
