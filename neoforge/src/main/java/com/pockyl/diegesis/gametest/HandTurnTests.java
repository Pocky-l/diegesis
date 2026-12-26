package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.impl.client.motion.HandTurn;
import com.pockyl.diegesis.impl.client.motion.HandTurn.Owner;

/** Whose hand it is beside a mod that draws the hands itself, frame by frame, without a client. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandTurnTests {
    private static final float FRAME = 1.0F / 60.0F;

    private HandTurnTests() {
    }

    private static void run(HandTurn turn, boolean wanted, Owner owner, float seconds) {
        for (float t = 0.0F; t < seconds; t += FRAME) {
            turn.step(wanted, owner, FRAME);
        }
    }

    /** Asked for, the hand is ours once the other mod lets go, stays ours through a flicker, and goes back after. */
    @GameTest(template = "empty")
    public static void handIsTakenAndGivenBack(GameTestHelper helper) {
        HandTurn turn = new HandTurn();
        run(turn, false, Owner.OTHER, 1.0F);
        helper.assertTrue(!turn.isOurs() && turn.isElsewhere(), "the other mod's to begin with");
        run(turn, true, Owner.OTHER, 0.05F);
        helper.assertTrue(!turn.isOurs(), "not ours while the other mod still draws it");
        turn.step(true, Owner.GAME, FRAME);
        helper.assertTrue(turn.isOurs() && turn.isElsewhere(), "ours, and still known as the other mod's");
        run(turn, true, Owner.OTHER, 0.1F);
        helper.assertTrue(turn.isOurs(), "a flicker does not take it away");
        run(turn, true, Owner.GAME, 5.0F);
        helper.assertTrue(turn.isOurs() && turn.isElsewhere(), "ours to the end");
        turn.step(false, Owner.GAME, FRAME);
        helper.assertTrue(!turn.isOurs() && turn.isElsewhere(), "given back at once");
        helper.succeed();
    }

    /** Switched off by the player: no second hand, no change of mind before the end, and asked anew the next time. */
    @GameTest(template = "empty")
    public static void refusedHandIsLeft(GameTestHelper helper) {
        HandTurn turn = new HandTurn();
        for (float t = 0.0F; t < 1.0F; t += FRAME) {
            turn.step(true, Owner.OTHER, FRAME);
            helper.assertTrue(!turn.isOurs(), "never ours");
        }
        helper.assertTrue(turn.isRefused(), "known as refused");
        run(turn, true, Owner.GAME, 1.0F);
        helper.assertTrue(!turn.isOurs() && !turn.isRefused(), "not ours before its end, but to be had again");
        run(turn, false, Owner.OTHER, 0.1F);
        turn.step(true, Owner.GAME, FRAME);
        helper.assertTrue(turn.isOurs(), "ours the next time");
        run(turn, true, Owner.OTHER, 1.0F);
        helper.assertTrue(!turn.isOurs() && turn.isRefused(), "drawn by the other mod all the same: left to it");
        helper.succeed();
    }

    /** What gives way sees neither a flicker nor another taking as a free hand, but does see a hand left to the game. */
    @GameTest(template = "empty")
    public static void freeHandIsSettled(GameTestHelper helper) {
        HandTurn turn = new HandTurn();
        run(turn, false, Owner.OTHER, 1.0F);
        run(turn, false, Owner.GAME, 0.1F);
        helper.assertTrue(turn.isElsewhere(), "a flicker is no free hand");
        run(turn, false, Owner.HIDDEN, 0.1F);
        run(turn, true, Owner.GAME, 2.0F);
        helper.assertTrue(turn.isElsewhere(), "one of ours has it, it is not free");
        run(turn, false, Owner.GAME, 0.5F);
        helper.assertTrue(!turn.isElsewhere() && turn.isOurs(), "left to the game for good");
        turn.step(false, Owner.OTHER, FRAME);
        helper.assertTrue(turn.isElsewhere() && !turn.isOurs(), "the other mod's again at once");
        run(turn, true, Owner.HIDDEN, 0.05F);
        helper.assertTrue(turn.isOurs(), "a hand the other mod hides can be taken");
        helper.succeed();
    }
}
