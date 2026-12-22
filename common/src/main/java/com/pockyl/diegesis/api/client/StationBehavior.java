package com.pockyl.diegesis.api.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.state.StationState;

/**
 * Client-side code of a station: animations, sounds and effects that react to the state and to what the player does.
 * Optional - a station works without one. Register it with {@link DiegesisClient#registerBehavior}; one object is
 * created per station shown on this client (in use by the local player, by someone nearby, or idle), so it may keep
 * per-station fields. All methods run on the render thread and have empty defaults.
 *
 * <p>For a client-only station this is the whole client logic; for a server station it is purely visual - real changes
 * go through the server ({@link StationView#sendAction}).
 */
public interface StationBehavior {
    /**
     * The scene's nodes are new: once when the station appears, and again when the scene is reloaded (F3+T). What code
     * did to the old nodes (moves, visuals, tooltips) is gone; put it back here.
     */
    default void onSceneReady(StationView view) {
    }

    /** The local player started working at the station. */
    default void onOpen(StationView view) {
    }

    /** The local player stopped working at the station. */
    default void onClose(StationView view) {
    }

    /** Every client tick while the station is shown. */
    default void tick(StationView view) {
    }

    /**
     * Whether the scene still stands in for the block although nobody works at the station any more: a lid still closing, a
     * door swinging shut. While true, a station that {@code hidesBlock()} keeps its block hidden, so draw the scene's copy of
     * the block until this turns false ({@code StationView.isBlockHidden} says when it is gone). Asked every frame and tick.
     */
    default boolean holdsBlock(StationView view) {
        return false;
    }

    /** Every frame before the station is drawn; {@code deltaSeconds} since the previous frame, for smooth animation. */
    default void frame(StationView view, float deltaSeconds) {
    }

    /** Slots, controls, tanks, outputs or the station's data changed (by any player, or by the server's logic). */
    default void onStateChanged(StationView view, StationState.Changes changes) {
    }

    /** The local player did something in the scene. */
    default void onEvent(StationView view, SceneEvent event) {
    }

    /**
     * The local player clicked a node with {@code stack} on the cursor, before the stack goes anywhere: dipping a bowl into a soup,
     * touching a tool to a part. Return true when that was handled here, usually with {@code view.sendAction}; the stack then stays
     * on the cursor and no slot sees the click. Any node with a hit box counts, and a stack let go there after a drag too.
     *
     * @param shift whether shift is held: for doing it to the whole stack at once
     */
    default boolean onItemClick(StationView view, String node, ItemStack stack, int button, boolean shift) {
        return false;
    }

    /**
     * A tracked hand (VR) shut at the station, before the library takes hold of anything with it: for a station whose things are
     * taken by hand in its own way (an ornament off a tree into the fist with {@link StationView#takeIntoHand}). {@code node} is
     * the node the palm is at, null when it is at none (the station's own code may still find what is near the palm by
     * {@link StationView#trackedHand(net.minecraft.world.InteractionHand)}). Return true when that grip was handled here: the
     * library then does nothing more with it. Never with the mouse, and not for a hand that already holds a thing in its fist.
     * Experimental, see {@link TrackedHand}.
     */
    default boolean onHandGrip(StationView view, net.minecraft.world.InteractionHand hand, String node) {
        return false;
    }

    /**
     * Whether a grip of the tracked hand (VR) would be the station's own just now ({@link #onHandGrip} would take it): the palm
     * at a thing the station's code finds itself, not at a node. Asked before the grip, so the VR mod lets the library have the
     * button instead of the game; a grip the library does not want goes to the game. Never with the mouse. Experimental, see
     * {@link TrackedHand}.
     */
    default boolean wantsHand(StationView view, net.minecraft.world.InteractionHand hand) {
        return false;
    }

    /**
     * A tracked hand (VR) opened with {@code stack} in its fist, the station open for the hands, before the library lays it into
     * a slot, hangs it at the belt or lets it fly: for a station that takes things from the hand in its own way (an ornament hung
     * on the branch the fist is at). Take it with {@link StationView#layFromHand} and return true; what the fist still held then
     * goes back into its stack. False lets the library go on as usual. Never with the mouse. Experimental, see
     * {@link TrackedHand}.
     */
    default boolean onHandLetGo(StationView view, net.minecraft.world.InteractionHand hand, ItemStack stack) {
        return false;
    }

    /**
     * How a held station's scene lies on the tracked hand (VR) that holds its item, asked as the station opens and once a frame
     * while it rides there: for a mod whose own code knows the numbers (the player's setting for how a rod lies in the hand),
     * the same ones its {@link HandLook} draws the item with, so that nothing jumps as the scene opens. {@code own} is what the
     * scene says ({@code "on_hand"}), or an added behaviour before this one. Answering something for a scene that says nothing
     * puts it on the hand too; whether it rides is settled as it opens, and an empty answer later leaves the scene as it lies.
     * Never asked at block stations and with the mouse. Experimental, see {@link TrackedHand}.
     */
    default java.util.Optional<com.pockyl.diegesis.api.scene.OnHand> onHand(StationView view,
            java.util.Optional<com.pockyl.diegesis.api.scene.OnHand> own) {
        return own;
    }

