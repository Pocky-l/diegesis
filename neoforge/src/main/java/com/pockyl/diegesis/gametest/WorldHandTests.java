package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.HandButton;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.impl.client.hands.HandPlaces;
import com.pockyl.diegesis.impl.client.hands.HandReach;
import com.pockyl.diegesis.impl.client.hands.HandUses;

/** A tracked hand drawn where a mod says ({@code WorldHands.placeHand}), and one whose swings are nothing to the VR mod. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldHandTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;
    private static final Vec3 KNOB = new Vec3(1.0, 2.0, 3.0);

    private WorldHandTests() {
    }

    private static boolean near(Vec3 one, Vec3 other) {
        return one.distanceTo(other) < 1.0e-6;
    }

    /** Placed, the hand is drawn there exactly, wherever the real one goes within the frame; a word said halfway counts for the next frame. */
    @GameTest(template = "empty")
    public static void handPlacedForAFrame(GameTestHelper helper) {
        HandPlaces places = new HandPlaces();
        Vec3 own = new Vec3(1.2, 2.0, 3.0);
        places.frame(OFF, own, 10.0);
        helper.assertTrue(near(places.drawn(OFF, own), own), "a hand nobody places is where it is");
        places.place(OFF, KNOB);
        helper.assertTrue(near(places.drawn(OFF, own), own), "said between the eyes, the second eye sees it where the first did");
        places.frame(OFF, own, 10.02);
        helper.assertTrue(near(places.drawn(OFF, own), KNOB) && near(places.drawn(OFF, own.add(0.0, 0.5, 0.0)), KNOB), "it is on the knob");
        helper.assertTrue(near(places.drawn(MAIN, own), own), "the other hand is not");
        Vec3 on = KNOB.add(0.0, 0.1, 0.0);
        places.place(OFF, on);
        places.frame(OFF, own, 10.04);
        helper.assertTrue(near(places.drawn(OFF, own), on), "and goes with it from frame to frame");
        helper.succeed();
    }

    /** Let go, it goes back to the real hand over a moment, without a jump and with the real hand's own movement. */
    @GameTest(template = "empty")
    public static void handGoesBackFromItsPlace(GameTestHelper helper) {
        HandPlaces places = new HandPlaces();
        Vec3 own = new Vec3(1.4, 2.0, 3.0);
        places.place(OFF, KNOB);
        places.frame(OFF, own, 5.0);
        double before = places.drawn(OFF, own).distanceTo(own);
        double longest = 0.0;
        for (int frame = 1; frame <= 12; frame++) {
            Vec3 moved = own.add(0.0, 0.03 * frame, 0.0);
            places.frame(OFF, moved, 5.0 + frame / 90.0);
            double left = places.drawn(OFF, moved).distanceTo(moved);
            helper.assertTrue(left <= before + 1.0e-9, "nearer with every frame: " + left + " after " + before);
            longest = Math.max(longest, before - left);
            before = left;
        }
        helper.assertTrue(before == 0.0, "back after an eighth of a second: " + before);
        helper.assertTrue(longest < 0.4 * 0.2, "no step of it is a jump: " + longest);
        places.place(OFF, KNOB);
        places.frame(OFF, null, 6.0);
        places.frame(OFF, own, 6.01);
        helper.assertTrue(near(places.drawn(OFF, own), own), "a hand lost forgets its place");
        helper.succeed();
    }

    /** Said by a station's own frame, before anything shows a hand, it counts at once; the next frame takes it back or goes on. */
    @GameTest(template = "empty")
    public static void handPlacedByAStationsFrame(GameTestHelper helper) {
        HandPlaces places = new HandPlaces();
        Vec3 own = new Vec3(1.4, 2.0, 3.0);
        places.frame(OFF, own, 7.0);
        places.placeNow(OFF, KNOB, own, 7.0);
        helper.assertTrue(places.isPlaced(OFF) && !places.isPlaced(MAIN) && near(places.drawn(OFF, own), KNOB), "it is there at once");
        places.frame(OFF, own, 7.01);
        double left = places.drawn(OFF, own).distanceTo(own);
        helper.assertTrue(!places.isPlaced(OFF) && left > 0.3 && left < 0.4, "said no more, it starts back without a jump: " + left);
        places.placeNow(OFF, KNOB, own, 7.01);
        helper.assertTrue(near(places.drawn(OFF, own), KNOB), "said again, it never left");
        helper.succeed();
    }

    /** Any use can still the swings of a hand, that hand only; without one nothing is changed. */
    @GameTest(template = "empty")
    public static void handUseStillsSwing(GameTestHelper helper) {
        HandUses uses = new HandUses();
        uses.register(ResourceLocation.fromNamespaceAndPath(Diegesis.MOD_ID, "plain"), hand -> true);
        helper.assertTrue(!uses.stillsSwing(MAIN) && !uses.stillsSwing(OFF), "a use stills nothing by itself");
        boolean[] cast = {false};
        uses.register(ResourceLocation.fromNamespaceAndPath(Diegesis.MOD_ID, "rod"), new HandUse() {
            @Override
            public boolean wants(WorldHand hand) {
                return false;
            }

            @Override
            public boolean stillsSwing(InteractionHand hand) {
                return cast[0] && hand == MAIN;
            }
        });
        helper.assertTrue(!uses.stillsSwing(MAIN), "asked now, not once");
        cast[0] = true;
        helper.assertTrue(uses.stillsSwing(MAIN) && !uses.stillsSwing(OFF), "the hand with the rod, not the other");
        helper.succeed();
    }

    /** The part of the controller names the button; whatever else is said is not guessed at. */
    @GameTest(template = "empty")
    public static void handButtonByItsPart(GameTestHelper helper) {
        helper.assertTrue(HandButton.of("trigger") == HandButton.TRIGGER && HandButton.of("Trigger_Left") == HandButton.TRIGGER, "trigger");
        helper.assertTrue(HandButton.of("grip") == HandButton.GRIP && HandButton.of("handgrip") == HandButton.GRIP, "grip");
        helper.assertTrue(HandButton.of("button_a") == HandButton.UNKNOWN && HandButton.of("") == HandButton.UNKNOWN
                && HandButton.of(null) == HandButton.UNKNOWN, "neither");
        helper.succeed();
    }

    /** A display used from afar is not left where the player stands, one used close by goes as every other station. */
    @GameTest(template = "empty")
    public static void displayLeftBeyondWhereItWasUsed(GameTestHelper helper) {
        helper.assertTrue(HandReach.ofDisplay(1.2) == HandReach.LEFT_BEYOND, "close by");
        for (double from = 0.5; from < 6.0; from += 0.25) {
            helper.assertTrue(HandReach.ofDisplay(from) >= from + 0.9, "it stays where it was used from: " + from);
        }
        helper.succeed();
    }

    /** The trigger is as the source says, the grip squeezed or not; one that cannot tell leaves it to what shut the hand. */
    @GameTest(template = "empty")
    public static void triggerDownIsNotTheGrip(GameTestHelper helper) {
        for (boolean shut : new boolean[] {true, false}) {
            for (HandButton by : HandButton.values()) {
                helper.assertTrue(HandUses.isTriggerDown(true, shut, by) && !HandUses.isTriggerDown(false, shut, by), "told: " + shut + " by " + by);
                helper.assertTrue(HandUses.isTriggerDown(null, shut, by) == (shut && by != HandButton.GRIP), "not told: " + shut + " by " + by);
            }
        }
        helper.succeed();
    }
}
