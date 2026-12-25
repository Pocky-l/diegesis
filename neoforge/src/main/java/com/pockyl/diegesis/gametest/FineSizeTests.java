package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.impl.client.render.FineSize;

/** The smooth pass's target is kept while a book sways and its pages turn, without a client: sizes only. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FineSizeTests {
    private static final int FRAMES = 60;

    private FineSizeTests() {
    }

    /** The box of an open book on a 1080p screen in frame {@code frame}: it sways, and with {@code turning} a sheet stands up from it. */
    private static int[] box(int frame, boolean turning) {
        double time = frame / (double) FRAMES;
        double lift = turning ? Math.sin(Math.PI * (time % 1.0)) : 0.0;
        int width = (int) Math.round(880 + 6 * Math.sin(time * 1.3) + 20 * lift);
        int height = (int) Math.round(540 + 5 * Math.sin(time * 1.7 + 1.0) + 160 * lift);
        // As SmoothPass picks it: four times as fine up to 8 million pixels, else twice.
        int scale = (long) width * height * 16 <= 8_000_000L ? 4 : 2;
        return new int[] {width * scale, height * scale};
    }

    private static int[] count(GameTestHelper helper, FineSize size, int frames, boolean turning) {
        int exact = 0;
        int kept = 0;
        int[] last = {0, 0};
        for (int frame = 0; frame < frames; frame++) {
            int[] box = box(frame, turning);
            if (box[0] != last[0] || box[1] != last[1]) {
                exact++;
            }
            last = box;
            if (size.fit(box[0], box[1])) {
                kept++;
            }
            helper.assertTrue(size.width() >= box[0] && size.height() >= box[1], "the box fits its target in frame " + frame);
            helper.assertTrue(size.width() % 4 == 0 && size.height() % 4 == 0, "the target halves evenly");
        }
        return new int[] {exact, kept};
    }

    /** Ten seconds at rest, then ten turned pages: a handful of targets, where one per changed box made hundreds. */
    @GameTest(template = "empty")
    public static void fineTargetIsKept(GameTestHelper helper) {
        FineSize size = new FineSize();
        int[] resting = count(helper, size, 10 * FRAMES, false);
        int[] turning = count(helper, size, 10 * FRAMES, true);
        DiegesisMod.LOGGER.info("Smooth targets made in 10 s at rest: {} (one per box: {}); in 10 page turns: {} (one per box: {})",
                resting[1], resting[0], turning[1], turning[0]);
        helper.assertTrue(resting[0] > 50 && turning[0] > 300, "the box does change: " + resting[0] + ", " + turning[0]);
        helper.assertTrue(resting[1] <= 2, "at rest it is made once, not " + resting[1] + " times");
        helper.assertTrue(turning[1] <= 4, "turned pages make a few, not " + turning[1]);
        helper.succeed();
    }

    /** It does not hold on to memory: a wide box and a high one never add up without bound, and a far too large target is given up. */
    @GameTest(template = "empty")
    public static void fineTargetStaysInBounds(GameTestHelper helper) {
        FineSize size = new FineSize();
        size.fit(7680, 1000);
        size.fit(1000, 4000);
        helper.assertTrue((long) size.width() * size.height() <= FineSize.KEPT_PIXELS, "a wide and a high box do not add up");

        size.clear();
        size.fit(3600, 2200);
        int width = size.width();
        int draws = 0;
        while (!size.fit(800, 600)) {
            draws++;
            helper.assertTrue(size.width() == width, "kept for now");
            helper.assertTrue(draws < FineSize.PATIENCE, "given up in the end");
        }
        helper.assertTrue(draws == FineSize.PATIENCE - 1 && size.width() == 1024 && size.height() == 768, "the next one fits: "
                + size.width() + "x" + size.height() + " after " + draws);
        helper.assertTrue(!size.fit(800, 600), "and stays");
        size.clear();
        helper.assertTrue(size.fit(800, 600), "after it was freed it is made anew");
        helper.succeed();
    }
}
