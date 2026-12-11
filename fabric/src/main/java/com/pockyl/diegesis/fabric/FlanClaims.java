package com.pockyl.diegesis.fabric;

import java.lang.reflect.Method;
import java.util.function.Supplier;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.DiegesisMod;

/**
 * Flan's answer to a block-use event that is only asked. Flan refuses a claimed block alone: it lets the event pass, so that the
 * item in the hand may still be used, and leaves the refusal as a flag on the player's game mode, which its mixin obeys in the
 * click itself. A click with its claiming or inspecting tool is taken for itself before any claim is asked. Without Flan only
 * the event's own refusal counts.
 */
final class FlanClaims {
    @Nullable
    private static final Flags FLAGS = find();

    private FlanClaims() {
    }

    /** Asks {@code event} whether the player may use a block, and refuses also where Flan does; its flags are cleared after. */
    static boolean ask(ServerPlayer player, Supplier<InteractionResult> event) {
        Object gameMode = player.gameMode;
        if (FLAGS == null || !FLAGS.flags().isInstance(gameMode)) {
            return event.get() != InteractionResult.FAIL;
        }
        // The event flags the item as well: put back, as the question may come in a click that still has its item to use.
        boolean itemAllowed = call(FLAGS.allowUseItems(), gameMode);
        call(FLAGS.stopCanUseBlocks(), gameMode, false);
        try {
            // Anything but a pass is not a use of the block: a refusal, or Flan's tool in a stranger's hand.
            return event.get() == InteractionResult.PASS && call(FLAGS.allowUseBlocks(), gameMode);
        } finally {
            call(FLAGS.stopCanUseBlocks(), gameMode, false);
            call(FLAGS.stopCanUseItems(), gameMode, !itemAllowed);
        }
    }

    /** What {@code method} says, or true (nothing refused) for one that says nothing. */
    private static boolean call(Method method, Object gameMode, Object... arguments) {
        try {
            return !Boolean.FALSE.equals(method.invoke(gameMode, arguments));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not ask Flan whether a block may be used", e);
        }
    }

    @Nullable
    private static Flags find() {
        if (!FabricLoader.getInstance().isModLoaded("flan")) {
            return null;
        }
        try {
            Class<?> flags = Class.forName("io.github.flemmli97.flan.api.fabric.ItemUseBlockFlags", false,
                    FlanClaims.class.getClassLoader());
            return new Flags(flags, method(flags, "stopCanUseBlocks", boolean.class), method(flags, "stopCanUseItems", boolean.class),
                    method(flags, "allowUseBlocks"), method(flags, "allowUseItems"));
        } catch (ReflectiveOperationException | LinkageError e) {
            DiegesisMod.LOGGER.warn("Could not find Flan's answer to the use of a block: its claims do not keep stations closed", e);
            return null;
        }
    }

    /** Flan prefixes the names on the newer Minecraft versions only. */
    private static Method method(Class<?> flags, String name, Class<?>... parameters) throws NoSuchMethodException {
        try {
            return flags.getMethod("flan$" + name, parameters);
        } catch (NoSuchMethodException e) {
            return flags.getMethod(name, parameters);
        }
    }

    private record Flags(Class<?> flags, Method stopCanUseBlocks, Method stopCanUseItems, Method allowUseBlocks,
                         Method allowUseItems) {
    }
}
