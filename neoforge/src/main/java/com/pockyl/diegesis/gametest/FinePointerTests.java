package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.impl.client.focus.FinePointer;

/** What the cursor drags moves as evenly as the mouse, without a client: places along one axis only. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FinePointerTests {
    private static final int WINDOW = 1920;
    private static final int GUI = 480;

    private FinePointerTests() {
    }

    /** A drag of 0.3 pixels a frame: the mouse tells whole pixels, so most frames have no movement of it. Never back, never a leap. */
    @GameTest(template = "empty")
    public static void slowDragIsEven(GameTestHelper helper) {
        double shown = 700.0;
        for (int frame = 0; frame < 400; frame++) {
            int mouse = 700 + (int) (frame * 0.3);
            int whole = (int) ((double) mouse * GUI / WINDOW);
            double now = FinePointer.exact(mouse, WINDOW, GUI, whole) * WINDOW / GUI;
            helper.assertTrue(Math.abs(now - mouse) < 1.0E-6, "frame " + frame + ": at " + now + ", the mouse at " + mouse);
            helper.assertTrue(now - shown > -1.0E-6 && now - shown < 1.0 + 1.0E-6, "frame " + frame + ": from " + shown + " to " + now);
            shown = now;
        }
        helper.succeed();
    }

    /** A cursor that is not the mouse's (a controller's) is taken as given, and so is one of a window without a size. */
    @GameTest(template = "empty")
    public static void foreignCursorStands(GameTestHelper helper) {
        helper.assertTrue(FinePointer.exact(700.0, WINDOW, GUI, 20) == 20.0, "a mod's own cursor");
        helper.assertTrue(FinePointer.exact(0.0, 0, GUI, 7) == 7.0, "a window without a size");
        helper.succeed();
    }
}
