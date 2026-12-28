package com.pockyl.diegesis.impl;

import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.pockyl.diegesis.DiegesisMod;

/**
 * Code a station's mod handed over, run so that its failure costs one item or one drawing and never the game. Such code asks other
 * mods' recipes and items about whatever the player carries, which the game's own screens never do.
 */
public final class Guarded {
    /** What failed before: each is told in the log once, for most of it is asked every frame. */
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private Guarded() {
    }

    /** {@code test}, but an item it fails on counts as not fitting. */
    public static Predicate<ItemStack> items(Predicate<ItemStack> test) {
        return stack -> {
            try {
                return test.test(stack);
            } catch (RuntimeException e) {
                report(test, stack.getItem().toString(), e);
                return false;
            }
        };
    }

    /** Logs the failure of {@code code} at {@code what}, the first time only. */
    public static void report(Object code, String what, RuntimeException e) {
        if (TOLD.add(code.getClass().getName() + ' ' + what)) {
            DiegesisMod.LOGGER.error("Station code {} failed at {}; it is left out while it fails", code.getClass().getName(), what, e);
        }
    }
}
