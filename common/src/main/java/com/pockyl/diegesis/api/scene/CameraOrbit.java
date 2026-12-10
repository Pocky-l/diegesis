package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * Turning the subject in view, as in a 3D editor ({@link CameraRig#orbit()}): dragging with the left button where nothing in the
 * scene takes the press turns it, and the wheel, where nothing else takes it, brings it nearer or further. With {@code node} the
 * camera stays where it is and that node turns in the hands: about the screen's up and across axes through its own origin, freely
 * (a drag to the side turns its front to that side, a drag down tips its front down), and the wheel makes it bigger or smaller.
 * Without it the camera swings round the shot's target (sideways about the up axis, up and down over it) and the wheel brings it
 * nearer or further. Either glides after the hand and starts as the scene has it every time the station opens.
 *
 * @param node   the node that turns, its children with it; none: the camera turns round the target instead
 * @param yaw    (camera only) how far (degrees) the camera may swing sideways from the shot, {@code [min, max]}; a range of
 *               360 or more goes round without end
 * @param pitch  (camera only) the lowest and highest the camera may look from, degrees above the target's level
 *               ({@code [-80, 80]}): never straight over or under it
 * @param zoom   the nearest and furthest the camera may be, as a share of the shot's own distance to the target; a turned node
 *               is as much bigger or smaller (0.5: twice its size)
 * @param speed  degrees the camera or the node turns for a drag over the window's whole height
 * @param step   how much one notch of the wheel brings the camera nearer: 0.15 is 15% of its distance
 * @param glide  how quickly the turn follows the hand, per second; higher is stiffer
 * @param keys   (camera only) the movement keys walk the camera round and up and down ({@link OrbitKeys}); none: they do what
 *               they did before (neighbours, glances, the drawer's edges)
 */
public record CameraOrbit(java.util.Optional<String> node, float[] yaw, float[] pitch, float[] zoom, float speed, float step,
        float glide, java.util.Optional<OrbitKeys> keys) {
    public static final CameraOrbit DEFAULT = new CameraOrbit(java.util.Optional.empty(), new float[] {-180.0F, 180.0F},
            new float[] {-75.0F, 80.0F}, new float[] {0.55F, 1.8F}, 240.0F, 0.15F, 16.0F, java.util.Optional.empty());

    public static final Codec<CameraOrbit> CODEC = StrictCodecs.<CameraOrbit>record(instance -> instance.group(
            StrictCodecs.optional(Codec.STRING, "node").forGetter(CameraOrbit::node),
            StrictCodecs.optional(StrictCodecs.RANGE, "yaw", DEFAULT.yaw).forGetter(CameraOrbit::yaw),
            StrictCodecs.optional(StrictCodecs.RANGE, "pitch", DEFAULT.pitch).forGetter(CameraOrbit::pitch),
            StrictCodecs.optional(StrictCodecs.RANGE, "zoom", DEFAULT.zoom).forGetter(CameraOrbit::zoom),
            StrictCodecs.optional(Codec.floatRange(1.0F, 2000.0F), "speed", DEFAULT.speed).forGetter(CameraOrbit::speed),
            StrictCodecs.optional(Codec.floatRange(0.0F, 0.9F), "step", DEFAULT.step).forGetter(CameraOrbit::step),
            StrictCodecs.optional(Codec.floatRange(1.0F, 100.0F), "glide", DEFAULT.glide).forGetter(CameraOrbit::glide),
            StrictCodecs.optional(OrbitKeys.CODEC, "keys").forGetter(CameraOrbit::keys)
    ).apply(instance, CameraOrbit::new)).comapFlatMap(CameraOrbit::check, orbit -> orbit);

    public CameraOrbit {
        yaw = yaw.clone();
        pitch = pitch.clone();
        zoom = zoom.clone();
    }

    /** An orbit without keys, as before they came. */
    public CameraOrbit(java.util.Optional<String> node, float[] yaw, float[] pitch, float[] zoom, float speed, float step, float glide) {
        this(node, yaw, pitch, zoom, speed, step, glide, java.util.Optional.empty());
    }

    /** The keys that walk the camera round, when the camera (not a node) turns. */
    public java.util.Optional<OrbitKeys> cameraKeys() {
        return node.isPresent() ? java.util.Optional.empty() : keys;
    }

    /** Whether the camera goes round without end. */
    public boolean endless() {
        return yaw[1] - yaw[0] >= 360.0F;
    }

    private static DataResult<CameraOrbit> check(CameraOrbit orbit) {
        if (orbit.yaw[0] > orbit.yaw[1] || orbit.pitch[0] > orbit.pitch[1] || orbit.zoom[0] > orbit.zoom[1]) {
            return DataResult.error(() -> "orbit: each range is [min, max]");
        }
        if (orbit.pitch[0] < -89.0F || orbit.pitch[1] > 89.0F) {
            return DataResult.error(() -> "orbit: pitch stays within [-89, 89]");
        }
        if (orbit.zoom[0] <= 0.05F) {
            return DataResult.error(() -> "orbit: zoom starts above 0.05");
        }
        return DataResult.success(orbit);
    }
}
