package com.pockyl.diegesis.impl.client.render;

import com.pockyl.diegesis.impl.Clamp;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.api.scene.CameraBackdrop;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;

/**
 * The world behind a shot darkened ({@code camera.backdrop}): one sheet as wide as the view on a plane square to it just behind
 * the shot's target, tested against the frame's depth without writing it, so only what lies further is shaded. Its shade is
 * {@code middle} in the middle of the screen and {@code edge} in the corners, soft in between, and comes with the camera.
 * <p>
 * Minecraft 26.x draws the level in passes the library cannot add a late one to, so the sheet is submitted with the scene as
 * the first of its blended layers: it shades the blocks and everything opaque, and the scene's see-through parts lie over it.
 * What the level draws blended after the scene (water, weather) is not shaded, unlike on 1.20.1 and 1.21.1. A held station comes
 * after the whole level ({@link SceneRenderer#submitHeld}).
 */
final class Backdrop {
    /** Blended, writing no depth, lit full: the game's translucent entity type on a white texture. */
    static final RenderType TYPE = DiegesisRenderTypes.ghostEntity(Identifier.fromNamespaceAndPath("diegesis", "textures/block/white.png"));
    /** Cells of the sheet across and down: enough for a soft round shade. */
    private static final int COLUMNS = 24;
    private static final int ROWS = 14;
    /** Where the shade starts to deepen towards the corners, as a share of the way out from the middle. */
    private static final float FALLOFF_FROM = 0.3F;
    /** The sheet reaches a little past the view's edges. */
    private static final float OVERSCAN = 1.05F;

    private Backdrop() {
    }

    /** Puts the sheet into {@code buffers} as {@link #TYPE}, in the level pose's space (relative to the camera, not turned). */
    static void submit(ClientStation station, CameraBackdrop backdrop, Matrix4f projection, Camera camera, SceneBuffers buffers) {
        float shown = FocusController.get().arrival();
        if (shown <= 0.0F || backdrop.middle() <= 0.0F && backdrop.edge() <= 0.0F) {
            return;
        }
        Vector3fc target = FocusController.get().rig().target();
        Vec3 middle = station.toWorld(target.x(), target.y(), target.z());
        Vec3 eye = camera.position();
        Vector3fc look = camera.forwardVector();
        double ahead = (middle.x - eye.x) * look.x() + (middle.y - eye.y) * look.y() + (middle.z - eye.z) * look.z();
        float distance = (float) Math.max(0.1, ahead + backdrop.behind() / 16.0);
        // Half the view's width and height at that distance, from the projection (x and y over -z in view space).
        float halfWide = distance / Math.abs(projection.m00()) * OVERSCAN;
        float halfHigh = distance / Math.abs(projection.m11()) * OVERSCAN;
        Quaternionf turn = new Quaternionf(camera.rotation());
        VertexConsumer consumer = buffers.getBuffer(TYPE);
        int red = backdrop.color() >> 16 & 0xFF;
        int green = backdrop.color() >> 8 & 0xFF;
        int blue = backdrop.color() & 0xFF;
        Vector3f normal = turn.transform(new Vector3f(0.0F, 0.0F, 1.0F));
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                // Counter-clockwise as seen from the camera.
                corner(consumer, turn, normal, column, row, distance, halfWide, halfHigh, backdrop, shown, red, green, blue);
                corner(consumer, turn, normal, column + 1, row, distance, halfWide, halfHigh, backdrop, shown, red, green, blue);
                corner(consumer, turn, normal, column + 1, row + 1, distance, halfWide, halfHigh, backdrop, shown, red, green, blue);
                corner(consumer, turn, normal, column, row + 1, distance, halfWide, halfHigh, backdrop, shown, red, green, blue);
            }
        }
    }

    private static void corner(VertexConsumer consumer, Quaternionf turn, Vector3f normal, int column, int row, float distance,
            float halfWide, float halfHigh, CameraBackdrop backdrop, float shown, int red, int green, int blue) {
        float x = column * 2.0F / COLUMNS - 1.0F;
        float y = row * 2.0F / ROWS - 1.0F;
        // 0 in the middle, 1 in the corners.
        float out = Clamp.clamp((float) Math.sqrt((x * x + y * y) / 2.0F), 0.0F, 1.0F);
        float t = Clamp.clamp((out - FALLOFF_FROM) / (1.0F - FALLOFF_FROM), 0.0F, 1.0F);
        t = t * t * (3.0F - 2.0F * t);
        float alpha = Mth.lerp(t, backdrop.middle(), backdrop.edge()) * shown;
        // View space (x right, y up, looking down -z), turned into the level's axes about the camera.
        Vector3f at = turn.transform(new Vector3f(x * halfWide, y * halfHigh, -distance));
        consumer.addVertex(at.x(), at.y(), at.z())
                .setColor(red, green, blue, Math.round(alpha * 255.0F))
                .setUv(0.5F, 0.5F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(normal.x(), normal.y(), normal.z());
    }
}
