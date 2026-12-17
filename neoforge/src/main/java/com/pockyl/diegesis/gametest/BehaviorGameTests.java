package com.pockyl.diegesis.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;

/** Defaults of the client hooks ({@code api.client.StationBehavior}): stations made before a hook keep behaving as they did. */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BehaviorGameTests {
    private BehaviorGameTests() {
    }

    /** A click on an inventory stack: Shift goes to the old shift hook, a plain click to the library, unless the station takes it. */
    @GameTest(template = "empty")
    public static void inventoryClickKeepsShiftClickStations(GameTestHelper helper) {
        ItemStack stack = new ItemStack(Items.BONE, 5);
        StationBehavior none = new StationBehavior() {
        };
        helper.assertTrue(!none.onInventoryClick(null, 3, stack, 0, false), "a plain click goes to the library");
        helper.assertTrue(!none.onInventoryClick(null, 3, stack, 0, true), "a shift click goes to the library");

        int[] shiftSlot = {-1};
        StationBehavior shiftOnly = new StationBehavior() {
            @Override
            public boolean onInventoryShiftClick(StationView view, int slot, ItemStack at) {
                shiftSlot[0] = slot;
                return at == stack;
            }
        };
        helper.assertTrue(!shiftOnly.onInventoryClick(null, 3, stack, 0, false), "a plain click never reaches the shift hook");
        helper.assertTrue(shiftSlot[0] == -1, "the shift hook was not asked about a plain click");
        helper.assertTrue(shiftOnly.onInventoryClick(null, 3, stack, 0, true), "a shift click reaches the shift hook");
        helper.assertTrue(shiftSlot[0] == 3, "with its slot");
        helper.assertTrue(shiftOnly.onInventoryClick(null, 7, stack, 1, true), "a shift right click too, as before");

        StationBehavior plain = new StationBehavior() {
            @Override
            public boolean onInventoryClick(StationView view, int slot, ItemStack at, int button, boolean shift) {
                return button == 0 && !at.isEmpty();
            }
        };
        helper.assertTrue(plain.onInventoryClick(null, 3, stack, 0, false), "a station takes a plain click");
        helper.assertTrue(!plain.onInventoryClick(null, 3, ItemStack.EMPTY, 0, false), "and leaves an empty slot to the library");
        helper.succeed();
    }
}
