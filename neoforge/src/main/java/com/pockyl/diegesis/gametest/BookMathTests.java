package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.book.PageStyle;
import com.pockyl.diegesis.impl.PixelMath;
import com.pockyl.diegesis.impl.book.BookMath;

/** The book's arithmetic ({@code api.client.book.Book}): turning pages, leafing through them with a held click, and what a search finds. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BookMathTests {
    private BookMathTests() {
    }

    /** The book's foot and wheel: kept within the list, round the ends only when asked, nothing to turn with one page. */
    @GameTest(template = "empty")
    public static void bookTurns(GameTestHelper helper) {
        helper.assertTrue(BookMath.turned(0, -1, 5, false) == 0, "back from the first page stays");
        helper.assertTrue(BookMath.turned(4, 1, 5, false) == 4, "on from the last page stays");
        helper.assertTrue(BookMath.turned(4, 1, 5, true) == 0, "a click on from the last page goes to the first");
        helper.assertTrue(BookMath.turned(0, -1, 5, true) == 4, "a click back from the first page goes to the last");
        helper.assertTrue(BookMath.turned(2, 1, 5, false) == 3, "a turn on");
        helper.assertTrue(BookMath.turned(0, 1, 1, true) == 0, "one page has nothing to turn");
        helper.succeed();
    }

    /** A held click: one page at once, a wait, then quicker and quicker. */
    @GameTest(template = "empty")
    public static void bookLeafing(GameTestHelper helper) {
        helper.assertTrue(BookMath.turnsDue(0.0F) == 1, "one page at once");
        helper.assertTrue(BookMath.turnsDue(0.3F) == 1, "then a wait");
        helper.assertTrue(BookMath.turnsDue(0.36F) == 2, "then it goes on");
        int atOneAndAHalf = BookMath.turnsDue(1.5F);
        helper.assertTrue(atOneAndAHalf >= 9 && atOneAndAHalf <= 12, "about ten pages in a second and a half: " + atOneAndAHalf);
        helper.assertTrue(BookMath.turnsDue(2.5F) - atOneAndAHalf >= 15, "faster after that");
        helper.assertTrue(BookMath.repeatDue(0.36F, 1) && !BookMath.repeatDue(0.36F, 2), "one turn per page due");
        helper.succeed();
    }

    /** The book's search: every word in the name or the id, case aside. */
    @GameTest(template = "empty")
    public static void bookSearch(GameTestHelper helper) {
        helper.assertTrue(BookMath.matches("beef st", "Beef Stew", "farmersdelight:beef_stew"), "words of the name");
        helper.assertTrue(BookMath.matches("youkai", "Tuna Nigiri", "youkaisfeasts:tuna_nigiri"), "the mod of the id");
        helper.assertTrue(BookMath.matches("", "Tomato Sauce", "farmersdelight:tomato_sauce"), "nothing typed finds all");
        helper.assertTrue(!BookMath.matches("pumpkin", "Beef Stew", "farmersdelight:beef_stew"), "another dish is not found");
        helper.assertTrue(BookMath.matches("STEW", "Fish Stew", "farmersdelight:fish_stew"), "case aside");
        helper.succeed();
    }

    /** A hand points at an open book from above: on the risen page, not from behind, nor from under the paper. */
    @GameTest(template = "empty")
    public static void bookPointedAt(GameTestHelper helper) {
        Vector3f down = new Vector3f(0.0F, -1.0F, 0.0F);
        Vector3f at = BookMath.onPages(new Vector3f(-3.0F, 20.0F, 1.0F), down, 0.5F, 0.2F).orElse(null);
        helper.assertTrue(at != null && Math.abs(at.y - 1.1F) < 1.0E-3F && at.x == -3.0F && at.z == 1.0F, "straight down: " + at);
        Vector3f slant = BookMath.onPages(new Vector3f(8.0F, 9.0F, 0.0F), new Vector3f(-1.0F, -1.0F, 0.0F), 0.5F, 0.2F).orElse(null);
        helper.assertTrue(slant != null && Math.abs(slant.y - 0.5F - Math.abs(slant.x) * 0.2F) < 0.02F, "slanting it is on the page: " + slant);
        helper.assertTrue(BookMath.onPages(new Vector3f(0.0F, 20.0F, 0.0F), new Vector3f(0.0F, 1.0F, 0.0F), 0.5F, 0.2F).isEmpty(), "away");
        helper.assertTrue(BookMath.onPages(new Vector3f(0.0F, -8.0F, 0.0F), down, 0.5F, 0.2F).isEmpty(), "from behind the cover");
        helper.assertTrue(BookMath.onPlane(null, null, 0.0F).isEmpty(), "no hand");
        helper.succeed();
    }

    /** A picture made smaller for smooth drawing: colours count by how opaque they are, so clear pixels do not darken a line. */
    @GameTest(template = "empty")
    public static void smoothedColours(GameTestHelper helper) {
        helper.assertTrue(PixelMath.average(0, 0, 0, 0) == 0, "nothing stays nothing");
        helper.assertTrue(PixelMath.average(0xFF204060, 0xFF204060, 0xFF204060, 0xFF204060) == 0xFF204060, "one colour stays itself");
        helper.assertTrue(PixelMath.average(0xFF204060, 0, 0, 0) == 0x40204060, "a line's end fades and keeps its colour");
        helper.assertTrue(PixelMath.average(0xFFFFFFFF, 0xFF000000, 0xFFFFFFFF, 0xFF000000) == 0xFF808080, "white and black make grey");
        helper.succeed();
    }

    /** Pages larger than the covers would hang over them. */
    @GameTest(template = "empty")
    public static void pagesStayOnTheirCovers(GameTestHelper helper) {
        helper.assertTrue(PageStyle.DEFAULT.withSize(3.0F).size() == PageStyle.LARGEST, "too large");
        PageStyle own = PageStyle.DEFAULT.withSize(1.1F).withInk(0xFF101010).withRibbon(false).withArrows(false);
        helper.assertTrue(own.equals(new PageStyle(1.1F, 0xFF101010, false, false, 1.0F, false)), "each part is kept: " + own);
        helper.succeed();
    }
}
