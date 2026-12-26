package com.pockyl.diegesis.impl.client.focus;

import com.pockyl.diegesis.DiegesisMod;

import java.lang.reflect.Method;
import java.util.function.Predicate;

/**
 * Keeps camera mods off the camera while it is at a station. Real Camera binds the camera to the player model's head, and besides its
 * own hook at the end of the camera's setup it sets the camera's position once more just before the frame's frustum is built: the
 * station's view kept its angle but not its place, and the work was off screen. Real Camera lets other mods switch it off by a
 * condition (Freecam does); the condition here is working at a station, the flights in and out included.
 *
 * <p>Mods that place the camera only in the camera's setup, as Perspective API does for Leawind's Third Person, need nothing here: the
 * station's camera hook runs after theirs ({@code CameraMixin}).
 *
 * <p>First-person Model draws the player's own body, headless, for a camera in the player's eyes. The station's camera is not
 * there, and the working player's own body is not drawn at a station: without a word to that mod the headless body stood at the
 * station in the middle of the shot. It asks registered handlers whether to keep out; the answer here is working at a station.
 * While a mod of ours draws the player's own hand that is not enough: asked to keep its body out it still cancels the game's hands,
 * ours with them. So it is switched off for that time, as its own key does it ({@link #bodyAside}).
 */
public final class CameraMods {
    private static boolean done;
    private static boolean bodyDone;
    /** First-person Model's own switch; null without that mod. */
    private static Method bodyIsOn;
    private static Method switchBody;
    /** Whether it is off because of us. */
    private static boolean switchedOff;

    private CameraMods() {
    }

    /** Hands the camera to the stations while one is worked at, once per game. */
    static void giveWay() {
        if (done) {
            return;
        }
        done = true;
        realCamera();
    }

    /** Keeps First-person Model's body away where ours needs the view; from the first client tick on, once per game. */
    public static void firstPersonModel() {
        if (bodyDone) {
            return;
        }
        bodyDone = true;
        Class<?> api = load("dev.tr7zw.firstperson.api.FirstPersonAPI");
        Class<?> handler = load("dev.tr7zw.firstperson.api.ActivationHandler");
        if (api == null || handler == null) {
            return;
        }
        try {
            // Its interface is known only by name here: a proxy answers its one question.
            Object keepsOut = java.lang.reflect.Proxy.newProxyInstance(handler.getClassLoader(), new Class<?>[] {handler},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "preventFirstperson" -> FocusController.get().isActive();
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "toString" -> "Diegesis";
                        default -> null;
                    });
            api.getMethod("registerPlayerHandler", Object.class).invoke(null, keepsOut);
            bodyIsOn = api.getMethod("isEnabled");
            switchBody = api.getMethod("setEnabled", boolean.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not keep First-person Model's body out of the stations' and hands' way", e);
        }
    }

    /**
     * Once a frame, before anything of it is drawn: First-person Model off while a mod of ours has a hand in the first person, and
     * on again after it. The switch is not in its config file. Pressed by the player meanwhile, its key means off for good.
     */
    public static void bodyAside(boolean taken) {
        if (switchBody == null || !taken && !switchedOff) {
            return;
        }
        try {
            if (!taken) {
                switchedOff = false;
                switchBody.invoke(null, true);
            } else if ((Boolean) bodyIsOn.invoke(null)) {
                switchedOff = !switchedOff;
                switchBody.invoke(null, false);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not switch First-person Model for a hand; it is not asked again", e);
            switchBody = null;
        }
    }

    private static void realCamera() {
        Class<?> helper = load("com.xtracr.realcamera.compat.DisableHelper");
        if (helper == null) {
            return;
        }
        try {
            // Its main switch: an entry whose conditions are or-ed, tested with the camera's player every frame.
            Object mainFeature = helper.getField("MAIN_FEATURE").get(null);
            Predicate<Object> atStation = entity -> FocusController.get().isActive();
            mainFeature.getClass().getMethod("registerOr", Predicate.class).invoke(mainFeature, atStation);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not keep Real Camera off the stations' camera", e);
        }
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name, false, CameraMods.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }
}
