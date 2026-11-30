package com.pockyl.diegesis.fabric.compat;

import com.pockyl.diegesis.impl.client.focus.FocusScreen;
import dev.isxander.controlify.api.screenop.ScreenBehaviour;
import dev.isxander.controlify.api.screenop.ScreenContext;
import dev.isxander.controlify.api.screenop.ScreenopEvents;
import dev.isxander.controlify.api.screenop.SnapPoint;
import dev.isxander.controlify.api.screenop.VirtualMouseMode;

import java.util.function.Consumer;

/**
 * Controlify 4.0+ integration using {@link ScreenopEvents#REGISTER_SCREEN_BEHAVIOURS}.
 */
public final class ControlifyV4Compat {
    private ControlifyV4Compat() {}

    public static void init() {
        ScreenopEvents.REGISTER_SCREEN_BEHAVIOURS.subscribeForever(registry ->
                registry.register(FocusScreen.class, ctx -> {
                    ctx.virtualMouse().setMode(VirtualMouseMode.ENABLED);
                    return new FocusScreenBehaviour(ctx);
                }));
    }

    private static final class FocusScreenBehaviour implements ScreenBehaviour {
        private final ScreenContext<? extends FocusScreen> context;

        private FocusScreenBehaviour(ScreenContext<? extends FocusScreen> context) {
            this.context = context;
        }

        @Override
        public void onScreenActiveChanged(boolean active) {
            if (active) {
                context.virtualMouse().setMode(VirtualMouseMode.ENABLED);
            }
        }

        @Override
        public void collectSnapPoints(Consumer<SnapPoint> consumer, Runnable next) {
            ControlifyCompat.collectSnapTargets((x, y, range) -> consumer.accept(new SnapPoint(x, y, range)));
            next.run();
        }
    }
}
