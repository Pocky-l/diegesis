package com.pockyl.diegesis.fabric.compat;

import com.pockyl.diegesis.impl.client.focus.FocusScreen;
import dev.isxander.controlify.api.vmousesnapping.SnapPoint;
import dev.isxander.controlify.screenop.ScreenProcessor;
import dev.isxander.controlify.screenop.ScreenProcessorFactory;
import dev.isxander.controlify.virtualmouse.VirtualMouseBehaviour;
import org.joml.Vector2i;

import java.util.function.Consumer;

/**
 * Legacy Controlify 3.x integration compiled against Controlify 3.5.3.
 */
public final class ControlifyV3Compat {
    private ControlifyV3Compat() {}

    public static void init() {
        ScreenProcessorFactory.registerProvider(FocusScreen.class, FocusScreenProcessor::new);
    }

    public static void collectSnapPoints(Consumer<SnapPoint> consumer) {
        ControlifyCompat.collectSnapTargets((x, y, range) -> consumer.accept(new SnapPoint(new Vector2i(x, y), range)));
    }

    public static final class FocusScreenProcessor extends ScreenProcessor<FocusScreen> {
        public FocusScreenProcessor(FocusScreen screen) {
            super(screen);
        }

        @Override
        public VirtualMouseBehaviour virtualMouseBehaviour() {
            return VirtualMouseBehaviour.ENABLED;
        }
    }
}
