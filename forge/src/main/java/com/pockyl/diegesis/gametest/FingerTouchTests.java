package com.pockyl.diegesis.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.FingerTouch;
import com.pockyl.diegesis.api.client.FingerTouch.Phase;
import com.pockyl.diegesis.api.scene.NodeDefinition;

/** A fingertip on a display ({@code api.client.FingerTouch}) by series of places, sixty a second, on a face one metre wide, 0.6 high. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FingerTouchTests {
    private static final double FRAME = 1.0 / 60.0;

    private FingerTouchTests() {
    }

    /** A finger led from place to place, writing down every phase it changes to. */
    private static final class Hand {
        private final FingerTouch touch = new FingerTouch(1.0F, 0.6F, 1.0F);
        private final StringBuilder told = new StringBuilder();
        private float across;
        private float down;
        private float before;
        private double time;
        private Phase last;

        private Hand(float across, float down, float before) {
            this.across = across;
            this.down = down;
            this.before = before;
            feed();
        }

        private void feed() {
            tell(touch.feed(across, down, before, time));
            time += FRAME;
        }

        private void tell(Phase phase) {
            if (phase != last) {
                told.append(told.isEmpty() ? "" : " ").append(phase).append(phase == Phase.UP && touch.isTap() ? "(tap)" : "");
            }
            last = phase;
        }

        private Hand to(float across, float down, float before, int frames) {
            float fromAcross = this.across;
            float fromDown = this.down;
            float fromBefore = this.before;
            for (int i = 1; i <= frames; i++) {
                float share = (float) i / frames;
                this.across = fromAcross + (across - fromAcross) * share;
                this.down = fromDown + (down - fromDown) * share;
                this.before = fromBefore + (before - fromBefore) * share;
                feed();
            }
            return this;
        }

        private String told() {
            String all = told.toString();
            told.setLength(0);
            return all;
        }
    }

    private static void is(GameTestHelper helper, String told, String expected, String what) {
        helper.assertTrue(told.equals(expected), what + ": " + told + " instead of " + expected);
    }

    @GameTest(template = "empty")
    public static void fingerTaps(GameTestHelper helper) {
        Hand hand = new Hand(0.5F, 0.3F, 0.2F).to(0.5F, 0.3F, -0.01F, 10).to(0.505F, 0.302F, 0.1F, 8);
        is(helper, hand.told(), "AWAY HOVER DOWN HOLD UP(tap) HOVER AWAY", "a tap");
        helper.assertTrue(Math.abs(hand.touch.startAcross() - 0.5F) < 0.001F && Math.abs(hand.touch.startDown() - 0.3F) < 0.001F,
                "A tap is where the finger went down");
        // One quick jab through the face and out, in three frames: where it met the face, not where it ended.
        hand = new Hand(0.2F, 0.2F, 0.1F).to(0.3F, 0.2F, -0.1F, 1).to(0.3F, 0.2F, 0.1F, 1);
        is(helper, hand.told(), "AWAY DOWN UP(tap)", "a jab");
        helper.assertTrue(Math.abs(hand.touch.startAcross() - 0.25F) < 0.001F, "A jab counts where it met the face: " + hand.touch.startAcross());
        // Two quick taps are two.
        hand = new Hand(0.5F, 0.3F, 0.05F);
        for (int i = 0; i < 2; i++) {
            hand.to(0.5F, 0.3F, -0.01F, 3).to(0.5F, 0.3F, 0.03F, 3);
        }
        is(helper, hand.told(), "HOVER DOWN HOLD UP(tap) HOVER DOWN HOLD UP(tap) HOVER", "two quick taps");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tremblingFingerTapsOnce(GameTestHelper helper) {
        Hand hand = new Hand(0.5F, 0.3F, 0.05F).to(0.5F, 0.3F, 0.0F, 5);
        for (int i = 0; i < 40; i++) {
            // Six millimetres to and fro through the glass, and along it.
            hand.to(0.5F + (i % 3 - 1) * 0.004F, 0.3F + (i % 2) * 0.004F, i % 2 == 0 ? 0.006F : -0.006F, 1);
        }
        hand.to(0.5F, 0.3F, 0.1F, 8);
        is(helper, hand.told(), "HOVER DOWN HOLD UP(tap) HOVER AWAY", "a trembling hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fingerPushedDeepStaysDown(GameTestHelper helper) {
        Hand hand = new Hand(0.5F, 0.3F, 0.1F).to(0.5F, 0.3F, -0.6F, 20).to(0.5F, 0.3F, -0.6F, 60);
        is(helper, hand.told(), "AWAY HOVER DOWN HOLD", "a deep push");
        hand.to(0.5F, 0.3F, 0.1F, 60);
        is(helper, hand.told(), "UP(tap) HOVER AWAY", "out of a deep push");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fingerFromTheSideNeverPresses(GameTestHelper helper) {
        // Behind the glass, past an edge, and out through the front.
        Hand hand = new Hand(-0.2F, 0.3F, 0.1F).to(-0.2F, 0.3F, -0.05F, 5).to(0.5F, 0.3F, -0.05F, 20);
        is(helper, hand.told(), "AWAY", "a finger from the side");
        hand.to(0.5F, 0.3F, 0.03F, 5);
        is(helper, hand.told(), "HOVER", "out through the front");
        hand.to(0.5F, 0.3F, -0.01F, 5);
        is(helper, hand.told(), "DOWN HOLD", "and in from the front");
        // From the back, not far enough out in front to be one that was drawn back.
        hand = new Hand(0.5F, 0.3F, -0.1F).to(0.5F, 0.3F, 0.01F, 5).to(0.5F, 0.3F, -0.05F, 5);
        is(helper, hand.told(), "AWAY HOVER AWAY", "a finger from behind");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fingerDrags(GameTestHelper helper) {
        Hand hand = new Hand(0.5F, 0.3F, 0.05F).to(0.5F, 0.3F, -0.01F, 5).to(0.51F, 0.3F, -0.01F, 3);
        is(helper, hand.told(), "HOVER DOWN HOLD", "a finger moved a little");
        helper.assertTrue(Math.abs(hand.touch.across() - 0.5F) < 0.001F, "The point stays until it drags: " + hand.touch.across());
        hand.to(0.5F, 0.1F, -0.01F, 10);
        is(helper, hand.told(), "DRAG", "a drag");
        helper.assertTrue(Math.abs(hand.touch.down() - 0.1F) < 0.001F, "A drag goes with the finger: " + hand.touch.down());
        hand.to(0.5F, 0.1F, 0.05F, 5);
        is(helper, hand.told(), "UP HOVER", "the end of a drag is no tap");
        // Off the edge: a little past it the point waits at the edge, further off the finger is up, and coming back is no touch.
        hand = new Hand(0.9F, 0.3F, 0.05F).to(0.9F, 0.3F, -0.01F, 5).to(1.015F, 0.3F, -0.01F, 12);
        is(helper, hand.told(), "HOVER DOWN HOLD DRAG", "a drag past the edge");
        helper.assertTrue(hand.touch.across() == 1.0F, "Past the edge the point is on it: " + hand.touch.across());
        hand.to(1.2F, 0.3F, -0.01F, 5).to(0.9F, 0.3F, -0.01F, 5);
        is(helper, hand.told(), "UP AWAY", "a drag off the edge");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lostFingerIsNoTap(GameTestHelper helper) {
        Hand hand = new Hand(0.5F, 0.3F, 0.05F).to(0.5F, 0.3F, -0.01F, 5);
        hand.told();
        hand.tell(hand.touch.lose());
        is(helper, hand.told(), "UP", "tracking lost while down");
        hand.to(0.5F, 0.3F, -0.02F, 3);
        is(helper, hand.told(), "AWAY", "found again behind the glass");
        // The same when nobody said so and the finger was only not told about for a while.
        hand = new Hand(0.5F, 0.3F, 0.05F).to(0.5F, 0.3F, -0.01F, 5);
        hand.told();
        hand.time += 1.0;
        hand.to(0.5F, 0.3F, -0.02F, 3);
        is(helper, hand.told(), "UP AWAY", "a gap while down");
        helper.succeed();
    }

    /** Twice as big in the world (the VR mod's world scale), the same hand does the same. */
    @GameTest(template = "empty")
    public static void fingerGoesByThePlayersMetres(GameTestHelper helper) {
        FingerTouch pixels = new FingerTouch(16.0F, 9.6F, 32.0F);
        pixels.feed(8.0F, 5.0F, 1.0F, 0.0);
        helper.assertTrue(pixels.phase() == Phase.HOVER, "Half a decimetre before the face hovers");
        helper.assertTrue(pixels.feed(8.0F, 5.0F, -0.1F, FRAME) == Phase.DOWN, "Through the face it is down");
        helper.assertTrue(pixels.feed(8.3F, 5.0F, 0.4F, 2 * FRAME) == Phase.HOLD, "Under the lift and the slop it stays");
        helper.assertTrue(pixels.feed(8.3F, 5.0F, 0.6F, 3 * FRAME) == Phase.UP && pixels.isTap(), "Past the lift it was a tap");
        helper.succeed();
    }

    /** The scene's word for it: a display has no other role and may take strokes and items. */
    @GameTest(template = "empty")
    public static void touchScreenNodesAreChecked(GameTestHelper helper) {
        helper.assertTrue(reads("{\"id\": \"display\", \"touch_screen\": true, \"strokes\": true, \"takes_items\": true}"), "A display is read");
        helper.assertTrue(!reads("{\"id\": \"display\", \"touch_screen\": true, \"drop_zone\": \"input\"}"), "A display is no drop zone");
        helper.assertTrue(!reads("{\"id\": \"display\", \"touch_screen\": true, \"pickable\": false}"), "A display can be hit");
        NodeDefinition built = NodeDefinition.builder("display").touchScreen().strokes().build();
        NodeDefinition read = NodeDefinition.CODEC.parse(JsonOps.INSTANCE, NodeDefinition.CODEC.encodeStart(JsonOps.INSTANCE, built).result().orElseThrow())
                .result().orElseThrow();
        helper.assertTrue(read.touchScreen() && read.strokes(), "Written and read again it is still one");
        helper.succeed();
    }

    private static boolean reads(String json) {
        return NodeDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().isPresent();
    }
}
