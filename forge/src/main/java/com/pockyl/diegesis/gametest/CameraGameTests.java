package com.pockyl.diegesis.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.scene.CameraParallax;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.OrbitKeys;
import com.pockyl.diegesis.api.scene.SlotBinding;
import com.pockyl.diegesis.impl.client.focus.CameraSwing;

/** The camera round its subject: the parallax, the keys that swing it, and the ghosts of hidden slots, as scene files name them. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CameraGameTests {
    private static final float CLOSE = 1.0E-3F;

    private CameraGameTests() {
    }

    private static <T> DataResult<T> parse(Codec<T> codec, String json) {
        return codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    @GameTest(template = "empty")
    public static void theParallaxAndThePitchKeysParse(GameTestHelper helper) {
        helper.assertTrue(parse(CameraRig.CODEC, "{}").getOrThrow(false, s -> { }).parallax().isEmpty(), "the camera keeps still by default");
        CameraRig rig = parse(CameraRig.CODEC, "{\"parallax\": {\"yaw\": 7}, \"orbit\": {\"keys\": {\"pitch\": 45}}}").getOrThrow(false, s -> { });
        helper.assertTrue(rig.parallax().orElseThrow().equals(new CameraParallax(7.0F, CameraParallax.DEFAULT.pitch(),
                CameraParallax.DEFAULT.glide())), "its own yaw, the rest by default");
        helper.assertTrue(rig.forHeld().parallax().isPresent() && rig.withKeepWidth(1.0F).parallax().isPresent(), "kept by the copies");
        helper.assertTrue(rig.orbit().orElseThrow().cameraKeys().orElseThrow().pitch() == 45.0F && OrbitKeys.DEFAULT.pitch() == 0.0F,
                "the keys swing the camera only when asked");
        helper.assertTrue(parse(CameraRig.CODEC, "{\"parallax\": {\"yaw\": 90}}").error().isPresent(), "a lean, not a turn");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCameraSwingsRoundItsTarget(GameTestHelper helper) {
        Vector3f target = new Vector3f(8.0F, 10.0F, 8.0F);
        // In front of a block facing north the camera looks south: its right is the west.
        Vector3f right = new Vector3f(8.0F, 10.0F, -12.0F);
        CameraSwing.swing(right, target, 30.0F, 0.0F, 1.0F, -80.0F, 80.0F);
        helper.assertTrue(right.x < 8.0F - CLOSE && Math.abs(right.distance(target) - 20.0F) < CLOSE, "to its right, as far as before: " + right);
        Vector3f high = new Vector3f(8.0F, 10.0F, -12.0F);
        CameraSwing.swing(high, target, 0.0F, 70.0F, 0.5F, 5.0F, 55.0F);
        helper.assertTrue(Math.abs(CameraSwing.elevation(high, target) - 55.0F) < 0.01F && Math.abs(high.distance(target) - 10.0F) < CLOSE,
                "over it no further than it may, half as far: " + high);
        helper.assertTrue(CameraSwing.share(0.0, 400.0) == -1.0F && CameraSwing.share(200.0, 400.0) == 0.0F
                && CameraSwing.share(900.0, 400.0) == 1.0F && CameraSwing.share(5.0, 0.0) == 0.0F, "the cursor's share of the window");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aGhostStandsAsItsSlotOrAsAsked(GameTestHelper helper) {
        helper.assertTrue(ghost("upright", "") == SlotBinding.ItemDisplay.UPRIGHT, "standing where items stand");
        helper.assertTrue(ghost("hidden", "") == SlotBinding.ItemDisplay.FLAT, "lying in a hidden slot, as before");
        helper.assertTrue(ghost("hidden", ", \"ghost_display\": \"upright\"") == SlotBinding.ItemDisplay.UPRIGHT, "standing when asked");
        helper.succeed();
    }

    private static SlotBinding.ItemDisplay ghost(String display, String more) {
        return parse(SlotBinding.CODEC, "{\"slot\": \"left\", \"display\": \"" + display + "\"" + more + "}").getOrThrow(false, s -> { }).shownGhostDisplay();
    }
}
