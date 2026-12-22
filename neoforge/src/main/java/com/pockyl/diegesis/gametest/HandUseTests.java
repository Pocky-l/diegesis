package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.impl.client.hands.HandUses;

import java.util.ArrayList;
import java.util.List;

/** Whose a tracked hand's grip is ({@code api.client.WorldHands}): stations, uses of the hands in the world, or nobody here. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandUseTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;

    private HandUseTests() {
    }

    /** A use that wants a hand within a block of a height, and writes down what it is told. */
    private static final class Probe implements HandUse {
        private final double height;
        private final List<String> told = new ArrayList<>();
        private InteractionHand whole;
        private int asked;

        private Probe(double height) {
            this.height = height;
        }

        @Override
        public boolean wants(WorldHand hand) {
            asked++;
            return Math.abs(hand.position().y - height) < 1.0;
        }

        @Override
        public boolean takesHand(InteractionHand hand) {
            return hand == whole;
        }

        @Override
        public void press(WorldHand hand) {
            told.add(hand.closed() ? "press" : "press open");
        }

        @Override
        public void hold(WorldHand hand) {
            told.add("hold");
        }

        @Override
        public void release(InteractionHand hand) {
            told.add("release");
        }

        private String told() {
            String all = String.join(" ", told);
            told.clear();
            return all;
        }
    }

    /** What keeps the VR mod's own doings from a hand is asked of every use, and is that hand's only. */
    @GameTest(template = "empty")
    public static void usesStillOneHand(GameTestHelper helper) {
        HandUses uses = new HandUses();
        uses.register(id("probe"), new Probe(0.0));
        helper.assertTrue(!uses.stillsSwing(MAIN) && !uses.stillsUse(MAIN), "Nothing is stilled by itself");
        uses.register(id("stills"), new HandUse() {
            @Override
            public boolean wants(WorldHand hand) {
                return false;
            }

            @Override
            public boolean stillsSwing(InteractionHand hand) {
                return hand == MAIN;
            }

            @Override
            public boolean stillsUse(InteractionHand hand) {
                return hand == OFF;
            }
        });
        helper.assertTrue(uses.stillsSwing(MAIN) && !uses.stillsSwing(OFF), "Only the main hand's swings are stilled");
        helper.assertTrue(uses.stillsUse(OFF) && !uses.stillsUse(MAIN), "Only the off hand's use is stilled");
        helper.succeed();
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Diegesis.MOD_ID, name);
    }

    private static WorldHand at(InteractionHand hand, double height, boolean closed) {
        return new WorldHand(hand, new Vec3(0.0, height, 0.0), new Quaternionf(), Vec3.ZERO, closed);
    }

    /** The first use registered that wants the hand has its grip, whatever else it passes, until it opens. */
    @GameTest(template = "empty")
    public static void handUseKeepsItsGrip(GameTestHelper helper) {
        HandUses uses = new HandUses();
        Probe low = new Probe(0.0);
        Probe both = new Probe(0.5);
        uses.register(id("low"), low);
        uses.register(id("both"), both);
        uses.tick(MAIN, at(MAIN, 0.0, false), () -> false);
        helper.assertTrue(uses.isWanted(MAIN) && !uses.isWanted(OFF), "only the hand that is there is wanted");
        helper.assertTrue(!uses.isHidden(MAIN), "an open hand is the stations' to see");
        helper.assertTrue(uses.press(MAIN, at(MAIN, 0.0, false), () -> false), "the grip is taken");
        helper.assertTrue(uses.isShut(MAIN) && uses.isHidden(MAIN) && !uses.isStations(MAIN), "and is not the stations'");
        // Over a station and out of what it wants: the grip stays.
        uses.tick(MAIN, at(MAIN, 5.0, true), () -> true);
        uses.release(MAIN);
        uses.release(MAIN);
        helper.assertTrue(low.told().equals("press hold release"), "the first registered hears it once each");
        helper.assertTrue(both.told().isEmpty(), "the second hears nothing");
        helper.assertTrue(!uses.isShut(MAIN) && !uses.isHidden(MAIN), "an open hand is free again");
        uses.tick(MAIN, at(MAIN, 1.2, false), () -> false);
        uses.press(MAIN, at(MAIN, 1.2, false), () -> false);
        helper.assertTrue(low.told().isEmpty() && both.told().equals("press"), "where only the second wants it, it is the second's");
        helper.succeed();
    }

    /** A thing of a station goes first, and a station's grip stays the station's over what a use wants. */
    @GameTest(template = "empty")
    public static void handUseAfterStations(GameTestHelper helper) {
        HandUses uses = new HandUses();
        Probe probe = new Probe(0.0);
        uses.register(id("probe"), probe);
        uses.tick(MAIN, at(MAIN, 0.0, false), () -> true);
        helper.assertTrue(probe.asked == 0 && !uses.isWanted(MAIN), "not asked over a station's thing");
        uses.press(MAIN, at(MAIN, 0.0, false), () -> true);
        helper.assertTrue(uses.isStations(MAIN) && !uses.isHidden(MAIN), "the station has the grip");
        uses.tick(MAIN, at(MAIN, 0.0, true), () -> false);
        helper.assertTrue(probe.asked == 0 && uses.isStations(MAIN) && probe.told().isEmpty(), "and keeps it");
        uses.release(MAIN);
        uses.tick(MAIN, at(MAIN, 5.0, false), () -> false);
        helper.assertTrue(!uses.isWanted(MAIN), "nothing wants a hand away from everything");
        uses.press(MAIN, at(MAIN, 5.0, false), () -> false);
        helper.assertTrue(uses.isStations(MAIN) && probe.told().isEmpty(), "a hand shut at nothing is the stations', as without uses");
        helper.succeed();
    }

    /** A hand a use has whole: no station and no other use sees it; one that holds a station's thing puts it down first. */
    @GameTest(template = "empty")
    public static void handUseTakesHandWhole(GameTestHelper helper) {
        HandUses uses = new HandUses();
        Probe other = new Probe(0.0);
        Probe device = new Probe(0.0);
        uses.register(id("other"), other);
        uses.register(id("device"), device);
        uses.tick(MAIN, at(MAIN, 0.0, false), () -> true);
        uses.press(MAIN, at(MAIN, 0.0, false), () -> true);
        device.whole = MAIN;
        uses.tick(MAIN, at(MAIN, 0.0, true), () -> true);
        helper.assertTrue(!uses.isHidden(MAIN), "a hand with a station's thing is not taken yet");
        uses.release(MAIN);
        uses.tick(MAIN, at(MAIN, 0.0, false), () -> true);
        helper.assertTrue(!uses.isHidden(MAIN), "the stations see it open first");
        other.asked = 0;
        uses.tick(MAIN, at(MAIN, 0.0, false), () -> false);
        helper.assertTrue(uses.isHidden(MAIN) && !uses.isHidden(OFF), "then it is the device's, the other hand is not");
        helper.assertTrue(uses.isWanted(MAIN) && other.asked == 0, "only the device is asked");
        helper.assertTrue(uses.press(MAIN, at(MAIN, 0.0, false), () -> true), "its grip is the device's before a station's");
        uses.release(MAIN);
        helper.assertTrue(device.told().equals("press release") && other.told().isEmpty(), "and only the device hears it");
        uses.tick(MAIN, at(MAIN, 5.0, false), () -> false);
        helper.assertTrue(!uses.press(MAIN, at(MAIN, 5.0, false), () -> true) && !uses.isShut(MAIN) && uses.isHidden(MAIN),
                "a grip the device does not want is nobody's here");
        device.whole = null;
        uses.tick(MAIN, at(MAIN, 5.0, false), () -> false);
        helper.assertTrue(!uses.isHidden(MAIN), "a hand given back is the stations' to see");
        helper.succeed();
    }

    /** A grip ends once when the hand is lost or a screen comes up, and is not begun again by itself; an id is used once. */
    @GameTest(template = "empty")
    public static void handUseLosesHand(GameTestHelper helper) {
        HandUses uses = new HandUses();
        Probe probe = new Probe(0.0);
        uses.register(id("probe"), probe);
        uses.tick(OFF, at(OFF, 0.0, false), () -> false);
        uses.press(OFF, at(OFF, 0.0, false), () -> false);
        uses.tick(OFF, null, () -> false);
        uses.tick(OFF, null, () -> false);
        helper.assertTrue(probe.told().equals("press release") && !uses.isShut(OFF), "a screen or a lost hand ends the grip once");
        uses.tick(OFF, at(OFF, 0.0, false), () -> false);
        helper.assertTrue(probe.told().isEmpty() && uses.isWanted(OFF), "it is only wanted again");
        uses.press(OFF, at(OFF, 0.0, false), () -> false);
        uses.lose();
        uses.lose();
        helper.assertTrue(probe.told().equals("press release") && !uses.isWanted(OFF), "out of VR as well");
        boolean refused = false;
        try {
            uses.register(id("probe"), new Probe(1.0));
        } catch (IllegalStateException e) {
            refused = true;
        }
        helper.assertTrue(refused, "an id has one use");
        helper.succeed();
    }
}
