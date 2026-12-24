package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.impl.OpenReach;

/** How far from its block a station opens, and what a block kept far from where it is seen does (a ship's). */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OpenReachTests {
    private static final double REACH = 6.0;

    private OpenReachTests() {
    }

    @GameTest(template = "empty")
    public static void stationsOpenWithinTheirReach(GameTestHelper helper) {
        helper.assertTrue(OpenReach.opens(5.9 * 5.9, REACH, false), "a station opens within its reach");
        helper.assertTrue(!OpenReach.opens(6.1 * 6.1, REACH, false), "and not beyond it");
        helper.assertTrue(OpenReach.opens(6.5 * 6.5, REACH, true), "a menu station opens on every use the game let through");
        helper.assertTrue(OpenReach.opens(40.0 * 40.0, REACH, true), "with a reach made longer as well");
        helper.assertTrue(OpenReach.opens(90.0 * 90.0, 96.0, true), "and a station's own longer reach holds");
        helper.succeed();
    }

    /** Valkyrien Skies keeps a ship's blocks millions of blocks away: the camera flew there and showed an empty sky. */
    @GameTest(template = "empty")
    public static void blocksKeptFarAwayOpenNoStation(GameTestHelper helper) {
        double far = 28_672_000.0;
        helper.assertTrue(!OpenReach.opens(far * far, REACH, true), "a ship's block opens no station by a use");
        helper.assertTrue(!OpenReach.opens(far * far * 2.0, REACH, false), "nor in any other way");
        helper.assertTrue(!OpenReach.opens(Double.NaN, REACH, true), "nor one that is nowhere");
        helper.succeed();
    }
}
