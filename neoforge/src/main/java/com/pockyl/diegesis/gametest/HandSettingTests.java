package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.impl.client.hands.HandBoard;
import com.pockyl.diegesis.impl.client.hands.HandOpening;
import com.pockyl.diegesis.impl.client.hands.HandsConfig;

import java.io.IOException;
import java.io.StringReader;
import java.util.Properties;

/** The player's settings for tracked hands: stations that open by themselves or not, a board that comes along or stays. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandSettingTests {
    private static final double AT = 0.1;
    private static final double NEAR = 0.4;

    private HandSettingTests() {
    }

    private static Properties file(String text) {
        Properties read = new Properties();
        try {
            read.load(new StringReader(text));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return read;
    }

    /** As it always was: a hand coming near opens a station, with one open already only a grip does. */
    @GameTest(template = "empty")
    public static void stationsOpenByNearness(GameTestHelper helper) {
        boolean waits = HandOpening.waits(true, false, false);
        helper.assertTrue(!waits, "a station waits for nothing by default");
        helper.assertTrue(HandOpening.opens(waits, false, false, false, false, NEAR), "an open hand near it opens it");
        helper.assertTrue(!HandOpening.opens(waits, true, false, false, false, AT), "not with another one open");
        helper.assertTrue(HandOpening.opens(waits, true, true, false, false, NEAR), "a grip goes over to it then");
        boolean touch = HandOpening.waits(true, true, false);
        helper.assertTrue(touch && HandOpening.hearsFinger(true, true, false) && HandOpening.hearsFinger(true, false, true),
                "one opened by touch, or left by its own code, waits for a grip or a finger");
        helper.assertTrue(!HandOpening.opens(touch, false, true, false, false, NEAR) && HandOpening.opens(touch, false, true, false, false, AT),
                "and hears a grip only right at it");
        helper.succeed();
    }

    /** With the setting off nothing but a grip at the station opens it, whether another one is open or not. */
    @GameTest(template = "empty")
    public static void stationsWaitForAGrip(GameTestHelper helper) {
        boolean waits = HandOpening.waits(false, false, false);
        helper.assertTrue(waits, "every station waits");
        for (boolean working : new boolean[] {false, true}) {
            helper.assertTrue(!HandOpening.opens(waits, working, false, false, true, 0.0), "a hand in it opens nothing");
            helper.assertTrue(HandOpening.opens(waits, working, true, false, false, AT), "a grip at it opens it");
            helper.assertTrue(!HandOpening.opens(waits, working, true, false, false, NEAR), "a grip further off is the game's");
            helper.assertTrue(HandOpening.opens(waits, working, true, false, true, NEAR), "but not at a part of it that stands out");
        }
        helper.assertTrue(!HandOpening.hearsFinger(false, false, false) && !HandOpening.hearsFinger(false, false, true),
                "a finger brushing its block does not");
        helper.assertTrue(HandOpening.hearsFinger(false, true, false), "a display made for the finger still hears it");
        helper.succeed();
    }

    /** Both settings are on in a file without them, and such a file is given their lines once. */
    @GameTest(template = "empty")
    public static void settingsOfAnOlderFile(GameTestHelper helper) {
        Properties old = file("board=body\nboard_level=0.55\n");
        helper.assertTrue(HandsConfig.isOn(old, "open_near") && HandsConfig.isOn(old, "board_follow"), "on without a word");
        String added = String.join("\n", HandsConfig.missing(old));
        Properties now = file("board=body\n" + added);
        helper.assertTrue("true".equals(now.getProperty("open_near")) && "true".equals(now.getProperty("board_follow")), "added: " + added);
        helper.assertTrue(now.size() == 3 && HandsConfig.missing(now).isEmpty(), "nothing else, and only once: " + now);
        Properties off = file("open_near = False \nboard_follow=false");
        helper.assertTrue(!HandsConfig.isOn(off, "open_near") && !HandsConfig.isOn(off, "board_follow"), "switched off");
        helper.assertTrue(HandsConfig.missing(off).isEmpty(), "what the player set is left alone");
        helper.succeed();
    }

    /** A board that stays keeps its way in the world as the room is turned by the stick, and is let go of only out of reach. */
    @GameTest(template = "empty")
    public static void boardStaysPut(GameTestHelper helper) {
        for (int degrees = -720; degrees <= 720; degrees += 45) {
            double turn = Math.toRadians(degrees);
            double way = HandBoard.headingKept(2.5, turn) + turn - 2.5;
            helper.assertTrue(Math.abs(Math.sin(way)) < 1.0e-9 && Math.cos(way) > 0.0, "turned by " + degrees + ": off by " + way);
        }
        helper.assertTrue(!HandBoard.isOutOfReach(0.8, 1.0) && HandBoard.isOutOfReach(1.2, 1.0), "a step is within reach, two are not");
        helper.assertTrue(!HandBoard.isOutOfReach(1.2, 1.7), "a bigger player reaches further");
        helper.succeed();
    }
}