    /**
     * The local player turned the mouse wheel over the scene, {@code node} under the cursor (null over nothing), before the
     * library turns a control or a placed object with it: going up or down a tower, leafing through something. Return true when
     * that was handled here.
     *
     * @param amount the wheel's turn, positive away from the player (up)
     */
    default boolean onScroll(StationView view, String node, double amount) {
        return false;
    }

    /**
     * A tracked hand's finger (VR) went down on the {@code touch_screen} node: what a drag from there does. 0 (the default) drags, as
     * the mouse button held does. More than 0 scrolls the list under the finger, which follows it: {@link #onScroll} is called
     * with parts of a step, and the number is how far one step of the wheel moves the content, in the node's own pixels (the
     * height of a row, often). The touch is then a press only when it comes up without a drag. Ask {@code pointerOn} for the
     * place. Never with the mouse. Experimental, see {@link TrackedHand}.
     */
    default float touchScroll(StationView view, String node) {
        return 0.0F;
    }

    /**
     * A key went down while the local player works at the station, before the library's own keys (leaving, going over, the slot and
     * drop keys). Return true to take it: the library then does nothing with it. Repeats of a held key come too. Take only what
     * the station needs at that moment (typing into a field it shows), or the player loses the library's keys.
     *
     * @param keyCode   the key, as {@code InputConstants} numbers it ({@code InputConstants.KEY_*}; on Minecraft 26.1.2 a GLFW key
     *                  code, on 26.3 an SDL scancode: compare with {@code InputConstants.KEY_*}, never with GLFW's or SDL's own)
     * @param scanCode  the keyboard's scancode of the key (GLFW; on 26.3 the SDL keycode)
     * @param modifiers the modifier bits (shift, control, alt)
     */
    default boolean onKey(StationView view, int keyCode, int scanCode, int modifiers) {
        return false;
    }

    /** A character was typed while the local player works at the station. Return true to take it. */
    default boolean onChar(StationView view, char character, int modifiers) {
        return false;
    }

    /**
     * Worked by tracked hands (VR), typing is over while text was still wanted ({@link DiegesisClient#textInput}): the player pressed
     * Escape, put the VR mod's keyboard away or went over to another station. By default it is told as Escape to {@link #onKey};
     * override it where Escape does more than leave the text field. Never with the mouse. Experimental, see {@link TrackedHand}.
     */
    default void onTypingEnd(StationView view) {
        onKey(view, org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
    }

    /**
     * Shift + click on a stack of the player's inventory while working at the station. Return true when the station takes care
     * of it (it sends its own action); false lets the library move the stack into the station's slots as usual. It comes through
     * {@link #onInventoryClick}'s default: a behaviour that overrides that one sees Shift clicks there.
     *
     * @param slot  the inventory slot, 0-35
     * @param stack what lies there
     */
    default boolean onInventoryShiftClick(StationView view, int slot, ItemStack stack) {
        return false;
    }

    /**
     * A left or right click on a slot of the player's inventory while working at the station, with nothing on the cursor, before
     * the library picks the stack up or moves it. Return true when the station takes care of it (it sends its own action): the
     * click then does nothing else, no pick-up, no move, no drag after it. By default a click with Shift goes to
     * {@link #onInventoryShiftClick}, every other click to the library as usual.
     * <p>
     * Not offered: clicks with a stack on the cursor (putting down, spreading, gathering by double click), the middle button,
     * and the keys over a slot (1-9, swap hands, drop). A double click on a stack comes as two clicks when the station takes
     * the first; a Mouse Tweaks drag with Shift offers every slot it passes as a Shift click.
     *
     * @param slot   the inventory slot, 0-35
     * @param stack  what lies there, empty for an empty slot
     * @param button 0 for the left button, 1 for the right
     * @param shift  whether Shift is held
     */
    default boolean onInventoryClick(StationView view, int slot, ItemStack stack, int button, boolean shift) {
        return shift && onInventoryShiftClick(view, slot, stack);
    }

    /** The station logic played an effect ({@code StationContext.effect}); runs after the effect itself. */
    default void onEffect(StationView view, Identifier effect, String node, CompoundTag data) {
    }

    /** A menu-backed station's vanilla menu arrived from the server: {@link StationView#menu()} is there from now on. */
    default void onMenuOpened(StationView view) {
    }

    /** A menu-backed station ended without the local player leaving: the camera flies back on its own. */
    default void onMenuRefused(StationView view, MenuRefusal why) {
    }

    @FunctionalInterface
    interface Factory {
        StationBehavior create(StationView view);
    }
}
