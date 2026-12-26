package com.pockyl.diegesis.impl.client.body;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

import com.pockyl.diegesis.DiegesisMod;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;

/**
 * Other mods that pose or draw the player. Most pose the game's own model parts, and the station's stance is laid over what
 * they left (the model hook runs after theirs), so they need nothing here: Not Enough Animations, a Figura avatar that follows
 * the vanilla parts.
 *
 * <p>playerAnimator plays whole animations on a player, and some mods keep one playing always (Serious Player Animations:
 * standing, walking). With such a set installed the station's model comes first: the player's animations fade out of that
 * player's draw as the model sets off and into it again as it comes back ({@link #silence}). They go on ticking meanwhile, so
 * nothing of theirs is lost. Without one, an animation that plays is an action (an emote): the model gives way to it.
 *
 * <p>A mod that draws the player with a model of its own (Epic Fight's battle mode, the others of {@link OtherAnimations})
 * owns that player for as long as it does: the station's model steps back (the player is drawn where they stand, as that mod
 * draws them) and comes back when the mod lets go. So does it for playerAnimator where its animations cannot be kept out.
 */
public final class BodyCompat {
    private static boolean looked;
    /** playerAnimator (Emotecraft's emotes, Better Combat's attacks): the player's animation stack and whether it plays. */
    private static Method animationOf;
    private static Method isActive;
    /** playerAnimator: where a player's processor keeps what it plays, and a stack that plays nothing to put there. */
    private static Field played;
    private static Object nothing;
    /** A stand-in for a player's stack that plays it weakened, and what it needs of playerAnimator's vector for that. */
    private static Object fading;
    private static final Fade FADE = new Fade();
    private static Method subtract;
    private static Method scale;
    private static Method add;
    /** The processor that plays nothing for the draw going on, and what it played before. */
    private static Object silenced;
    private static Entity silencedPlayer;
    private static Object silencedPlayed;
    /** Epic Fight: the player's patch, and whether it draws the player with its own armature (its battle mode). */
    private static Method patchOf;
    private static Class<?> patchType;
    private static Method overridesRender;

    private BodyCompat() {
    }

    /**
     * Whether another mod owns the look of {@code player} now: it draws the whole model, or an action of its plays there (an
     * emote started at the station). Sets that play all the time are silenced instead ({@link OtherAnimations}).
     */
    static boolean yields(AbstractClientPlayer player) {
        look();
        return played == null && playsAnimation(player) || OtherAnimations.takesFromStation(player);
    }

    private static void look() {
        if (!looked) {
            looked = true;
            findPlayerAnimator();
            findEpicFight();
        }
    }

    /**
     * Before a player whose model is at a station is drawn: till {@link #restore}, playerAnimator plays on them only
     * {@code theirs} of what it would (0 nothing, 1 all of it), the rest being the pose the game gave. At 0 the model, its
     * armour and what it holds are posed by the game and the station only.
     */
    static void silence(AbstractClientPlayer player, float theirs) {
        if (!looked) {
            looked = true;
            findPlayerAnimator();
            findEpicFight();
        }
        if (played == null || silenced != null || theirs >= 0.999F || !animationOf.getDeclaringClass().isInstance(player)) {
            return;
        }
        try {
            Object processor = animationOf.invoke(player);
            if (processor == null) {
                return;
            }
            Object before = played.get(processor);
            if (theirs <= 0.001F) {
                played.set(processor, nothing);
            } else {
                FADE.inner = before;
                FADE.weight = theirs;
                played.set(processor, fading);
            }
            silenced = processor;
            silencedPlayer = player;
            silencedPlayed = before;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not keep playerAnimator's animations out of a station's model; the model steps"
                    + " back for them instead", e);
            played = null;
        }
    }

    /** After that draw: the player's animations are theirs again. A draw of something else inside it changes nothing. */
    static void restore(Entity drawn) {
        if (silenced == null || silencedPlayer != drawn) {
            return;
        }
        Object processor = silenced;
        silenced = null;
        silencedPlayer = null;
        try {
            played.set(processor, silencedPlayed);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not give a player's animations back to playerAnimator", e);
        }
        silencedPlayed = null;
        FADE.inner = null;
    }

    /**
     * A player's animation, weakened: every transform it gives is taken only {@link #weight} of the way from the value it
     * was given (the game's pose, or nothing for the whole body and the bends). All else is the animation's own answer.
     */
    private static final class Fade implements InvocationHandler {
        private Object inner;
        private float weight;

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            try {
                Object result = method.invoke(inner, args);
                if (result == null || args == null || args.length != 4 || !method.getName().equals("get3DTransform")) {
                    return result;
                }
                return add.invoke(args[3], scale.invoke(subtract.invoke(result, args[3]), weight));
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    /** Whether an animation of a mod on playerAnimator plays on {@code player} (an emote, a weapon's swing). */
    public static boolean playsAnimation(AbstractClientPlayer player) {
        look();
        if (animationOf == null || !animationOf.getDeclaringClass().isInstance(player)) {
            return false;
        }
        try {
            Object animation = animationOf.invoke(player);
            return animation != null && (Boolean) isActive.invoke(animation);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask playerAnimator about a player's animation; it is not asked again", e);
            animationOf = null;
            return false;
        }
    }

    static boolean drawnByEpicFight(AbstractClientPlayer player) {
        look();
        if (patchOf == null) {
            return false;
        }
        try {
            Object patch = patchOf.invoke(null, player, patchType);
            return patch != null && (Boolean) overridesRender.invoke(patch);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask Epic Fight how it draws a player; it is not asked again", e);
            patchOf = null;
            return false;
        }
    }

    private static void findPlayerAnimator() {
        try {
            Class<?> animated = Class.forName("dev.kosmx.playerAnim.impl.IAnimatedPlayer", false, BodyCompat.class.getClassLoader());
            Method stack = animated.getMethod("playerAnimator_getAnimation");
            isActive = stack.getReturnType().getMethod("isActive");
            animationOf = stack;
            findPlayed(stack.getReturnType());
        } catch (ClassNotFoundException | LinkageError e) {
            animationOf = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("playerAnimator is here but not as expected: its animations and the stations' may mix", e);
            animationOf = null;
        }
    }

    /** The field of playerAnimator's processor that holds the animation stack; without it the model yields as before. */
    private static void findPlayed(Class<?> applier) {
        try {
            Class<?> stackType = Class.forName("dev.kosmx.playerAnim.api.layered.AnimationStack", false,
                    BodyCompat.class.getClassLoader());
            Class<?> animationType = Class.forName("dev.kosmx.playerAnim.api.layered.IAnimation", false,
                    BodyCompat.class.getClassLoader());
            Field found = null;
            for (Class<?> type = applier; type != null && found == null; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && field.getType() == animationType) {
                        found = field;
                        break;
                    }
                }
            }
            if (found == null) {
                throw new NoSuchFieldException("no " + animationType.getName() + " in " + applier.getName());
            }
            found.setAccessible(true);
            nothing = stackType.getConstructor().newInstance();
            Class<?> vector = animationType.getMethod("get3DTransform", String.class,
                    Class.forName("dev.kosmx.playerAnim.api.TransformType", false, BodyCompat.class.getClassLoader()),
                    float.class, Class.forName("dev.kosmx.playerAnim.core.util.Vec3f", false, BodyCompat.class.getClassLoader()))
                    .getReturnType();
            subtract = vector.getMethod("subtract", vector);
            scale = vector.getMethod("scale", float.class);
            add = vector.getMethod("add", vector);
            fading = Proxy.newProxyInstance(animationType.getClassLoader(), new Class<?>[] {animationType}, FADE);
            played = found;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            DiegesisMod.LOGGER.warn("playerAnimator's animations cannot be kept out of a station's model here: the model steps"
                    + " back while one plays", e);
            played = null;
        }
    }

    private static void findEpicFight() {
        try {
            ClassLoader loader = BodyCompat.class.getClassLoader();
            Class<?> capabilities = Class.forName("yesman.epicfight.world.capabilities.EpicFightCapabilities", false, loader);
            patchType = Class.forName("yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch", false, loader);
            overridesRender = patchType.getMethod("overrideRender");
            patchOf = capabilities.getMethod("getEntityPatch", Entity.class, Class.class);
        } catch (ClassNotFoundException | LinkageError e) {
            patchOf = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Epic Fight is here but not as expected: its model and the stations' may mix", e);
            patchOf = null;
        }
    }
}
